package com.localtranslate.hymt2

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.view.WindowManager
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.update

class InterpretationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HyTranslatorTheme { LiveScreen { finish() } } }
    }
}

internal class PackViewModel(app:android.app.Application) : AndroidViewModel(app) {
    private val pack=ZipformerPack(app)
    private val speech=BundledSpeechModelManager(app)
    var ready by mutableStateOf(pack.ready())
        private set
    var sense by mutableStateOf(speech.isInstalled())
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    fun install(uri:android.net.Uri?, multilingual:Boolean) {
        if(busy || LiveSession.state.value.running) return
        busy=true
        message="正在校验并安装…"
        viewModelScope.launch {
            message=try {
                withContext(Dispatchers.IO) {
                    if(uri==null) pack.remove()
                    else if(multilingual) speech.importPack(uri) {}
                    else getApplication<android.app.Application>().contentResolver.openInputStream(uri)
                        ?.use(pack::install) ?: error("无法读取语音包")
                }
                if(uri==null) "已移除 Zipformer" else "资源已就绪"
            } catch(e:Exception) { e.message ?: "资源操作失败" }
            ready=pack.ready()
            sense=speech.isInstalled()
            busy=false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveScreen(finish:()->Unit) {
    val context=LocalContext.current as InterpretationActivity
    val resources:PackViewModel=androidx.lifecycle.viewmodel.compose.viewModel()
    val state by LiveSession.state.collectAsStateWithLifecycle()
    val mode=state.mode
    val installed=if(mode.sense) resources.sense else resources.ready
    val editable=!state.running && !resources.busy
    val list=rememberLazyListState()
    var follow by rememberSaveable { mutableStateOf(true) }
    var large by rememberSaveable { mutableStateOf(false) }
    var controls by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf("") }
    var resume by rememberSaveable { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) resources.install(uri,mode.sense)
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if(uri!=null) scope.launch {
            val rows=state.rows
            feedback=try {
                withContext(Dispatchers.IO) {
                    val out=context.contentResolver.openOutputStream(uri) ?: error("无法创建文件")
                    out.bufferedWriter().use { writer ->
                        for(row in rows) writer.write("[${row.time}] ${row.source} → ${row.target}\n${row.text}\n${row.translation}\n\n")
                    }
                }
                "已导出 ${rows.size} 段"
            } catch(e:Exception) { "导出失败，请检查存储位置。" }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
            LiveSession.start(context,resume)
        else feedback="需要麦克风权限才能开始同传。"
    }
    fun begin(continuing:Boolean) {
        resume=continuing
        feedback=""
        follow=true
        controls=false
        val permissions=mutableListOf(Manifest.permission.RECORD_AUDIO)
        if(Build.VERSION.SDK_INT>=33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        permission.launch(permissions.toTypedArray())
    }
    fun back() {
        if(state.running) confirm="结束同传并返回？" else finish()
    }
    BackHandler { back() }
    DisposableEffect(state.running) {
        if(state.running) context.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { context.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(state.rows.lastOrNull(),state.draft,follow) {
        if(follow && (state.rows.isNotEmpty() || state.draft.isNotEmpty())) list.scrollToItem(state.rows.size)
    }
    val dragging by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) { if(dragging) follow=false }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=::back) { Text("返回") }
                Text("离线同传",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                TextButton(onClick={ large=!large }) { Text(if(large) "标准字" else "大字幕") }
                TextButton(onClick={ controls=true }) { Text("设置") }
            }
            var expanded by remember { mutableStateOf(false) }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box {
                    OutlinedButton(onClick={expanded=true},enabled=editable) { Text(mode.title+" ▾") }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                        LiveMode.entries.forEach { option ->
                            DropdownMenuItem(text={ Text(option.title) },onClick={
                                expanded=false
                                LiveSession.state.update { it.copy(mode=option,notice="") }
                            })
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(if(state.running || state.paused) state.status else if(!installed) "待导入" else state.status,
                    modifier=Modifier.weight(1f),color=MaterialTheme.colorScheme.primary)
                if(state.pending>0) Text("待译 ${state.pending}")
            }
            if(state.running) LinearProgressIndicator(progress={state.level},modifier=Modifier.fillMaxWidth())
            if(state.notice.isNotEmpty()) Text(state.notice,color=MaterialTheme.colorScheme.error)
            if(feedback.isNotEmpty()) Text(feedback,style=MaterialTheme.typography.bodySmall)
            if(state.dropped>0) Text("仅保留最近 2000 段，请及时导出。")
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(state.rows.isEmpty() && !state.running) item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Text(if(mode.sense) "SenseVoice · 停顿后翻译" else "Zipformer INT8 · 中英实时字幕",
                                style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                            Text(if(installed) "开始后会持续使用麦克风，切到后台也会继续。暂停或结束即可停止收音。"
                                else if(mode.sense) "请导入 sensevoice-int8.tar.bz2，保留原始压缩格式。"
                                else "请选择 zipformer-zh-en-int8.zip，无需解压。安装需要约 210 MB 空间。")
                            if(!installed) Button(onClick={pick.launch(arrayOf("*/*"))},enabled=editable) { Text("导入语音包") }
                            if(resources.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(resources.message.isNotEmpty()) Text(resources.message)
                            Text("原始录音不落盘。字幕仅在当前进程保留，最多 2000 段。开启播报建议佩戴耳机。",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(state.rows,key={it.id}) { row ->
                    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text("${row.time}   ${row.source} → ${row.target}",style=MaterialTheme.typography.labelMedium,
                            color=MaterialTheme.colorScheme.primary)
                        Text(row.text,fontSize=if(large) 21.sp else 16.sp,lineHeight=if(large) 29.sp else 23.sp)
                        Text(row.translation.ifBlank { if(state.running) "翻译中…" else "未完成" },
                            fontSize=if(large) 29.sp else 21.sp,lineHeight=if(large) 39.sp else 30.sp,
                            fontWeight=FontWeight.SemiBold)
                        HorizontalDivider(Modifier.padding(top=6.dp))
                    }
                }
                item {
                    if(state.running) Text(state.draft.ifBlank { state.status },fontSize=if(large) 24.sp else 18.sp,
                        color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(vertical=10.dp))
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("自动播报")
                Spacer(Modifier.width(6.dp))
                Switch(checked=state.speak,onCheckedChange=LiveSession::changeSpeech)
                Spacer(Modifier.weight(1f))
                if(!follow) TextButton(onClick={follow=true}) { Text("最新") }
                TextButton(onClick={export.launch("HY2同传-${System.currentTimeMillis()}.txt")},enabled=state.rows.isNotEmpty()) { Text("导出") }
            }
            Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                if(state.stopping) {
                    Button(onClick=LiveSession::abort,modifier=Modifier.weight(1f)) { Text("立即停止") }
                } else if(state.running) {
                    OutlinedButton(onClick={LiveSession.finish(true)},modifier=Modifier.weight(1f)) { Text("暂停") }
                    Button(onClick={LiveSession.finish(false)},modifier=Modifier.weight(1f)) { Text("结束同传") }
                } else {
                    if(state.rows.isNotEmpty()) TextButton(onClick={confirm="清空当前字幕？"}) { Text("清空") }
                    Button(onClick={
                        if(!installed) pick.launch(arrayOf("*/*"))
                        else begin(state.rows.isNotEmpty() || state.paused)
                    },enabled=editable,modifier=Modifier.weight(1f)) {
                        Text(if(!installed) "导入语音包" else if(state.paused || state.rows.isNotEmpty()) "继续同传" else "开始同传")
                    }
                }
            }
        }
    }
    if(controls) AlertDialog(onDismissRequest={controls=false},title={Text("同传设置")},text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("中英双向按每句文字判断语言，混合语句可能误判。使用耳机可减少播报回录。")
            Text(if(resources.ready) "Zipformer · 已安装" else "Zipformer · 未安装")
            Text(if(resources.sense) "SenseVoice · 已安装" else "SenseVoice · 未安装")
            TextButton(onClick={pick.launch(arrayOf("*/*"))},enabled=editable) { Text(if(mode.sense) "导入 SenseVoice" else "导入 Zipformer") }
            if(resources.ready) TextButton(onClick={confirm="移除 Zipformer 语音包？"},enabled=editable) { Text("移除 Zipformer") }
            if(resources.message.isNotEmpty()) Text(resources.message)
        }
    },confirmButton={TextButton(onClick={controls=false}) { Text("完成") }})
    if(confirm.isNotEmpty()) AlertDialog(onDismissRequest={confirm=""},title={Text(confirm)},
        confirmButton={ TextButton(onClick={
            when {
                confirm.startsWith("移除") -> resources.install(null,false)
                confirm.startsWith("清空") -> LiveSession.state.update { it.copy(rows=emptyList(),paused=false,dropped=0,notice="",status="就绪") }
                else -> { LiveSession.finish(false); finish() }
            }
            confirm=""
        }) { Text("确定") } },dismissButton={TextButton(onClick={confirm=""}) { Text("取消") }})
}
