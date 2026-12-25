#include <jni.h>
#include <asm/hwcap.h>
#include <sys/auxv.h>

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_supportsDotProduct(JNIEnv *, jobject) {
    return (getauxval(AT_HWCAP) & HWCAP_ASIMDDP) != 0;
}
