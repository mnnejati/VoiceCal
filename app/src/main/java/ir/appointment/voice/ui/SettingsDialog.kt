package ir.appointment.voice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.appointment.voice.BuildConfig
import ir.appointment.voice.data.OnlineProvider
import ir.appointment.voice.data.RecognitionMode
import ir.appointment.voice.data.SettingsStore
import ir.appointment.voice.ui.theme.AccentTeal
import ir.appointment.voice.ui.theme.TextSecondary
import ir.appointment.voice.voice.ModelInfo

@Composable
fun SettingsDialog(
    currentMode: RecognitionMode,
    currentProvider: OnlineProvider,
    currentApiKey: String,
    currentGeminiKey: String,
    currentElevenLabsKey: String,
    currentAlarmEnabled: Boolean,
    currentAlarmSoundUri: String,
    currentAlarmDurationSeconds: Int,
    currentReminderLeadMinutes: Int,
    onPickAlarmSound: (current: String, onPicked: (String) -> Unit) -> Unit,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    canScheduleExactAlarms: Boolean,
    onRequestExactAlarmPermission: () -> Unit,
    onSave: (RecognitionMode, OnlineProvider, String, String, String, Boolean, String, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(currentMode) }
    var provider by remember { mutableStateOf(currentProvider) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val lastGeminiModel = remember { SettingsStore(context).lastGeminiModelUsed }
    var apiKey by remember { mutableStateOf(currentApiKey) }
    var geminiKey by remember { mutableStateOf(currentGeminiKey) }
    var elevenLabsKey by remember { mutableStateOf(currentElevenLabsKey) }
    var alarmEnabled by remember { mutableStateOf(currentAlarmEnabled) }
    var alarmSoundUri by remember { mutableStateOf(currentAlarmSoundUri) }
    var alarmDurationText by remember { mutableStateOf(currentAlarmDurationSeconds.toString()) }
    var reminderLeadText by remember { mutableStateOf(currentReminderLeadMinutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیمات", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("تشخیص گفتار", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                Spacer(Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { mode = RecognitionMode.ONLINE }
                        .padding(vertical = 6.dp)
                ) {
                    RadioButton(selected = mode == RecognitionMode.ONLINE, onClick = { mode = RecognitionMode.ONLINE })
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text("آنلاین (Groq — رایگان)", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text("دقت بالا و سریع، کاملاً رایگان؛ نیاز به اینترنت و یک کلید API رایگان دارد.", fontSize = 11.5.sp, color = TextSecondary)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { mode = RecognitionMode.OFFLINE }
                        .padding(vertical = 6.dp)
                ) {
                    RadioButton(selected = mode == RecognitionMode.OFFLINE, onClick = { mode = RecognitionMode.OFFLINE })
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text("آفلاین (Vosk، روی خود گوشی)", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text("بدون نیاز به اینترنت؛ نیاز به دانلود دستی فایل مدل فارسی.", fontSize = 11.5.sp, color = TextSecondary)
                    }
                }

                if (mode == RecognitionMode.ONLINE) {
                    Spacer(Modifier.height(10.dp))
                    Text("سرویس تبدیل گفتار به متن (آنلاین)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    Spacer(Modifier.height(2.dp))

                    ProviderOption(provider == OnlineProvider.GROQ, { provider = OnlineProvider.GROQ }, "Groq — Whisper Large v3", "سریع و رایگان؛ دقت فارسی متوسط.")
                    ProviderOption(provider == OnlineProvider.GEMINI, { provider = OnlineProvider.GEMINI }, "Google Gemini", "دقت فارسی بهتر؛ ابتدا مدل اختصاصی تبدیل گفتار گوگل، و در صورت مشکل مدل‌های بعدی. کلید رایگان از aistudio.google.com/apikey (سهمیه‌ی محدود).")
                    ProviderOption(provider == OnlineProvider.ELEVENLABS, { provider = OnlineProvider.ELEVENLABS }, "ElevenLabs — Scribe v2", "دقت فارسی بالا؛ کلید از elevenlabs.io (سطح رایگان: سهمیه‌ی ماهانه، فقط استفاده‌ی غیرتجاری).")

                    Spacer(Modifier.height(8.dp))
                    when (provider) {
                        OnlineProvider.GROQ -> OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("کلید API از Groq") },
                            placeholder = { Text("gsk_...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OnlineProvider.GEMINI -> OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("کلید API از Google AI Studio") },
                            placeholder = { Text("AIza...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OnlineProvider.ELEVENLABS -> OutlinedTextField(
                            value = elevenLabsKey,
                            onValueChange = { elevenLabsKey = it },
                            label = { Text("کلید API از ElevenLabs") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "کلیدها فقط روی همین گوشی و به‌صورت محلی ذخیره می‌شوند. کلید Groq رایگان را از console.groq.com/keys بسازید.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )

                    if (provider != OnlineProvider.GROQ) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("کلید Groq (برای استخراج هوشمند اطلاعات — اختیاری)") },
                            placeholder = { Text("gsk_...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "استخراج تاریخ/ساعت/محل/شخص/موضوع همچنان با مدل زبانی Groq انجام می‌شود. بدون کلید Groq، فقط استخراج ساده‌ی آفلاین کار می‌کند و فیلد «موضوع» خالی می‌ماند.",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("آلارم یادآوری", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                        Text(
                            if (alarmEnabled) "فعال" else "غیرفعال — هیچ یادآوری‌ای نمایش داده نمی‌شود",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    Switch(checked = alarmEnabled, onCheckedChange = { alarmEnabled = it })
                }

                if (alarmEnabled) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reminderLeadText,
                        onValueChange = { reminderLeadText = it.filter(Char::isDigit).take(4) },
                        label = { Text("چند دقیقه قبل از زمان قرار یادآوری شود") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.AccessTime, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("پیش‌فرض ۳۰ دقیقه؛ عدد صفر یعنی دقیقاً همان لحظه‌ی شروع.", fontSize = 11.sp, color = TextSecondary)

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onPickAlarmSound(alarmSoundUri) { picked -> alarmSoundUri = picked }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (alarmSoundUri.isBlank()) "انتخاب آهنگ آلارم (پیش‌فرض سیستم)" else "تغییر آهنگ آلارم")
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = alarmDurationText,
                        onValueChange = { alarmDurationText = it.filter(Char::isDigit).take(3) },
                        label = { Text("مدت زمان پخش آلارم (ثانیه)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("بین ۳ تا ۱۲۰ ثانیه؛ پیش‌فرض ۱۵ ثانیه.", fontSize = 11.sp, color = TextSecondary)

                    if (!isIgnoringBatteryOptimizations) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestIgnoreBatteryOptimizations,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("افزایش قابلیت‌اطمینان آلارم", fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "بعضی گوشی‌ها (شیائومی، هواوی، سامسونگ و...) برای صرفه‌جویی باتری ممکن است اپ‌ها را در پس‌زمینه ببندند و مانع اجرای آلارم شوند. این دکمه از اندروید می‌خواهد این اپ را از آن محدودیت مستثنی کند.",
                            fontSize = 10.5.sp,
                            color = TextSecondary
                        )
                    }

                    if (!canScheduleExactAlarms) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestExactAlarmPermission,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("فعال‌کردن دقت بالای آلارم", fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "با این مجوز، یادآوری دقیقاً سر همان دقیقه‌ی تعیین‌شده اجرا می‌شود؛ بدون آن ممکن است چند دقیقه دیرتر برسد.",
                            fontSize = 10.5.sp,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                Text("درباره‌ی برنامه", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text("VoiceCal", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text("نسخه ${BuildConfig.VERSION_NAME}  •  آخرین بیلد: ${BuildConfig.BUILD_DATE}", fontSize = 11.5.sp, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text("توسعه‌دهنده: M.Nejati", fontSize = 12.5.sp, color = TextSecondary, fontWeight = FontWeight.Medium)

                if (mode == RecognitionMode.ONLINE) {
                    Spacer(Modifier.height(10.dp))
                    Text("مدل‌های آنلاین مورد استفاده:", fontSize = 11.5.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(3.dp))
                    Text("• تشخیص گفتار: ${ModelInfo.transcriptionDisplay(provider)}", fontSize = 11.sp, color = TextSecondary)
                    if (provider == OnlineProvider.GEMINI && lastGeminiModel.isNotBlank()) {
                        Text("   آخرین مدل Gemini که پاسخ داد: $lastGeminiModel", fontSize = 10.5.sp, color = TextSecondary)
                    }
                    Text("• استخراج اطلاعات: ${ModelInfo.EXTRACTION_MODEL_DISPLAY}", fontSize = 11.sp, color = TextSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val duration = alarmDurationText.toIntOrNull()?.coerceIn(3, 120) ?: 15
                val lead = reminderLeadText.toIntOrNull()?.coerceIn(0, 1440) ?: 30
                onSave(mode, provider, apiKey, geminiKey, elevenLabsKey, alarmEnabled, alarmSoundUri, duration, lead)
            }) {
                Text("ذخیره", color = AccentTeal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun ProviderOption(selected: Boolean, onSelect: () -> Unit, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(vertical = 4.dp)
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(4.dp))
        Column {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            Text(subtitle, fontSize = 11.sp, color = TextSecondary)
        }
    }
}
