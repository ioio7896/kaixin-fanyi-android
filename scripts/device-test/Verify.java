package com.localtranslate.hymt2.devicetest;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.lang.reflect.*;

public class Verify extends Instrumentation {
    Object vm;
    StringBuilder log = new StringBuilder();
    Bundle args;
    public void onCreate(Bundle b) { super.onCreate(b); args=b; start(); }
    Object call(Object o, String name,Object... p) {
        try {
            for(Method m:o.getClass().getMethods()) if(m.getName().equals(name)&&m.getParameterCount()==p.length) {
                m.setAccessible(true);return m.invoke(o,p);
            }
            throw new NoSuchMethodException(name);
        } catch(Exception e) { throw new RuntimeException(e); }
    }
    Object get(String s) { return call(call(call(vm,"getState"),"getValue"),"get"+s); }
    void action(String name,Object... p) { runOnMainSync(()->call(vm,name,p)); }
    void check(boolean b,String m){if(!b)throw new AssertionError(m+" "+get("Error"));}
    void waitUntil(String key,boolean expected,int timeout){
        long end=SystemClock.elapsedRealtime()+timeout;
        while(!get(key).equals(expected)&&SystemClock.elapsedRealtime()<end) SystemClock.sleep(10);
        check(get(key).equals(expected),key);
    }
    void report(String s){log.append(s).append("\n");android.util.Log.i("HyDeviceTest",s);}
    void translate(boolean force,Integer retry) {
        action("translate",force,retry);waitUntil("Translating",false,600000);
        check((boolean)get("TranslationCurrent"),"translation failed");
        report("ms="+get("TranslationMillis")+" rows="+((List)get("Segments")).size()+" status="+get("TranslationStatus"));
    }
    void streaming(Context c,boolean sense) throws Exception {
        if(!sense) {
            Object pack=c.getClassLoader().loadClass("com.localtranslate.hymt2.ZipformerPack").getConstructor(Context.class).newInstance(c);
            if(!(boolean)call(pack,"ready")) {
                try(java.io.InputStream in=getContext().getAssets().open("zipformer-zh-en-int8.zip")){
                    call(pack,"install",in);
                }
            }
            call(pack,"verify");
            report("Zipformer pack verified");
        }
        long init=SystemClock.elapsedRealtime();
        Object decoder=c.getClassLoader().loadClass("com.localtranslate.hymt2.LiveDecoder").getConstructor(Context.class,boolean.class).newInstance(c,sense);
        report("sense="+sense+" init_ms="+(SystemClock.elapsedRealtime()-init));
        try {
            for(int j=0;j<4;j++) {
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                try(java.io.InputStream in=getContext().getAssets().open(j+".wav")){
                    byte[] buf=new byte[32768];int n;while((n=in.read(buf))>0)data.write(buf,0,n);
                }
                byte[] bytes=data.toByteArray();
                java.nio.ByteBuffer wav=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
                int pos=12;
                while(wav.getInt(pos)!=0x61746164)pos+=8+wav.getInt(pos+4);
                int size=wav.getInt(pos+4)/2;
                wav.position(pos+8);
                long started=SystemClock.elapsedRealtime();
                List<String> rows=new ArrayList<>();int partial=0;
                for(int offset=0;offset<size+32000;offset+=512){
                    float[] block=new float[512];
                    for(int i=0;i<512&&offset+i<size;i++)block[i]=wav.getShort()/32768f;
                    rows.addAll((List<String>)call(decoder,"accept",block,false));
                    if(!call(decoder,"getPartial").toString().isEmpty())partial++;
                }
                report("wav="+j+" duration_ms="+size/16+" compute_ms="+(SystemClock.elapsedRealtime()-started)+" draft_frames="+partial+" segments="+rows);
                check(!rows.isEmpty(),"missing transcript");
                if(!sense)check(partial>0,"no streaming text");
                String line=String.join(" ",rows);
                boolean chinese=line.matches(".*[一-龥].*");
                if(chinese)action("swapLanguages");
                try{
                    action("setSourceText",line);translate(true,null);report("translated="+get("Translation"));
                }finally{if(chinese)action("swapLanguages");}
            }
            call(decoder,"accept",new float[0],true);
        }finally{call(decoder,"close");}
    }
    // Send PCM to the same bounded queues as AudioRecord without opening the microphone.
    void replay(Context c) throws Exception {
        ClassLoader loader=c.getClassLoader();
        String pkg="com.localtranslate.hymt2.";
        Class<?> engineType=loader.loadClass(pkg+"NativeLlamaEngine");
        Object engine=engineType.getConstructor().newInstance();
        Class<?> runnerType=loader.loadClass(pkg+"LiveInterpreter");
        Object runner=runnerType.getConstructor(Context.class,engineType).newInstance(c,engine);
        Class<?> capture=loader.loadClass(pkg+"LiveCapture");
        Class<?> modeType=loader.loadClass(pkg+"LiveMode");
        Object mode=modeType.getField("AUTO").get(null);
        Class<?> cont=loader.loadClass("kotlin.coroutines.Continuation");
        Object empty=loader.loadClass("kotlin.coroutines.EmptyCoroutineContext").getField("INSTANCE").get(null);
        Object unit=loader.loadClass("kotlin.Unit").getField("INSTANCE").get(null);
        Object session=loader.loadClass(pkg+"LiveSession").getField("INSTANCE").get(null);
        Object flow=call(session,"getState");
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        Object cb=Proxy.newProxyInstance(loader,new Class[]{cont},(p,m,a)->{
            if(m.getName().equals("getContext"))return empty;
            if(m.getName().equals("resumeWith")){report("completion="+a[0]);done.countDown();}
            return null;
        });
        Object src=Proxy.newProxyInstance(loader,new Class[]{capture},(p,m,a)->{
            if(!m.getName().equals("collect"))return null;
            Object sink=a[0];
            long next=SystemClock.elapsedRealtime();
            for(int j=0;j<4;j++) {
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                try(java.io.InputStream in=getContext().getAssets().open(j+".wav")){
                    byte[] buf=new byte[32768];int n;while((n=in.read(buf))>0)data.write(buf,0,n);
                }
                java.nio.ByteBuffer wav=java.nio.ByteBuffer.wrap(data.toByteArray()).order(java.nio.ByteOrder.LITTLE_ENDIAN);
                int pos=12;
                while(wav.getInt(pos)!=0x61746164)pos+=8+wav.getInt(pos+4);
                int size=wav.getInt(pos+4)/2;
                wav.position(pos+8);
                for(int offset=0;offset<size+(j==3?0:32000);offset+=512){
                    float[] block=new float[512];
                    for(int i=0;i<512&&offset+i<size;i++)block[i]=wav.getShort()/32768f;
                    if(!(boolean)call(sink,"offer",block))throw new AssertionError("overflow");
                    next+=32;SystemClock.sleep(Math.max(0,next-SystemClock.elapsedRealtime()));
                }
                report("source "+j+" complete");
            }
            return unit;
        });
        try {
            runnerType.getMethod("runSession",modeType,capture,loader.loadClass(pkg+"LiveSpeaker"),cont)
                .invoke(runner,mode,src,null,cb);
            int peak=0,drafts=0;long started=SystemClock.elapsedRealtime();
            while(!done.await(100,java.util.concurrent.TimeUnit.MILLISECONDS)){
                Object state=call(flow,"getValue");
                if(!call(state,"getDraft").toString().isEmpty())drafts++;
                peak=Math.max(peak,(Integer)call(state,"getPending"));
                check(SystemClock.elapsedRealtime()-started<120000,"replay timeout");
            }
            Object state=call(flow,"getValue");
            List<?> captions=(List<?>)call(state,"getRows");
            report("draft_samples="+drafts+" max_pending="+peak+" final_pending="+call(state,"getPending"));
            check(captions.size()>=4&&drafts>0&&(int)call(state,"getPending")==0,"incomplete stream");
            for(Object row:captions){
                report(row.toString());
                String output=call(row,"getTranslation").toString();
                check(!output.isEmpty()&&!output.contains("失败")&&!output.contains("积压"),"translation missing");
            }
        }finally{call(engine,"releaseAndWait");}
    }
    public void onStart(){
        Bundle out = new Bundle();
        int code=Activity.RESULT_CANCELED;
        Object mode=null;String terms=null; boolean quality=true,history=true;
        try{
            Context c=getTargetContext();
            Activity act=startActivitySync(new Intent().setClassName(c,"com.localtranslate.hymt2.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Field f=act.getClass().getDeclaredField("translatorViewModel$delegate");f.setAccessible(true);
            vm=call(f.get(act),"getValue");SystemClock.sleep(600);
            mode=get("Performance");terms=(String)get("Glossary");quality=(boolean)get("Quality");history=(boolean)get("KeepHistory");
            check("英语".equals(get("SourceLanguage"))&&"中文".equals(get("TargetLanguage")),"Requires default direction");
            action("configure",mode,true,"",false);
            if ("1".equals(args.getString("replay"))) {
                replay(c);report("REPLAY PASS");code=Activity.RESULT_OK;return;
            }
            if ("1".equals(args.getString("live"))) {
                streaming(c,false);
                if ((boolean)get("PackReady")) streaming(c,true);
                report("STREAM PASS");code=Activity.RESULT_OK;return;
            }
            action("searchHistory","",false,30);
            SystemClock.sleep(450);
            action("stopHistory");
            if ("1".equals(args.getString("speech")) && !(boolean)get("PackReady")) {
                java.io.File file=new java.io.File(c.getCacheDir(),"verify-voice.tmp");
                try{
                    try(java.io.OutputStream dest=new java.io.FileOutputStream(file)){ dest.write(7); }
                    action("manageSpeech",android.net.Uri.fromFile(file));waitUntil("SpeechModelInstalling",false,5000);
                    check(!(boolean)get("PackReady"),"bad pack accepted");
                    try(java.io.InputStream in=getContext().getAssets().open("sensevoice-int8.tar.bz2");
                        java.io.OutputStream dest=new java.io.FileOutputStream(file)){
                        byte[] buf=new byte[1048576];
                        int n;while((n=in.read(buf))>0)dest.write(buf,0,n);
                    }
                    action("manageSpeech",android.net.Uri.fromFile(file));waitUntil("SpeechModelInstalling",false,180000);
                    check((boolean)get("PackReady"),"voice import "+get("PackMessage"));
                    report("voice import + invalid pack rejection passed");
                    if ("1".equals(args.getString("vad"))) streaming(c,true);
                    action("manageSpeech",(Object)null);waitUntil("SpeechModelInstalling",false,10000);
                    check(!(boolean)get("PackReady"),"delete imported test pack");
                }finally{file.delete();}
            }
            String input="Where is the nearest subway station?";
            action("setSourceText",input);translate(true,null);
            report("mapped="+get("Mapped")+" text="+get("Translation"));
            check((boolean)get("Mapped"),"mmap failed");
            translate(false,null);
            check("已复用本机译文".equals(get("TranslationStatus")),"cache miss");
            action("releaseMemory");waitUntil("Restoring",false,5000);
            check(!(boolean)get("ModelReady"),"release failed");
            action("setSourceText","Order 123 has shipped.\n\nPlease pay 25 dollars.\nThank you.");
            action("translate",true,null);
            long start=SystemClock.elapsedRealtime();
            while(((List)get("Segments")).isEmpty()&&SystemClock.elapsedRealtime()-start<30000)SystemClock.sleep(10);
            long cancel=SystemClock.elapsedRealtime();action("cancelTranslation");waitUntil("Translating",false,5000);
            report("cancel_ms="+(SystemClock.elapsedRealtime()-cancel));
            check((boolean)get("Partial"),"cancel");
            translate(false,null);
            check(((List)get("Segments")).size()==3&&get("Translation").toString().contains("\n\n"),"resume");
            translate(true,1);
            report("retry="+get("Translation"));
            for(Object m:mode.getClass().getEnumConstants()){
                action("configure",m,true,"Apple=苹果公司",false);
                action("setSourceText","Apple released a new phone in 2026.");
                translate(true,null);report("mode="+m+" threads="+get("Threads")+" result="+get("Translation"));
            }
            if("1".equals(args.getString("cycles"))){
                action("configure",mode,true,"",false);
                action("setSourceText","Hello!");
                for(int i=0;i<50;i++){
                    action("background",true);
                    long end=SystemClock.elapsedRealtime()+5000;
                    while(((boolean)get("ModelReady")||get("ModelStatus").toString().contains("释放中")) &&
                            SystemClock.elapsedRealtime()<end) SystemClock.sleep(10);
                    check(!(boolean)get("ModelReady"),"background release");
                    SystemClock.sleep(100);
                    action("resumeEngine");
                    action("translate",true,null);waitUntil("Translating",false,30000);
                    check((boolean)get("TranslationCurrent")&&(boolean)get("ModelReady"),"recover "+i);
                    if(i%10==9) report("cycles="+(i+1));
                }
            }
            if("1".equals(args.getString("long"))){
                action("configure",mode,true,"",false);
                StringBuilder doc=new StringBuilder();
                for(int i=0;i<200;i++)doc.append(String.format(Locale.US,"Please send shipment %03d to the station by Monday.\n",i));
                report("chars="+doc.length());action("setSourceText",doc.toString());translate(true,null);
                check(((List)get("Segments")).size()==200,"long document");
            }
            code=Activity.RESULT_OK;report("PASS");
        }catch(Throwable e){report(android.util.Log.getStackTraceString(e));}
        finally{
            if(mode!=null) action("configure",mode,quality,terms,history);
            out.putString("result",log.toString());finish(code,out);
        }
    }
}
