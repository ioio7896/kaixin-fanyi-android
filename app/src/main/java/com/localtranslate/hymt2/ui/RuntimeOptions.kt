package com.localtranslate.hymt2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuntimeOptions(state: TranslatorUiState, vm: TranslationViewModel) {
    val enabled = !state.inputBusy && !state.restoring
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.manageSpeech(uri)
    }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(state.glossary) { mutableStateOf(state.glossary) }
    fun save(mode: Performance=state.performance, quality: Boolean=state.quality,
             terms: String=state.glossary, history: Boolean=state.keepHistory) =
        vm.configure(mode, quality, terms, history)
    Text("模型 572.71 MiB · 后台闲置 ${state.performance.idleSeconds} 秒释放", style=MaterialTheme.typography.bodySmall)
    FlowRow {
        Performance.entries.forEach { mode ->
            TextButton(onClick={ save(mode) }, enabled=enabled) {
                Text((if (state.performance == mode) "✓ " else "") + mode.label)
            }
        }
    }
    Text("温度升高或开启省电模式时自动降速。", style=MaterialTheme.typography.bodySmall)
    TextButton(onClick=vm::releaseMemory, enabled=enabled) { Text("释放模型与内存缓存") }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("译文完整性检查", Modifier.weight(1f))
        Switch(checked=state.quality, onCheckedChange={ save(quality=it) },enabled=enabled)
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("保存与复用历史", Modifier.weight(1f))
        Switch(checked=state.keepHistory, onCheckedChange={ save(history=it) },enabled=enabled)
    }
    OutlinedTextField(value=draft, onValueChange={ draft=it.take(4096) }, enabled=enabled,
        label={ Text("术语词典") }, placeholder={ Text("每行一条，例如 Apple=苹果公司") },
        minLines=2, maxLines=5, modifier=Modifier.fillMaxWidth())
    val valid = draft.lineSequence().filter { it.isNotBlank() }.all { line ->
        line.split('=',limit=2).let { it.size==2 && it.all { v -> v.trim().length in 1..64 } }
    } && draft.lines().count { it.isNotBlank() } <= 100
    if (!valid) Text("最多 100 条，每行原词=译词，各限 64 字。")
    TextButton(onClick={ save(terms=draft) },enabled=valid && enabled && draft!=state.glossary) { Text("保存术语") }
    HorizontalDivider()
    Text(if (state.packReady) "离线语音 · 已安装" else "离线语音 · 需导入 sensevoice-int8.tar.bz2")
    if (state.speechModelInstalling) LinearProgressIndicator(progress={state.speechModelInstallProgress})
    state.packMessage?.let { Text(it) }
    Row {
        TextButton(onClick={ pick.launch(arrayOf("*/*")) },enabled=enabled) { Text("导入语音包") }
        if (state.packReady) TextButton(onClick={confirm=true},enabled=enabled) { Text("移除语音包") }
    }
    if (confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("移除离线语音包？")},
        text={Text("再次使用语音输入前需要重新导入。文字翻译和朗读不受影响。")},
        confirmButton={TextButton(onClick={confirm=false; vm.manageSpeech(null)}) { Text("移除") }},
        dismissButton={TextButton(onClick={confirm=false}) { Text("取消") }})
}
