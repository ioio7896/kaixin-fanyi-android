package com.localtranslate.hymt2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun SpeechDialog(initial: String, close: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { SpeechSettings(context) }
    var language by rememberSaveable { mutableStateOf(initial) }
    val locale = TranslationLanguages.locale(language) ?: Locale.CHINA
    var profile by remember(locale) { mutableStateOf(settings.read(locale)) }
    var speaker by remember { mutableStateOf<OfflineTextToSpeech?>(null) }
    var engineReady by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(context) {
        val engine = OfflineTextToSpeech(context, object : OfflineTextToSpeech.Listener {
            override fun onReady(ready: Boolean) {
                engineReady = ready
                if (!ready) error = "系统朗读服务不可用"
            }
            override fun onSpeakingChanged(speaking: Boolean) { playing = speaking }
            override fun onError(message: String) { error = message; playing = false }
        })
        speaker = engine
        onDispose { engine.close() }
    }
    val voices = remember(locale, engineReady, speaker) {
        if (engineReady) speaker?.available(locale).orEmpty() else emptyList()
    }
    fun update(value: SpeechProfile) {
        if (playing) speaker?.stop()
        if (engineReady) error = ""
        profile = value
        settings.save(locale, value)
    }
    var menu by remember { mutableStateOf(false) }
    val selected = voices.find { it.name == profile.voice }
    var sample by rememberSaveable(language) { mutableStateOf(sampleText(locale)) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("离线朗读") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("朗读语言", Modifier.weight(1f))
                    LanguagePicker("朗读", language, {
                        speaker?.stop()
                        if (engineReady) error = ""
                        language = it
                    }, true)
                }
                Box {
                    OutlinedButton(onClick = { menu = true }, enabled = voices.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()) {
                        Text((selected?.name ?: "自动选择音色") + " ▾")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("自动选择音色") }, onClick = {
                            update(profile.copy(voice = "")); menu = false
                        })
                        voices.forEach { voice ->
                            DropdownMenuItem(text = { Text(voice.name + " · " + voice.locale.toLanguageTag()) },
                                onClick = { update(profile.copy(voice = voice.name)); menu = false })
                        }
                    }
                }
                Text(when {
                    !engineReady && error.isEmpty() -> "正在加载离线音色…"
                    voices.isEmpty() -> "未找到离线音色，请在系统语音设置中安装。"
                    selected != null -> "地区 · " + selected.locale.toLanguageTag()
                    profile.voice.isNotEmpty() -> "原音色不可用，已回退到 " + voices.first().name
                    else -> "优先使用 " + voices.first().name
                }, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
                SpeechSlider("语速", profile.rate, 10, 40) { update(profile.copy(rate = it)) }
                SpeechSlider("音调", profile.pitch, 16, 24) { update(profile.copy(pitch = it)) }
                SpeechSlider("音量", profile.volume, 0, 20, true) { update(profile.copy(volume = it)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("同传积压时自动加速", Modifier.weight(1f))
                    Switch(profile.adaptive, { update(profile.copy(adaptive = it)) })
                }
                OutlinedTextField(sample, { sample = it }, label = { Text("试听内容") },
                    maxLines = 3, modifier = Modifier.fillMaxWidth())
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                Text("按语言自动保存，下次朗读生效。", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { update(SpeechProfile()) }) { Text("恢复当前语言默认值") }
            }
        },
        dismissButton = {
            TextButton(enabled = playing || (voices.isNotEmpty() && sample.isNotBlank()), onClick = {
                if (playing) speaker?.stop() else {
                    error = ""
                    playing = true
                    speaker?.speak(sample, language, profile)
                }
            }) { Text(if (playing) "停止试听" else "试听") }
        },
        confirmButton = { TextButton(onClick = close) { Text("完成") } },
    )
}

@Composable
private fun SpeechSlider(label: String, value: Float, low: Int, high: Int, percent: Boolean = false,
                         change: (Float) -> Unit) {
    val display = if (percent) "${(value * 100).roundToInt()}%" else String.format(Locale.ROOT, "%.2f×", value)
    Text("$label  $display")
    Slider(value * 20, { change(it.roundToInt() / 20f) },
        valueRange = low.toFloat()..high.toFloat(), steps = high - low - 1)
}

private fun sampleText(locale: Locale) = when (locale.language) {
    "zh" -> "你好，欢迎使用离线翻译。现在的语速合适吗？"
    "yue" -> "你好，歡迎使用離線翻譯。"
    "en" -> "Hello, welcome to offline translation. How does this sound?"
    "ja" -> "こんにちは。音声の速さはいかがですか？"
    "ko" -> "안녕하세요. 말하는 속도가 어떤가요?"
    "fr" -> "Bonjour, bienvenue dans la traduction hors ligne."
    "de" -> "Hallo, wie klingt diese Stimme?"
    "es" -> "Hola, ¿qué te parece esta voz?"
    else -> locale.getDisplayLanguage(locale) + " 1, 2, 3, 4, 5."
}
