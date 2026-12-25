package com.localtranslate.hymt2

import android.content.Context
import com.k2fsa.sherpa.onnx.*
import java.io.*
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal class ZipformerPack(context: Context) {
    val dir = File(context.filesDir, "models/zipformer-zh-en")
    private val files = mapOf(
        "encoder.onnx" to (181895032L to "8fa764187a261844f859d7143ebaa563af5d10adfece4c18a8f414c88cba2a9b"),
        "decoder.onnx" to (13091040L to "1a70c593d71e53f023f5f55b0b4cfff5055abb786ee3992e5f63dc2e273cc4fa"),
        "joiner.onnx" to (3228404L to "1ed689c5ed19dbaa725d9d191bb4822b5f4855a39e1ffd28cbc1f340d25b2ee0"),
        "tokens.txt" to (56317L to "a8e0e4ec53810e433789b54a5c0134a7eaa2ffca595a6334d54c00da858841d3")
    )
    private val backup = File(dir.parentFile,"zipformer-previous")
    fun ready(): Boolean {
        if (!dir.exists() && backup.exists()) backup.renameTo(dir)
        return files.all { (name, spec) -> File(dir,name).length() == spec.first }
    }
    private fun digest(md: MessageDigest) = md.digest().joinToString("") { "%02x".format(it) }
    fun verify() {
        check(ready()) { "请先导入 zipformer-zh-en-int8.zip" }
        val buf = ByteArray(256*1024)
        files.forEach { (name,spec) ->
            val md = MessageDigest.getInstance("SHA-256")
            File(dir,name).inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf,0,n)
                }
            }
            check(digest(md)==spec.second) { "语音包校验失败，请重新导入。" }
        }
    }
    fun remove() {
        check(backup.deleteRecursively() && dir.deleteRecursively()) { "无法移除同传资源" }
    }
    fun install(input: InputStream) {
        val temp = File(dir.parentFile,"zipformer-staging")
        temp.deleteRecursively()
        check(temp.mkdirs() && temp.usableSpace > 210_000_000) { "请预留至少 210 MB 空间。" }
        try {
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                val found = mutableSetOf<String>()
                val buffer = ByteArray(256*1024)
                while (found.size < files.size) {
                    val entry = zip.nextEntry ?: break
                    val spec = files[entry.name] ?: error("请选择原始 zipformer-zh-en-int8.zip")
                    check(found.add(entry.name)) { "语音包条目重复" }
                    val md = MessageDigest.getInstance("SHA-256")
                    var size = 0L
                    File(temp,entry.name).outputStream().use { out ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            size += n
                            check(size <= spec.first) { "语音包大小异常" }
                            md.update(buffer,0,n)
                            out.write(buffer,0,n)
                        }
                    }
                    check(size == spec.first && digest(md)==spec.second) { "同传模型校验失败" }
                }
                check(found.size == files.size) { "缺少模型，请选择 zipformer-zh-en-int8.zip" }
            }
            if (dir.exists()) {
                check(backup.deleteRecursively() && dir.renameTo(backup))
            }
            if (!temp.renameTo(dir)) {
                backup.renameTo(dir)
                error("无法保存同传模型")
            }
            backup.deleteRecursively()
        } finally { temp.deleteRecursively() }
    }
}

// One owner thread per decoder. Only final segments leave this layer for translation.
internal class LiveDecoder(context: Context, private val multilingual: Boolean) : Closeable {
    private var online: OnlineRecognizer? = null
    private var stream: OnlineStream? = null
    private var offline: OfflineRecognizer? = null
    private var vad: Vad? = null
    var partial = ""
        private set
    init {
        try {
            if (multilingual) {
                val pack = BundledSpeechModelManager(context)
                pack.verifyInstalledModel()
                offline = OfflineRecognizer(null, OfflineRecognizerConfig().apply {
                    modelConfig = OfflineModelConfig().apply {
                        senseVoice = OfflineSenseVoiceModelConfig().apply {
                            model = pack.modelFile.absolutePath
                            language = "auto"
                            useInverseTextNormalization = true
                        }
                        tokens = pack.tokensFile.absolutePath
                        numThreads = 2
                        provider = "cpu"
                    }
                })
                vad = Vad(context.assets, VadModelConfig().apply {
                    sileroVadModelConfig = SileroVadModelConfig().apply {
                        model = "silero_vad.onnx"
                        minSilenceDuration = 0.45f
                        minSpeechDuration = 0.22f
                        maxSpeechDuration = 7f
                        windowSize = 512
                    }
                    sampleRate = 16000
                    numThreads = 1
                })
            } else {
                val pack = ZipformerPack(context)
                pack.verify()
                val base = pack.dir
                val config = OnlineRecognizerConfig().apply {
                    featConfig = FeatureConfig().apply { sampleRate=16000; featureDim=80 }
                    modelConfig = OnlineModelConfig().apply {
                        transducer = OnlineTransducerModelConfig().apply {
                            encoder=File(base,"encoder.onnx").path
                            decoder=File(base,"decoder.onnx").path
                            joiner=File(base,"joiner.onnx").path
                        }
                        tokens=File(base,"tokens.txt").path
                        provider="cpu"
                        numThreads=2
                        modelType="zipformer"
                    }
                    enableEndpoint=true
                    endpointConfig.rule1.minTrailingSilence=1.6f
                    endpointConfig.rule2.minTrailingSilence=1.05f
                    endpointConfig.rule2.minUtteranceLength=2.2f
                    endpointConfig.rule3.minUtteranceLength=7f
                    decodingMethod="greedy_search"
                }
                online=OnlineRecognizer(null,config)
                stream=online!!.createStream("")
            }
        } catch (e: Throwable) { close(); throw e }
    }

    fun accept(samples: FloatArray, end: Boolean): List<String> {
        val result=mutableListOf<String>()
        val detector=vad
        if (detector != null) {
            if (samples.isNotEmpty()) detector.acceptWaveform(samples)
            if (end) detector.flush()
            val rec=offline!!
            while (!detector.empty()) {
                val segment=detector.front()
                detector.pop()
                val s=rec.createStream()
                try {
                    s.acceptWaveform(segment.samples,16000)
                    rec.decode(s)
                    rec.getResult(s).text.trim().takeIf { it.isNotBlank() }?.let(result::add)
                } finally { s.release() }
            }
            partial=if (detector.isSpeechDetected() && !end) "正在听取这一句…" else ""
        } else {
            val rec=online!!
            val s=stream!!
            if (samples.isNotEmpty()) s.acceptWaveform(samples,16000)
            if (end) {
                s.acceptWaveform(FloatArray(12800),16000)
                s.inputFinished()
            }
            while (rec.isReady(s)) {
                rec.decode(s)
                partial=rec.getResult(s).text.trim()
                if (rec.isEndpoint(s)) {
                    if (partial.isNotBlank()) result.add(partial)
                    rec.reset(s)
                    partial=""
                }
            }
            if (end && partial.isNotBlank()) { result.add(partial); partial="" }
        }
        return result
    }
    override fun close() {
        stream?.release()
        online?.release()
        vad?.release()
        offline?.release()
    }
}
