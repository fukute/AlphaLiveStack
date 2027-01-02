/* Loads liblivestack.so the way Dalvik does and calls it through JNI. Runs natively or under qemu-arm. */
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <dlfcn.h>
#include <time.h>
static const char *JNICALL gs(JNIEnv *e, jstring s, jboolean *c) { return (const char *)s; }
static void JNICALL rs(JNIEnv *e, jstring s, const char *c) {}
static jsize JNICALL al(JNIEnv *e, jarray a) { return ((int *)a)[0]; }
static void JNICALL gi(JNIEnv *e, jintArray a, jsize o, jsize n, jint *b) { memcpy(b, (int *)a + 1 + o, n * 4); }
static void JNICALL si(JNIEnv *e, jintArray a, jsize o, jsize n, const jint *b) { memcpy((int *)a + 1 + o, b, n * 4); }
static void *JNICALL da(JNIEnv *e, jobject b) { return b; }
static int t_cap = 1 << 30; static jlong JNICALL dc(JNIEnv *e, jobject b) { return t_cap; }
static void *lib; static void *sym(const char *n) { char b[128]; sprintf(b, "Java_com_junkski_livestack_Native_%s", n); void *p = dlsym(lib, b); if (!p) { puts(dlerror()); exit(1); } return p; }
#define J(n, r, ...) ((r (*)(JNIEnv *, jclass, ##__VA_ARGS__))sym(#n))
static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1e3 + t.tv_nsec / 1e6; }
static void ppm(const char *f, unsigned short *b, int w, int h) { FILE *o = fopen(f, "wb"); fprintf(o, "P6 %d %d 255\n", w, h);
    for (int i = 0; i < w * h; i++) { int v = b[i]; fputc((v >> 11) * 255 / 31, o); fputc(((v >> 5) & 63) * 255 / 63, o); fputc((v & 31) * 255 / 31, o); } fclose(o); }
int main(int c, char **v) {
    struct JNINativeInterface_ t; memset(&t, 0, sizeof t); t.GetStringUTFChars = gs; t.ReleaseStringUTFChars = rs; t.GetArrayLength = al;
    t.GetIntArrayRegion = gi; t.SetIntArrayRegion = si; t.GetDirectBufferAddress = da; t.GetDirectBufferCapacity = dc; JNIEnv env = &t, *e = &env;
    lib = dlopen(v[1], RTLD_NOW); if (!lib) { puts(dlerror()); return 1; }
    if (dlsym(lib, "Java_com_junkski_livestack_Native_threads")) J(threads, jint, jint)(e, 0, getenv("THREADS") ? atoi(getenv("THREADS")) : 4);
    if (!strcmp(v[2], "files")) {           /* harness lib files flags out.ppm w h "stretch black ..." a.ARW b.ARW ...: real files */
        int P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 }, inf[40] = { 39 }, w = atoi(v[5]), h = atoi(v[6]), H[513] = { 512 }; char *q = v[7];
        for (int i = 1; i <= 19 && *q; i++) { P[i] = strtol(q, &q, 10); while (*q == ' ') q++; }
        unsigned short *fb = malloc(2200 * 1500 * 2); J(init, jint, jint)(e, 0, getenv("BIN") ? atoi(getenv("BIN")) : 4);
        if (getenv("EVEN")) J(vignette, void, jboolean)(e, 0, 1);
        if (getenv("FLAT")) printf("flat wrong tag %d, right tag %d\n", J(flatLoad, jint, jstring, jint)(e, 0, (jstring)getenv("FLAT"), 7), J(flatLoad, jint, jstring, jint)(e, 0, (jstring)getenv("FLAT"), 42));
        for (int i = 8; i < c; i++) { int r = J(load, jint, jstring, jint)(e, 0, (jstring)v[i], 0), s = J(stack, jint, jint)(e, 0, atoi(v[3])); J(info, void, jintArray)(e, 0, (jintArray)inf);
            printf("%s load %d stack %d n %d stars %d match %d fwhm %.1f d %.1f,%.1f rot %.3f bg %d sig %.1f hot %d noise 1/%.1f even %d corner %.1f\n", v[i], r, s, inf[1], inf[3], inf[4], inf[5] / 10., inf[6] / 10., inf[7] / 10., inf[8] / 1000., inf[9], inf[10] / 10., inf[14], inf[20] / 10., inf[28], inf[29] / 10.);
            if (getenv("STOP")) for (int k = 0; k < 4; k++) { P[17] = k & 1; J(stop, void, jboolean)(e, 0, k == 2); int r = J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); if (r != (k == 2 ? -6 : 0)) printf("FAIL picture %d: %d\n", k, r); P[17] = 0; } }
        if (getenv("DRAFT")) { P[17] = 1; for (int i = 0; i < 2; i++) { double a = now(); J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); printf("draft %.0f ms\n", now() - a); } ppm("out/draft.ppm", fb, 640, 480); P[17] = 0;
            double a = now(); J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); printf("again %.0f ms\n", now() - a); }
        if (!w) { w = inf[11]; h = inf[12]; P[8] = 1; }
        printf("render %d\n", J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, w, h, (jintArray)P, 0)); ppm(v[4], fb, w, h);
        J(histogram, void, jintArray)(e, 0, (jintArray)H); for (int k = 0; k < 4; k++) { for (int i = 0; i < 128; i++) printf("%d ", H[1 + k * 128 + i]); puts(""); }
        if (getenv("JPEG")) { double a = now(); printf("jpeg %d", J(jpeg, jint, jstring, jobject, jint, jint, jint, jint, jintArray)(e, 0, (jstring)getenv("JPEG"), 0, inf[11], inf[12], 95, 0, (jintArray)P)); printf(" in %.0f ms\n", now() - a);
            unsigned char *m = malloc(1500000); int n = J(jpeg, jint, jstring, jobject, jint, jint, jint, jint, jintArray)(e, 0, 0, (jobject)m, inf[11] / 2, inf[12] / 2, 88, 1, (jintArray)P); printf("half %d\n", n); char q[300]; sprintf(q, "%s.half.jpg", getenv("JPEG")); FILE *f = fopen(q, "wb"); if (n > 0) fwrite(m, 1, n, f); fclose(f); free(m); }
        printf("fits %d\n", J(saveFits, jint, jstring, jint, jint)(e, 0, (jstring)"out/files.fit", 0, 0)); J(free, void)(e, 0); free(fb); return 0; }
    if (!strcmp(v[2], "flat")) {            /* harness lib flat out.dat a.ARW ...: a flat of these */
        J(init, jint, jint)(e, 0, getenv("BIN") ? atoi(getenv("BIN")) : 4); J(darkBegin, jint)(e, 0); for (int i = 4; i < c; i++) { int r = J(load, jint, jstring, jint)(e, 0, (jstring)v[i], 0); printf("load %d add %d\n", r, J(darkAdd, jint)(e, 0)); }
        double a = now(); int r = J(flatEnd, jint)(e, 0); printf("flat %d in %.0f ms", r, now() - a); printf(" save %d\n", J(flatSave, jint, jstring, jint)(e, 0, (jstring)v[3], 42)); J(free, void)(e, 0); return r ? 1 : 0; }
    if (!strcmp(v[2], "send")) {            /* harness lib send a.ARW bin x y w h out.txt cap: what a computer gets */
        int bin = atoi(v[4]), cap = atoi(v[10]), o[3] = { 2 }; unsigned char *b = malloc(cap > 2880 ? cap : 2880); J(init, jint, jint)(e, 0, bin > 1 ? bin : 4);
        int rs_ = J(rawSize, jint, jstring, jintArray)(e, 0, (jstring)v[3], (jintArray)o); printf("size %d %d %d\n", rs_, o[1], o[2]);
        if (bin > 1) printf("load %d\n", J(load, jint, jstring, jint)(e, 0, (jstring)v[3], 0));
        memset(b, 'H', 2880); int n = J(sendBegin, jint, jstring, jint, jint, jint, jint, jint, jobject, jint)(e, 0, (jstring)v[3], bin, atoi(v[5]), atoi(v[6]), atoi(v[7]), atoi(v[8]), (jobject)b, 2880), r, t = 0; printf("begin %d\n", n);
        t_cap = cap; FILE *f = fopen(v[9], "wb"); double a = now(); while ((r = J(sendNext, jint, jobject)(e, 0, (jobject)b)) > 0) { fwrite(b, 1, r, f); t += r; } fclose(f); printf("sent %d end %d in %.0f ms\n", t, r, now() - a); J(sendEnd, void)(e, 0); J(free, void)(e, 0); free(b); return 0; }
    if (!strcmp(v[2], "live")) {            /* harness lib live dir groups per flags: w x h RGBA pictures, `per` of them averaged into each frame */
        int g = atoi(v[4]), per = atoi(v[5]), fl = atoi(v[6]), w = 640, h = 424, inf[40] = { 39 }, P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 }; char q[300];
        unsigned char *px = malloc(w * h * 4); unsigned short *fb = malloc(640 * 480 * 2); J(init, jint, jint)(e, 0, 4);
        printf("end without pictures %d\n", J(liveEnd, jint)(e, 0));
        for (int i = 0; i < g; i++) { double a = now(); int r = 0; for (int k = 0; k < per; k++) { sprintf(q, "%s/%03d.rgba", v[3], i * per + k); FILE *f = fopen(q, "rb"); if (!f) { puts(q); return 1; } if (fread(px, 4, w * h, f) != w * h) return 1; fclose(f);
                r |= J(liveAdd, jint, jobject, jint, jint)(e, 0, (jobject)px, w, h); }
            r |= J(liveEnd, jint)(e, 0); double b = now(); int s = J(stack, jint, jint)(e, 0, fl); double d = now(); int o = J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); double f = now();
            J(info, void, jintArray)(e, 0, (jintArray)inf);
            printf("live %d add %d stack %d render %d | n %d rej %d stars %d d %.1f,%.1f rot %.3f sig %.1f | %.0f %.0f %.0f ms noise 1/%.1f\n", i, r, s, o, inf[1], inf[2], inf[3], inf[6] / 10., inf[7] / 10., inf[8] / 1000., inf[10] / 10., b - a, d - b, f - d, inf[20] / 10.); }
        if (getenv("HOLD")) { P[18] = atoi(getenv("HOLD")); J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); }
        ppm("out/live.ppm", fb, 640, 480); printf("fits %d\n", J(saveFits, jint, jstring, jint, jint)(e, 0, (jstring)"out/live.fit", 1000, 12800));
        J(free, void)(e, 0); free(fb); free(px); return 0; }
    if (!strcmp(v[2], "livejpeg")) {        /* harness lib livejpeg per bin out.ppm "stretch ..." a.jpg b.jpg ...: the live view as the camera gives it */
        int per = atoi(v[3]), bin = atoi(v[4]), inf[40] = { 39 }, k = 0, P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 }; char *q = v[6]; for (int i = 1; i <= 19 && *q; i++) { P[i] = strtol(q, &q, 10); while (*q == ' ') q++; }
        unsigned short *fb = malloc(2200 * 1500 * 2); unsigned char *b = malloc(1 << 20); J(init, jint, jint)(e, 0, 4);
        for (int i = 7; i < c; i++) { FILE *f = fopen(v[i], "rb"); if (!f) { puts(v[i]); return 1; } int n = fread(b, 1, 1 << 20, f); fclose(f); unsigned char *m = malloc(n); memcpy(m, b, n); double a = now(); int r = J(liveJpeg, jint, jobject, jint, jint)(e, 0, (jobject)m, n, bin); double d = now(); free(m); if (c < 20) printf("jpeg %d in %.1f ms\n", r, d - a); if (r) continue;
            if (++k == per || i == c - 1) { k = 0; J(liveEnd, jint)(e, 0); int s = J(stack, jint, jint)(e, 0, 5); J(info, void, jintArray)(e, 0, (jintArray)inf); if (i == c - 1) printf("stack %d n %d rej %d sig %.1f noise 1/%.1f\n", s, inf[1], inf[2], inf[10] / 10., inf[20] / 10.); } }
        printf("render %d\n", J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0)); ppm(v[5], fb, 640, 480); printf("fits %d\n", J(saveFits, jint, jstring, jint, jint)(e, 0, (jstring)"out/live.fit", 1000, 12800)); J(free, void)(e, 0); free(b); free(fb); return 0; }
    if (!strcmp(v[2], "mix")) {             /* harness lib mix simdir livedir rounds: from RAWs to the live view and back, as when the mode is changed */
        int P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 }, o[6] = { 5 }, H[513] = { 512 }, w = 640, h = 424, bad = 0; char q[300]; unsigned char *px = malloc(w * h * 4); unsigned short *fb = malloc(640 * 480 * 2); J(init, jint, jint)(e, 0, 4);
        for (int k = 0; k < atoi(v[5]); k++) {
            J(reset, void)(e, 0); J(darkClear, void)(e, 0);
            for (int i = 1; i <= 3; i++) { sprintf(q, "%s/DSC%05d.ARW", v[3], i); if (J(load, jint, jstring, jint)(e, 0, (jstring)q, 0)) bad++; J(stack, jint, jint)(e, 0, 5); P[17] = i & 1; if (J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0)) bad++; }
            J(histogram, void, jintArray)(e, 0, (jintArray)H); if (J(saveFits, jint, jstring, jint, jint)(e, 0, (jstring)"out/mix.fit", 1000, 800)) bad++;
            sprintf(q, "%s/%03d.rgba", v[4], k); FILE *f = fopen(q, "rb"); if (!f || fread(px, 4, w * h, f) != w * h) { puts(q); return 1; } fclose(f);
            if (k & 1) J(focus, jint, jobject, jint, jint, jintArray)(e, 0, (jobject)px, w, h, (jintArray)o);
            J(reset, void)(e, 0); J(darkClear, void)(e, 0); P[17] = 0; if (k & 1) J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0);
            for (int i = 0; i < 4; i++) { if (J(liveAdd, jint, jobject, jint, jint)(e, 0, (jobject)px, w, h) || J(liveAdd, jint, jobject, jint, jint)(e, 0, (jobject)px, w, h) || J(liveEnd, jint)(e, 0)) bad++; J(stack, jint, jint)(e, 0, 5); if (J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0)) bad++; }
            if (k % 3 == 1) J(liveAdd, jint, jobject, jint, jint)(e, 0, (jobject)px, w, h);       /* left half done */
        }
        printf("mix %d\n", bad); J(free, void)(e, 0); free(px); free(fb); return bad; }
    if (!strcmp(v[2], "focus")) {           /* harness lib focus w h times a.rgba b.rgba ...: each shown so many times, as a still live view would */
        int w = atoi(v[3]), h = atoi(v[4]), o[6] = { 5 }; unsigned char *px = malloc(w * h * 4); J(init, jint, jint)(e, 0, 4);
        for (int i = 6; i < c; i++) { FILE *f = fopen(v[i], "rb"); if (!f || fread(px, 4, w * h, f) != w * h) { puts(v[i]); return 1; } fclose(f); int r = 0; double a = now(); for (int k = 0; k < atoi(v[5]); k++) r |= J(focus, jint, jobject, jint, jint, jintArray)(e, 0, (jobject)px, w, h, (jintArray)o);
            printf("focus %d stars %d size %.2f at %d,%d sharp %d | %.1f ms\n", r, o[1], o[2] / 100., o[3], o[4], o[5], (now() - a) / atoi(v[5])); }
        J(free, void)(e, 0); free(px); return 0; }
    int n = atoi(v[3]), fast = atoi(v[4]), bin = atoi(v[5]); char p[300]; int info[40] = { 39 }; unsigned short *fb = malloc(2200 * 1500 * 2);
    if (getenv("CRASH")) { J(crashFile, void, jstring)(e, 0, (jstring)getenv("CRASH")); int P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 }; J(init, jint, jint)(e, 0, 4); sprintf(p, "%s/DSC00001.ARW", v[2]);
        J(load, jint, jstring, jint)(e, 0, (jstring)p, 0); J(stack, jint, jint)(e, 0, 1); J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)16, 640, 480, (jintArray)P, 0); return 0; }
    printf("init %d\n", J(init, jint, jint)(e, 0, bin));
    if (n > 0) { /* dark */
        printf("darkLoad(missing) %d\n", J(darkLoad, jint, jstring, jint)(e, 0, (jstring)"/nope", 1));
        J(darkBegin, jint)(e, 0); for (int i = 1; i <= 3; i++) { sprintf(p, "%s/DARK%04d.ARW", v[2], i); int r = J(load, jint, jstring, jint)(e, 0, (jstring)p, fast), a = J(darkAdd, jint)(e, 0); printf("dark %d %d\n", r, a); }
        printf("darkEnd %d\n", J(darkEnd, jint)(e, 0)); sprintf(p, "%s/DARK.DAT", v[2]); printf("save %d\n", J(darkSave, jint, jstring, jint)(e, 0, (jstring)p, 42));
        J(darkClear, void)(e, 0); int wr = J(darkLoad, jint, jstring, jint)(e, 0, (jstring)p, 7), ri = J(darkLoad, jint, jstring, jint)(e, 0, (jstring)p, 42); printf("reload wrong tag %d, right tag %d\n", wr, ri); }
    int P[20] = { 19, 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 0, 0, 0, 50, 100, 0, 0, 2 };
    for (int i = 1; i <= n; i++) { sprintf(p, "%s/DSC%05d.ARW", v[2], i); if (i == n - 1 && getenv("SNAP")) ppm("out/view_preflip.ppm", fb, 640, 480);
        if (i == n && n > 10) sprintf(p, "%s/CLOUD001.ARW", v[2]);
        double a = now(); int r = J(load, jint, jstring, jint)(e, 0, (jstring)p, fast); double b = now(); int s = J(stack, jint, jint)(e, 0, 1); double d = now();
        int q = J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); double f = now(); J(info, void, jintArray)(e, 0, (jintArray)info);
        printf("%2d load %d stack %d render %d | n %d rej %d stars %d match %d fwhm %.1f d %.1f,%.1f rot %.3f bg %d sig %.1f hot %d | %.0f %.0f %.0f ms\n", i, r, s, q, info[1], info[2], info[3], info[4], info[5] / 10., info[6] / 10., info[7] / 10., info[8] / 1000., info[9], info[10] / 10., info[14], b - a, d - b, f - d);
        if (i == 1) ppm("out/view1.ppm", fb, 640, 480); }
    if (n) { ppm("out/view.ppm", fb, 640, 480); P[8] = 2; J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, 640, 480, (jintArray)P, 0); ppm("out/zoom.ppm", fb, 640, 480); P[8] = 1; P[7] = 0; P[6]=0;
        J(render, jint, jobject, jint, jint, jintArray, jint)(e, 0, (jobject)fb, info[11], info[12], (jintArray)P, 0); ppm("out/full.ppm", fb, info[11], info[12]);
        printf("fits %d\n", J(saveFits, jint, jstring, jint, jint)(e, 0, (jstring)"out/st.fit", 80000, 12800)); }
    else { sprintf(p, "%s/DSC00001.ARW", v[2]); J(darkBegin, jint)(e, 0); int a = J(load, jint, jstring, jint)(e, 0, (jstring)p, fast), b = J(darkAdd, jint)(e, 0), d = J(darkEnd, jint)(e, 0), s = J(darkSave, jint, jstring, jint)(e, 0, (jstring)"out/bin.dat", 1); printf("load %d add %d end %d save %d\n", a, b, d, s);
        printf("bad file %d, missing %d\n", J(load, jint, jstring, jint)(e, 0, (jstring)v[1], 0), J(load, jint, jstring, jint)(e, 0, (jstring)"/nope", 0)); }
    J(free, void)(e, 0); free(fb); return 0;
}
