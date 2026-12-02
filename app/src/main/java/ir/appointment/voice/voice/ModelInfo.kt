package ir.appointment.voice.voice

import ir.appointment.voice.data.OnlineProvider

/** Single source of truth for which online models are in use — referenced both by
 * the actual API calls and by the "About" screen, so they can never drift apart. */
object ModelInfo {
    // --- Groq (speech-to-text) ---
    const val TRANSCRIPTION_MODEL_ID = "whisper-large-v3"
    const val TRANSCRIPTION_MODEL_DISPLAY = "Whisper Large v3 (Groq)"

    // --- Groq (smart extraction, used with ANY speech-to-text provider if a Groq key is set) ---
    const val EXTRACTION_MODEL_ID = "openai/gpt-oss-120b"
    const val EXTRACTION_MODEL_DISPLAY = "GPT-OSS 120B (Groq)"

    // --- Google Gemini (speech-to-text) ---
    // Tried IN THIS ORDER, strongest first; the next one is used only when a model fails
    // (unknown/retired, quota used up, overloaded, returns nothing, rejects the request).
    //  1. gemini-3.5-transcribe : Google's dedicated speech-to-text model (public preview since
    //     Aug 2026), explicitly lists Farsi (fa-IR) and supports custom vocabulary.
    //  2. gemini-3.8-flash      : newest general Flash model confirmed in Google's docs.
    //  3. gemini-3.6-flash      : general Flash model reported to transcribe correctly over REST.
    //  4. gemini-3.5-flash-lite : lightest/cheapest, last resort (largest free daily quota).
    // NOTE: no public Persian benchmark ranks these models; the order follows "dedicated ASR
    // model first, then general models from most to least capable". Model names change often —
    // to adapt, just edit this list (the first entry may be the dedicated model, see below).
    val GEMINI_MODEL_CANDIDATES = listOf(
        "gemini-3.5-transcribe",
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash-lite"
    )
    /** This one uses the dedicated Interactions-API transcription request (language + vocabulary);
     * every other candidate uses a normal generateContent request with a transcription prompt. */
    const val GEMINI_DEDICATED_TRANSCRIBE_MODEL = "gemini-3.5-transcribe"
    const val GEMINI_MODEL_DISPLAY = "Gemini (Google)"

    /** Hints for the dedicated model: place types, titles and names it tends to get wrong. */
    val GEMINI_CUSTOM_VOCABULARY = listOf(
        "درمانگاه", "دندانپزشکی", "بیمارستان", "آرایشگاه", "فیزیوتراپی",
        "ابوالفضل", "محمدرضا", "علیرضا", "امیرحسین", "فاطمه", "زهرا",
        "رزین‌شهر", "حاج آقا", "حاجیه خانم", "امشب", "پس‌فردا", "اردیبهشت", "شهریور"
    )

    // --- ElevenLabs (speech-to-text) ---
    const val ELEVENLABS_MODEL_ID = "scribe_v2"
    const val ELEVENLABS_MODEL_DISPLAY = "Scribe v2 (ElevenLabs)"

    fun transcriptionDisplay(provider: OnlineProvider): String = when (provider) {
        OnlineProvider.GROQ -> TRANSCRIPTION_MODEL_DISPLAY
        OnlineProvider.GEMINI -> GEMINI_MODEL_DISPLAY
        OnlineProvider.ELEVENLABS -> ELEVENLABS_MODEL_DISPLAY
    }

    /** Short provider name for the main-screen mode label. */
    fun providerShortName(provider: OnlineProvider): String = when (provider) {
        OnlineProvider.GROQ -> "Groq"
        OnlineProvider.GEMINI -> "Gemini"
        OnlineProvider.ELEVENLABS -> "ElevenLabs"
    }
}
