package com.localtranslate.hymt2

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln

internal const val AUTO_LANGUAGE = "自动识别"

internal class LanguageDetector(private val context: Context) {
    private val profiles = mutableMapOf<String, JSONObject>()

    @Synchronized
    fun detect(input: String): String? {
        val sample = input.take(1500).lowercase(Locale.ROOT)
        val counts = sample.filter(Char::isLetter).groupingBy { Character.UnicodeScript.of(it.code) }.eachCount()
        val script = counts.maxByOrNull { it.value }?.key?.name ?: return null
        val code = when (script) {
            "HIRAGANA", "KATAKANA" -> "ja"
            "HAN" -> when {
                sample.any { it in '\u3040'..'\u30ff' } -> "ja"
                sample.any { it in "這個們說國學體臺灣裡譯來會發時間點車為請謝與對嗎還應該" } -> "zh-Hant"
                else -> "zh"
            }
            "HANGUL" -> "ko"
            "THAI" -> "th"
            "HEBREW" -> "he"
            "KHMER" -> "km"
            "MYANMAR" -> "my"
            "GUJARATI" -> "gu"
            "BENGALI" -> "bn"
            "TAMIL" -> "ta"
            "TELUGU" -> "te"
            "CYRILLIC" -> best(sample, "ru uk")
            "DEVANAGARI" -> best(sample, "hi mr")
            "ARABIC" -> best(sample, "ar fa ur")
            "LATIN" -> {
                val words = sample.split(Regex("[^a-z]+"))
                if (words.any { it in setOf("ialah", "kerana", "mahu", "bolehkah", "tersebutlah", "awak", "pejabat", "bas", "kereta", "wang", "bilik", "selamatkah") }) "ms"
                else best(sample, "en fr de es pt tr it vi id tl pl cs nl")
            }
            else -> return null
        }
        return TranslationLanguages.find(code)?.modelName
    }

    private fun best(text: String, candidates: String): String {
        val normalized = " " + text.replace(Regex("[^\\p{L}\\p{M}]+"), " ").trim() + " "
        val grams = (1..3).flatMap { normalized.windowed(it) }.filter { it.isNotBlank() }
        return candidates.split(' ').maxBy { code ->
            val profile = profiles.getOrPut(code) {
                context.assets.open("langdetect/$code").bufferedReader().use { JSONObject(it.readText()) }
            }
            val freq = profile.getJSONObject("freq")
            val totals = profile.getJSONArray("n_words")
            grams.sumOf { gram ->
                ln(freq.optDouble(gram, 0.0) / totals.getDouble(gram.length - 1) + 0.000002)
            }
        }
    }

    @Synchronized fun clear() = profiles.clear()
}
