#include <jni.h>
#include "core.h"
#define F(name) Java_com_junkski_livestack_Native_##name
#define PATH(js) const char *p = (*e)->GetStringUTFChars(e, js, 0); if (!p) return LS_E_MEM; int rc
#define DONE(js) ls_phase = "idle"; (*e)->ReleaseStringUTFChars(e, js, p); return rc

JNIEXPORT jint JNICALL F(threads)(JNIEnv *e, jclass c, jint n) { return ls_threads(n); }
JNIEXPORT jint JNICALL F(init)(JNIEnv *e, jclass c, jint bin) { return ls_init(bin); }
JNIEXPORT void JNICALL F(crashFile)(JNIEnv *e, jclass c, jstring s) { const char *p = (*e)->GetStringUTFChars(e, s, 0); if (!p) return; ls_crash_init(p); (*e)->ReleaseStringUTFChars(e, s, p); }
JNIEXPORT void JNICALL F(free)(JNIEnv *e, jclass c) { ls_free(); }
JNIEXPORT void JNICALL F(reset)(JNIEnv *e, jclass c) { ls_reset(); }
JNIEXPORT jint JNICALL F(load)(JNIEnv *e, jclass c, jstring s, jint fast) { PATH(s) = ls_load(p, fast); DONE(s); }
JNIEXPORT jint JNICALL F(stack)(JNIEnv *e, jclass c, jint flags) { int r = ls_stack(flags); ls_phase = "idle"; return r; }
JNIEXPORT jint JNICALL F(darkBegin)(JNIEnv *e, jclass c) { return ls_dark_begin(); }
JNIEXPORT jint JNICALL F(darkAdd)(JNIEnv *e, jclass c) { return ls_dark_add(); }
JNIEXPORT jint JNICALL F(darkEnd)(JNIEnv *e, jclass c) { return ls_dark_end(); }
JNIEXPORT void JNICALL F(darkClear)(JNIEnv *e, jclass c) { ls_dark_clear(); }
JNIEXPORT jint JNICALL F(darkSave)(JNIEnv *e, jclass c, jstring s, jint tag) { PATH(s) = ls_dark_save(p, tag); DONE(s); }
JNIEXPORT jint JNICALL F(darkLoad)(JNIEnv *e, jclass c, jstring s, jint tag) { PATH(s) = ls_dark_load(p, tag); DONE(s); }
JNIEXPORT jint JNICALL F(flatLevel)(JNIEnv *e, jclass c) { return ls_flat_level(); }
JNIEXPORT jint JNICALL F(flatEnd)(JNIEnv *e, jclass c) { return ls_flat_end(); }
JNIEXPORT void JNICALL F(flatClear)(JNIEnv *e, jclass c) { ls_flat_clear(); }
JNIEXPORT jint JNICALL F(flatSave)(JNIEnv *e, jclass c, jstring s, jint tag) { PATH(s) = ls_flat_save(p, tag); DONE(s); }
JNIEXPORT jint JNICALL F(flatLoad)(JNIEnv *e, jclass c, jstring s, jint tag) { PATH(s) = ls_flat_load(p, tag); DONE(s); }
JNIEXPORT void JNICALL F(vignette)(JNIEnv *e, jclass c, jboolean on) { ls_vignette(on); }
JNIEXPORT void JNICALL F(stop)(JNIEnv *e, jclass c, jboolean on) { ls_stop(on); }
JNIEXPORT void JNICALL F(cores)(JNIEnv *e, jclass c, jintArray a) { jint v[3]; ls_cores((int *)v); if ((*e)->GetArrayLength(e, a) >= 3) (*e)->SetIntArrayRegion(e, a, 0, 3, v); }
JNIEXPORT jint JNICALL F(saveFits)(JNIEnv *e, jclass c, jstring s, jint ms, jint iso) { PATH(s) = ls_save_fits(p, ms, iso); DONE(s); }
JNIEXPORT void JNICALL F(info)(JNIEnv *e, jclass c, jintArray a) { jint v[I_COUNT]; ls_info((int *)v);
    if ((*e)->GetArrayLength(e, a) >= I_COUNT) (*e)->SetIntArrayRegion(e, a, 0, I_COUNT, v); }
JNIEXPORT jint JNICALL F(render)(JNIEnv *e, jclass c, jobject buf, jint w, jint h, jintArray pa, jint source) {
    void *d = (*e)->GetDirectBufferAddress(e, buf); jint v[P_COUNT];
    if (!d || (*e)->GetDirectBufferCapacity(e, buf) < (jlong)w * h * 2 || (*e)->GetArrayLength(e, pa) < P_COUNT) return LS_E_MEM;
    (*e)->GetIntArrayRegion(e, pa, 0, P_COUNT, v); int r = ls_render(d, w, h, (const int *)v, source); ls_phase = "idle"; return r; }
JNIEXPORT jint JNICALL F(liveAdd)(JNIEnv *e, jclass c, jobject buf, jint w, jint h) { void *d = (*e)->GetDirectBufferAddress(e, buf);
    if (!d || w < 64 || h < 64 || (*e)->GetDirectBufferCapacity(e, buf) < (jlong)w * h * 4) return LS_E_MEM;
    int r = ls_live_add(d, w, h); ls_phase = "idle"; return r; }
JNIEXPORT jint JNICALL F(liveJpeg)(JNIEnv *e, jclass c, jobject buf, jint n, jint bin) { void *d = (*e)->GetDirectBufferAddress(e, buf);
    if (!d || n < 4 || (*e)->GetDirectBufferCapacity(e, buf) < n) return LS_E_MEM;
    int r = ls_live_jpeg(d, n, bin); ls_phase = "idle"; return r; }
JNIEXPORT jint JNICALL F(liveEnd)(JNIEnv *e, jclass c) { return ls_live_end(); }
JNIEXPORT jint JNICALL F(bench)(JNIEnv *e, jclass c, jintArray a) { int v[6] = { 0 }, r = ls_bench(v); if ((*e)->GetArrayLength(e, a) >= 6) (*e)->SetIntArrayRegion(e, a, 0, 6, v); return r; }
JNIEXPORT void JNICALL F(histogram)(JNIEnv *e, jclass c, jintArray a) { static jint v[LS_HISTS * LS_BINS]; ls_histogram((int *)v);
    if ((*e)->GetArrayLength(e, a) >= LS_HISTS * LS_BINS) (*e)->SetIntArrayRegion(e, a, 0, LS_HISTS * LS_BINS, v); }
JNIEXPORT jint JNICALL F(focus)(JNIEnv *e, jclass c, jobject buf, jint w, jint h, jintArray a) { void *d = (*e)->GetDirectBufferAddress(e, buf); jint v[F_COUNT];
    if (!d || w < 64 || h < 64 || (*e)->GetDirectBufferCapacity(e, buf) < (jlong)w * h * 4 || (*e)->GetArrayLength(e, a) < F_COUNT) return LS_E_MEM;
    int r = ls_focus(d, w, h, (int *)v); ls_phase = "idle"; if (!r) (*e)->SetIntArrayRegion(e, a, 0, F_COUNT, v); return r; }
/* the picture goes into out when there is no path. Bytes, or an error */
JNIEXPORT jint JNICALL F(jpeg)(JNIEnv *e, jclass c, jstring js, jobject buf, jint w, jint h, jint quality, jint half, jintArray pa) {
    jint v[P_COUNT]; if ((*e)->GetArrayLength(e, pa) < P_COUNT) return LS_E_MEM;
    (*e)->GetIntArrayRegion(e, pa, 0, P_COUNT, v);
    if (js) { PATH(js) = ls_jpeg(p, 0, 0, w, h, quality, half, (const int *)v); DONE(js); }
    void *d = buf ? (*e)->GetDirectBufferAddress(e, buf) : 0; if (!d) return LS_E_MEM;
    int r = ls_jpeg(0, d, (int)(*e)->GetDirectBufferCapacity(e, buf), w, h, quality, half, (const int *)v); ls_phase = "idle"; return r; }
JNIEXPORT jint JNICALL F(rawSize)(JNIEnv *e, jclass c, jstring s, jintArray a) { jint v[2] = { 0, 0 }; PATH(s) = ls_raw_size(p, (int *)v);
    if (!rc && (*e)->GetArrayLength(e, a) >= 2) (*e)->SetIntArrayRegion(e, a, 0, 2, v); DONE(s); }
/* head: a FITS header of n bytes at the beginning of the buffer */
JNIEXPORT jint JNICALL F(sendBegin)(JNIEnv *e, jclass c, jstring s, jint bin, jint x, jint y, jint w, jint h, jobject buf, jint n) {
    void *d = (*e)->GetDirectBufferAddress(e, buf); if (!d || (*e)->GetDirectBufferCapacity(e, buf) < n) return LS_E_MEM;
    PATH(s) = ls_send_begin(p, bin, x, y, w, h, d, n); DONE(s); }
JNIEXPORT jint JNICALL F(sendNext)(JNIEnv *e, jclass c, jobject buf) { void *d = (*e)->GetDirectBufferAddress(e, buf); if (!d) return LS_E_MEM;
    int r = ls_send_next(d, (int)(*e)->GetDirectBufferCapacity(e, buf)); ls_phase = "idle"; return r; }
JNIEXPORT void JNICALL F(sendEnd)(JNIEnv *e, jclass c) { ls_send_end(); }
