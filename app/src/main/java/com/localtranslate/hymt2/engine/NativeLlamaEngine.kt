package com.localtranslate.hymt2

import java.util.concurrent.Executors

internal class NativeLlamaEngine {
    // Inference holds the engine monitor. Cancellation uses a separate, short-lived
    // lock so a handle cannot be destroyed between reading it and setting the flag.
    private val lifetime = Any()
    @Volatile private var handle = 0L
    @Volatile private var closed = false
    @Volatile var lean = false
        private set

    @Synchronized
    fun load(path: String, lowMemory: Boolean, fd: Int = -1, offset: Long = 0) {
        check(!closed)
        if (handle != 0L) return
        check(NativeBindings.nativeAvailable()) { "本机无法加载 ARM64 CPU 引擎。" }
        val model = NativeBindings.nativeLoadModel(path, THREAD_COUNT, lowMemory, fd, offset)
        check(model != 0L) { NativeBindings.nativeLastError().ifBlank { "无法加载翻译模型。" } }
        lean = lowMemory
        synchronized(lifetime) { handle = model }
    }

    @Synchronized
    fun releaseAndWait() {
        val old = synchronized(lifetime) { handle.also { handle = 0L } }
        if (old != 0L) NativeBindings.nativeReleaseModel(old)
    }

    fun isLoaded() = handle != 0L

    @Synchronized
    fun count(text: String): Int {
        check(handle != 0L)
        return NativeBindings.nativeCount(handle, text)
    }

    fun interface Stream { fun onText(value: String) }

    @Synchronized
    fun translate(text: String, source: String, target: String, threads: Int, profile: Int, stream: Stream): String? {
        check(handle != 0L) { "本地模型尚未载入。" }
        return NativeBindings.nativeTranslate(handle, text, source, target, threads, profile, stream)
    }

    fun prepareTranslation() = synchronized(lifetime) {
        if (handle != 0L) NativeBindings.nativeClearCancel(handle)
    }

    fun cancel() = synchronized(lifetime) {
        if (handle != 0L) NativeBindings.nativeCancelModel(handle)
    }

    fun closeAsync() {
        closed = true
        cancel()
        RELEASE_EXECUTOR.execute { releaseAndWait() }
    }

    private object NativeBindings {
        private val available: Boolean = try {
            System.loadLibrary("hymt2_features")
            System.loadLibrary(if (supportsDotProduct()) "hymt2_dot" else "hymt2_android")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }

        fun nativeAvailable(): Boolean = available

        external fun nativeLoadModel(modelPath: String, threads: Int, lean: Boolean, fd: Int, offset: Long): Long
        private external fun supportsDotProduct(): Boolean
        external fun nativeClearCancel(handle: Long)
        external fun nativeCancelModel(handle: Long)
        external fun nativeCount(handle: Long, text: String): Int
        external fun nativeTranslate(handle: Long, text: String, sourceLanguage: String, targetLanguage: String, threads: Int, profile: Int, stream: Stream): String?
        external fun nativeReleaseModel(handle: Long)
        external fun nativeLastError(): String
    }

    companion object {
        val THREAD_COUNT = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        private val RELEASE_EXECUTOR = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "hymt2-model-release").apply { isDaemon = true }
        }
    }
}
