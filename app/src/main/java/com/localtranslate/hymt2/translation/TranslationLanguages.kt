package com.localtranslate.hymt2

import java.util.Locale

/** Names follow the Hy-MT2 model card; stored names remain compatible with existing history. */
data class TranslationLanguage(val displayName: String, val modelName: String, val code: String, val localeTag: String)

object TranslationLanguages {
    val all = listOf(
        TranslationLanguage("中文", "中文", "zh", "zh-CN"),
        TranslationLanguage("英语", "英语", "en", "en-US"),
        TranslationLanguage("日语", "日语", "ja", "ja-JP"),
        TranslationLanguage("韩语", "韩语", "ko", "ko-KR"),
        TranslationLanguage("法语", "法语", "fr", "fr-FR"),
        TranslationLanguage("德语", "德语", "de", "de-DE"),
        TranslationLanguage("西班牙语", "西班牙语", "es", "es-ES"),
        TranslationLanguage("俄语", "俄语", "ru", "ru-RU"),
        TranslationLanguage("葡萄牙语", "葡萄牙语", "pt", "pt-PT"),
        TranslationLanguage("土耳其语", "土耳其语", "tr", "tr-TR"),
        TranslationLanguage("阿拉伯语", "阿拉伯语", "ar", "ar"),
        TranslationLanguage("泰语", "泰语", "th", "th-TH"),
        TranslationLanguage("意大利语", "意大利语", "it", "it-IT"),
        TranslationLanguage("越南语", "越南语", "vi", "vi-VN"),
        TranslationLanguage("马来语", "马来语", "ms", "ms-MY"),
        TranslationLanguage("印尼语", "印尼语", "id", "id-ID"),
        TranslationLanguage("菲律宾语", "菲律宾语", "tl", "fil-PH"),
        TranslationLanguage("印地语", "印地语", "hi", "hi-IN"),
        TranslationLanguage("繁体中文", "繁体中文", "zh-Hant", "zh-TW"),
        TranslationLanguage("波兰语", "波兰语", "pl", "pl-PL"),
        TranslationLanguage("捷克语", "捷克语", "cs", "cs-CZ"),
        TranslationLanguage("荷兰语", "荷兰语", "nl", "nl-NL"),
        TranslationLanguage("高棉语", "高棉语", "km", "km-KH"),
        TranslationLanguage("缅甸语", "缅甸语", "my", "my-MM"),
        TranslationLanguage("波斯语", "波斯语", "fa", "fa-IR"),
        TranslationLanguage("古吉拉特语", "古吉拉特语", "gu", "gu-IN"),
        TranslationLanguage("乌尔都语", "乌尔都语", "ur", "ur-PK"),
        TranslationLanguage("泰卢固语", "泰卢固语", "te", "te-IN"),
        TranslationLanguage("马拉地语", "马拉地语", "mr", "mr-IN"),
        TranslationLanguage("希伯来语", "希伯来语", "he", "he-IL"),
        TranslationLanguage("孟加拉语", "孟加拉语", "bn", "bn-BD"),
        TranslationLanguage("泰米尔语", "泰米尔语", "ta", "ta-IN"),
        TranslationLanguage("乌克兰语", "乌克兰语", "uk", "uk-UA"),
    )

    fun find(value: String): TranslationLanguage? = all.firstOrNull {
        it.displayName.equals(value, ignoreCase = true) || it.modelName.equals(value, ignoreCase = true) ||
            it.code.equals(value, ignoreCase = true) || it.localeTag.equals(value, ignoreCase = true)
    }

    fun locale(value: String): Locale? = when (value.lowercase()) {
        "yue", "粤语" -> Locale.forLanguageTag("yue-HK")
        else -> find(value)?.let { Locale.forLanguageTag(it.localeTag) }
    }
}
