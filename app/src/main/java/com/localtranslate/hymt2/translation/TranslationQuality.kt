package com.localtranslate.hymt2

internal object TranslationQuality {
    private val protected = Regex("""https?://[^\s，。！？；]+|[\w.+-]+@[\w.-]+\.\w+|[A-Za-z]+[-_]\d+|\d+(?:[.,:/-]\d+)*%?""")
    private val repeated = Regex("""(.{6,60}?)\1{3,}$""")

    fun looping(text: String) = repeated.containsMatchIn(text.takeLast(250))
    fun warnings(rows: List<ParallelText>, terms: Map<String,String>): Map<Int,String> = buildMap {
        rows.forEachIndexed { index, row ->
            warning(row.original, row.translated, terms)?.let { put(index, it) }
        }
    }

    private fun warning(input: String, output: String, terms: Map<String,String>): String? {
        fun values(text: String) = protected.findAll(text).map { it.value.trimEnd('.',',',')') }
        val remaining = values(output).groupingBy { it }.eachCount().toMutableMap()
        val missing = values(input).filter { token ->
            val count = remaining[token] ?: 0
            remaining[token] = count - 1
            count <= 0
        }.distinct().take(3).map { it.take(64) }.toList()
        val vocab = terms.filter { (a,b) -> a in input && b !in output }.keys.take(3)
        return when {
            missing.isNotEmpty() -> "请核对数字、编号或链接 · " + missing.joinToString()
            vocab.isNotEmpty() -> "请核对术语 · " + vocab.joinToString()
            input.length >= 16 && input.trim() == output.trim() -> "译文与原文相同，请核对语言。"
            input.length > 60 && output.length * 8 < input.length -> "译文较短，请检查是否漏译。"
            else -> null
        }
    }

    fun terms(raw: String) = raw.lineSequence().mapNotNull { line ->
        val pair = line.split('=', limit = 2).map { it.trim() }
        if (pair.size == 2 && pair.all { it.length in 1..64 }) pair[0] to pair[1] else null
    }.take(100).toMap()
}
