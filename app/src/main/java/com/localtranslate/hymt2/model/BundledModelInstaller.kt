package com.localtranslate.hymt2

import android.content.Context
import android.content.res.AssetManager
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class BundledModelInstaller(private val context: Context) {
    // A mapped model needs no second copy. Verify the signed asset once per version.
    suspend fun load(engine: NativeLlamaEngine, lean: Boolean, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val descriptor = runCatching { context.assets.openFd(MODEL_FILENAME) }.getOrNull()
            descriptor?.use { asset ->
                if (asset.startOffset % 64L == 0L && asset.length == MODEL_BYTES) {
                    val prefs = context.getSharedPreferences("asset-verification", Context.MODE_PRIVATE)
                    val key = BuildConfig.VERSION_NAME + MODEL_SHA256
                    if (prefs.getString("verified", null) != key) {
                        val md = MessageDigest.getInstance("SHA-256")
                        context.assets.open(MODEL_FILENAME).use { input ->
                            val buffer = ByteArray(IO_BUFFER_SIZE)
                            var read = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                md.update(buffer, 0, n)
                                read += n
                                onProgress(read.toFloat() / MODEL_BYTES)
                            }
                        }
                        check(md.digest().toHex() == MODEL_SHA256) { "安装包中的模型损坏，请重新安装。" }
                        prefs.edit().putString("verified", key).apply()
                    }
                    onProgress(1f)
                    if (runCatching { engine.load("", lean, asset.parcelFileDescriptor.fd, asset.startOffset) }.isSuccess) {
                        val dir = File(context.filesDir, "models/Hy-MT2-1.8B")
                        removeLegacyCopies(dir)
                        File(dir, MODEL_FILENAME).delete()
                        File(dir, ".installed.sha256").delete()
                        return@withContext true
                    }
                }
            }
            val model = install(onProgress)
            try {
                engine.load(model.absolutePath, lean)
            } catch (failure: IllegalStateException) {
                val digest = MessageDigest.getInstance("SHA-256")
                model.inputStream().use { input ->
                    val buf = ByteArray(IO_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buf)
                        if (count < 0) break
                        digest.update(buf, 0, count)
                    }
                }
                if (digest.digest().toHex() == MODEL_SHA256) throw failure
                File(model.parentFile, ".installed.sha256").delete()
                check(model.delete()) { "损坏的翻译模型无法移除。" }
                engine.load(install(onProgress).absolutePath, lean)
            }
            removeLegacyCopies(model.parentFile!!)
            false
        }

    private fun removeLegacyCopies(dir: File) {
        listOf("Q3_K_M", "Q4_K_M").forEach { q -> File(dir, "Hy-MT2-1.8B-$q.gguf").delete() }
    }

    private suspend fun install(onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val modelDirectory = File(context.filesDir, "models/Hy-MT2-1.8B")
        val model = File(modelDirectory, MODEL_FILENAME)
        val marker = File(modelDirectory, ".installed.sha256")
        if (model.isFile && model.length() == MODEL_BYTES && marker.takeIf(File::isFile)?.readText()?.trim() == MODEL_SHA256) {
            onProgress(1f)
            return@withContext model
        }

        val stagingDirectory = File(context.filesDir, "models/.hymt2-installing")
        stagingDirectory.deleteRecursively()
        val required = MODEL_BYTES + MIN_FREE_SPACE_MARGIN
        val freeBytes = StatFs(context.filesDir.absolutePath).availableBytes
        check(freeBytes >= required) {
            "安装翻译模型需要 ${(required + MIB - 1) / MIB} MiB，当前可用 ${freeBytes / MIB} MiB。"
        }

        check(stagingDirectory.mkdirs()) { "无法创建模型暂存目录。" }

        val stagedModel = File(stagingDirectory, MODEL_FILENAME)
        val stagedLicense = File(stagingDirectory, "LICENSE.txt")
        val startedAt = SystemClock.elapsedRealtime()
        val digest = MessageDigest.getInstance("SHA-256")
        var extractedBytes = 0L
        var lastReportedBytes = 0L

        try {
            context.assets.open(MODEL_FILENAME, AssetManager.ACCESS_STREAMING).use { input ->
                BufferedOutputStream(FileOutputStream(stagedModel), IO_BUFFER_SIZE).use { output ->
                    val buffer = ByteArray(IO_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        extractedBytes += count
                        if (extractedBytes - lastReportedBytes >= PROGRESS_STEP_BYTES) {
                            onProgress((extractedBytes.toFloat() / MODEL_BYTES).coerceIn(0f, 0.99f))
                            lastReportedBytes = extractedBytes
                        }
                    }
                }
            }
            context.assets.open(LICENSE_ASSET).use { input ->
                FileOutputStream(stagedLicense).use { output -> input.copyTo(output) }
            }
            Log.i(PERF_TAG, "model_copy_and_hash_ms=${SystemClock.elapsedRealtime() - startedAt}")

            check(stagedModel.isFile && stagedModel.length() == MODEL_BYTES) {
                "安装包中的模型大小不正确。"
            }
            check(stagedLicense.isFile) { "安装包缺少模型许可证文件。" }
            val actualHash = digest.digest().toHex()
            check(actualHash.equals(MODEL_SHA256, ignoreCase = true)) {
                "模型 SHA-256 校验失败；请重新安装应用。"
            }

            check(modelDirectory.mkdirs() || modelDirectory.isDirectory) { "无法创建模型目录。" }
            val installedLicense = File(modelDirectory, "LICENSE.txt")
            check(stagedLicense.copyTo(installedLicense, overwrite = true).isFile) { "无法保存模型许可证。" }
            if (model.exists()) check(model.delete()) { "无法替换旧模型文件。" }
            check(stagedModel.renameTo(model)) { "无法将模型移动到应用存储。" }
            marker.writeText(MODEL_SHA256)
            Log.i(PERF_TAG, "model_install_total_ms=${SystemClock.elapsedRealtime() - startedAt}")
            onProgress(1f)
            model
        } finally {
            stagingDirectory.deleteRecursively()
        }
    }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { "%02x".format(it.toInt() and 0xff) }

    companion object {
        const val PERF_TAG = "HyMT2Perf"
        const val LICENSE_ASSET = "LICENSE.txt"
        const val QUANT = "2Bit"
        val MODEL_FILENAME = "Hy-MT2-1.8B-$QUANT.gguf"
        const val MODEL_BYTES = 600_534_880L
        const val MODEL_SHA256 = "dcc33bbae9b28d923c8c76a64f6157840841d26f8774f3dfd770d5fabeeb1cd7"
        const val IO_BUFFER_SIZE = 4 * 1024 * 1024
        const val PROGRESS_STEP_BYTES = 16L * 1024 * 1024
        const val MIN_FREE_SPACE_MARGIN = 64L * 1024 * 1024
        const val MIB = 1024L * 1024
    }
}
