package com.localtranslate.hymt2

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfflineTranslatorScreen(vm: TranslationViewModel, onReplaceProcessedText: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var handledRequest by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var showSpeech by rememberSaveable { mutableStateOf(false) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showClearHistory by rememberSaveable { mutableStateOf(false) }
    var showExpandedTranslation by rememberSaveable { mutableStateOf(false) }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var historyLimit by rememberSaveable { mutableIntStateOf(30) }
    LaunchedEffect(page, historyQuery, onlyFavorites, historyLimit) {
        if (page == 1) vm.searchHistory(historyQuery, onlyFavorites, historyLimit) else vm.stopHistory()
    }
    var historyUndoVersion by remember { mutableIntStateOf(0) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    val translationList = rememberLazyListState()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.startVoiceInput() else vm.reportAudioPermissionDenied()
    }
    fun feedback(message: String) { scope.launch { snackbar.showSnackbar(message) } }
    fun dismissKeyboard() { focus.clearFocus(); keyboard?.hide() }
    fun startVoice() {
        dismissKeyboard()
        if (!state.packReady) {
            feedback("请在设置中导入离线语音包。")
            showSettings = true
            return
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.startVoiceInput()
        } else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(state.recording) {
        recordingSeconds = 0
        if (state.recording) {
            val started = SystemClock.elapsedRealtime()
            while (true) {
                recordingSeconds = ((SystemClock.elapsedRealtime() - started) / 1000).toInt().coerceAtMost(60)
                delay(1000)
            }
        }
    }
    LaunchedEffect(state.incomingRequest) {
        if (state.incomingRequest != handledRequest && state.incomingRequest != 0) {
            handledRequest = state.incomingRequest
            page = 0
            showSettings = false
            showSpeech = false
            showLicenses = false
            showExpandedTranslation = false
            showClearHistory = false
            dismissKeyboard()
            translationList.scrollToItem(0)
        }
    }
    LaunchedEffect(state.translating, state.voiceBusy) {
        if (state.inputBusy) {
            page = 0
            showExpandedTranslation = false
        }
    }
    LaunchedEffect(state.translating) {
        if (page == 0 && state.translating && !state.conversation) translationList.animateScrollToItem(2)
    }
    LaunchedEffect(state.translationMillis) {
        if (page == 0 && !state.conversation && state.translationMillis != null && state.translationCurrent) {
            // The result follows the direction and editor. Short results scroll only as far as needed.
            translationList.animateScrollToItem(2)
        }
    }
    LaunchedEffect(state.error) {
        if (page == 0 && !state.conversation && state.error != null) {
            translationList.animateScrollToItem(if (state.modelInitializationFailed) 0 else 2)
        }
    }
    BackHandler(enabled = page == 0 && state.conversation) {
        when {
            state.recording -> vm.cancelVoiceInput()
            state.translating -> vm.cancelTranslation()
            else -> vm.toggleConversation()
        }
    }
    BackHandler(enabled = page != 0) { dismissKeyboard(); page = 0 }

    // Own all system insets here: status/caption bars, cutouts, navigation and IME.
    // The scaffold receives zero insets so the bars are not padded twice.
    HyTranslatorTheme(themeMode = state.themeMode) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Scaffold(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TranslatorHeader(
                    state = state,
                    title = if (page != 0) "翻译历史" else if (state.conversation) "双人对话" else "HY2 翻译",
                    onLive = {
                        dismissKeyboard()
                        vm.stopSpeaking()
                        vm.releaseMemory()
                        context.startActivity(Intent(context, InterpretationActivity::class.java))
                    },
                    onConversation = { dismissKeyboard(); vm.stopSpeaking(); vm.toggleConversation() },
                    recordingSeconds = recordingSeconds,
                    history = page != 0,
                    onHistory = {
                        dismissKeyboard()
                        vm.stopSpeaking()
                        page = 1 - page
                    },
                    onSettings = { dismissKeyboard(); showSettings = true },
                )
            },
            bottomBar = {
                if (page == 0) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (state.conversation && !state.recording && !state.translating) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    listOf(state.left, state.right).forEachIndexed { index, language ->
                                        Button(
                                            enabled = !state.restoring && !state.inputBusy,
                                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                                            onClick = { vm.selectSpeaker(index == 0); startVoice() },
                                        ) {
                                            AppIcon(R.drawable.ic_voice, null)
                                            Text("  " + language)
                                        }
                                    }
                                }
                            } else TranslationAction(
                                state, recordingSeconds,
                                onTranslate = { dismissKeyboard(); snackbar.currentSnackbarData?.dismiss(); vm.translate(force = state.translationCurrent) },
                                onCancel = vm::cancelTranslation,
                                onFinishVoice = vm::finishVoiceInput,
                                onCancelVoice = vm::cancelVoiceInput,
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (page == 0 && state.conversation) {
                    ConversationPage(state)
                } else if (page == 0) {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                        state = translationList,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!state.modelReady && !state.voiceBusy && (state.modelInitializationFailed || (state.translating && state.modelStatus.contains("正在准备")))) {
                            item {
                                ContentCard {
                                    Text(state.modelStatus, style = MaterialTheme.typography.titleMedium)
                                    if (state.modelInitializationFailed) {
                                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                        TextButton(onClick = vm::retryModelInitialization) { Text("重试加载") }
                                    } else {
                                        if (state.installProgress < 1f) {
                                            LinearProgressIndicator(progress = { state.installProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                                            Text("准备离线模型 · ${(state.installProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                        } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                        item(key = "direction") {
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        LanguagePicker("原文", state.sourceLanguage, vm::setSourceLanguage, !state.inputBusy)
                                    }
                                    IconButton(
                                        enabled = !state.inputBusy,
                                        onClick = { dismissKeyboard(); vm.swapLanguages() },
                                        modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)),
                                    ) {
                                        Icon(painterResource(R.drawable.ic_swap), "互换原文和目标语言",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        LanguagePicker("目标", state.targetLanguage, vm::setTargetLanguage, !state.inputBusy)
                                    }
                                }
                            }
                        }
                        item {
                            ContentCard {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("原文", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        if (state.sourceText.isEmpty()) "" else "${state.sourceText.codePointCount(0, state.sourceText.length)} 字符",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = {
                                            val original = vm.state.value.sourceText
                                            vm.setSourceText("")
                                            snackbar.currentSnackbarData?.dismiss()
                                            scope.launch {
                                                if (snackbar.showSnackbar("已清空原文", actionLabel = "撤销", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed &&
                                                    vm.state.value.sourceText.isEmpty() && !vm.state.value.inputBusy
                                                ) vm.setSourceText(original)
                                            }
                                        },
                                        enabled = state.sourceText.isNotEmpty() && !state.inputBusy,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("清空") }
                                }
                                OutlinedTextField(
                                    value = state.sourceText, onValueChange = vm::setSourceText,
                                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "原文输入框" }, minLines = 4, maxLines = 8,
                                    placeholder = { Text("输入或粘贴${state.sourceLanguage}文本") },
                                    readOnly = state.inputBusy, shape = RoundedCornerShape(14.dp),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = clipboard.primaryClip
                                            val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString() else null
                                            if (text.isNullOrBlank()) feedback("剪贴板中没有文字")
                                            else {
                                                val previous = state.sourceText
                                                vm.setSourceText(text)
                                                if (previous.isNotEmpty() && text != previous) {
                                                    snackbar.currentSnackbarData?.dismiss()
                                                    scope.launch {
                                                        if (snackbar.showSnackbar("已替换原文", "撤销", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed &&
                                                            vm.state.value.sourceText == text && !vm.state.value.inputBusy
                                                        ) vm.setSourceText(previous)
                                                    }
                                                }
                                            }
                                        }, enabled = !state.inputBusy, modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("粘贴") }
                                    TextButton(
                                        onClick = ::startVoice,
                                        enabled = !state.restoring && !state.inputBusy,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        AppIcon(R.drawable.ic_voice, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("语音输入")
                                    }
                                    if (!state.recording && state.sourceText.isNotBlank()) {
                                        TextButton(onClick = vm::speakSource, enabled = !state.inputBusy, modifier = Modifier.heightIn(min = 48.dp)) {
                                            AppIcon(R.drawable.ic_volume, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (state.speakingTarget == SpeakingTarget.SOURCE) "停止原文" else "朗读原文")
                                        }
                                    }
                                }
                                if (state.recording) {
                                    LinearProgressIndicator(progress = { recordingSeconds / 60f }, modifier = Modifier.fillMaxWidth())
                                    Text(if (state.autoVoice) "最长录音 60 秒，结束后自动翻译。" else "最长录音 60 秒，转写后可编辑。", style = MaterialTheme.typography.bodySmall)
                                }
                                when {
                                    state.speechModelInstalling -> {
                                        LinearProgressIndicator(progress = { state.speechModelInstallProgress }, modifier = Modifier.fillMaxWidth())
                                        Text("首次准备语音模型 · ${(state.speechModelInstallProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                        Text(state.speechStatus ?: "", style = MaterialTheme.typography.bodySmall)
                                    }
                                    state.voicePreparing -> LoadingLine("正在准备离线语音输入…")
                                    state.recognizingSpeech -> LoadingLine(state.speechStatus ?: "正在识别…")
                                    !state.recording -> state.speechStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                        state.error?.takeUnless { state.modelInitializationFailed }?.let { error ->
                            item {
                                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(16.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                                        FlowRow {
                                            if (error.contains("麦克风权限")) {
                                                TextButton(onClick = ::startVoice) { Text("再次授权") }
                                                TextButton(onClick = {
                                                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
                                                        .onFailure { feedback("请在系统设置中开启麦克风权限") }
                                                }) { Text("打开应用设置") }
                                            }
                                            if (error.contains("语音数据") || error.contains("离线朗读")) {
                                                TextButton(onClick = { openSpeechSettings(context) }) { Text("打开语音设置") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        state.translationStatus?.let { status -> item { Text(status, style = MaterialTheme.typography.bodySmall) } }
                        item(key = "result") {
                            TranslationResult(
                                state,
                                onSpeak = vm::speakTranslation, onRetry = { vm.translate(force=true, retry=it) },
                                onCopy = { copyText(context, state.translation); feedback("已复制译文") },
                                onShare = { shareText(context, state.translation) },
                                onExpand = { showExpandedTranslation = true },
                                onReplace = { onReplaceProcessedText(state.translation) },
                            )
                        }
                    }
                } else {
                    HistoryPage(
                        state, historyQuery, onQuery = { historyQuery = it; historyLimit = 30 },
                        favorites = onlyFavorites, onFilter = { onlyFavorites = !onlyFavorites; historyLimit = 30 },
                        onFavorite = vm::favorite, onMore = { historyLimit += 30 },
                        onClear = { showClearHistory = true },
                        onLoad = {
                            vm.loadHistory(it)
                            dismissKeyboard()
                            page = 0
                            scope.launch { translationList.scrollToItem(0) }
                        },
                        onDelete = { record ->
                            val undoVersion = historyUndoVersion
                            scope.launch {
                                vm.deleteHistory(record)
                                if (snackbar.showSnackbar("已删除记录", actionLabel = "撤销", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed &&
                                    undoVersion == historyUndoVersion
                                ) vm.restoreHistory(record)
                            }
                        },
                    )
                }
            }
        }
    }
    if (showSpeech) SpeechDialog(state.targetLanguage) { showSpeech = false }
    if (showSettings && showLicenses) LicenseDialog { showLicenses = false }
    if (showSettings && !showSpeech && !showLicenses) {
        AlertDialog(
            onDismissRequest = { showSettings = false }, title = { Text("设置") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("外观", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.localtranslate.hymt2.data.AppThemeMode.entries.forEach { mode ->
                            val selected = state.themeMode == mode
                            Surface(
                                onClick = { vm.setThemeMode(mode) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("离线翻译", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Hy-MT2-1.8B · " + BundledModelInstaller.QUANT, style = MaterialTheme.typography.bodyMedium)
                    Text("纯 CPU · 自适应 1–4 线程 · 当前 " + state.threads + " 线程", style = MaterialTheme.typography.bodySmall)
                    if (state.modelReady) Text(
                        (if (state.lean) "低内存设备" else "CPU 推理") + (if (state.mapped) " · APK 直接映射" else " · 本地副本"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    RuntimeOptions(state, vm)
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("语音转写后自动翻译", modifier = Modifier.weight(1f))
                        androidx.compose.material3.Switch(checked = state.autoVoice, onCheckedChange = vm::setAutoVoice)
                    }
                    Text("原文选「自动识别」时，优先使用语音识别的语言。双人对话始终自动翻译。", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    TextButton(onClick = { vm.stopSpeaking(); showSpeech = true }) { Text("音色、语速与试听") }
                    TextButton(onClick = { openSpeechSettings(context) }) { Text("管理系统离线语音") }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        TextButton(onClick = { requestQuickSettingsTile(context) }) { Text("添加快捷设置磁贴") }
                    }
                    Text("翻译与语音识别在本机完成，历史记录仅保存在此设备。", style = MaterialTheme.typography.bodySmall)
                    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                    TextButton(onClick = { showLicenses = true }) { Text("开源许可与源码") }
                    Text("版本 $version", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("完成") } },
        )
    }
    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false }, title = { Text("清空全部历史？") },
            text = { Text("将删除全部翻译、收藏和缓存，无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    historyUndoVersion++
                    snackbar.currentSnackbarData?.dismiss()
                    vm.clearHistory()
                    showClearHistory = false
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { showClearHistory = false }) { Text("取消") } },
        )
    }
    if (showExpandedTranslation && state.translationCurrent) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showExpandedTranslation = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(20.dp)) {
                    Text("译文 · ${state.translatedTargetLanguage}", style = MaterialTheme.typography.titleMedium)
                    LazyColumn(modifier = Modifier.weight(1f, fill = false).padding(vertical = 16.dp)) {
                        item { SelectionContainer { Text(state.translation, fontSize = 26.sp, lineHeight = 38.sp) } }
                    }
                    TextButton(onClick = { showExpandedTranslation = false }, modifier = Modifier.align(Alignment.End)) { Text("关闭") }
                }
            }
        }
    }
    }
}

@Composable
private fun TranslationAction(
    state: TranslatorUiState, recordingSeconds: Int, onTranslate: () -> Unit, onCancel: () -> Unit,
    onFinishVoice: () -> Unit, onCancelVoice: () -> Unit,
) {
    Row(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.recording) {
            TextButton(onClick = onCancelVoice) { Text("取消录音") }
        }
        val stopping = state.translating && state.translationStatus != null
        Button(
            onClick = when {
                state.recording -> onFinishVoice
                state.translating -> onCancel
                else -> onTranslate
            },
            enabled = !stopping && (state.recording || state.translating ||
                (!state.restoring && !state.voiceBusy && state.sourceText.isNotBlank())),
            modifier = Modifier.weight(1f).heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                contentColor = if (state.recording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            if (state.translating) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else AppIcon(if (state.recording) R.drawable.ic_voice else R.drawable.ic_translate, null)
            Spacer(Modifier.width(8.dp))
            Text(when {
                state.recording -> "结束录音  ${formatDuration(recordingSeconds)}"
                stopping -> "正在停止…"
                state.translating -> "正在翻译 · 取消"
                state.recognizingSpeech -> "正在识别…"
                state.voiceBusy -> "正在准备语音…"
                state.partial -> "继续翻译"
                state.translationCurrent -> "重新翻译"
                else -> "翻译为${state.targetLanguage}"
            }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun TranslatorHeader(
    state: TranslatorUiState, title: String, recordingSeconds: Int,
    onLive: () -> Unit, onConversation: () -> Unit, history: Boolean, onHistory: () -> Unit, onSettings: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (history) IconButton(onClick = onHistory) { AppIcon(R.drawable.ic_back, "返回翻译") }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!history) {
                val status = when {
                    state.recording -> "录音中 ${formatDuration(recordingSeconds)}"
                    state.translating -> "正在本机翻译"
                    state.speechModelInstalling -> "首次准备语音模型"
                    state.voicePreparing -> "正在准备离线语音"
                    state.recognizingSpeech -> "正在识别语音"
                    state.modelReady -> "2Bit 离线就绪 · 仅在本机处理"
                    else -> state.modelStatus
                }
                Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!history && !state.conversation) TextButton(onClick=onLive, enabled=!state.inputBusy && !state.restoring) { Text("同传") }
        if (!history) TextButton(onClick = onConversation, enabled = !state.inputBusy && !state.restoring) {
            Text(if (state.conversation) "退出" else "对话")
        }
        if (!history && !state.conversation) IconButton(onClick = onHistory, enabled = !state.inputBusy) {
            AppIcon(R.drawable.ic_history, "翻译历史")
        }
        IconButton(onClick = onSettings) { AppIcon(R.drawable.ic_settings, "设置") }
    }
}

@Composable
private fun ContentCard(highlight: Boolean = false, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            contentColor = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
    ) { Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
}

@Composable
private fun AppIcon(resource: Int, description: String?) {
    Icon(painterResource(resource), contentDescription = description, modifier = Modifier.size(22.dp))
}

@Composable
private fun LoadingLine(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun LanguagePicker(label: String, selected: String, onSelected: (String) -> Unit, enabled: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    TextButton(onClick = { query = ""; expanded = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("$selected ▾", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { contentDescription = "${label}语言，$selected" })
    }
    if (expanded && enabled) {
        val choices = if (label == "朗读") TranslationLanguages.all + TranslationLanguage("粤语", "粤语", "yue", "yue-HK") else TranslationLanguages.all
        val matches = choices.filter {
            it.displayName.contains(query.trim(), ignoreCase = true) || it.code.contains(query.trim(), ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("选择${label}语言") },
            text = {
                Column {
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("搜索语言或语言代码") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (label == "原文" && (query.isBlank() || AUTO_LANGUAGE.contains(query))) {
                        TextButton(onClick = { onSelected(AUTO_LANGUAGE); expanded = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(AUTO_LANGUAGE + if (selected == AUTO_LANGUAGE) " ✓" else "")
                        }
                    }
                    if (matches.isEmpty() && query != AUTO_LANGUAGE) Text("没有找到匹配的语言", modifier = Modifier.padding(vertical = 16.dp))
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                        items(matches, key = { it.code }) { language ->
                            TextButton(onClick = { onSelected(language.modelName); expanded = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(language.displayName + if (language.modelName == selected) " ✓" else "", modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("关闭") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslationResult(
    state: TranslatorUiState,
    onRetry: (Int) -> Unit, onSpeak: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit, onExpand: () -> Unit, onReplace: () -> Unit,
) {
    var paired by rememberSaveable { mutableStateOf(false) }
    var more by remember(state.translationCurrent) { mutableStateOf(false) }
    val canUse = state.translationCurrent && !state.inputBusy
    ContentCard(highlight = state.translationCurrent) {
        Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            Text("译文 · ${state.translatedTargetLanguage.takeIf { state.translation.isNotBlank() && state.sourceText.isNotBlank() } ?: state.targetLanguage}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (state.translationCurrent) state.translationMillis?.let {
                Text(java.lang.String.format(java.util.Locale.ROOT, "%.2f 秒", it / 1000.0), style = MaterialTheme.typography.labelMedium)
            }
        }
        when {
            state.translating -> {
                LoadingLine(state.progress ?: "正在停止…")
                if (state.translation.isNotBlank()) Text(state.translation, fontSize = 20.sp, lineHeight = 30.sp)
            }
            state.partial -> {
                Text("译文未完成", color = MaterialTheme.colorScheme.error)
                SelectionContainer { Text(state.translation, fontSize = 20.sp, lineHeight = 30.sp) }
            }
            state.translation.isBlank() || state.sourceText.isBlank() -> Text("译文将在这里显示", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                if (!state.translationCurrent) {
                    Text("原文或语言已修改，请重新翻译。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (state.translationCurrent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((state.translatedSourceLanguage ?: state.sourceLanguage) + " → " + state.targetLanguage,
                            style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { paired = !paired }) { Text(if (paired) "只看译文" else "双语对照") }
                    }
                }
                if (paired && state.translationCurrent) {
                    state.segments.ifEmpty { listOf(ParallelText(state.sourceText, state.translation)) }.forEachIndexed { index, pair ->
                        HorizontalDivider()
                        SelectionContainer { Text(pair.original, style = MaterialTheme.typography.bodyMedium) }
                        SelectionContainer { Text(pair.translated, fontSize = 20.sp, lineHeight = 30.sp) }
                        state.review[index]?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onRetry(index) }, enabled = canUse) { Text("重译第 ${index + 1} 段") }
                    }
                } else SelectionContainer {
                    Text(state.translation, fontSize = 20.sp, lineHeight = 30.sp, color = if (state.translationCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onSpeak, enabled = canUse, modifier = Modifier.heightIn(min = 48.dp)) {
                        AppIcon(R.drawable.ic_volume, null); Spacer(Modifier.width(6.dp))
                        Text(if (state.speakingTarget == SpeakingTarget.TRANSLATION) "停止译文" else "朗读")
                    }
                    TextButton(onClick = onCopy, enabled = canUse, modifier = Modifier.heightIn(min = 48.dp)) {
                        AppIcon(R.drawable.ic_copy, null); Spacer(Modifier.width(6.dp)); Text("复制")
                    }
                    Box {
                        IconButton(onClick = { more = true }, enabled = canUse) { AppIcon(R.drawable.ic_more, "更多译文操作") }
                        DropdownMenu(more && canUse, onDismissRequest = { more = false }) {
                            DropdownMenuItem(text = { Text("分享译文") }, onClick = { more = false; onShare() })
                            DropdownMenuItem(text = { Text("放大阅读") }, onClick = { more = false; onExpand() })
                            if (state.processTextReadOnly == false) {
                                DropdownMenuItem(text = { Text("替换选中的原文") }, onClick = { more = false; onReplace() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationPage(state: TranslatorUiState) {
    val list = rememberLazyListState()
    LaunchedEffect(state.turns, state.translating, state.recording, state.error) {
        list.animateScrollToItem(state.turns.size + 1)
    }
    LazyColumn(
        state = list, modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("两人轮流点击自己的语言，结束录音后自动翻译。退出对话后可在历史中查看译文。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(state.turns) { turn ->
            val left = turn.source == state.left
            Box(Modifier.fillMaxWidth(), contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd) {
                Surface(
                    modifier = Modifier.fillMaxWidth(.9f), shape = RoundedCornerShape(18.dp),
                    color = if (left) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(turn.source + " → " + turn.target, style = MaterialTheme.typography.labelMedium)
                        SelectionContainer { Text(turn.input) }
                        SelectionContainer { Text(turn.output, fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.recording) Text(state.sourceLanguage + " · 正在录音")
                else if (state.voiceBusy || state.restoring) LoadingLine(state.speechStatus ?: "准备中…")
                else if (!state.modelReady) Text(state.modelStatus)
                if (state.translating) {
                    LoadingLine(state.progress ?: "正在停止…")
                    Text(state.sourceText)
                    Text(state.translation, fontSize = 21.sp)
                } else if (state.partial) Text("未完成 · " + state.translation)
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun HistoryPage(
    state: TranslatorUiState, query: String, onQuery: (String) -> Unit, onClear: () -> Unit,
    favorites: Boolean, onFilter: () -> Unit, onMore: () -> Unit,
    onFavorite: (com.localtranslate.hymt2.data.TranslationRecord) -> Unit,
    onLoad: (com.localtranslate.hymt2.data.TranslationRecord) -> Unit,
    onDelete: (com.localtranslate.hymt2.data.TranslationRecord) -> Unit,
) {
    val records = state.recentTranslations
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (favorites) "我的收藏" else "全部记录", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onFilter) { Text(if (favorites) "查看全部" else "只看收藏") }
                TextButton(onClick = onClear, enabled = state.recentTranslations.isNotEmpty()) { Text("清空全部") }
            }
            OutlinedTextField(query, onQuery, label = { Text("搜索原文或译文") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
        }
        if (records.isEmpty()) {
            item { Text(if (favorites && query.isBlank()) "还没有收藏" else if (query.isBlank()) "还没有翻译记录" else "没有找到匹配的记录", modifier = Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(records, key = { it.id }) { record ->
            Card(
                onClick = { onLoad(record) }, enabled = !state.inputBusy,
                shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(record.sourceText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(record.translatedText, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${record.sourceLanguage?.let { "$it → " }.orEmpty()}${record.targetLanguage} · ${dateFormat.format(Date(record.createdAtMillis))}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onFavorite(record) }) { Text(if (record.favorite) "★ 已收藏" else "☆ 收藏") }
                        TextButton(onClick = { onDelete(record) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("删除") }
                    }
                }
            }
        }
        if (state.moreHistory) item {
            TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("加载更多") }
        }
    }
}

private fun formatDuration(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)

private fun openSpeechSettings(context: Context) {
    try {
        context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
    } catch (_: android.content.ActivityNotFoundException) {
        try {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "请到系统设置中打开文字转语音设置。", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
