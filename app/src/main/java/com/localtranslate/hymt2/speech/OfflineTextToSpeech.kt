package com.localtranslate.hymt2

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

internal class SpeechSettings(context: Context) {
    private val prefs = context.getSharedPreferences("speech_profiles", Context.MODE_PRIVATE)

    fun read(locale: Locale): SpeechProfile {
        val key = locale.toLanguageTag()
        return SpeechProfile(
            prefs.getString("$key.voice", "").orEmpty(),
            prefs.getFloat("$key.rate", 1f),
            prefs.getFloat("$key.pitch", 1f),
            prefs.getFloat("$key.volume", 1f),
            prefs.getBoolean("$key.adaptive", true),
        )
    }

    fun save(locale: Locale, profile: SpeechProfile) {
        val key = locale.toLanguageTag()
        prefs.edit().putString("$key.voice", profile.voice).putFloat("$key.rate", profile.rate)
            .putFloat("$key.pitch", profile.pitch).putFloat("$key.volume", profile.volume)
            .putBoolean("$key.adaptive", profile.adaptive).apply()
    }
}

internal class OfflineTextToSpeech(context: Context, private val listener: Listener) {
    interface Listener {
        fun onReady(ready: Boolean)
        fun onSpeakingChanged(speaking: Boolean)
        fun onError(message: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val settings = SpeechSettings(context.applicationContext)
    @Volatile private var ready = false
    @Volatile private var closed = false
    private var tts: TextToSpeech? = null
    private var sequence = 0L
    private var active: String? = null
    private val remaining = ArrayDeque<SpeechPart>()
    private lateinit var primary: Locale
    private lateinit var profile: SpeechProfile
    private var voices = emptyList<Voice>()
    private var candidates = ArrayDeque<Voice>()
    private var started = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                main.post {
                    if (closed) return@post
                    ready = status == TextToSpeech.SUCCESS && tts != null
                    if (ready) tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {
                            main.post {
                                if (id != null && id == active) {
                                    started = true
                                    listener.onSpeakingChanged(true)
                                }
                            }
                        }

                        override fun onDone(id: String?) {
                            main.post {
                                if (id != null && id == active) {
                                    active = null
                                    remaining.removeFirst()
                                    next()
                                }
                            }
                        }

                        @Suppress("OVERRIDE_DEPRECATION")
                        override fun onError(id: String?) {
                            main.post {
                                if (id != null && id == active) {
                                    active = null
                                    if (started) fail("系统离线朗读中断。") else tryVoice()
                                }
                            }
                        }

                        override fun onError(id: String?, errorCode: Int) = onError(id)
                    })
                    listener.onReady(ready)
                }
            }
        } catch (_: RuntimeException) {
            main.post { if (!closed) listener.onReady(false) }
        }
    }

    fun isReady() = ready && !closed

    private fun installed() = tts?.voices.orEmpty().filter {
        !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
    }

    private fun ranked(pool: List<Voice>, locale: Locale, preferred: String) =
        pool.filter { it.locale.language == locale.language }
            .sortedWith(compareByDescending<Voice> { it.name == preferred }
                .thenByDescending { it.locale == locale }
                .thenByDescending { it.locale.country == locale.country }
                .thenByDescending { it.quality }
                .thenBy { it.latency }.thenBy { it.name })

    fun available(locale: Locale) = ranked(installed(), locale, "")

    fun speak(text: String, language: String, preview: SpeechProfile? = null, backlog: Double = 0.0) {
        clear()
        tts?.stop()
        if (!isReady()) return fail("系统朗读服务尚未就绪。")
        primary = TranslationLanguages.locale(language) ?: return fail("无法确定朗读语言。")
        val base = preview ?: settings.read(primary)
        profile = base.copy(rate = SpeechPlan.liveRate(base, backlog))
        voices = installed()
        if (ranked(voices, primary, base.voice).isEmpty()) return fail("请先在系统语音设置中安装$language 离线音色。")
        val limit = minOf(180, TextToSpeech.getMaxSpeechInputLength() - 1)
        remaining.addAll(SpeechPlan.parts(text, primary, limit))
        if (remaining.isEmpty()) return fail("没有可以朗读的文字。")
        next()
    }

    private fun next() {
        val part = remaining.firstOrNull() ?: return listener.onSpeakingChanged(false)
        val defaults = ranked(voices, primary, profile.voice)
        candidates = if (part.locale == primary) ArrayDeque(defaults) else {
            ArrayDeque(ranked(voices, part.locale, settings.read(part.locale).voice) + defaults)
        }
        tryVoice()
    }

    private fun tryVoice() {
        val engine = tts ?: return
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, profile.volume) }
        while (candidates.isNotEmpty()) {
            val voice = candidates.removeFirst()
            if (engine.setVoice(voice) == TextToSpeech.ERROR) continue
            engine.setSpeechRate(profile.rate)
            engine.setPitch(profile.pitch)
            started = false
            val id = "hy-" + ++sequence
            active = id
            if (engine.speak(remaining.first().text, TextToSpeech.QUEUE_ADD, params, id) == TextToSpeech.SUCCESS) return
            active = null
        }
        fail("可用的离线音色均无法朗读，请检查系统语音数据。")
    }

    private fun clear() {
        active = null
        remaining.clear()
        candidates.clear()
    }

    private fun fail(message: String) {
        clear()
        listener.onError(message)
    }

    fun stop() {
        clear()
        tts?.stop()
        listener.onSpeakingChanged(false)
    }

    fun close() {
        closed = true
        ready = false
        clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
