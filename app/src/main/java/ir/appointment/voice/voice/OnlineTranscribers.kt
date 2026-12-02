package ir.appointment.voice.voice

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private fun HttpURLConnection.readResponseBody(code: Int): String =
    (if (code in 200..299) inputStream else errorStream)
        ?.bufferedReader()?.use { it.readText() } ?: ""

/**
 * Online speech-to-text via Google Gemini.
 *
 * Models from [ModelInfo.GEMINI_MODEL_CANDIDATES] are tried in order, strongest first (the
 * dedicated gemini-3.5-transcribe model, then general Flash models). A model is skipped over —
 * and put on a short "cooldown" so the next recordings don't waste time retrying it right away —
 * when it is unknown/retired (404), out of quota or rate-limited (429), overloaded (5xx), rejects
 * the request, or returns no text for audio that isn't silent. Problems no other model could fix
 * (invalid API key, unsupported region, no network) stop immediately with a clear message.
 */
class GeminiTranscriber(
    private val apiKey: String,
    private val onModelUsed: (String) -> Unit = {}
) : TranscriptionEngine {

    private sealed class CallResult {
        data class Text(val text: String) : CallResult()

        /** This model can't serve the request right now; try the next one. */
        data class TryNext(
            val message: String,
            val httpCode: Int = 0,
            val cooldownMs: Long = 60_000L,
            val blank: Boolean = false
        ) : CallResult()

        data class Fatal(val message: String) : CallResult()
    }

    override suspend fun transcribe(wavFilePath: String): Result<String> {
        val file = File(wavFilePath)
        if (!file.exists()) return Result.failure(IllegalStateException("فایل صوتی یافت نشد"))
        if (apiKey.isBlank()) return Result.failure(IllegalStateException("کلید API جمینای تنظیم نشده است"))

        return try {
            val audioBase64 = Base64.getEncoder().encodeToString(file.readBytes())
            val now = System.currentTimeMillis()
            val all = ModelInfo.GEMINI_MODEL_CANDIDATES
            val available = all.filter { (cooldownUntil[it] ?: 0L) <= now }
            // If every model is cooling down, ignore the cooldowns rather than failing outright.
            val toTry = if (available.isEmpty()) all else available

            var lastMessage = "پاسخی از Gemini دریافت نشد."
            var attempts = 0
            var blankAttempts = 0
            for (model in toTry) {
                attempts++
                val result: CallResult = if (model == ModelInfo.GEMINI_DEDICATED_TRANSCRIBE_MODEL) {
                    val first = callDedicatedModel(model, audioBase64, withVocabulary = true)
                    // A 400 may be the custom-vocabulary option being rejected: retry once without it.
                    if (first is CallResult.TryNext && first.httpCode == 400) {
                        callDedicatedModel(model, audioBase64, withVocabulary = false)
                    } else {
                        first
                    }
                } else {
                    callGeneralModel(model, audioBase64)
                }

                when (result) {
                    is CallResult.Text -> {
                        cooldownUntil.remove(model)
                        onModelUsed(model)
                        return Result.success(TranscriptRepair.repair(result.text))
                    }
                    is CallResult.TryNext -> {
                        cooldownUntil[model] = System.currentTimeMillis() + result.cooldownMs
                        lastMessage = result.message
                        if (result.blank) blankAttempts++
                    }
                    is CallResult.Fatal -> return Result.failure(Exception(result.message))
                }
            }
            // Every model answered but none heard any speech: report "no speech", not an error.
            if (attempts > 0 && blankAttempts == attempts) {
                Result.success("")
            } else {
                Result.failure(Exception(lastMessage))
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطا در ارتباط با Gemini: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    /** Dedicated speech-to-text model, via the Interactions API (Persian language + vocabulary hints). */
    private fun callDedicatedModel(model: String, audioBase64: String, withVocabulary: Boolean): CallResult {
        val transcriptionConfig = JSONObject().put("language_codes", JSONArray().put("fa-IR"))
        if (withVocabulary) {
            transcriptionConfig.put("custom_vocabulary", JSONArray(ModelInfo.GEMINI_CUSTOM_VOCABULARY))
        }
        val requestBody = JSONObject()
            .put("model", model)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("type", "audio")
                        .put("data", audioBase64)
                        .put("mime_type", "audio/wav")
                )
            )
            .put("generation_config", JSONObject().put("transcription_config", transcriptionConfig))

        val (code, body) = post("https://generativelanguage.googleapis.com/v1beta/interactions", requestBody)
        if (code !in 200..299) return errorResult(model, code, body)

        val text = extractInteractionText(JSONObject(body))
        // Silence is filtered out before we get here, so "no text" from this model means it
        // failed (it has had such bugs) — move on, and don't retry it for a few minutes.
        return if (text.isBlank()) {
            CallResult.TryNext("مدل «$model» متنی برنگرداند.", code, 10 * 60_000L, blank = true)
        } else {
            CallResult.Text(text)
        }
    }

    /** General Gemini model, via generateContent with a transcription prompt. */
    private fun callGeneralModel(model: String, audioBase64: String): CallResult {
        val requestBody = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", PROMPT))
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject().put("mime_type", "audio/wav").put("data", audioBase64)
                                )
                            )
                    )
                )
            )
            put("generationConfig", JSONObject().put("temperature", 0))
        }

        val (code, body) = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            requestBody
        )
        if (code !in 200..299) return errorResult(model, code, body)
        return parseGenerateContent(model, body)
    }

    private fun post(url: String, body: JSONObject): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        return code to conn.readResponseBody(code)
    }

    private fun errorResult(model: String, code: Int, body: String): CallResult = when {
        body.contains("API_KEY_INVALID") || body.contains("API key not valid") ->
            CallResult.Fatal("کلید API جمینای نامعتبر است. آن را در تنظیمات دوباره بررسی کنید.")
        body.contains("location is not supported", ignoreCase = true) ->
            CallResult.Fatal("Gemini از موقعیت جغرافیایی شما پشتیبانی نمی‌کند (فیلترشکن لازم است).")
        code == 401 || code == 403 ->
            CallResult.TryNext(
                "دسترسی به مدل «$model» رد شد (کلید محدودشده یا مدل برای حساب شما فعال نیست).",
                code, 30 * 60_000L
            )
        code == 404 ->
            CallResult.TryNext("مدل «$model» در Gemini یافت نشد (احتمالاً منسوخ شده).", code, 6 * 3_600_000L)
        code == 429 ->
            CallResult.TryNext("سهمیه‌ی رایگان مدل «$model» تمام شده یا درخواست‌ها زیاد است.", code, 3 * 60_000L)
        code >= 500 ->
            CallResult.TryNext("سرور Gemini موقتاً در دسترس نیست (کد $code).", code, 60_000L)
        else ->
            CallResult.TryNext("خطای Gemini برای مدل «$model» (کد $code).", code, 10 * 60_000L)
    }

    private fun parseGenerateContent(model: String, body: String): CallResult {
        val json = JSONObject(body)
        val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            return if (blockReason.isNotBlank()) {
                CallResult.Fatal("Gemini این صدا را پردازش نکرد ($blockReason).")
            } else {
                CallResult.TryNext("مدل «$model» پاسخی برنگرداند.", 200, 60_000L, blank = true)
            }
        }
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (part.optBoolean("thought", false)) continue
                    append(part.optString("text", ""))
                }
            }
        }.trim()
        return when {
            text == EMPTY_MARKER -> CallResult.Text("") // the model itself says: no intelligible speech
            text.isBlank() -> CallResult.TryNext("مدل «$model» متنی برنگرداند.", 200, 60_000L, blank = true)
            else -> CallResult.Text(text)
        }
    }

    /** Reads the transcript from an Interactions-API response (current "steps" format, with
     * fallbacks for the older flat "outputs" format and a plain "output_text" field). */
    private fun extractInteractionText(json: JSONObject): String {
        val sb = StringBuilder()
        val steps = json.optJSONArray("steps")
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val item = content.optJSONObject(j) ?: continue
                    if (item.optString("type") == "text") sb.append(item.optString("text", ""))
                }
            }
        }
        if (sb.isBlank()) {
            val outputs = json.optJSONArray("outputs")
            if (outputs != null) {
                for (i in 0 until outputs.length()) {
                    val item = outputs.optJSONObject(i) ?: continue
                    if (item.optString("type") == "text") sb.append(item.optString("text", ""))
                }
            }
        }
        if (sb.isBlank()) sb.append(json.optString("output_text", ""))
        return sb.toString().trim()
    }

    private companion object {
        const val EMPTY_MARKER = "[EMPTY]"
        val PROMPT = """
            Transcribe this audio recording exactly as spoken. The language is Persian (Farsi), spoken in a casual, colloquial style. Write the transcript in Persian script.
            Rules:
            - Output ONLY the transcript text: no introduction, no translation, no explanations, no timestamps, no quotation marks.
            - Do not correct grammar and do not add words that were not said.
            - If the recording contains no intelligible speech (only silence or noise), output exactly: $EMPTY_MARKER
        """.trimIndent()

        /** model -> time (epoch ms) until which it is skipped after a failure, so a model that is
         * retired / out of quota / buggy isn't retried (and doesn't slow down) every single recording.
         * Lives only as long as the app process, so everything is retried after a restart. */
        val cooldownUntil = ConcurrentHashMap<String, Long>()
    }
}

/**
 * Online speech-to-text via ElevenLabs Scribe (multipart upload to /v1/speech-to-text).
 */
class ElevenLabsTranscriber(private val apiKey: String) : TranscriptionEngine {

    override suspend fun transcribe(wavFilePath: String): Result<String> {
        val file = File(wavFilePath)
        if (!file.exists()) return Result.failure(IllegalStateException("فایل صوتی یافت نشد"))
        if (apiKey.isBlank()) return Result.failure(IllegalStateException("کلید API ElevenLabs تنظیم نشده است"))

        return try {
            val boundary = "----VoiceCalBoundary${UUID.randomUUID()}"
            val conn = (URL("https://api.elevenlabs.io/v1/speech-to-text")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("xi-api-key", apiKey)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }

            conn.outputStream.use { out ->
                fun field(name: String, value: String) {
                    out.write("--$boundary\r\n".toByteArray())
                    out.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
                    out.write("$value\r\n".toByteArray())
                }
                field("model_id", ModelInfo.ELEVENLABS_MODEL_ID)
                field("language_code", "fas") // Persian
                field("tag_audio_events", "false") // no "(laughter)" / "(music)" tags inside the text

                out.write("--$boundary\r\n".toByteArray())
                out.write("Content-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\n".toByteArray())
                out.write("Content-Type: audio/wav\r\n\r\n".toByteArray())
                FileInputStream(file).use { it.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }

            val code = conn.responseCode
            val body = conn.readResponseBody(code)

            if (code in 200..299) {
                val text = JSONObject(body).optString("text", "").trim()
                Result.success(TranscriptRepair.repair(text))
            } else {
                Result.failure(Exception(friendlyError(code, body)))
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطا در ارتباط با ElevenLabs: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    private fun friendlyError(code: Int, body: String): String = when {
        body.contains("quota_exceeded") ->
            "سهمیه‌ی رایگان ماهانه‌ی ElevenLabs تمام شده است."
        body.contains("unusual_activity") ->
            "ElevenLabs استفاده‌ی رایگان را به‌دلیل «فعالیت غیرعادی» مسدود کرده است (معمولاً هنگام استفاده از VPN)."
        code == 401 || code == 403 ->
            "کلید API ElevenLabs نامعتبر است. آن را در تنظیمات دوباره بررسی کنید."
        code == 429 -> "تعداد درخواست‌های ElevenLabs زیاد است؛ کمی بعد دوباره امتحان کنید."
        code >= 500 -> "سرور ElevenLabs موقتاً در دسترس نیست. بعداً دوباره امتحان کنید."
        else -> "خطای ElevenLabs (کد $code)."
    }
}
