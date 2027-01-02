/* The camera hands over its live view as JPEG. Android can read that, but rounds each picture to 8 bits and cuts it off at black, which is where
 * most of a night sky is, and it takes half a second and a new bitmap each time, for which the whole app stands still when the memory is tidied
 * up. So the pictures are read here, with four more bits below and with what is darker than black, and are added up in linear light. */
#include "unjpeg.h"
#include "threads.h"
#include <stddef.h>
extern void *malloc(size_t); extern void free(void *); extern void *memset(void *, int, size_t); extern void *memcpy(void *, const void *, size_t);
typedef uint8_t u8; typedef int16_t s16; typedef uint16_t u16; typedef uint32_t u32;

typedef struct { u16 fast[512]; int most[18], at[17]; u8 sym[256]; int ok; } Huff;      /* fast: length << 8 | symbol by the next 9 bits */
static Huff huff[2][4];
static struct { int w, h, hy, vy, mx, my, per, every; u16 q[3][64]; int dc[3], ac[3]; s16 *co; u8 *last; int cap; u16 **to; int bin; int fail; } J;      /* per: blocks in an MCU; co: 64 for each block, in its places; last: of the coefficients that are there */
static const u8 zig[64] = { 0,1,8,16,9,2,3,10,17,24,32,25,18,11,4,5,12,19,26,33,40,48,41,34,27,20,13,6,7,14,21,28,35,42,49,56,57,50,43,36,29,22,15,23,30,37,44,51,58,59,52,45,38,31,39,46,53,60,61,54,47,55,62,63 };
static const u16 LINEAR8[256] = {
#include "srgb.inc"
};
/* sixteenths of a level, from UNDER below black on, to linear light; what is darker than black goes on as straight as the curve begins */
#define UNDER 512
#define TABLE (UNDER + 4096)
static u16 lin[TABLE]; static int linReady;
static void table(void) { for (int i = 0; i < TABLE; i++) { int v = i - UNDER, a = v >> 4, l = v < 0 ? (v * 149) >> 10 : LINEAR8[a] + ((a < 255 ? LINEAR8[a + 1] - LINEAR8[a] : 0) * (v & 15) >> 4); l += LIVE_OFF; lin[i] = l < 0 ? 0 : l > LIVE_TOP ? LIVE_TOP : l; } linReady = 1; }

static int make(Huff *H, const u8 *n, const u8 *s, int total) {
    int code = 0, k = 0; memset(H, 0, sizeof *H);
    for (int l = 1; l <= 16; l++) { H->at[l] = k - code; for (int i = 0; i < n[l - 1]; i++, k++, code++) { if (code >= 1 << l) return 0;
            H->sym[k] = s[k]; if (l <= 9) for (int j = 0; j < 1 << (9 - l); j++) H->fast[(code << (9 - l)) + j] = l << 8 | s[k]; }
        H->most[l] = n[l - 1] ? code : 0; code <<= 1; }
    (void)total; H->ok = 1; return 1;
}
static struct { const u8 *p, *end; u32 b; int n, mark; } B;      /* the next bits are the upper n of b; mark: the data is over, zeros follow */
static inline void more(void) { while (B.n <= 24) { int c = 0; if (!B.mark) { if (B.p >= B.end) B.mark = 1; else { c = *B.p; if (c == 0xff) { if (B.p + 1 < B.end && B.p[1] == 0) B.p += 2; else { B.mark = 1; c = 0; } } else B.p++; } }
        B.b |= (u32)c << (24 - B.n); B.n += 8; } }
static inline int bits(int n) { if (!n) return 0; if (B.n < n) more(); int v = B.b >> (32 - n); B.b <<= n; B.n -= n; return v; }
static inline int symbol(const Huff *H) {
    if (B.n < 16) more();
    int f = H->fast[B.b >> 23]; if (f) { B.b <<= f >> 8; B.n -= f >> 8; return f & 255; }
    for (int l = 10; l <= 16; l++) { int c = B.b >> (32 - l); if (c < H->most[l] && c + H->at[l] >= 0) { B.b <<= l; B.n -= l; return H->sym[(c + H->at[l]) & 255]; } }
    return -1;
}
static inline int grow(int v, int n) { return n && v < 1 << (n - 1) ? v - (1 << n) + 1 : v; }
static int block(s16 *o, u8 *last, const Huff *D, const Huff *A, const u16 *q, int *dc) {
    int s = symbol(D), far = 0; if (s < 0 || s > 11) return 0;
    *dc += grow(bits(s), s); int v = *dc * q[0]; o[0] = v > 16000 ? 16000 : v < -16000 ? -16000 : v;
    for (int k = 1; k < 64; k++) { int rs = symbol(A); if (rs < 0) return 0;
        int r = rs >> 4, n = rs & 15; if (!n) { if (r != 15) break; k += 15; continue; }
        k += r; if (k > 63) return 0;
        v = grow(bits(n), n) * q[k]; o[zig[k]] = v > 16000 ? 16000 : v < -16000 ? -16000 : v; if (zig[k] > far) far = zig[k]; }
    *last = far; return 1;
}

/* the inverse DCT of Loeffler, Ligtenberg and Moschytz, as everywhere, but to sixteenths of a level */
#define MUL(v, c) ((v) * (c))
static void idct(const s16 *c, int last, s16 *o, int stride) {
    int t[64]; if (!last) { int v = c[0] * 2; for (int y = 0; y < 8; y++, o += stride) for (int x = 0; x < 8; x++) o[x] = v; return; }
    int rows = (last >> 3) + 1;
    for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 8; i++) {
        int a0, a1, a2, a3, a4, a5, a6, a7; if (!pass) { const s16 *p = c + i; if (rows == 1) { int v = p[0] * 4; for (int k = 0; k < 8; k++) t[i + 8 * k] = v; continue; }
            a0 = p[0]; a1 = p[8]; a2 = p[16]; a3 = p[24]; a4 = p[32]; a5 = p[40]; a6 = p[48]; a7 = p[56]; }
        else { const int *p = t + 8 * i; a0 = p[0]; a1 = p[1]; a2 = p[2]; a3 = p[3]; a4 = p[4]; a5 = p[5]; a6 = p[6]; a7 = p[7]; }
        int z1 = MUL(a2 + a6, 4433), e2 = z1 - MUL(a6, 15137), e3 = z1 + MUL(a2, 6270), e0 = (a0 + a4) * 8192, e1 = (a0 - a4) * 8192;
        int s0 = e0 + e3, s3 = e0 - e3, s1 = e1 + e2, s2 = e1 - e2;
        int y1 = a7 + a1, y2 = a5 + a3, y3 = a7 + a3, y4 = a5 + a1, y5 = MUL(y3 + y4, 9633);
        int b0 = MUL(a7, 2446), b1 = MUL(a5, 16819), b2 = MUL(a3, 25172), b3 = MUL(a1, 12299); y1 = -MUL(y1, 7373); y2 = -MUL(y2, 20995); y3 = y5 - MUL(y3, 16069); y4 = y5 - MUL(y4, 3196);
        b0 += y1 + y3; b1 += y2 + y4; b2 += y2 + y3; b3 += y1 + y4;
        if (!pass) { int *q = t + i; const int r = 1 << 10; q[0] = (s0 + b3 + r) >> 11; q[56] = (s0 - b3 + r) >> 11; q[8] = (s1 + b2 + r) >> 11; q[48] = (s1 - b2 + r) >> 11; q[16] = (s2 + b1 + r) >> 11; q[40] = (s2 - b1 + r) >> 11; q[24] = (s3 + b0 + r) >> 11; q[32] = (s3 - b0 + r) >> 11; }
        else { s16 *q = o + i * stride; const int r = 1 << 13; q[0] = (s0 + b3 + r) >> 14; q[7] = (s0 - b3 + r) >> 14; q[1] = (s1 + b2 + r) >> 14; q[6] = (s1 - b2 + r) >> 14; q[2] = (s2 + b1 + r) >> 14; q[5] = (s2 - b1 + r) >> 14; q[3] = (s3 + b0 + r) >> 14; q[4] = (s3 - b0 + r) >> 14; } }
}
#define WIDEST 2048
static s16 lines[CREW][3][16][WIDEST + 16]; static int sums[CREW][3][WIDEST / 2];
static void row_job(void *arg, int r, int who) {
    s16 (*Y)[WIDEST + 16] = lines[who][0], (*U)[WIDEST + 16] = lines[who][1], (*V)[WIDEST + 16] = lines[who][2]; int k = r * J.mx * J.per, hy = J.hy, vy = J.vy, w = J.w, bin = J.bin;
    for (int m = 0; m < J.mx; m++) { for (int v = 0; v < vy; v++) for (int u = 0; u < hy; u++, k++) idct(J.co + 64 * k, J.last[k], Y[v * 8] + (m * hy + u) * 8, WIDEST + 16);
        idct(J.co + 64 * k, J.last[k], U[0] + m * 8, WIDEST + 16); k++; idct(J.co + 64 * k, J.last[k], V[0] + m * 8, WIDEST + 16); k++; }
    for (int y = 0; y < 8 * vy; y++) { int at = r * 8 * vy + y; if (at >= J.h) break;
        const s16 *l = Y[y], *u = U[y / vy], *v = V[y / vy]; int edge = J.mx * 8 - 1, row = at / bin, ow = w / bin; if (row >= J.h / bin) break;
        u16 *o0 = J.to[0] + row * ow, *o1 = J.to[1] + row * ow, *o2 = J.to[2] + row * ow; int *s0 = sums[who][0], *s1 = sums[who][1], *s2 = sums[who][2]; if (bin == 2 && !(at & 1)) { memset(s0, 0, ow * 4); memset(s1, 0, ow * 4); memset(s2, 0, ow * 4); }
        for (int x = 0; x < w; x++) { int cb, cr; if (hy == 2) { int i = x >> 1, j = x & 1 ? i < edge ? i + 1 : i : i ? i - 1 : 0; cb = (3 * u[i] + u[j] + 2) >> 2; cr = (3 * v[i] + v[j] + 2) >> 2; } else { cb = u[x]; cr = v[x]; }
            int Yy = l[x] + 2048 + UNDER, a = Yy + (cr * 22970 >> 14), b = Yy - ((cb * 5638 + cr * 11700) >> 14), c = Yy + (cb * 29032 >> 14);
#define AT(q) lin[(q) < 0 ? 0 : (q) >= TABLE ? TABLE - 1 : (q)]
            if (bin == 1) { o0[x] += AT(a); o1[x] += AT(b); o2[x] += AT(c); } else { int i = x >> 1; s0[i] += AT(a); s1[i] += AT(b); s2[i] += AT(c); } }
        if (bin == 2 && at & 1) for (int x = 0; x < ow; x++) { o0[x] += (s0[x] + 2) >> 2; o1[x] += (s1[x] + 2) >> 2; o2[x] += (s2[x] + 2) >> 2; } }
}

void unjpeg_free(void) { free(J.co); J.co = 0; J.last = 0; J.cap = 0; }
/* 0: read and waiting for unjpeg_add; 1: not a kind this reads; 2: damaged */
int unjpeg(const u8 *p, int n, int *w, int *h) {
    int i = 2, id[3] = { 0 }, tq[3] = { 0 }, have = 0, seen = 0; u16 qt[4][64]; J.every = 0; J.w = 0; if (!linReady) table();
    if (n < 4 || p[0] != 0xff || p[1] != 0xd8) return 1;
    for (;;) {
        while (i + 4 <= n && p[i] == 0xff && p[i + 1] == 0xff) i++;
        if (i + 4 > n || p[i] != 0xff) return 2;
        int m = p[i + 1], len = p[i + 2] << 8 | p[i + 3]; const u8 *s = p + i + 4, *e = p + i + 2 + len; if (len < 2 || i + 2 + len > n) return 2;
        if (m == 0xdb) while (s < e) { int t = *s++, wide = t >> 4; t &= 15; if (t > 3 || e - s < (wide ? 128 : 64)) return 2; for (int k = 0; k < 64; k++) { qt[t][k] = wide ? s[0] << 8 | s[1] : s[0]; s += wide ? 2 : 1; } have |= 1 << t; }
        else if (m == 0xc4) while (s < e) { if (e - s < 17) return 2; int t = *s++, sum = 0; if ((t & 15) > 3 || t >> 4 > 1) return 2; for (int k = 0; k < 16; k++) sum += s[k]; if (sum > 256 || e - s < 16 + sum || !make(&huff[t >> 4][t & 15], s, s + 16, sum)) return 2; s += 16 + sum; seen |= 1 << (t >> 4) * 4 << (t & 15); }
        else if (m == 0xdd) { if (len < 4) return 2; J.every = s[0] << 8 | s[1]; }
        else if (m == 0xc0 || m == 0xc1) { if (len < 17 || s[0] != 8 || s[5] != 3) return 1; J.h = s[1] << 8 | s[2]; J.w = s[3] << 8 | s[4];
            for (int c = 0; c < 3; c++) { id[c] = s[6 + 3 * c]; int f = s[7 + 3 * c]; tq[c] = s[8 + 3 * c]; if (tq[c] > 3) return 2; if (!c) { J.hy = f >> 4; J.vy = f & 15; if (J.hy < 1 || J.hy > 2 || J.vy < 1 || J.vy > 2) return 1; } else if (f != 0x11) return 1; }
            if (J.w < 64 || J.h < 64 || J.w > WIDEST || J.h > WIDEST) return 1; }
        else if (m >= 0xc2 && m <= 0xcf && m != 0xcc) return 1;
        else if (m == 0xda) { if (!J.w || len < 12 || s[0] != 3) return 1; for (int c = 0; c < 3; c++) { if (s[1 + 2 * c] != id[c] || !(have >> tq[c] & 1)) return 1; int t = s[2 + 2 * c]; J.dc[c] = t >> 4; J.ac[c] = t & 15; if (J.dc[c] > 3 || J.ac[c] > 3 || !(seen >> J.dc[c] & 1) || !(seen >> (4 + J.ac[c]) & 1)) return 2;
                memcpy(J.q[c], qt[tq[c]], 128); } i += 2 + len; break; }
        i += 2 + len;
    }
    J.mx = (J.w + 8 * J.hy - 1) / (8 * J.hy); J.my = (J.h + 8 * J.vy - 1) / (8 * J.vy); J.per = J.hy * J.vy + 2; int blocks = J.mx * J.my * J.per;
    if (J.cap < blocks) { unjpeg_free(); J.co = malloc(blocks * 129); if (!J.co) return 2; J.last = (u8 *)(J.co + blocks * 64); J.cap = blocks; }
    memset(J.co, 0, blocks * 128); memset(J.last, 0, blocks);
    B.p = p + i; B.end = p + n; B.b = 0; B.n = 0; B.mark = 0; int dc[3] = { 0, 0, 0 }, k = 0, left = J.every;
    for (int m = J.mx * J.my; m > 0; m--) {
        for (int c = 0; c < 3; c++) for (int b = c ? 1 : J.hy * J.vy; b > 0; b--, k++) if (!block(J.co + 64 * k, J.last + k, &huff[0][J.dc[c]], &huff[1][J.ac[c]], J.q[c], dc + c)) return 2;
        if (B.mark && B.p >= B.end && m > 1) return 2;        /* cut short */
        if (J.every && !--left && m > 1) { while (B.p + 1 < B.end && !(B.p[0] == 0xff && B.p[1] >= 0xd0 && B.p[1] <= 0xd7)) B.p++; if (B.p + 1 >= B.end) return 2; B.p += 2; B.b = 0; B.n = B.mark = 0; dc[0] = dc[1] = dc[2] = 0; left = J.every; }
    }
    *w = J.w; *h = J.h; return 0;
}
void unjpeg_add(u16 *to[3], int bin, int w) { J.to = to; J.bin = bin; J.w = w; par(row_job, 0, J.my); }
