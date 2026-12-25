package com.localtranslate.hymt2

import java.util.Locale

// Compile together with SpeechPlan.kt and run SpeechPlanTestKt on JDK 21.
fun main() {
    val profile = SpeechProfile()
    val rates = listOf(0.0, 1.99, 2.0, 4.0, 6.0, 10.0).map { SpeechPlan.liveRate(profile, it) }
    check(rates == listOf(1f, 1f, 1.1f, 1.2f, 1.3f, 1.4f))
    check(SpeechPlan.liveRate(profile.copy(rate = 1.9f), 12.0) == 2f)
    check(SpeechPlan.liveRate(profile.copy(adaptive = false), 20.0) == 1f)
    check(SpeechPlan.seconds("中文".repeat(10)) in 4.7..4.9)
    check(SpeechPlan.seconds("one two three") in 1.1..1.2)
    fun read(text: String, locale: Locale = Locale.CHINA) =
        SpeechPlan.parts(text, locale, 180).joinToString("") { it.text }
    check(read("**2024-02-29**，￥12.50") == "二零二四年2月29日，12.50元")
    check(read("2025/02/29") == "2025/02/29")
    check(read("000-0000-0000") == "零零零零零零零零零零零")
    check(read("2026-12-25", Locale.US) == "December 25, 2026")
    check(read("Pay $12.50.", Locale.US) == "Pay 12.50 dollars.")
    check(read("￥2万元") == "￥2万元")
    val mixed = SpeechPlan.parts("打开 USB，然后点击 Start。", Locale.CHINA, 180)
    check(mixed.map { it.text } == listOf("打开", "U S B，", "然后点击", "Start。")) { mixed }
    check(mixed.map { it.locale.language } == listOf("zh", "en", "zh", "en"))
    check(SpeechPlan.parts("Hello 世界!", Locale.US, 180).last().locale == Locale.CHINA)
    check(read("今日は良い天気です。", Locale.JAPAN) == "今日は良い天気です。")
    val long = "甲乙丙丁。甲乙丙丁戊己" + "😀".repeat(20)
    val chunks = SpeechPlan.parts(long, Locale.CHINA, 10)
    check(chunks.first().text == "甲乙丙丁。")
    check(chunks.all { it.text.length <= 10 && !it.text.last().isHighSurrogate() })
    check(chunks.joinToString("") { it.text } == long)
    println("SpeechPlan checks passed")
}
