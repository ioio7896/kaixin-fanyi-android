package com.localtranslate.hymt2

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

internal enum class LiveMode(val title:String, val from:String, val to:String, val sense:Boolean=false) {
    EN("英语 → 中文","英语","中文"),
    ZH("中文 → 英语","中文","英语"),
    AUTO("中英双向","自动","自动"),
    JA("日语 → 中文","日语","中文",true),
    KO("韩语 → 中文","韩语","中文",true),
    YUE("粤语 → 中文","粤语","中文",true)
}

internal data class Caption(val id:Int, val time:String, val source:String, val target:String, val text:String, val translation:String="")
internal data class LiveState(
    val mode: LiveMode=LiveMode.EN, val running:Boolean=false, val stopping:Boolean=false,
    val paused:Boolean=false, val status:String="就绪", val draft:String="", val level:Float=0f,
    val rows:List<Caption> = emptyList(), val pending:Int=0, val speak:Boolean=false,
    val notice:String="", val started:Long=0, val dropped:Int=0
)

internal object LiveSession {
    val state=MutableStateFlow(LiveState())
    var service: InterpretationService?=null
    fun finish(pause:Boolean) {
        state.update { if (!it.running) it else it.copy(stopping=true,paused=pause,status="正在整理末句…",level=0f) }
        service?.halt()
    }
    fun abort() { service?.abort() }
    fun changeSpeech(enabled:Boolean) {
        state.update { it.copy(speak=enabled,notice="") }
        if (!enabled) service?.silence()
    }
    fun start(context:Context, resume:Boolean) {
        val old=state.value
        if(old.running) return
        state.value=old.copy(running=true,stopping=false,paused=false,notice="",status="正在加载离线模型…",
            started=if(resume) old.started else SystemClock.elapsedRealtime(),
            rows=if(resume) old.rows else emptyList(),dropped=if(resume) old.dropped else 0)
        try { context.startForegroundService(Intent(context,InterpretationService::class.java)) }
        catch(e:Exception) { state.value=old.copy(notice="系统未允许启动麦克风服务，请回到前台重试。") }
    }
}

class InterpretationService : Service() {
    private val state=LiveSession.state
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val engine=NativeLlamaEngine()
    private var task:Job?=null
    @Volatile private var recorder:AudioRecord?=null
    private var tts:OfflineTextToSpeech?=null
    private val spoken=ArrayDeque<Caption>()
    private var playing=false
    private var destroyed=false
    override fun onBind(intent:Intent?)=null

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="stop") {
            if(task==null) stopSelf() else LiveSession.finish(false)
            return START_NOT_STICKY
        }
        if(task?.isActive==true) return START_NOT_STICKY
        LiveSession.service=this
        val channel="interpretation"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel,"离线同传",NotificationManager.IMPORTANCE_LOW))
        val back=PendingIntent.getActivity(this,0,Intent(this,InterpretationActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        val stop=PendingIntent.getService(this,1,Intent(this,javaClass).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val note=Notification.Builder(this,channel).setSmallIcon(R.drawable.ic_translate)
            .setContentTitle("HY2 正在同传").setContentText(state.value.mode.title+" · 点此查看字幕")
            .setContentIntent(back).addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"结束同传",stop).build())
            .setOngoing(true).build()
        try {
            startForeground(29,note)
        } catch(e:Exception) {
            state.update { it.copy(running=false,stopping=false,notice="无法启动录音服务，请检查麦克风权限。") }
            stopSelf()
            return START_NOT_STICKY
        }
        task=scope.launch {
            try {
                val interpreter=LiveInterpreter(applicationContext,engine)
                withContext(Dispatchers.IO) {
                    interpreter.runSession(state.value.mode,LiveCapture(::record),LiveSpeaker { row ->
                        if (state.value.speak) {
                            if (spoken.size >= 3) {
                                spoken.removeFirst()
                                state.update { it.copy(notice="播报积压，已跳过旧句朗读。字幕完整保留。") }
                            }
                            spoken.addLast(row)
                            playNext()
                        }
                    })
                }
                // Do not truncate the last queued sentence on a normal stop.
                withTimeoutOrNull(20000) {
                    while (playing || spoken.isNotEmpty()) delay(100)
                }
            } catch(e:CancellationException) {
                state.update { it.copy(notice="已停止，未完成的句子只保留原文。") }
            } catch(e:Exception) {
                state.update { it.copy(notice=e.message ?: "同传中断，请检查语音包和麦克风。") }
            } finally {
                withContext(NonCancellable+Dispatchers.IO) { engine.releaseAndWait() }
                if(!destroyed) silence()
                state.update { it.copy(running=false,stopping=false,draft="",level=0f,pending=0,
                    status=if(it.paused) "已暂停" else "已结束") }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    fun halt() { runCatching { recorder?.stop() } }
    fun abort() { task?.cancel(); engine.cancel(); halt() }
    fun silence() { spoken.clear(); playing=false; tts?.stop() }
    private fun playNext() {
        if(playing || spoken.isEmpty() || !state.value.speak) return
        if(tts==null) {
            tts=OfflineTextToSpeech(this,object:OfflineTextToSpeech.Listener {
                override fun onReady(ready:Boolean) {
                    if(ready) playNext() else onError("系统离线朗读不可用")
                }
                override fun onSpeakingChanged(speaking:Boolean) {
                    if(!speaking) { playing=false; playNext() }
                }
                override fun onError(message:String) {
                    spoken.clear()
                    tts?.close()
                    tts=null
                    playing=false
                    state.update { it.copy(speak=false,notice=message) }
                }
            })
            return
        }
        if(tts?.isReady()!=true) return
        val item=spoken.removeFirst()
        playing=true
        val backlog = spoken.sumOf { SpeechPlan.seconds(it.translation) }
        tts?.speak(item.translation, item.target, backlog = backlog)
    }

    private fun record(sink:LiveFrames) {
        check(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) { "请允许麦克风权限" }
        val min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        check(min>0) { "设备不支持 16 kHz 录音" }
        val mic=AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,maxOf(32000,min*2))
        recorder=mic
        var echo:AcousticEchoCanceler?=null
        var noise:NoiseSuppressor?=null
        try {
            if(state.value.stopping) return
            check(mic.state==AudioRecord.STATE_INITIALIZED) { "麦克风初始化失败" }
            runCatching { echo=AcousticEchoCanceler.create(mic.audioSessionId); echo?.enabled=true }
            runCatching { noise=NoiseSuppressor.create(mic.audioSessionId); noise?.enabled=true }
            mic.startRecording()
            check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING) { "麦克风被占用" }
            state.update { it.copy(status="正在聆听") }
            val buf=ShortArray(512)
            var tick=0
            while(!state.value.stopping) {
                val n=mic.read(buf,0,buf.size)
                if(n<=0 && state.value.stopping) break
                check(n>0) { "录音中断，请重新开始。" }
                val frame=FloatArray(n) { buf[it]/32768f }
                if(!sink.offer(frame)) break
                if(++tick%4==0) {
                    val volume=(sqrt(frame.sumOf { (it*it).toDouble() }/n)*8).toFloat().coerceIn(0f,1f)
                    state.update { it.copy(level=volume) }
                }
            }
        } finally {
            recorder=null
            runCatching { mic.stop() }
            echo?.release()
            noise?.release()
            mic.release()
        }
    }

    override fun onDestroy() {
        destroyed=true
        if(LiveSession.service===this) LiveSession.service=null
        abort()
        scope.cancel()
        tts?.close()
        super.onDestroy()
    }
}
