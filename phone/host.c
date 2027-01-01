#ifdef __ANDROID__
#include <jni.h>
#include <pthread.h>
#include <stdint.h>
#include <string.h>
#include <sys/syscall.h>
#include <sys/utsname.h>
#include <unistd.h>

static JavaVM *vm;
static jclass shell;
static jclass core;
static jmethodID tell;
static jmethodID ask;
static _Thread_local jbyteArray held;
static pthread_key_t key;

static void leave(void *env) {
    if (env) (*vm)->DetachCurrentThread(vm);
}

static JNIEnv *here(void) {
    JNIEnv *env = NULL;
    if (!vm) return NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) == JNI_OK) return env;
    if ((*vm)->AttachCurrentThread(vm, &env, NULL) != JNI_OK) return NULL;
    pthread_setspecific(key, env);
    return env;
}


uint64_t blud_core_begin(uint32_t id, const uint8_t *room, uint64_t len);
int32_t blud_core_run(uint64_t far, uint32_t id, const uint8_t *room, uint64_t len);
int32_t blud_core_end(uint64_t near);
int32_t blud_core_draw(uint64_t batch);

int32_t blud_core_invite(const uint8_t *bytes, uint64_t len);
int32_t blud_core_reach(const uint8_t *bytes, uint64_t len);

static jboolean check(JNIEnv *env, jclass cls, jbyteArray link, int32_t (*decide)(const uint8_t *, uint64_t)) {
    (void)cls;
    jsize len = (*env)->GetArrayLength(env, link);
    jbyte *bytes = (*env)->GetByteArrayElements(env, link, NULL);
    if (!bytes) return JNI_FALSE;
    int32_t ok = decide((const uint8_t *)bytes, (uint64_t)len);
    (*env)->ReleaseByteArrayElements(env, link, bytes, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

static jboolean valid(JNIEnv *env, jclass cls, jbyteArray data) { return check(env, cls, data, blud_core_invite); }
static jboolean reach(JNIEnv *env, jclass cls, jbyteArray data) { return check(env, cls, data, blud_core_reach); }

static void draw(JNIEnv *env, jclass cls, jlong batch) {
    (void)env, (void)cls;
    blud_core_draw((uint64_t)batch);
}

static jlong core_begin(JNIEnv *env, jclass cls, jint id, jbyteArray room) {
    (void)cls;
    jsize len = (*env)->GetArrayLength(env, room);
    jbyte *bytes = (*env)->GetByteArrayElements(env, room, NULL);
    if (!bytes) return 0;
    uint64_t out = blud_core_begin((uint32_t)id, (const uint8_t *)bytes, (uint64_t)len);
    (*env)->ReleaseByteArrayElements(env, room, bytes, JNI_ABORT);
    return (jlong)out;
}

static void core_run(JNIEnv *env, jclass cls, jlong far, jint id, jbyteArray room) {
    (void)cls;
    jsize len = (*env)->GetArrayLength(env, room);
    jbyte *bytes = (*env)->GetByteArrayElements(env, room, NULL);
    if (!bytes) return;
    blud_core_run((uint64_t)far, (uint32_t)id, (const uint8_t *)bytes, (uint64_t)len);
    (*env)->ReleaseByteArrayElements(env, room, bytes, JNI_ABORT);
}

static void core_end(JNIEnv *env, jclass cls, jlong near) {
    (void)env, (void)cls;
    blud_core_end((uint64_t)near);
}

int32_t blud_shell_load(uint64_t java) {
    JavaVM *found = (JavaVM *)(uintptr_t)java;
    JNIEnv *env = NULL;
    if ((*found)->GetEnv(found, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return 0;
    jclass cls = (*env)->FindClass(env, "io/github/onenoted/blud/Shell");
    if (!cls) return 0;
    tell = (*env)->GetStaticMethodID(env, cls, "tell", "(IJ[B)J");
    if (!tell) return 0;
    jclass mid = (*env)->FindClass(env, "io/github/onenoted/blud/Core");
    if (!mid) return 0;
    const JNINativeMethod worker[] = {{"draw", "(J)V", draw}, {"valid", "([B)Z", valid}, {"reach", "([B)Z", reach}};
    if ((*env)->RegisterNatives(env, cls, worker, 3) != JNI_OK) return 0;
    ask = (*env)->GetStaticMethodID(env, cls, "ask", "(IJ[B)[B");
    if (!ask) return 0;
    const JNINativeMethod theirs[] = {{"begin", "(I[B)J", core_begin}, {"run", "(JI[B)V", core_run}, {"end", "(J)V", core_end}};
    if ((*env)->RegisterNatives(env, mid, theirs, 3) != JNI_OK) return 0;
    core = (*env)->NewGlobalRef(env, mid);
    shell = (*env)->NewGlobalRef(env, cls);
    pthread_key_create(&key, leave);
    vm = found;
    return 1;
}

uint64_t blud_shell_tell(uint32_t code, uint64_t n, const uint8_t *data, uint64_t len);

static int threw(JNIEnv *env) {
    if (!(*env)->ExceptionCheck(env)) return 0;
    (*env)->ExceptionDescribe(env);
    (*env)->ExceptionClear(env);
    return 1;
}

uint64_t blud_shell_ask(uint32_t code, uint64_t n, const uint8_t *data, uint64_t len) {
    JNIEnv *env = here();
    if (!env || len > INT32_MAX) return 0;
    if (held) {
        (*env)->DeleteGlobalRef(env, held);
        held = NULL;
    }
    jbyteArray bytes = (*env)->NewByteArray(env, (jsize)len);
    if (!bytes) return threw(env), 0;
    if (len) (*env)->SetByteArrayRegion(env, bytes, 0, (jsize)len, (const jbyte *)data);
    jbyteArray out = (*env)->CallStaticObjectMethod(env, shell, ask, (jint)code, (jlong)n, bytes);
    (*env)->DeleteLocalRef(env, bytes);
    if (threw(env) || !out) return 0;
    uint64_t size = (uint64_t)(*env)->GetArrayLength(env, out);
    held = (*env)->NewGlobalRef(env, out);
    (*env)->DeleteLocalRef(env, out);
    return held ? size : 0;
}

uint64_t blud_shell_take(uint8_t *out, uint64_t room) {
    JNIEnv *env = here();
    if (!env || !held) return 0;
    uint64_t size = (uint64_t)(*env)->GetArrayLength(env, held);
    if (size <= room) (*env)->GetByteArrayRegion(env, held, 0, (jsize)size, (jbyte *)out);
    (*env)->DeleteGlobalRef(env, held);
    held = NULL;
    return size <= room ? size : 0;
}

uint64_t blud_shell_tell(uint32_t code, uint64_t n, const uint8_t *data, uint64_t len) {
    JNIEnv *env = here();
    if (!env || len > INT32_MAX) return 0;
    jbyteArray bytes = (*env)->NewByteArray(env, (jsize)len);
    if (!bytes) {
        (*env)->ExceptionClear(env);
        return 0;
    }
    if (len) (*env)->SetByteArrayRegion(env, bytes, 0, (jsize)len, (const jbyte *)data);
    jlong out = (*env)->CallStaticLongMethod(env, shell, tell, (jint)code, (jlong)n, bytes);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        out = 0;
    }
    (*env)->DeleteLocalRef(env, bytes);
    return (uint64_t)out;
}
#endif
