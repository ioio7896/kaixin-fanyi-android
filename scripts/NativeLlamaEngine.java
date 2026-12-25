package com.localtranslate.hymt2;
import java.io.*;
public class NativeLlamaEngine {
 static class NativeBindings {
  static native long nativeLoadModel(String p,int t,boolean lean,int fd,long off);
  static native String nativeTranslate(long h,String src,String from,String to,int threads,int profile,NativeLlamaEngine sink);
  static native String nativeLastError();
  static native int nativeCount(long h,String input);
  static native void nativeReleaseModel(long h);
  static native void nativeCancelModel(long h);
  static native void nativeClearCancel(long h);
 }
 long first;
 public void onText(String text){if(first==0)first=now();}
 static long now(){return System.nanoTime()/1000000;}
 static String path="/data/local/tmp/hy2verify/";
 static long load(String path){
  long t=now();
  long h=NativeBindings.nativeLoadModel(path,4,true,-1,0);
  if(h==0)throw new IllegalStateException(NativeBindings.nativeLastError());
  System.out.println("load_ms="+(now()-t));return h;
 }
 public static void main(String[] args)throws Exception{
  System.load(path+"libc++_shared.so");
  System.load(path+args[0]);
  String model=path+args[1];
  long h=load(model);
  NativeLlamaEngine sink=new NativeLlamaEngine();
  try(BufferedReader reader=new BufferedReader(new FileReader(path+"cases.tsv"))){
   String line;int i=0;
   while((line=reader.readLine())!=null && i<Integer.parseInt(args[2])){
    String[] c=line.split("\t");sink.first=0;long t=now();
    String out=NativeBindings.nativeTranslate(h,c[2],c[0],c[1],Integer.parseInt(args[3]),args.length>5?Integer.parseInt(args[5]):1,sink);
    long finish=now();
    if(out!=null)System.out.println(++i+"\t"+(finish-t)+"\t"+(sink.first-t)+"\t"+out+"\t"+(NativeBindings.nativeCount(h,out)-NativeBindings.nativeCount(h,"")));
    if(out==null||out.isEmpty())throw new AssertionError();
   }
  }
  try(BufferedReader r=new BufferedReader(new FileReader("/proc/self/status"))){
   String l;while((l=r.readLine())!=null)if(l.startsWith("VmHWM"))System.out.println(l);
  }
  NativeBindings.nativeReleaseModel(h);
  for(int j=0;j<Integer.parseInt(args[4]);j++) NativeBindings.nativeReleaseModel(load(model));
 }
}
