package com.localtranslate.hymt2

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localtranslate.hymt2.data.AppThemeMode
import com.localtranslate.hymt2.data.TranslationDatabase
import com.localtranslate.hymt2.data.TranslationPreferences
import com.localtranslate.hymt2.data.TranslationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TranslationViewModel(application: Application) : AndroidViewModel(application) {
    private val installer = BundledModelInstaller(application)
    private val engine = NativeLlamaEngine()
    private val historyDao = TranslationDatabase.get(application).translationHistoryDao()
    private val preferences = TranslationPreferences(application)
    private val speechModels = BundledSpeechModelManager(application)
    private val voiceInput = OfflineVoiceInputController(application, speechModels)
    private val _state = MutableStateFlow(TranslatorUiState())
    val state: StateFlow<TranslatorUiState> = _state.asStateFlow()
    private val textToSpeech = OfflineTextToSpeech(application, object : OfflineTextToSpeech.Listener {
        override fun onReady(ready: Boolean) {
            _state.update { it.copy(ttsReady = ready) }
        }

        override fun onSpeakingChanged(speaking: Boolean) {
            _state.update { it.copy(speaking = speaking, speakingTarget = it.speakingTarget.takeIf { speaking }) }
        }

        override fun onError(message: String) {
            _state.update { it.copy(error = message, speaking = false, speakingTarget = null) }
        }
    })

    private var languagesReady = false
    private var pendingAutoTranslation = false
    @Volatile private var translationGeneration = 0
    private var runningGeneration = 0
    private var voiceStartInProgress = false
    private var voiceStartGeneration = 0
    private var voiceRecognitionGeneration = 0
    private var modelInitializationInProgress = false
    private val cpu = CpuPolicy(application)
    private val detector = LanguageDetector(application)
    private val pipeline = TranslationPipeline(engine, cpu)
    private val options = application.getSharedPreferences("offline-options", Application.MODE_PRIVATE)
    private val cache = object : android.util.LruCache<Triple<String,String,String>,TranslationOutput>(200_000) {
        override fun sizeOf(key: Triple<String,String,String>, value: TranslationOutput) =
            maxOf(2000, key.first.length + value.text.length)
    }
    private fun engineKey(s: TranslatorUiState): String {
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest((s.glossary + "\u0000" + s.quality).toByteArray())
        return BundledModelInstaller.MODEL_SHA256 + "-v3-" + hash.joinToString("") { "%02x".format(it) }
    }
    private var historyJob: Job? = null
    private var idleJob: Job? = null
    private var foreground = true
    private var releasing = false
    private var voiceSource: String? = null

    private suspend fun loadEngine() {
        if (engine.isLoaded()) return
        _state.update { it.copy(installProgress = 0f, modelStatus = "正在准备 2Bit 模型…") }
        val lean = cpu.conserve()
        val mapped = installer.load(engine, lean) { progress ->
            _state.update { it.copy(installProgress = progress) }
        }
        _state.update { it.copy(mapped = mapped, lean = lean, threads = cpu.threads(), modelReady = true, modelInitializationFailed = false, modelStatus = "离线就绪") }
    }

    fun resumeEngine() {
        foreground = true
        if (!releasing) idleJob?.cancel()
        startPendingAutoTranslation()
    }

    fun configure(mode: Performance, quality: Boolean, glossary: String, history: Boolean) {
        if (_state.value.inputBusy) return
        cpu.mode = mode
        cache.evictAll()
        options.edit().putString("mode",mode.name).putBoolean("quality",quality)
            .putString("terms",glossary).putBoolean("history",history).apply()
        _state.update { it.copy(performance=mode, quality=quality, glossary=glossary,
            keepHistory=history, threads=cpu.threads(), partial=it.partial && glossary==it.glossary, review=emptyMap(), translationStatus=null) }
    }

    fun releaseMemory() {
        if (_state.value.inputBusy || _state.value.restoring || releasing || modelInitializationInProgress) return
        releasing = true
        cache.evictAll()
        voiceInput.releaseIdle()
        _state.update { it.copy(modelReady=false, restoring=true, modelStatus="释放中…") }
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { engine.releaseAndWait(); detector.clear() } }
            finally {
                releasing=false
                _state.update { it.copy(restoring=false, modelStatus="已释放 · 按需加载") }
                startPendingAutoTranslation()
            }
        }
    }

    fun background(immediate: Boolean = false) {
        foreground = false
        if (releasing) return
        idleJob?.cancel()
        idleJob = viewModelScope.launch {
            if (!immediate) delay(cpu.mode.idleSeconds * 1000L)
            while (!foreground && (_state.value.inputBusy || _state.value.restoring || modelInitializationInProgress)) delay(1500)
            if (foreground) return@launch
            releasing = true
            voiceInput.releaseIdle()
            cache.evictAll()
            _state.update { it.copy(modelReady = false, modelStatus = "后台已释放模型") }
            try {
                withContext(Dispatchers.IO) { engine.releaseAndWait(); detector.clear() }
            } finally {
                releasing = false
                if (foreground) startPendingAutoTranslation()
            }
        }
    }

    fun setAutoVoice(value: Boolean) {
        options.edit().putBoolean("autoVoice", value).apply()
        _state.update { it.copy(autoVoice = value) }
    }

    fun toggleConversation() {
        val s = _state.value
        if (s.inputBusy || s.restoring) return
        if (!s.conversation && (s.targetLanguage !in VOICE_LANGUAGES || (s.sourceLanguage != AUTO_LANGUAGE && s.sourceLanguage !in VOICE_LANGUAGES))) {
            showInputError("双人语音对话支持中文、繁体中文、英语、日语、韩语，请先选择对应语言。")
            return
        }
        voiceSource = null
        _state.update { it.copy(
            conversation = !it.conversation, turns = emptyList(),
            left = if (it.sourceLanguage == AUTO_LANGUAGE) {
                if (it.targetLanguage == "英语") "中文" else "英语"
            } else it.sourceLanguage, right = it.targetLanguage,
        ) }
    }

    fun selectSpeaker(left: Boolean) {
        val s = _state.value
        if (s.inputBusy || !s.conversation) return
        val from = if (left) s.left else s.right
        val to = if (left) s.right else s.left
        _state.update { it.copy(sourceLanguage = from, targetLanguage = to, translation = "", translationMillis = null, translationStatus = null, speechStatus = null, error = null) }
    }

    fun stopHistory() {
        historyJob?.cancel()
        _state.update { it.copy(recentTranslations = emptyList()) }
    }

    fun searchHistory(query: String = "", favorites: Boolean = false, limit: Int = 30) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(180)
            historyDao.search(query.trim(), favorites, limit + 1).collect { records ->
                _state.update { it.copy(recentTranslations = records.take(limit), moreHistory = records.size > limit) }
            }
        }
    }

    fun favorite(record: TranslationRecord) {
        viewModelScope.launch { historyDao.favorite(record.id, !record.favorite) }
    }


    init {
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) { speechModels.isInstalled() }
            _state.update { it.copy(packReady=ready) }
        }
        _state.update { it.copy(autoVoice = options.getBoolean("autoVoice", false)) }
        viewModelScope.launch {
            preferences.themeMode.collect { mode ->
                _state.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            val (source, target) = preferences.languages.first()
            if (!languagesReady) _state.update { it.copy(sourceLanguage = source, targetLanguage = target) }
            languagesReady = true
            startPendingAutoTranslation()
        }
        cpu.mode = Performance.entries.firstOrNull { it.name == options.getString("mode",null) } ?: Performance.AUTO
        _state.update { it.copy(performance=cpu.mode, threads=cpu.threads(), quality=options.getBoolean("quality",true),
            glossary=options.getString("terms","").orEmpty(), keepHistory=options.getBoolean("history",true)) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun retryModelInitialization() {
        if (_state.value.modelReady || _state.value.inputBusy || modelInitializationInProgress) return
        initializeModel()
    }

    private fun initializeModel() {
        if (modelInitializationInProgress || releasing) return
        modelInitializationInProgress = true
        viewModelScope.launch {
            try {
                _state.update { it.copy(modelStatus = "正在准备离线模型…", restoring = true, installProgress = 0f, modelInitializationFailed = false, error = null) }
                loadEngine()
                _state.update {
                    it.copy(modelStatus = "本地模型已就绪", modelReady = true, modelInitializationFailed = false, error = null)
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        modelStatus = "模型初始化失败",
                        modelReady = false,
                        modelInitializationFailed = true,
                        error = (error.message ?: "无法安装或载入本地模型。") +
                            if (error.message?.contains("可用空间") == true || error.message?.contains("ENOSPC") == true) " 请清理存储空间后重试。" else "",
                    )
                }
            } finally {
                modelInitializationInProgress = false
                _state.update { it.copy(restoring=false) }
                if (engine.isLoaded()) startPendingAutoTranslation()
            }
        }
    }

    fun setSourceText(value: String) {
        if (_state.value.inputBusy || value == _state.value.sourceText) return
        textToSpeech.stop()
        voiceSource = null
        pendingAutoTranslation = false
        _state.update { it.copy(sourceText = value, partial = false, translationStatus = null, speechStatus = null, error = null) }
    }

    fun receiveText(value: String, processTextReadOnly: Boolean? = null) {
        voiceSource = null
        if (_state.value.translating) {
            translationGeneration++
            engine.cancel()
        }
        if (voiceInput.isRecording() || _state.value.voicePreparing || _state.value.recognizingSpeech) {
            voiceStartGeneration++
            voiceRecognitionGeneration++
            voiceStartInProgress = false
            voiceInput.cancelRecording()
        }
        _state.update {
            it.copy(
                sourceText = value,
                incomingRequest = it.incomingRequest + 1, conversation = false, turns = emptyList(), partial = false,
                translation = "", translationStatus = null, translationMillis = null,
                processTextReadOnly = processTextReadOnly,
                recording = false,
                recognizingSpeech = false,
                voicePreparing = false,
                speechStatus = null,
                error = null,
            )
        }
        textToSpeech.stop()
        pendingAutoTranslation = value.isNotBlank()
        startPendingAutoTranslation()
    }

    fun startNewTranslation() {
        pendingAutoTranslation = false
        voiceSource = null
        if (_state.value.translating) {
            translationGeneration++
            engine.cancel()
        }
        if (voiceInput.isRecording() || _state.value.voicePreparing || _state.value.recognizingSpeech) {
            voiceStartGeneration++
            voiceRecognitionGeneration++
            voiceStartInProgress = false
            voiceInput.cancelRecording()
        }
        textToSpeech.stop()
        _state.update {
            it.copy(
                sourceText = "",
                incomingRequest = it.incomingRequest + 1, conversation = false, turns = emptyList(), partial = false,
                translation = "", translationStatus = null, translationMillis = null,
                processTextReadOnly = null,
                recording = false,
                recognizingSpeech = false,
                voicePreparing = false,
                speechStatus = null,
                error = null,
            )
        }
    }

    fun showInputError(message: String) {
        _state.update { it.copy(error = message) }
    }

    fun reportAudioPermissionDenied() {
        showInputError("需要麦克风权限才能进行离线语音输入。")
    }

    fun clearProcessTextMode() {
        _state.update { it.copy(processTextReadOnly = null) }
    }

    private fun startPendingAutoTranslation() {
        val current = _state.value
        if (!pendingAutoTranslation || !languagesReady ||
            releasing || modelInitializationInProgress || current.restoring || current.translating ||
            current.recording || current.recognizingSpeech || current.voicePreparing || current.speechModelInstalling
        ) return
        pendingAutoTranslation = false
        translate()
    }

    fun setSourceLanguage(value: String) {
        val current = _state.value
        if (value == current.targetLanguage) swapLanguages()
        else setDirection(value, current.targetLanguage)
    }

    fun setTargetLanguage(value: String) {
        val current = _state.value
        if (value == current.sourceLanguage) swapLanguages()
        else setDirection(current.sourceLanguage, value)
    }

    fun swapLanguages() {
        val current = _state.value
        val language = if (current.sourceLanguage == AUTO_LANGUAGE) {
            current.translatedSourceLanguage.takeIf { current.translationCurrent }
                ?: if (current.targetLanguage == "英语") "中文" else "英语"
        } else current.sourceLanguage
        setDirection(current.targetLanguage, language, swap = true)
    }

    private fun setDirection(source: String, target: String, swap: Boolean = false) {
        val current = _state.value
        if (current.inputBusy || (source == current.sourceLanguage && target == current.targetLanguage)) return
        textToSpeech.stop()
        voiceSource = null
        val reverse = swap && current.translationCurrent
        _state.update {
            it.copy(
                sourceLanguage = source, targetLanguage = target, partial = false,
                sourceText = if (reverse) current.translation else it.sourceText,
                translation = if (reverse) "" else it.translation,
                translationStatus = null, speechStatus = null, error = null,
            )
        }
        saveDirection(source, target)
    }

    private fun saveDirection(source: String, target: String) {
        languagesReady = true
        viewModelScope.launch { preferences.setLanguages(source, target) }
    }

    fun manageSpeech(uri: android.net.Uri?) {
        if (_state.value.inputBusy || _state.value.restoring) return
        _state.update { it.copy(speechModelInstalling=true, speechModelInstallProgress=0f, packMessage=null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    voiceInput.releaseForImport()
                    if (uri == null) speechModels.remove()
                    else speechModels.importPack(uri) { f -> _state.update { it.copy(speechModelInstallProgress=f) } }
                }
            }
            val installed = withContext(Dispatchers.IO) { speechModels.isInstalled() }
            _state.update { it.copy(speechModelInstalling=false, packReady=installed,
                packMessage=result.exceptionOrNull()?.message ?: if (installed) "语音包已就绪" else "语音包已移除") }
            startPendingAutoTranslation()
        }
    }

    fun startVoiceInput() {
        val snapshot = _state.value
        if (releasing || modelInitializationInProgress || snapshot.restoring || snapshot.translating || snapshot.recording || snapshot.recognizingSpeech ||
            snapshot.speechModelInstalling || snapshot.voicePreparing || voiceStartInProgress
        ) return
        if (getApplication<Application>().checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            reportAudioPermissionDenied()
            return
        }

        voiceStartInProgress = true
        val generation = ++voiceStartGeneration
        val recognitionGeneration = ++voiceRecognitionGeneration
        textToSpeech.stop()
        _state.update { it.copy(voicePreparing = true, translationStatus = null, speechStatus = "正在准备离线语音输入…", error = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { speechModels.verifyInstalledModel() }
                if (generation != voiceStartGeneration) return@launch

                val listener = object : OfflineVoiceInputController.Listener {
                    override fun onDurationLimitReached() {
                        _state.update {
                            it.copy(
                                recording = false,
                                recognizingSpeech = true,
                                modelReady = false,
                                modelStatus = "正在离线识别…",
                                speechStatus = "已达到 60 秒录音上限，正在识别…",
                            )
                        }
                    }

                    override fun onRecognitionFinished(result: RecognizedSpeech?, error: String?) {
                        restoreTranslationModelAfterVoice(result, error, recognitionGeneration)
                    }
                }
                withContext(Dispatchers.IO) {
                    val ampleMemory = hasAmpleMemoryForVoice()
                    voiceInput.startRecording(listener, keepRecognizer = ampleMemory) {
                        prepareTranslationModelForSpeech(ampleMemory)
                    }
                }
                if (generation != voiceStartGeneration) {
                    voiceInput.cancelRecording()
                    return@launch
                }
                _state.update {
                    it.copy(
                        speechModelInstalling = false,
                        speechModelInstallProgress = 1f,
                        voicePreparing = false,
                        recording = true,
                        recognizingSpeech = false,
                        speechStatus = "正在录音，点击“结束录音”结束。仅在本机识别。",
                        error = null,
                    )
                }
            } catch (error: Exception) {
                if (generation == voiceStartGeneration) {
                    _state.update {
                        it.copy(
                            speechModelInstalling = false,
                            voicePreparing = false,
                            recording = false,
                            recognizingSpeech = false,
                            speechStatus = null,
                            error = error.message ?: "无法启动离线语音输入。",
                        )
                    }
                }
            } finally {
                if (generation == voiceStartGeneration) {
                    voiceStartInProgress = false
                    _state.update { it.copy(voicePreparing = false) }
                }
            }
        }
    }

    /** Enough memory to keep both the translation model and the speech recognizer resident. */
    private fun hasAmpleMemoryForVoice(): Boolean {
        val memory = ActivityManager.MemoryInfo()
        val activityManager = getApplication<Application>().getSystemService(ActivityManager::class.java)
        activityManager?.getMemoryInfo(memory)
        val ample = cpu.mode != Performance.ECO && !engine.lean && activityManager != null && !memory.lowMemory &&
            memory.totalMem >= 8L * GIB && memory.availMem >= 3L * GIB
        Log.i(PERF_TAG, "voice_keep_models_loaded=$ample available_mb=${memory.availMem / MIB}")
        return ample
    }

    private fun prepareTranslationModelForSpeech(keepLoaded: Boolean) {
        if (!keepLoaded) {
            val startedAt = SystemClock.elapsedRealtime()
            engine.releaseAndWait()
            Log.i(PERF_TAG, "voice_model_release_ms=${SystemClock.elapsedRealtime() - startedAt}")
        }
    }

    fun finishVoiceInput() {
        if (!voiceInput.stopAndRecognize()) return
        _state.update {
            it.copy(
                recording = false,
                recognizingSpeech = true,
                modelReady = false,
                modelStatus = "正在离线识别…",
                speechStatus = "正在识别语音…",
                error = null,
            )
        }
    }

    fun cancelVoiceInput() {
        voiceStartGeneration++
        voiceRecognitionGeneration++
        voiceStartInProgress = false
        voiceInput.cancelRecording()
        _state.update {
            it.copy(
                voicePreparing = false,
                speechModelInstalling = false,
                recording = false,
                recognizingSpeech = false,
                speechStatus = "录音已取消。",
            )
        }
    }

    private fun restoreTranslationModelAfterVoice(
        result: RecognizedSpeech?,
        recognitionError: String?,
        recognitionGeneration: Int,
    ) {
        if (recognitionGeneration == voiceRecognitionGeneration) {
            val code = result?.language?.removePrefix("<|")?.removeSuffix("|")
            voiceSource = if (code == "yue") "中文" else code?.let { TranslationLanguages.find(it)?.modelName }
            if (result != null && (_state.value.autoVoice || _state.value.conversation)) pendingAutoTranslation = true
            _state.update { current ->
                current.copy(
                    sourceText = result?.text ?: current.sourceText, restoring = true, partial = false,
                    recording = false,
                    recognizingSpeech = result == null,
                    modelReady = false,
                    modelStatus = "正在恢复翻译模型…",
                    speechStatus = if (result == null) "语音识别已结束，正在恢复翻译模型…" else "已转写，可先修改原文。",
                )
            }
        }
        viewModelScope.launch {
            val restoreError = runCatching {
                loadEngine()
            }.exceptionOrNull()

            _state.update { current ->
                val applySpeechResult = recognitionGeneration == voiceRecognitionGeneration
                val activeResult = result.takeIf { applySpeechResult }
                val finalError = restoreError?.message ?: if (applySpeechResult) recognitionError else null
                current.copy(
                    modelStatus = if (restoreError == null) "本地模型已就绪" else "翻译模型恢复失败",
                    modelReady = restoreError == null, restoring = false,
                    modelInitializationFailed = restoreError != null,
                    sourceText = current.sourceText,
                    recognizingSpeech = false,
                    speechStatus = when {
                        restoreError != null && activeResult != null -> "识别已完成，但翻译模型恢复失败。"
                        restoreError != null -> "翻译模型恢复失败。"
                        activeResult != null && pendingAutoTranslation -> "转写完成，开始翻译…"
                        activeResult != null && current.sourceText == activeResult.text -> "已转写，请核对原文后翻译。"
                        activeResult != null -> null
                        applySpeechResult -> "语音识别未完成。"
                        else -> current.speechStatus
                    },
                    error = finalError,
                )
            }
            startPendingAutoTranslation()
        }
    }

    fun speakTranslation() {
        val current = _state.value
        if (!current.translationCurrent || current.inputBusy) return
        if (current.speakingTarget == SpeakingTarget.TRANSLATION) textToSpeech.stop()
        else {
            textToSpeech.stop()
            _state.update { it.copy(speakingTarget = SpeakingTarget.TRANSLATION) }
            textToSpeech.speak(current.translation, current.translatedTargetLanguage ?: current.targetLanguage)
        }
    }

    fun speakSource() {
        val current = _state.value
        if (current.sourceText.isBlank() || current.inputBusy) return
        if (current.sourceLanguage == AUTO_LANGUAGE && !current.translationCurrent && voiceSource == null) {
            viewModelScope.launch {
                val language = withContext(Dispatchers.Default) { detector.detect(current.sourceText) }
                if (_state.value.sourceText == current.sourceText && !_state.value.inputBusy && language != null) {
                    _state.update { it.copy(speakingTarget = SpeakingTarget.SOURCE) }
                    textToSpeech.speak(current.sourceText, language)
                }
            }
            return
        }
        if (current.speakingTarget == SpeakingTarget.SOURCE) textToSpeech.stop()
        else {
            textToSpeech.stop()
            _state.update { it.copy(speakingTarget = SpeakingTarget.SOURCE) }
            textToSpeech.speak(current.sourceText, if (current.sourceLanguage == AUTO_LANGUAGE) voiceSource ?: current.translatedSourceLanguage!! else current.sourceLanguage)
        }
    }

    fun stopSpeaking() = textToSpeech.stop()

    fun loadHistory(record: TranslationRecord) {
        if (_state.value.inputBusy) return
        voiceSource = null
        pendingAutoTranslation = false
        textToSpeech.stop()
        _state.update {
            it.copy(
                sourceText = record.sourceText, automaticResult = false, review = emptyMap(), segments = record.segments.decodeSegments(),
                partial = false, conversation = false, turns = emptyList(),
                sourceLanguage = record.sourceLanguage ?: it.sourceLanguage,
                targetLanguage = record.targetLanguage,
                translation = record.translatedText,
                translationMillis = null, translationStatus = null, speechStatus = null,
                translatedSourceText = record.sourceText,
                translatedSourceLanguage = record.sourceLanguage ?: it.sourceLanguage,
                translatedTargetLanguage = record.targetLanguage,
                processTextReadOnly = null,
                error = null,
            )
        }
        saveDirection(_state.value.sourceLanguage, record.targetLanguage)
    }

    suspend fun deleteHistory(record: TranslationRecord) {
        cache.evictAll()
        historyDao.delete(record)
    }

    suspend fun restoreHistory(record: TranslationRecord) = withContext(Dispatchers.IO) { historyDao.insert(record) }

    fun clearHistory() {
        cache.evictAll()
        viewModelScope.launch(Dispatchers.IO) { historyDao.clear() }
    }

    fun cancelTranslation() {
        if (!_state.value.translating) return
        pendingAutoTranslation = false
        translationGeneration++
        engine.cancel()
        _state.update { it.copy(
            translation = it.completed, progress = null, partial = it.completed.isNotEmpty(),
            translationStatus = if (it.completed.isEmpty()) "已停止翻译，原文已保留。" else "已停止，仅保留已完成的段落。",
        ) }
    }

    fun translate(force: Boolean = false, retry: Int? = null) {
        val snapshot = _state.value
        if (releasing || snapshot.restoring || modelInitializationInProgress || snapshot.sourceText.isBlank() || snapshot.inputBusy) return
        pendingAutoTranslation = false
        val generation = ++translationGeneration
        val input = snapshot.sourceText
        val target = snapshot.targetLanguage
        val speechHint = voiceSource
        runningGeneration = generation
        viewModelScope.launch {
            textToSpeech.stop()
            _state.update {
                it.copy(translating = true, translation = "", translationStatus = null,
                    translatedSourceText = null, translatedSourceLanguage = null, translatedTargetLanguage = null,
                    segments = emptyList(), review = emptyMap(), partial = false, progress = "正在准备…", completed = "",
                    translationMillis = null, speechStatus = null, error = null)
            }
            val startedAt = SystemClock.elapsedRealtime()
            val active = { generation == translationGeneration && isActive }
            try {
                val source = if (snapshot.sourceLanguage == AUTO_LANGUAGE) {
                    speechHint ?: withContext(Dispatchers.Default) { detector.detect(input) }
                        ?: error("无法识别原文语言，请手动选择。")
                } else snapshot.sourceLanguage
                if (!active()) return@launch
                check(source != target) { "识别到原文是$source，与目标相同，请调整翻译方向。" }
                val key = Triple(input, source, target)
                val engineKey = engineKey(snapshot)
                val cached = if (force || retry != null || snapshot.partial) null else cache.get(key) ?: if (!snapshot.keepHistory) null else try {
                    historyDao.cached(input, source, target, engineKey, input.hashCode())?.let {
                        TranslationOutput(it.translatedText, it.segments.decodeSegments())
                    }
                } catch (_: android.database.sqlite.SQLiteException) { null }
                if (!active()) return@launch
                if (cached == null) {
                    if (!engine.isLoaded()) {
                        try { loadEngine() } catch (e: Exception) {
                            _state.update { it.copy(modelInitializationFailed=true, modelStatus="模型加载失败") }
                            throw e
                        }
                    }
                    if (!active()) return@launch
                    engine.prepareTranslation()
                }
                val terms = TranslationQuality.terms(snapshot.glossary)
                val output = cached ?: withContext(Dispatchers.Default) {
                    pipeline.run(input, source, target, active,
                        if (snapshot.partial || retry != null) snapshot.segments else emptyList(),
                        retry, terms, snapshot.quality) { update ->
                        _state.update {
                            if (!active()) it else it.copy(
                                progress = "$source → $target · " + update.info, translation = update.text,
                                threads = update.threads, completed = update.complete, segments = update.rows ?: it.segments,
                            )
                        }
                    }
                }
                if (!active()) return@launch
                val review = if (snapshot.quality) withContext(Dispatchers.Default) {
                    TranslationQuality.warnings(output.rows.ifEmpty { listOf(ParallelText(input,output.text)) }, terms)
                } else emptyMap()
                val notice = review.entries.firstOrNull()?.let { (index, warning) ->
                    if (output.rows.size <= 1) warning
                    else "有 ${review.size} 段待核对 · 第 ${index + 1} 段 $warning · 详见双语对照"
                }
                if (!active()) return@launch
                if (input.length + output.text.length <= 32000) cache.put(key, output)
                val turn = ConversationTurn(source, target, input, output.text)
                _state.update {
                    it.copy(
                        translation = output.text, segments = output.rows, review = review,
                        translatedSourceText = input, translatedSourceLanguage = source, translatedTargetLanguage = target,
                        automaticResult = snapshot.sourceLanguage == AUTO_LANGUAGE,
                        turns = if (snapshot.conversation) (it.turns + turn).takeLast(40) else it.turns,
                        translating = false, progress = null, completed = "",
                        translationStatus = notice ?: if (cached != null) "已复用本机译文" else null,
                        translationMillis = SystemClock.elapsedRealtime() - startedAt,
                    )
                }
                if (cached == null && snapshot.keepHistory) {
                    try {
                        withContext(Dispatchers.IO) {
                            historyDao.insert(TranslationRecord(
                                sourceText = input, sourceLanguage = source, targetLanguage = target,
                                translatedText = output.text, engineKey = engineKey, segments = output.rows.encode(),
                            ))
                        }
                    } catch (_: android.database.sqlite.SQLiteException) {
                        if (active()) _state.update { it.copy(translationStatus = "译文已生成，但历史保存失败。") }
                    }
                }
            } catch (error: Exception) {
                if (active()) _state.update {
                    it.copy(error = error.message ?: "本地翻译失败。", translation = it.completed,
                        partial = it.completed.isNotEmpty())
                }
            } finally {
                if (runningGeneration == generation) {
                    _state.update { it.copy(translating = false, progress = null) }
                    startPendingAutoTranslation()
                }
            }
        }
    }

    override fun onCleared() {
        voiceInput.close()
        textToSpeech.close()
        engine.cancel()
        engine.closeAsync()
        super.onCleared()
    }

    private companion object {
        val VOICE_LANGUAGES = setOf("中文", "繁体中文", "英语", "日语", "韩语")
        const val PERF_TAG = "HyMT2Perf"
        const val GIB = 1024L * 1024 * 1024
        const val MIB = 1024L * 1024
    }
}
