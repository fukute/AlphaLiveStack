/* The short cuts of jni/core.c against the plain way: no divisions, two pixels at a time, means of 20 bits. Also built for ARM, where
 * the processor's own instructions are used. */
#include <stdio.h>
#include "../jni/core.c"
static long tests, wrong;
static void is(int ok, const char *what, long a, long b, long got) { tests++; if (!ok && wrong++ < 20) printf("WRONG %s of %ld, %ld: %ld\n", what, a, b, got); }
static u32 R = 1; static u32 rnd(u32 n) { R = R * 1664525 + 1013904223; return (u32)((u64)(R ^ R >> 15) * n >> 32); }
static int slow(int a, int b) { int k = S.bin == 2 ? 2 : S.bin == 4 ? 3 : 4; return a >= FULL ? a : ((a << k) - a + b) >> k; }
int main(void) {
    for (int a = 1; a < 16; a++) for (int i = 0; i < 20000; i++) { int s = rnd(a * 65535 + 1), got = (u64)s * part16[a] >> 32, d = got - s / a; is(d >= -1 && d <= 0 || got == s / a, "a share", s, a, got); }
    for (int bin = 2; bin <= 8; bin *= 2) { ls_init(bin);
        for (int i = 0; i < 200000; i++) { int b = 1 + rnd(1 << (1 + rnd(16))), a = rnd(b * 8 < 131072 ? b * 8 : 131072), got = ratio(a, b); double want = 64. * a / b; is(got <= want * 1.005 + 1 && got >= want * .995 - 1, "a ratio", a, b, got); }
        for (int i = 0; i < 200000; i++) { int top = i & 1 ? 65536 : 66000 - FULL + 400, low = i & 1 ? 0 : 65536 - top, a0 = low + rnd(top), a1 = low + rnd(top), b0 = low + rnd(top), b1 = low + rnd(top); u32 v = between(a0 | a1 << 16, b0 | b1 << 16);
            int d0 = (int)(v & 0xffff) - slow(a0, b0), d1 = (int)(v >> 16) - slow(a1, b1); is(d0 <= 0 && d0 >= -2, "between", a0, b0, v & 0xffff); is(d1 <= 0 && d1 >= -2, "between", a1, b1, v >> 16); } }
    for (int i = 0; i < 200000; i++) { int v = (int)rnd(400000) - 200000; is(cut16(v) == clampi(v, 0, 65535), "a cut", v, 0, cut16(v));
        u32 p[2], a = rnd(1 << 20), b = rnd(1 << 20), c = rnd(1 << 20); pack(p, a, b, c); is(M0(p) == a && M1(p) == b && M2(p) == c, "a pixel", a, b, M1(p));
        int n = 2 + rnd(MAXFRAMES), x = rnd(65536); u32 m = toward(a, x, S.inv[n], R); double want = a + (x * 16. - a) / n; is(m > want - 1.01 && m < want + 1.01, "a mean", a, x, m); }
    for (int q = 0; q < 256; q++) { int seen = 0; for (int i = 0; i < 16; i++) seen |= 1 << place[q][i] / 4; is(seen == 0xffff && place[q][15] == (q & 15) * 4 && ((q & 15) == q >> 4 || place[q][14] == (q >> 4) * 4), "places", q, 0, seen);
        for (int i = 1; i < 14; i++) is(place[q][i] > place[q][i - 1], "their order", q, i, place[q][i]); }
    ls_free(); printf("short cuts: %ld cases, %ld wrong\n", tests, wrong); return wrong > 0;
}
