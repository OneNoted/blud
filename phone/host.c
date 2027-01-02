#ifdef __ANDROID__
#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <stdbool.h>
#include <string.h>
#include <stdio.h>

static JavaVM *vm;
static pthread_key_t key;
static uint32_t report;
static struct { char call[128]; jclass owner; jmethodID id; char result; unsigned count; bool shared; } methods[256];

static void leave(void *env) {
    if (env) (*vm)->DetachCurrentThread(vm);
}

static JNIEnv *here(void) {
    JNIEnv *env = NULL;
    if (!vm) return NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) == JNI_OK) return env;
    if ((*vm)->AttachCurrentThread(vm, &env, NULL) != JNI_OK) return NULL;
    if (pthread_setspecific(key, env)) { leave(env); return NULL; }
    return env;
}

bool blud_shell_load(JavaVM *java, uint32_t fault) {
    if (fault >= 256) return false;
    report = fault;
    if (pthread_key_create(&key, leave)) return false;
    vm = java;
    return true;
}

static bool checked(JNIEnv *env, const char *call) {
    if (!(*env)->ExceptionCheck(env)) return true;
    jthrowable error = (*env)->ExceptionOccurred(env);
    (*env)->ExceptionClear(env);
    if (error && methods[report].id) {
        jstring name = (*env)->NewStringUTF(env, call);
        if (name) {
            (*env)->CallStaticVoidMethod(env, methods[report].owner, methods[report].id, name, error);
            (*env)->DeleteLocalRef(env, name);
        }
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    }
    if (error) (*env)->DeleteLocalRef(env, error);
    return false;
}

bool blud_shell_bind(uint32_t slot, const char *owner, const char *name, const char *sig, bool shared) {
    JNIEnv *env = here();
    if (!env || slot >= 256 || methods[slot].id) return false;
    snprintf(methods[slot].call, sizeof(methods[slot].call), "%s.%s", owner, name);
    jclass cls = (*env)->FindClass(env, owner);
    if (!checked(env, methods[slot].call) || !cls) return false;
    jmethodID id = shared ? (*env)->GetStaticMethodID(env, cls, name, sig) : (*env)->GetMethodID(env, cls, name, sig);
    if (!checked(env, methods[slot].call) || !id) return false;
    methods[slot].owner = (*env)->NewGlobalRef(env, cls);
    (*env)->DeleteLocalRef(env, cls);
    if (!checked(env, methods[slot].call) || !methods[slot].owner) return false;
    methods[slot].id = id;
    methods[slot].shared = shared;
    const char *p = sig + 1;
    while (*p != ')') {
        while (*p == '[') p++;
        p = *p == 'L' ? strchr(p, ';') + 1 : p + 1;
        methods[slot].count++;
    }
    methods[slot].result = !shared && !strcmp(name, "<init>") ? 'N' : p[1];
    return true;
}

bool blud_shell_monitor(uint32_t slot, bool enter) {
    JNIEnv *env = here();
    if (!env || slot >= 256 || !methods[slot].owner) return false;
    jclass owner = methods[slot].owner;
    jint rc = enter ? (*env)->MonitorEnter(env, owner) : (*env)->MonitorExit(env, owner);
    return checked(env, methods[slot].call) && rc == JNI_OK;
}

bool blud_shell_call(uint32_t slot, jobject target, const jvalue *args, uint64_t count, uint64_t *result) {
    JNIEnv *env = here();
    if (!env || slot >= 256 || !methods[slot].id || count != methods[slot].count) return false;
    jmethodID id = methods[slot].id;
    jclass owner = methods[slot].owner;
    bool shared = methods[slot].shared;
    if ((shared || methods[slot].result == 'N') != (target == NULL)) return false;
#define CALL(kind) (shared ? (*env)->CallStatic##kind##MethodA(env, owner, id, args) : (*env)->Call##kind##MethodA(env, target, id, args))
    switch (methods[slot].result) {
        case 'N': *result = (uintptr_t)(*env)->NewObjectA(env, owner, id, args); break;
        case 'L': case '[': *result = (uintptr_t)CALL(Object); break;
        case 'J': *result = CALL(Long); break;
        case 'I': *result = (uint32_t)CALL(Int); break;
        case 'Z': *result = CALL(Boolean); break;
        case 'V': CALL(Void); break;
        default: return false;
    }
#undef CALL
    return checked(env, methods[slot].call);
}

jobject blud_shell_hold(jobject ref) {
    JNIEnv *env = here();
    if (!env || !ref) return NULL;
    jobject global = (*env)->NewGlobalRef(env, ref);
    return checked(env, __func__) ? global : NULL;
}

void blud_shell_release(jobject ref) {
    JNIEnv *env = here();
    if (env && ref) (*env)->DeleteGlobalRef(env, ref);
}

void blud_shell_drop(jobject ref) {
    JNIEnv *env = here();
    if (env && ref) (*env)->DeleteLocalRef(env, ref);
}

jbyteArray blud_shell_bytes(const jbyte *data, uint64_t n) {
    JNIEnv *env = here();
    if (!env || n > INT32_MAX) return NULL;
    jbyteArray out = (*env)->NewByteArray(env, n);
    if (!checked(env, __func__) || !out) return NULL;
    if (n) (*env)->SetByteArrayRegion(env, out, 0, n, data);
    if (!checked(env, __func__)) { (*env)->DeleteLocalRef(env, out); return NULL; }
    return out;
}

jstring blud_shell_string(const jchar *data, uint64_t n) {
    JNIEnv *env = here();
    if (!env || n > INT32_MAX) return NULL;
    jstring out = (*env)->NewString(env, data, n);
    return checked(env, __func__) ? out : NULL;
}

int32_t blud_shell_length(jobject ref, bool text) {
    JNIEnv *env = here();
    if (!env || !ref) return -1;
    jsize n = text ? (*env)->GetStringLength(env, ref) : (*env)->GetArrayLength(env, ref);
    return checked(env, __func__) ? n : -1;
}

bool blud_shell_read(jbyteArray ref, jbyte *out, uint64_t n) {
    JNIEnv *env = here();
    if (!env || !ref || n > INT32_MAX) return false;
    if (n) (*env)->GetByteArrayRegion(env, ref, 0, n, out);
    return checked(env, __func__);
}

bool blud_shell_units(jstring ref, jchar *out, uint64_t n) {
    JNIEnv *env = here();
    if (!env || !ref || n > INT32_MAX) return false;
    if (n) (*env)->GetStringRegion(env, ref, 0, n, out);
    return checked(env, __func__);
}
#endif
