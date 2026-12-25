package com.localtranslate.hymt2

import java.time.LocalDate
import java.util.Locale

internal data class SpeechProfile(
    val voice: String = "",
    val rate: Float = 1f,
    val pitch: Float = 1f,
    val volume: Float = 1f,
    val adaptive: Boolean = true,
)

internal data class SpeechPart(val text: String, val locale: Locale)

internal object SpeechPlan {
    fun liveRate(profile: SpeechProfile, seconds: Double): Float {
        if (!profile.adaptive) return profile.rate
        val factor = when {
            seconds >= 10 -> 1.4f
            seconds >= 6 -> 1.3f
            seconds >= 4 -> 1.2f
            seconds >= 2 -> 1.1f
            else -> 1f
        }
        return (profile.rate * factor).coerceAtMost(2f)
    }

    private val tokens = Regex("""[a-zA-Z]+|[0-9]+|[\u3400-\u9FFF\u3040-\u30FF\uAC00-\uD7AF]|[\p{L}\p{M}]+""")
    fun seconds(text: String): Double = tokens.findAll(text).sumOf {
        when {
            it.value.first().isDigit() -> it.value.length * 0.22
            it.value.first() in 'A'..'Z' || it.value.first() in 'a'..'z' -> 0.38
            else -> 0.24
        }
    }

    private val date = Regex("""(?<![0-9])([0-9]{4})[-/]([0-9]{1,2})[-/]([0-9]{1,2})(?![0-9])""")
    private val phone = Regex("""(?<![0-9.])(?:1[3-9][0-9]{9}|[0-9]{3}[- ][0-9]{3,4}[- ][0-9]{4})(?![0-9]|\.[0-9])""")
    private val money = Regex("""([¥￥$])([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)(?![0-9]|[.,][0-9]|\s*[万亿萬億])""")
    private val foreign = Regex("""[A-Za-z]+(?:['’-][A-Za-z]+)*(?: +[A-Za-z]+(?:['’-][A-Za-z]+)*)*|[\u3400-\u9FFF]+""")
    private val acronym = Regex("""\b[A-Z]{2,5}\b""")
    private fun digits(s: String) = s.map { "零一二三四五六七八九"[it - '0'] }.joinToString("")

    private fun normalize(text: String, zh: Boolean): String {
        var result = text.replace("**", "").replace("\u0060", "")
            .replace(Regex("""(?m)^#{1,6}\s+"""), "")
        result = date.replace(result) { match ->
            val (y, m, d) = match.destructured
            runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }
                .getOrNull()?.let { if (zh) digits(y) + "年" + it.monthValue + "月" + it.dayOfMonth + "日"
                    else it.format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.US)) } ?: match.value
        }
        result = phone.replace(result) { match ->
            val number = match.value.filter(Char::isDigit)
            if (zh) digits(number) else number.toList().joinToString(" ")
        }
        return money.replace(result) {
            val (symbol, amount) = it.destructured
            when {
                symbol == "$" -> amount + if (zh) "美元" else if (amount == "1" || amount == "1.00") " dollar" else " dollars"
                zh -> amount + "元"
                else -> it.value
            }
        }
    }

    fun parts(text: String, locale: Locale, limit: Int): List<SpeechPart> {
        require(limit >= 2)
        val result = mutableListOf<SpeechPart>()
        val zh = locale.language == "zh"
        val en = locale.language == "en"
        val content = if (zh || en) normalize(text, zh) else text
        fun append(value: String, lang: Locale) {
            val clean = value.trim()
            if (clean.isBlank()) return
            val words = if (zh && lang.language == "en") acronym.replace(clean) {
                if (it.value in setOf("NASA", "NATO", "WHO", "AM", "PM")) it.value
                else it.value.toList().joinToString(" ")
            } else clean
            var start = 0
            while (start < words.length) {
                val max = minOf(start + limit, words.length)
                var end = max
                if (max < words.length) {
                    val range = max - 1 downTo start + limit / 3
                    val cut = range.firstOrNull { words[it] in "。！？!?；;\n" || (words[it] == '.' && words[it+1].isWhitespace()) }
                        ?: range.firstOrNull { words[it] in "，、 " || (words[it] == ',' && words[it+1].isWhitespace()) }
                    if (cut != null) end = cut + 1
                    if (words[end-1].isHighSurrogate()) end--
                }
                val chunk = words.substring(start, end).trim()
                if (chunk.isNotEmpty()) result += SpeechPart(chunk, lang)
                start = end
            }
        }
        var start = 0
        if (zh || en) for (match in foreign.findAll(content)) {
            val latin = match.value.first().code < 128
            if (latin != zh) continue
            val before = content.substring(start, match.range.first).trim()
            val marks = before.takeWhile { it in "，。、；：！？,.!?;:" }
            if (marks.isNotEmpty() && result.isNotEmpty() && result.last().text.length + marks.length <= limit) {
                result[result.lastIndex] = result.last().let { it.copy(text = it.text + marks) }
                append(before.drop(marks.length), locale)
            } else append(before, locale)
            append(match.value, if (zh) Locale.US else Locale.CHINA)
            start = match.range.last + 1
        }
        val tail = content.substring(start).trim()
        if (result.isNotEmpty() && tail.isNotBlank() && tail.none(Char::isLetterOrDigit) &&
            result.last().text.length + tail.length <= limit) {
            result[result.lastIndex] = result.last().let { it.copy(text = it.text + tail) }
        } else append(tail, locale)
        return result
    }
}
