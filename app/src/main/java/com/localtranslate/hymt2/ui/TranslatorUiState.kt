package com.localtranslate.hymt2

import com.localtranslate.hymt2.data.AppThemeMode
import com.localtranslate.hymt2.data.TranslationRecord

enum class SpeakingTarget { SOURCE, TRANSLATION }

data class ConversationTurn(val source: String, val target: String, val input: String, val output: String)

data class TranslatorUiState(
    val performance: Performance = Performance.AUTO,
    val quality: Boolean = true,
    val glossary: String = "",
    val keepHistory: Boolean = true,
    val mapped: Boolean = false,
    val lean: Boolean = false,
    val threads: Int = 1,
    val restoring: Boolean = false,
    val automaticResult: Boolean = false,
    val autoVoice: Boolean = false,
    val progress: String? = null,
    val completed: String = "",
    val partial: Boolean = false,
    val review: Map<Int,String> = emptyMap(),
    val segments: List<ParallelText> = emptyList(),
    val moreHistory: Boolean = false,
    val conversation: Boolean = false,
    val left: String = "英语",
    val right: String = "中文",
    val turns: List<ConversationTurn> = emptyList(),
    val modelStatus: String = "离线可用 · 按需加载",
    val installProgress: Float = 0f,
    val modelReady: Boolean = false,
    val modelInitializationFailed: Boolean = false,
    val translating: Boolean = false,
    val translationStatus: String? = null,
    val sourceText: String = "",
    val sourceLanguage: String = "英语",
    val targetLanguage: String = "中文",
    val translation: String = "",
    val translatedSourceText: String? = null,
    val translatedSourceLanguage: String? = null,
    val translatedTargetLanguage: String? = null,
    val incomingRequest: Int = 0,
    val processTextReadOnly: Boolean? = null,
    val recentTranslations: List<TranslationRecord> = emptyList(),
    val error: String? = null,
    val packReady: Boolean = false,
    val packMessage: String? = null,
    val voicePreparing: Boolean = false,
    val speechModelInstalling: Boolean = false,
    val speechModelInstallProgress: Float = 0f,
    val recording: Boolean = false,
    val recognizingSpeech: Boolean = false,
    val speechStatus: String? = null,
    val ttsReady: Boolean = false,
    val speaking: Boolean = false,
    val speakingTarget: SpeakingTarget? = null,
    val themeMode: AppThemeMode = AppThemeMode.MODERN_AI,
    val translationMillis: Long? = null,
) {
    val voiceBusy: Boolean get() = recording || recognizingSpeech || voicePreparing || speechModelInstalling
    val inputBusy: Boolean get() = translating || voiceBusy
    val translationCurrent: Boolean get() = translation.isNotBlank() &&
        sourceText == translatedSourceText && (if (automaticResult) sourceLanguage == AUTO_LANGUAGE else sourceLanguage == translatedSourceLanguage) &&
            targetLanguage == translatedTargetLanguage
}

