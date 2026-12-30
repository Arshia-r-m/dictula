// TinyASR and TinyLID behind calls that Blood can make: flat buffers in, text copied out.
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include "tinyasr.h"
#include "tinylid.h"

// The build stores the models under the names of their jobs, whichever files config.env picks for them.
#define RECOGNISER "recogniser.tzf"
#define VOICE_DETECTOR "voice.onnx"
#define LANGUAGE_DETECTOR "languages.bin"
// The two languages the app is built for, as the language detector is asked for them.
#define LANGUAGES "en,fa"

typedef struct { tinyasr_models *asr; TinylidModel *lid; } Models;

static const char *code(uint32_t lang) { return lang == 2 ? "fa" : "en"; }

static int64_t copy(const char *from, uint8_t *out, size_t cap) {
    size_t n = from ? strlen(from) : 0;
    if (n > cap) return -1;
    if (n) memcpy(out, from, n);
    return (int64_t)n;
}

static uint8_t *slurp(const char *path, size_t *len) {
    FILE *f = fopen(path, "rb");
    if (!f) return NULL;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    rewind(f);
    uint8_t *buf = n > 0 ? malloc((size_t)n) : NULL;
    if (buf && fread(buf, 1, (size_t)n, f) != (size_t)n) { free(buf); buf = NULL; }
    fclose(f);
    *len = buf ? (size_t)n : 0;
    return buf;
}

/// The three model files of a folder, or 0 with the reason in `err` (NUL-terminated).
uint64_t dt_load(const uint8_t *dir, size_t dir_len, uint8_t *err, size_t err_len) {
    char asr[1024], vad[1024], lid[1024];
    if (err_len == 0 || dir_len > 900) return 0;
    err[0] = 0;
    snprintf(asr, sizeof asr, "%.*s/" RECOGNISER, (int)dir_len, dir);
    snprintf(vad, sizeof vad, "%.*s/" VOICE_DETECTOR, (int)dir_len, dir);
    snprintf(lid, sizeof lid, "%.*s/" LANGUAGE_DETECTOR, (int)dir_len, dir);
    Models *m = calloc(1, sizeof *m);
    size_t vad_len = 0, lid_len = 0;
    uint8_t *vad_file = slurp(vad, &vad_len), *lid_file = slurp(lid, &lid_len);
    m->asr = tinyasr_load_file(asr, vad, (char *)err, err_len);
    m->lid = lid_file ? tinylid_load(lid_file, lid_len) : NULL;
    bool ok = m->asr && m->lid && vad_file && tinylid_set_vad(m->lid, vad_file, vad_len) == 0;
    free(vad_file);
    free(lid_file);
    if (!ok) {
        if (m->asr) snprintf((char *)err, err_len, "the language detector could not be read");
        tinyasr_free(m->asr);
        if (m->lid) tinylid_free(m->lid);
        free(m);
        return 0;
    }
    long cores = sysconf(_SC_NPROCESSORS_ONLN);
    uint32_t threads = cores >= 6 ? 2 : 1;
    tinyasr_set_threads(m->asr, threads);
    tinylid_set_threads(m->lid, threads);
    return (uint64_t)(uintptr_t)m;
}

void dt_unload(uint64_t models) {
    Models *m = (Models *)(uintptr_t)models;
    if (!m) return;
    tinyasr_free(m->asr);
    tinylid_free(m->lid);
    free(m);
}

/// How many samples of `pcm` are speech.
uint64_t dt_speech(uint64_t models, const float *pcm, size_t n) {
    Models *m = (Models *)(uintptr_t)models;
    float *scratch = n ? malloc(n * sizeof(float)) : NULL;
    if (!scratch) return 0;
    int64_t got = tinylid_speech(m->lid, pcm, n, scratch);
    free(scratch);
    return got > 0 ? (uint64_t)got : 0;
}

/// 1 English, 2 Persian, 0 when no speech is heard.
uint32_t dt_detect(uint64_t models, const float *pcm, size_t n) {
    Models *m = (Models *)(uintptr_t)models;
    char lang[32];
    if (tinylid_detect(m->lid, pcm, n, LANGUAGES, lang, sizeof lang, NULL) != 1) return 0;
    return strcmp(lang, "fa") == 0 ? 2 : 1;
}

/// The same for a part of a recording, plus 4 when that is only a guess.
uint32_t dt_tell(uint64_t models, const float *pcm, size_t n) {
    Models *m = (Models *)(uintptr_t)models;
    char lang[32];
    float p = 0;
    if (tinylid_detect(m->lid, pcm, n, LANGUAGES, lang, sizeof lang, &p) != 1) return 0;
    return (strcmp(lang, "fa") == 0 ? 2 : 1) + (p < 0.3f ? 4 : 0);
}

/// The likelier of the two for the sound as it is, speech or not: for when dt_detect hears no speech in it. 0 if it can't be told.
uint32_t dt_guess(uint64_t models, const float *pcm, size_t n) {
    Models *m = (Models *)(uintptr_t)models;
    uint32_t count = tinylid_num_languages(m->lid), best = 0;
    float *p = count ? calloc(count, sizeof(float)) : NULL;
    if (!p || n == 0) { free(p); return 0; }
    if (tinylid_predict(m->lid, pcm, n, 16000, 0, p) == 0 && tinylid_restrict(m->lid, p, LANGUAGES, p) == 0) {
        float en = 0, fa = 0;
        for (uint32_t i = 0; i < count; i++) {
            const char *name = tinylid_language(m->lid, i);
            if (strcmp(name, "en") == 0) en = p[i];
            if (strcmp(name, "fa") == 0) fa = p[i];
        }
        if (en > 0 || fa > 0) best = fa > en ? 2 : 1;
    }
    free(p);
    return best;
}

uint64_t dt_session(uint64_t models, uint32_t lang) {
    Models *m = (Models *)(uintptr_t)models;
    return (uint64_t)(uintptr_t)tinyasr_session_new(m->asr, code(lang), NULL, 1, 0, NULL, 0);
}

int64_t dt_push(uint64_t session, const float *pcm, size_t n, uint8_t *out, size_t cap) {
    return copy(tinyasr_session_push((tinyasr_session *)(uintptr_t)session, pcm, n), out, cap);
}

void dt_session_free(uint64_t session) { tinyasr_session_free((tinyasr_session *)(uintptr_t)session); }

/// The whole recording again with full context: JSON arrays, one a line. -1 when `out` is too small or it fails.
int64_t dt_transcribe(uint64_t models, uint32_t lang, const float *pcm, size_t n, uint8_t *out, size_t cap) {
    Models *m = (Models *)(uintptr_t)models;
    tinyasr_file *f = tinyasr_file_new(m->asr, code(lang), 0, NULL, 0);
    if (!f) return -1;
    tinyasr_file_push(f, pcm, n);
    tinyasr_file_finish(f);
    size_t used = 0;
    for (const char *piece; (piece = tinyasr_file_next(f));) {
        int64_t got = copy(piece, out + used, cap - used);
        if (got < 0 || used + (size_t)got + 1 > cap) { tinyasr_file_free(f); return -1; }
        used += (size_t)got;
        out[used++] = '\n';
    }
    tinyasr_file_free(f);
    return (int64_t)used;
}

/// The same for only the speech in it, end to end, with `before` and `after` samples of silence around it. 0 when it holds no speech.
int64_t dt_transcribe_speech(uint64_t models, uint32_t lang, const float *pcm, size_t n, uint64_t before, uint64_t after, uint8_t *out, size_t cap) {
    Models *m = (Models *)(uintptr_t)models;
    if (n == 0 || before > 160000 || after > 160000) return 0;
    float *framed = calloc(before + n + after, sizeof(float));
    if (!framed) return -1;
    int64_t speech = tinylid_speech(m->lid, pcm, n, framed + before);
    int64_t got = speech > 0 ? dt_transcribe(models, lang, framed, before + (size_t)speech + after, out, cap) : 0;
    free(framed);
    return got;
}
