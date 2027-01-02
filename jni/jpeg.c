#include "jpeg.h"
typedef uint8_t u8; typedef uint16_t u16; typedef uint32_t u32;
extern int write(int, const void *, __SIZE_TYPE__); extern void *memcpy(void *, const void *, __SIZE_TYPE__);

static const u8 ZIG[64] = { 0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21, 28,
    35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63 };
/* the tables of the standard's annex K, which every decoder knows */
static const u8 QUANT[2][64] = { { 16, 11, 10, 16, 24, 40, 51, 61, 12, 12, 14, 19, 26, 58, 60, 55, 14, 13, 16, 24, 40, 57, 69, 56, 14, 17, 22, 29, 51, 87, 80, 62,
    18, 22, 37, 56, 68, 109, 103, 77, 24, 35, 55, 64, 81, 104, 113, 92, 49, 64, 78, 87, 103, 121, 120, 101, 72, 92, 95, 98, 112, 100, 103, 99 },
  { 17, 18, 24, 47, 99, 99, 99, 99, 18, 21, 26, 66, 99, 99, 99, 99, 24, 26, 56, 99, 99, 99, 99, 99, 47, 66, 99, 99, 99, 99, 99, 99,
    99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99 } };
static const u8 DC_N[2][16] = { { 0, 1, 5, 1, 1, 1, 1, 1, 1 }, { 0, 3, 1, 1, 1, 1, 1, 1, 1, 1, 1 } }, DC_V[12] = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11 };
static const u8 AC_N[2][16] = { { 0, 2, 1, 3, 3, 2, 4, 3, 5, 5, 4, 4, 0, 0, 1, 0x7d }, { 0, 2, 1, 2, 4, 4, 3, 4, 7, 5, 4, 4, 0, 1, 2, 0x77 } };
static const u8 AC_V[2][162] = { {
    0x01, 0x02, 0x03, 0x00, 0x04, 0x11, 0x05, 0x12, 0x21, 0x31, 0x41, 0x06, 0x13, 0x51, 0x61, 0x07, 0x22, 0x71, 0x14, 0x32, 0x81, 0x91, 0xa1, 0x08, 0x23, 0x42, 0xb1, 0xc1, 0x15, 0x52, 0xd1, 0xf0,
    0x24, 0x33, 0x62, 0x72, 0x82, 0x09, 0x0a, 0x16, 0x17, 0x18, 0x19, 0x1a, 0x25, 0x26, 0x27, 0x28, 0x29, 0x2a, 0x34, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3a, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49,
    0x4a, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5a, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6a, 0x73, 0x74, 0x75, 0x76, 0x77, 0x78, 0x79, 0x7a, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89,
    0x8a, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9a, 0xa2, 0xa3, 0xa4, 0xa5, 0xa6, 0xa7, 0xa8, 0xa9, 0xaa, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8, 0xb9, 0xba, 0xc2, 0xc3, 0xc4, 0xc5,
    0xc6, 0xc7, 0xc8, 0xc9, 0xca, 0xd2, 0xd3, 0xd4, 0xd5, 0xd6, 0xd7, 0xd8, 0xd9, 0xda, 0xe1, 0xe2, 0xe3, 0xe4, 0xe5, 0xe6, 0xe7, 0xe8, 0xe9, 0xea, 0xf1, 0xf2, 0xf3, 0xf4, 0xf5, 0xf6, 0xf7, 0xf8, 0xf9, 0xfa }, {
    0x00, 0x01, 0x02, 0x03, 0x11, 0x04, 0x05, 0x21, 0x31, 0x06, 0x12, 0x41, 0x51, 0x07, 0x61, 0x71, 0x13, 0x22, 0x32, 0x81, 0x08, 0x14, 0x42, 0x91, 0xa1, 0xb1, 0xc1, 0x09, 0x23, 0x33, 0x52, 0xf0,
    0x15, 0x62, 0x72, 0xd1, 0x0a, 0x16, 0x24, 0x34, 0xe1, 0x25, 0xf1, 0x17, 0x18, 0x19, 0x1a, 0x26, 0x27, 0x28, 0x29, 0x2a, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3a, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48,
    0x49, 0x4a, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5a, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6a, 0x73, 0x74, 0x75, 0x76, 0x77, 0x78, 0x79, 0x7a, 0x82, 0x83, 0x84, 0x85, 0x86, 0x87,
    0x88, 0x89, 0x8a, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9a, 0xa2, 0xa3, 0xa4, 0xa5, 0xa6, 0xa7, 0xa8, 0xa9, 0xaa, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8, 0xb9, 0xba, 0xc2, 0xc3,
    0xc4, 0xc5, 0xc6, 0xc7, 0xc8, 0xc9, 0xca, 0xd2, 0xd3, 0xd4, 0xd5, 0xd6, 0xd7, 0xd8, 0xd9, 0xda, 0xe2, 0xe3, 0xe4, 0xe5, 0xe6, 0xe7, 0xe8, 0xe9, 0xea, 0xf2, 0xf3, 0xf4, 0xf5, 0xf6, 0xf7, 0xf8, 0xf9, 0xfa } };

/* code << 5 | length, by symbol; the same for every picture */
static u32 dcCode[2][12], acCode[2][256];
static void codes(const u8 *n, const u8 *v, u32 *to) { u32 code = 0; for (int l = 1; l <= 16; l++, code <<= 1) for (int i = 0; i < n[l - 1]; i++) to[*v++] = code++ << 5 | l; }

static void out(Jpeg *j, const u8 *b, int n) { for (int at = 0; at < n && !j->bad; ) { int r = write(j->fd, b + at, n - at); if (r <= 0) j->bad = 1; else at += r; } }
static void flush(Jpeg *j) { if (j->fd < 0) j->bad = 1; else out(j, j->out, j->n);
    j->n = 0; }
static inline void byte(Jpeg *j, int b) { if (j->n == j->cap) flush(j); j->out[j->n++] = (u8)b; j->total++; }
static void word(Jpeg *j, int v) { byte(j, v >> 8); byte(j, v & 255); }

/* One row of blocks, which begins anew: then several can be made at the same time, and the file tells them apart by its restart markers */
typedef struct { const Jpeg *j; u8 *out; int cap, n, bad; u32 bits; int nbits, dc[3]; } Strip;
static inline void put(Strip *s, u32 v, int len) { s->bits = s->bits << len | v; s->nbits += len;
    while (s->nbits >= 8) { int b = (s->bits >> (s->nbits - 8)) & 255; if (s->n + 2 > s->cap) { s->bad = 1; s->n = 0; }
        s->out[s->n++] = b; if (b == 255) s->out[s->n++] = 0; s->nbits -= 8; } }

void jpeg_begin(Jpeg *j, int w, int h, int quality, int half, int fd, u8 *out, int cap) {
    u8 q[2][64]; int s = quality < 1 ? 5000 : quality < 50 ? 5000 / quality : quality > 100 ? 0 : 200 - quality * 2;
    j->strips = 0; j->w = w; j->h = h; j->half = half; j->fd = fd; j->out = out; j->cap = cap; j->n = j->total = j->bad = 0;
    for (int t = 0; t < 2; t++) { codes(DC_N[t], DC_V, dcCode[t]); codes(AC_N[t], AC_V[t], acCode[t]);
        for (int i = 0; i < 64; i++) { int v = (QUANT[t][i] * s + 50) / 100; v = v < 1 ? 1 : v > 255 ? 255 : v; q[t][i] = v; j->rec[t][i] = (65536 + 4 * v) / (8 * v); } }      /* the transform gives 8 times the value */
    static const u8 head[20] = { 0xff, 0xd8, 0xff, 0xe0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1, 0, 1, 0, 0 };
    for (int i = 0; i < 20; i++) byte(j, head[i]);
    for (int t = 0; t < 2; t++) { word(j, 0xffdb); word(j, 67); byte(j, t); for (int i = 0; i < 64; i++) byte(j, q[t][ZIG[i]]); }
    word(j, 0xffc0); word(j, 17); byte(j, 8); word(j, h); word(j, w); byte(j, 3);
    for (int c = 0; c < 3; c++) { byte(j, c + 1); byte(j, c || !half ? 0x11 : 0x22); byte(j, c > 0); }
    for (int t = 0; t < 2; t++) { word(j, 0xffc4); word(j, 31); byte(j, t); for (int i = 0; i < 16; i++) byte(j, DC_N[t][i]); for (int i = 0; i < 12; i++) byte(j, DC_V[i]);
        word(j, 0xffc4); word(j, 181); byte(j, 16 + t); for (int i = 0; i < 16; i++) byte(j, AC_N[t][i]); for (int i = 0; i < 162; i++) byte(j, AC_V[t][i]); }
    int m = half ? 16 : 8; word(j, 0xffdd); word(j, 4); word(j, (w + m - 1) / m);
    word(j, 0xffda); word(j, 12); byte(j, 3); for (int c = 0; c < 3; c++) { byte(j, c + 1); byte(j, c ? 0x11 : 0); } byte(j, 0); byte(j, 63); byte(j, 0);
}

/* Loeffler, Ligtenberg and Moschytz: 8 values, 11 multiplications and one more for the scale. First along the rows (2 bits kept), then the columns */
static inline void line8(int *d, int s, int last) {
    int a0 = d[0] + d[7 * s], a7 = d[0] - d[7 * s], a1 = d[s] + d[6 * s], a6 = d[s] - d[6 * s], a2 = d[2 * s] + d[5 * s], a5 = d[2 * s] - d[5 * s], a3 = d[3 * s] + d[4 * s], a4 = d[3 * s] - d[4 * s];
    int b0 = a0 + a3, b3 = a0 - a3, b1 = a1 + a2, b2 = a1 - a2, sh = last ? 15 : 11, r = 1 << (sh - 1), z;
    if (last) { d[0] = (b0 + b1 + 2) >> 2; d[4 * s] = (b0 - b1 + 2) >> 2; } else { d[0] = (b0 + b1) * 4; d[4 * s] = (b0 - b1) * 4; }
    z = (b2 + b3) * 4433 + r; d[2 * s] = (z + b3 * 6270) >> sh; d[6 * s] = (z - b2 * 15137) >> sh;
    int z1 = (a4 + a7) * -7373, z2 = (a5 + a6) * -20995, z3 = a4 + a6, z4 = a5 + a7, z5 = (z3 + z4) * 9633;
    z3 = z3 * -16069 + z5; z4 = z4 * -3196 + z5;
    d[7 * s] = (a4 * 2446 + z1 + z3 + r) >> sh; d[5 * s] = (a5 * 16819 + z2 + z4 + r) >> sh; d[3 * s] = (a6 * 25172 + z2 + z3 + r) >> sh; d[s] = (a7 * 12299 + z1 + z4 + r) >> sh;
}
static inline int length(u32 v) { return v ? 32 - __builtin_clz(v) : 0; }
static void block(Strip *j, int *d, int c) {
    int t = c > 0; const u32 *rec = j->j->rec[t], *ac = acCode[t];
    for (int i = 0; i < 64; i += 8) line8(d + i, 1, 0);
    for (int i = 0; i < 8; i++) line8(d + i, 8, 1);
    for (int i = 0; i < 64; i++) { int v = d[i]; d[i] = v < 0 ? -(int)(((u32)-v * rec[i] + 32768) >> 16) : (int)(((u32)v * rec[i] + 32768) >> 16); }
    int v = d[0] - j->dc[c], n = length(v < 0 ? -v : v); j->dc[c] = d[0];
    put(j, dcCode[t][n] >> 5, dcCode[t][n] & 31); if (n) put(j, v < 0 ? v + (1 << n) - 1 : v, n);
    int run = 0;
    for (int k = 1; k < 64; k++) { v = d[ZIG[k]]; if (!v) { run++; continue; }
        for (; run > 15; run -= 16) put(j, ac[0xf0] >> 5, ac[0xf0] & 31);
        n = length(v < 0 ? -v : v); u32 s = ac[run << 4 | n]; put(j, s >> 5, s & 31); put(j, v < 0 ? v + (1 << n) - 1 : v, n); run = 0; }
    if (run) put(j, ac[0] >> 5, ac[0] & 31);
}
int jpeg_strip(const Jpeg *j, const u32 *px, int stride, int rows, u8 *out, int cap) {
    int m = j->half ? 16 : 8, d[6][64]; Strip s = { j, out, cap, 0, 0, 0, 0, { 0, 0, 0 } };
    for (int x = 0; x < j->w; x += m) {
        int cb4[64], cr4[64]; if (j->half) for (int i = 0; i < 64; i++) cb4[i] = cr4[i] = 0;
        for (int y = 0; y < m; y++) { const u32 *p = px + (y < rows ? y : rows - 1) * stride;
            for (int i = 0; i < m; i++) { u32 v = p[x + i < j->w ? x + i : j->w - 1]; int r = (v >> 16) & 255, g = (v >> 8) & 255, b = v & 255;
                int Y = ((r * 19595 + g * 38470 + b * 7471 + 32768) >> 16) - 128, cb = r * -11059 - g * 21709 + b * 32768, cr = r * 32768 - g * 27439 - b * 5329;
                if (j->half) { int k = (y >> 1) * 8 + (i >> 1); d[(y >> 3) * 2 + (i >> 3)][(y & 7) * 8 + (i & 7)] = Y; cb4[k] += cb; cr4[k] += cr; }
                else { int k = y * 8 + i; d[0][k] = Y; d[1][k] = (cb + 32767) >> 16; d[2][k] = (cr + 32767) >> 16; } } }
        if (j->half) { for (int i = 0; i < 64; i++) { d[4][i] = (cb4[i] + 131070) >> 18; d[5][i] = (cr4[i] + 131070) >> 18; }
            for (int i = 0; i < 4; i++) block(&s, d[i], 0);
            block(&s, d[4], 1); block(&s, d[5], 2);
        } else for (int c = 0; c < 3; c++) block(&s, d[c], c);
    }
    if (s.nbits) put(&s, (1 << (8 - s.nbits)) - 1, 8 - s.nbits);
    return s.bad ? -1 : s.n;
}
void jpeg_add(Jpeg *j, const u8 *b, int n, int last) {
    if (n < 0 || (j->fd < 0 && n > j->cap - j->n)) { j->bad = 1; return; }
    if (j->fd >= 0) { flush(j); out(j, b, n); } else { memcpy(j->out + j->n, b, n); j->n += n; }
    j->total += n;
    if (!last) word(j, 0xffd0 + (j->strips++ & 7));
}
int jpeg_end(Jpeg *j) { word(j, 0xffd9); if (j->fd >= 0) flush(j); return j->bad ? -1 : j->total; }
