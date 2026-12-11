#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

static const char* vinedroid_compiled_abi(void) {
#if defined(__aarch64__)
    return "arm64-v8a";
#elif defined(__arm__)
    return "armeabi-v7a";
#elif defined(__x86_64__)
    return "x86_64";
#elif defined(__i386__)
    return "x86";
#else
    return "unknown";
#endif
}

JNIEXPORT jstring JNICALL
Java_com_vinedroid_engine_VineDroidNativeBridge_nativeGetBuildAbi(
        JNIEnv* env,
        jobject thiz) {
    (void)thiz;
    return (*env)->NewStringUTF(env, vinedroid_compiled_abi());
}

JNIEXPORT jstring JNICALL
Java_com_vinedroid_engine_VineDroidNativeBridge_nativeInspectQemuBinary(
        JNIEnv* env,
        jobject thiz,
        jstring binaryPath) {
    (void)thiz;
    if (binaryPath == NULL) {
        return (*env)->NewStringUTF(env, "ERR|null_path");
    }

    const char* cpath = (*env)->GetStringUTFChars(env, binaryPath, NULL);
    if (cpath == NULL) {
        return (*env)->NewStringUTF(env, "ERR|oom_path");
    }

    char result[512];
    struct stat st;
    if (stat(cpath, &st) != 0) {
        snprintf(result, sizeof(result), "ERR|missing_file");
        (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
        return (*env)->NewStringUTF(env, result);
    }

    if (!S_ISREG(st.st_mode)) {
        snprintf(result, sizeof(result), "ERR|not_regular_file");
        (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
        return (*env)->NewStringUTF(env, result);
    }

    FILE* fp = fopen(cpath, "rb");
    if (fp == NULL) {
        snprintf(result, sizeof(result), "ERR|cannot_open_file");
        (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
        return (*env)->NewStringUTF(env, result);
    }

    unsigned char hdr[20];
    size_t nread = fread(hdr, 1, sizeof(hdr), fp);
    fclose(fp);

    if (nread < sizeof(hdr)) {
        snprintf(result, sizeof(result), "ERR|truncated_header|size=%lld", (long long)st.st_size);
        (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
        return (*env)->NewStringUTF(env, result);
    }

    if (hdr[0] != 0x7F || hdr[1] != 'E' || hdr[2] != 'L' || hdr[3] != 'F') {
        snprintf(result, sizeof(result), "ERR|not_elf|size=%lld", (long long)st.st_size);
        (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
        return (*env)->NewStringUTF(env, result);
    }

    uint8_t elfClass = hdr[4]; /* 1 = ELF32, 2 = ELF64 */
    uint16_t elfType = (uint16_t)(hdr[16] | ((uint16_t)hdr[17] << 8)); /* 3 = ET_DYN (PIE) */
    uint16_t machine = (uint16_t)(hdr[18] | ((uint16_t)hdr[19] << 8));
    int canExec = (access(cpath, X_OK) == 0) ? 1 : 0;

    const char* machineName = "unknown";
    if (machine == 183) machineName = "arm64-v8a";
    else if (machine == 40) machineName = "armeabi-v7a";
    else if (machine == 62) machineName = "x86_64";
    else if (machine == 3) machineName = "x86";

    snprintf(
        result,
        sizeof(result),
        "OK|abi=%s|elfClass=%u|elfType=%u|machine=%u|machineAbi=%s|size=%lld|exec=%s",
        vinedroid_compiled_abi(),
        (unsigned)elfClass,
        (unsigned)elfType,
        (unsigned)machine,
        machineName,
        (long long)st.st_size,
        canExec ? "true" : "false"
    );

    (*env)->ReleaseStringUTFChars(env, binaryPath, cpath);
    return (*env)->NewStringUTF(env, result);
}
