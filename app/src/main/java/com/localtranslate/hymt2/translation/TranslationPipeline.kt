package com.localtranslate.hymt2

import org.json.JSONArray
import kotlin.math.abs

data class ParallelText(val original: String, val translated: String)

internal fun List<ParallelText>.encode(): String = JSONArray().also { out ->
    forEach { out.put(JSONArray().put(it.original).put(it.translated)) }
}.toString()

internal fun String?.decodeSegments(): List<ParallelText> {
    if (this == null) return emptyList()
    return runCatching {
        val rows = JSONArray(this)
        List(rows.length()) { i ->
            val row = rows.getJSONArray(i)
            ParallelText(row.getString(0), row.getString(1))
        }
    }.getOrDefault(emptyList())
}

internal data class Progress(val text: String, val complete: String, val info: String, val threads: Int, val rows: List<ParallelText>? = null)
internal data class TranslationOutput(val text: String, val rows: List<ParallelText>)

internal class TranslationPipeline(private val engine: NativeLlamaEngine, private val cpu: CpuPolicy) {
    private fun boundary(value: String, around: Int): Int {
        val first = maxOf(1, around / 2)
        val last = minOf(value.lastIndex, around + around / 2)
        val valid = (first..last).filterNot { value[it].isLowSurrogate() }
        val spans = Regex("""https?://\S+|[\w.+-]+@[\w.-]+|\d+(?:[.,:/-]\d+)+""")
            .findAll(value).map { it.range }.toList()
        val indices = valid.filter { i -> spans.none { i > it.first && i <= it.last } }.ifEmpty { valid }
        for (marks in listOf("。！？!?；;.", "，,、：:", " \t")) {
            val pos = indices.filter { value[it - 1] in marks &&
                (value[it - 1] != '.' || value[it].isWhitespace()) }.minByOrNull { abs(it - around) }
            if (pos != null) return pos
        }
        return indices.minByOrNull { abs(it - around) } ?: error("译文达到长度上限，无法进一步拆分。")
    }

    fun run(
        text: String, source: String, target: String, active: () -> Boolean,
        previous: List<ParallelText> = emptyList(), retry: Int? = null,
        terms: Map<String,String> = emptyMap(), quality: Boolean = true, emit: (Progress) -> Unit,
    ): TranslationOutput {
        val chunks = ArrayDeque<String>()
        val profile = cpu.profile(text.length)
        val budget = intArrayOf(180, 320, 480)[profile]
        fun split(part: String) {
            check(active())
            if (part.length > 2048 || (part.isNotBlank() && engine.count(part) > budget)) {
                val i = boundary(part, part.length / 2)
                split(part.substring(0, i))
                split(part.substring(i))
            } else chunks.addLast(part)
        }
        // Preserve the original boundaries on retry, even after a profile change.
        var start = 0
        for (row in previous) {
            if (row.original.isBlank()) break
            val pos = text.indexOf(row.original, start)
            if (pos < 0 || text.substring(start,pos).isNotBlank()) break
            if (pos > start) chunks.addLast(text.substring(start,pos))
            chunks.addLast(row.original)
            start = pos + row.original.length
        }
        Regex("[\\r\\n]+").findAll(text, start).forEach {
            if (it.range.first > start) split(text.substring(start, it.range.first))
            chunks.addLast(it.value)
            start = it.range.last + 1
        }
        if (start < text.length) split(text.substring(start))
        var total = chunks.count { it.isNotBlank() }
        val rows = mutableListOf<ParallelText>()
        val out = StringBuilder()
        val tight = target in setOf("中文", "繁体中文", "日语", "泰语", "高棉语", "缅甸语")
        while (chunks.isNotEmpty()) {
            check(active())
            val raw = chunks.removeFirst()
            val part = raw.trim()
            if (part.isEmpty()) {
                out.append(raw)
                continue
            }
            val leading = raw.takeWhile(Char::isWhitespace)
            val gap = if (!tight && leading.isEmpty() && out.isNotEmpty() && !out.last().isWhitespace()) " " else leading
            val completed = out.toString()
            val threads = cpu.threads()
            val number = rows.size + 1
            val info = "第 $number / $total 段"
            fun preview(current: String) = emit(Progress(completed + gap + current, completed, info, threads))
            preview("")
            val reuse = previous.getOrNull(rows.size)?.takeIf {
                it.original == part && retry != rows.size
            }
            fun generate(): String? {
                val glossary = terms.entries.filter { it.key in part }.take(4)
                    .joinToString("；") { "${it.key}译为${it.value}" }.take(100)
                val instruction = if (glossary.isBlank()) target else "$target（术语要求：$glossary）"
                var loop = false
                val value = try {
                    engine.translate(part, source, instruction, threads, profile) {
                        if (active()) {
                            if (quality && it.length > 60 && TranslationQuality.looping(it)) {
                                loop = true
                                engine.cancel()
                            } else preview(it)
                        }
                    }
                } catch (e: IllegalStateException) {
                    if (!active()) throw e
                    if (loop) engine.prepareTranslation()
                    else if (!e.message.orEmpty().contains("空译文")) throw e
                    null
                }
                check(active())
                return value?.takeUnless { quality && TranslationQuality.looping(it) }
            }
            var result = reuse?.translated ?: generate()
            if (result == null && active()) {
                emit(Progress(completed, completed, "第 $number 段重试", threads))
                result = generate()
            }
            check(active())
            if (result == null) {
                check(part.codePointCount(0, part.length) > 1) { "译文超出上限，已保留完成的段落。" }
                val at = boundary(part, part.length / 2) + leading.length
                chunks.addFirst(raw.substring(at))
                chunks.addFirst(raw.substring(0, at))
                total++
                emit(Progress(completed, completed, "达到长度上限，正在拆分重译", threads))
                continue
            }
            val translated = result.trim()
            check(translated.isNotEmpty()) { "本段未生成有效译文。" }
            out.append(gap).append(translated).append(raw.takeLastWhile(Char::isWhitespace))
            rows += ParallelText(part, translated)
            val done = out.toString()
            emit(Progress(done, done, "已完成 $number / $total 段", threads, rows.toList()))
        }
        return TranslationOutput(out.toString(), rows)
    }
}
