package com.localtranslate.hymt2

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.update

internal fun interface LiveFrames { fun offer(samples:FloatArray):Boolean }
internal fun interface LiveCapture { fun collect(sink:LiveFrames) }
internal fun interface LiveSpeaker { fun enqueue(caption:Caption) }

internal class LiveInterpreter(private val applicationContext:Context, private val engine:NativeLlamaEngine) {
    private val state=LiveSession.state
    suspend fun runSession(mode:LiveMode, source:LiveCapture, speaker:LiveSpeaker?)=coroutineScope {
        val cpu=CpuPolicy(applicationContext).apply {
            this.mode=if(conserve()) Performance.ECO else Performance.BALANCED
        }
        val terms=TranslationQuality.terms(applicationContext.getSharedPreferences("offline-options",Context.MODE_PRIVATE).getString("terms","").orEmpty())
        val pipeline=TranslationPipeline(engine,cpu)
        val sentences=Channel<Caption>(12)
        val audio=Channel<FloatArray>(480)
        BundledModelInstaller(applicationContext).load(engine,true) {}
        if(state.value.stopping) return@coroutineScope
        val decoder=LiveDecoder(applicationContext,mode.sense)
        val translator=launch(Dispatchers.Default) {
            for(row in sentences) {
                engine.prepareTranslation()
                fun publish(value:String,done:Boolean) {
                    state.update { s ->
                        val index=s.rows.indexOfLast { it.id==row.id }
                        if(index<0) s.copy(pending=s.pending - (if(done) 1 else 0)) else s.copy(rows=s.rows.toMutableList().apply { set(index,row.copy(translation=value)) },
                            pending=s.pending - (if(done) 1 else 0))
                    }
                }
                try {
                    val out=pipeline.run(row.text,row.source,row.target,{isActive},terms=terms) { publish(it.text,false) }
                    publish(out.text,true)
                    if(state.value.speak) withContext(Dispatchers.Main) {
                        speaker?.enqueue(row.copy(translation=out.text))
                    }
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { publish("本句翻译失败 · "+(e.message ?: "请重试"),true) }
            }
        }
        try {
            val capture=launch(Dispatchers.IO) {
                try {
                    source.collect { frame ->
                        if (!isActive || state.value.stopping) false
                        else if (audio.trySend(frame).isSuccess) true
                        else {
                            state.update { it.copy(notice="识别落后超过 15 秒，已停止收音并处理缓冲区。",stopping=true) }
                            false
                        }
                    }
                } finally { audio.close() }
            }
            var number=state.value.rows.lastOrNull()?.id ?: 0
            fun submit(text:String) {
                val zh=text.count { it in '\u3400'..'\u9fff' }
                val from=if(mode!=LiveMode.AUTO) mode.from else if(zh*3 >= text.count { it.isLetter() } && zh>0) "中文" else "英语"
                val to=if(mode==LiveMode.AUTO) (if(from=="中文") "英语" else "中文") else mode.to
                val elapsed=(SystemClock.elapsedRealtime()-state.value.started)/1000
                val row=Caption(++number,"%02d:%02d".format(elapsed/60,elapsed%60),from,to,text)
                state.update { it.copy(rows=(it.rows+row).takeLast(2000),draft="",pending=it.pending+1,
                    dropped=it.dropped+if(it.rows.size>=2000) 1 else 0) }
                if(!sentences.trySend(row).isSuccess) {
                    state.update { it.copy(rows=it.rows.dropLast(1)+row.copy(translation="积压过多，仅保留原文"),
                        pending=it.pending-1,notice="翻译积压，部分句子只保留原文。") }
                }
            }
            for(block in audio) {
                ensureActive()
                decoder.accept(block,false).forEach(::submit)
                if(state.value.draft!=decoder.partial) state.update { it.copy(draft=decoder.partial) }
            }
            capture.join()
            decoder.accept(FloatArray(0),true).forEach(::submit)
        } finally {
            decoder.close()
            sentences.close()
        }
        translator.join()
    }

}
