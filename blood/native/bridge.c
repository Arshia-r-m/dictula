// The doors between Java (app.dictula.Core) and Blood. Empty on a Mac.
#ifdef __ANDROID__
#include <jni.h>
#include <stdint.h>
#include <string.h>
#include <sys/syscall.h>
#include <sys/utsname.h>
#include <unistd.h>

int32_t blood_last_trap_code(void);
const char *blood_last_trap_msg(void);
uint64_t dictula_open(const uint8_t *dir, size_t len);
int64_t dictula_draw(uint64_t app, const uint8_t *facts, size_t len, uint8_t *out, size_t cap);
int64_t dictula_tap(uint64_t app, const uint8_t *act, size_t act_len, const uint8_t *facts, size_t len, uint8_t *out, size_t cap);
int64_t dictula_note(uint64_t app, uint64_t id, uint8_t *out, size_t cap);
void dictula_keep(uint64_t app, const uint8_t *text, size_t len, uint32_t lang, int64_t now, bool again);
uint32_t dictula_settings(uint64_t app);
uint64_t dictula_load(const uint8_t *dir, size_t len, uint8_t *err, size_t cap);
uint64_t dictula_begin(uint64_t models, uint32_t lang, bool on_pause);
uint32_t dictula_feed(uint64_t dictation, const float *pcm, size_t n);
int64_t dictula_finish(uint64_t dictation, uint32_t lang, uint8_t *out, size_t cap);
uint32_t dictula_lang(uint64_t dictation);
void dictula_end(uint64_t dictation);

// Blood picks kernel layouts by uname, which an emulator's ARM translation answers with x86_64.
int uname(struct utsname *out) {
    int bad = (int)syscall(__NR_uname, out);
    if (!bad) strcpy(out->machine, "aarch64");
    return bad;
}

/// Every answer of Blood goes through this. After a trap the state can't be trusted, so say why and stop.
static uint64_t sound(JNIEnv *e, uint64_t answer) {
    if (blood_last_trap_code()) (*e)->FatalError(e, blood_last_trap_msg());
    return answer;
}

/// The bytes of a Java array for as long as the function runs.
typedef struct { JNIEnv *e; jbyteArray from; jbyte *at; jsize size; } Bytes;
static Bytes bytes(JNIEnv *e, jbyteArray from) {
    return (Bytes){e, from, (*e)->GetByteArrayElements(e, from, NULL), (*e)->GetArrayLength(e, from)};
}
static void let_go(Bytes *b) { (*b->e)->ReleaseByteArrayElements(b->e, b->from, b->at, JNI_ABORT); }
#define HELD [[gnu::cleanup(let_go)]] Bytes

static uint8_t *at(JNIEnv *e, jobject buffer) { return (*e)->GetDirectBufferAddress(e, buffer); }
static size_t size(JNIEnv *e, jobject buffer) { return (size_t)(*e)->GetDirectBufferCapacity(e, buffer); }

static jlong open_(JNIEnv *e, jclass, jbyteArray dir) {
    HELD d = bytes(e, dir);
    return (jlong)sound(e, dictula_open((uint8_t *)d.at, d.size));
}
static jint draw(JNIEnv *e, jclass, jlong app, jbyteArray facts, jobject out) {
    HELD f = bytes(e, facts);
    return (jint)sound(e, dictula_draw(app, (uint8_t *)f.at, f.size, at(e, out), size(e, out)));
}
static jint tap(JNIEnv *e, jclass, jlong app, jbyteArray act, jbyteArray facts, jobject out) {
    HELD a = bytes(e, act);
    HELD f = bytes(e, facts);
    return (jint)sound(e, dictula_tap(app, (uint8_t *)a.at, a.size, (uint8_t *)f.at, f.size, at(e, out), size(e, out)));
}
static jint note(JNIEnv *e, jclass, jlong app, jlong id, jobject out) { return (jint)sound(e, dictula_note(app, id, at(e, out), size(e, out))); }
static void keep(JNIEnv *e, jclass, jlong app, jbyteArray text, jint lang, jlong now, jboolean again) {
    HELD t = bytes(e, text);
    dictula_keep(app, (uint8_t *)t.at, t.size, lang, now, again);
    sound(e, 0);
}
static jint settings(JNIEnv *e, jclass, jlong app) { return (jint)sound(e, dictula_settings(app)); }

static jlong load(JNIEnv *e, jclass, jbyteArray dir) {
    HELD d = bytes(e, dir);
    char err[256] = {0};
    uint64_t models = sound(e, dictula_load((uint8_t *)d.at, d.size, (uint8_t *)err, sizeof err));
    if (!models) (*e)->ThrowNew(e, (*e)->FindClass(e, "java/lang/IllegalStateException"), err);
    return (jlong)models;
}
static jlong begin(JNIEnv *e, jclass, jlong models, jint lang, jboolean on_pause) { return (jlong)sound(e, dictula_begin(models, lang, on_pause)); }
static jint feed(JNIEnv *e, jclass, jlong dictation, jfloatArray pcm, jint n) {
    float chunk[4096];
    if (n > 4096) n = 4096;
    (*e)->GetFloatArrayRegion(e, pcm, 0, n, chunk);
    return (jint)sound(e, dictula_feed(dictation, chunk, n));
}
static jint finish(JNIEnv *e, jclass, jlong dictation, jint lang, jobject out) { return (jint)sound(e, dictula_finish(dictation, lang, at(e, out), size(e, out))); }
static jint lang(JNIEnv *e, jclass, jlong dictation) { return (jint)sound(e, dictula_lang(dictation)); }
static void end(JNIEnv *e, jclass, jlong dictation) { dictula_end(dictation); sound(e, 0); }

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *) {
    JNIEnv *e;
    if ((*vm)->GetEnv(vm, (void **)&e, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    static const JNINativeMethod all[] = {
        {"open", "([B)J", open_},
        {"draw", "(J[BLjava/nio/ByteBuffer;)I", draw},
        {"tap", "(J[B[BLjava/nio/ByteBuffer;)I", tap},
        {"note", "(JJLjava/nio/ByteBuffer;)I", note},
        {"keep", "(J[BIJZ)V", keep},
        {"settings", "(J)I", settings},
        {"load", "([B)J", load},
        {"begin", "(JIZ)J", begin},
        {"feed", "(J[FI)I", feed},
        {"finish", "(JILjava/nio/ByteBuffer;)I", finish},
        {"lang", "(J)I", lang},
        {"end", "(J)V", end},
    };
    jclass core = (*e)->FindClass(e, "app/dictula/Core");
    if (!core || (*e)->RegisterNatives(e, core, all, sizeof all / sizeof *all) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
#endif
