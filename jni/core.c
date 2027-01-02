#include "core.h"
#include "jpeg.h"
#include "unjpeg.h"
#include "threads.h"
#include <stddef.h>

/* the only libc entry points used; all exist in Android 2.3's bionic */
extern void *malloc(size_t); extern void free(void *);
extern void *memset(void *, int, size_t); extern void *memcpy(void *, const void *, size_t);
extern int open(const char *, int, ...); extern int close(int);
extern int read(int, void *, size_t); extern int write(int, const void *, size_t);
extern long lseek(int, long, int);
#define O_RD 0
#define O_WRCT (1 | 0100 | 01000)

typedef uint8_t u8; typedef uint16_t u16; typedef uint32_t u32; typedef int64_t s64; typedef uint64_t u64;

#define MAXSTAR 80
#define CELL 64
#define MAXCX 48                                      /* an α7S at 2x2 has 34 by 22 of them */
#define MAXCY 32
#ifndef MAXFRAMES
#define MAXFRAMES 4096
#endif

typedef struct { float x, y; int flux, peak, qx, qy; } Star;      /* q: in eighths */
typedef struct { float a, b, tx, ty; } Xf;           /* ref -> frame */

static struct {
    int bin, w, h, rw, rh;
    int loose;                                        /* this stack began without stars: it is not aligned */
    int live, liveN, scale;                           /* the frames are live-view pictures; how many are in cur; pixels of the source per pixel */
    u16 *cur[3]; u32 *px; u16 *cnt; u16 *dark[3];     /* px: the means, see below */
    int nframes, total, lastN, nrej, hot,             /* nframes: weight of the stack, halved when full; total: pictures in it */
        darkOn, darkN, darkRun;                       /* darkRun: the frames are darks */
    Star star[MAXSTAR]; int nstar;
    Star ref[MAXSTAR]; int nref;
    Xf last; int haveLast; int matched, fwhm10;
    int bg[3], refbg[3], sigma[3];                    /* sigma in 1/16 units */
    u16 mesh[3][MAXCY][MAXCX]; int cx, cy;
    int tRead, tDecode; int black4; int wbR, wbB;                                     /* Q8, relative to G */
    int inv[MAXFRAMES + 2];                           /* 2^32 / n */
    u16 lut1[4096], lut2[4096]; u8 pre1[4096], pre2[4096]; u16 level[1024], along[1024]; int levels;      /* to the stretched value, 0..4080; to the histogram; the sliders */
    int spread, tBg, tStars, tMatch, tAdd, tMesh, tMap, tDraw;
    int sigma1, quiet10;                              /* noise of the first frame, as sigma[1]; see noise_step */
    int hist[LS_HISTS][LS_BINS]; int drawn, shown;            /* the stack has not changed since it was drawn; it has been drawn */
    int even, corner10;                               /* ls_vignette */
} S;

#define FULL 65200                /* from here on a pixel counts as burnt out */
static u8 *iobuf; static int iocap;                   /* raw rows as they are in the file */
static u16 *curve;                /* 14-bit tone curve [4096] */
static u16 *tone;                 /* the same for the 11-bit codes in the file, with room for overshoot [4096] */
static u16 *toneCut[2];           /* and for red and blue beside burnt-out green */
static u16 over[256];             /* 2^22 / (256 + i), see ratio() */
static u16 *fbuf; static int fbufN;                   /* ls_focus: brightness, the last pictures blended */

/* what makes the frames even: nodes every NODE pixels of the sensor both ways, three planes of them, 4096 times what the brightness there is multiplied by */
#define NODE 16
#define MOSTGAIN 8
static struct { u16 *g; int w, h, rw, rh, kind; } FL;      /* kind: I_FLAT */

/* what each of the crew has for itself */
#define MAXW (CELL * MAXCX)
#define RING 8                                        /* rows of the picture in hand when it is drawn */
typedef struct {
    u16 *line; u32 *acc[3]; u16 cand[1024]; int ncand;                   /* a raw row, decoded; sums of blocks; where to look for hot pixels */
    u16 rows[3][RING][MAXW]; int have[RING], chroma[2][MAXW / 4][3], tint[MAXW / 4][3], even[3][MAXW / 2 + 2], lastLy[2], lastV, lastSy, top3, hist[LS_HISTS][LS_BINS]; u32 rc[3][MAXCX + 1];
    u32 *strip;
} Hand;
static Hand hand[CREW]; static int linecap;

/* ---------------------------------------------------------------- helpers */
static float fsqrt_(float x) { if (x <= 0) return 0; union { float f; u32 i; } u; u.f = x;
    u.i = 0x1fbd1df5 + (u.i >> 1); float y = u.f; y = .5f * (y + x / y); y = .5f * (y + x / y); return y; }
static float fabs_(float x) { return x < 0 ? -x : x; }
static int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }
/* two 16-bit values at a time: the processor has instructions for that which are neither VFP nor NEON */
#if defined(__ARM_FEATURE_SIMD32) && defined(__ARM_FEATURE_SAT)
#include <arm_acle.h>
static inline int cut16(int v) { return (int)__usat(v, 16); }                      /* to 0..65535 */
static inline u32 mean2(u32 a, u32 b) { return __uhadd16(a, b); }
static inline u32 burnt2(u32 a, u32 other) { u32 r;      /* a where that is burnt out: where the sum carries */
    __asm__("uadd16 %0, %1, %2\n\tsel %0, %1, %3" : "=&r"(r) : "r"(a), "r"((65536 - FULL) * 0x10001u), "r"(other) : "cc"); return r; }
#else
static inline int cut16(int v) { return v < 0 ? 0 : v > 65535 ? 65535 : v; }
static inline u32 mean2(u32 a, u32 b) { return (a & b) + (((a ^ b) & 0xfffefffeu) >> 1); }
static inline u32 burnt2(u32 a, u32 other) { u32 m = ((a & 0xffff) >= FULL ? 0xffff : 0) | (a >> 16 >= FULL ? 0xffff0000u : 0); return (a & m) | (other & ~m); }
#endif

static int kth(u16 *a, int n, int k) {            /* quickselect */
    int l = 0, r = n - 1;
    while (l < r) { u16 p = a[(l + r) >> 1]; int i = l, j = r;
        while (i <= j) { while (a[i] < p) i++; while (a[j] > p) j--;
            if (i <= j) { u16 t = a[i]; a[i] = a[j]; a[j] = t; i++; j--; } }
        if (k <= j) r = j; else if (k >= i) l = i; else break; }
    return a[k];
}
static int read_full(int fd, void *b, int n) { u8 *p = b; int got = 0;
    while (got < n) { int r = read(fd, p + got, n - got); if (r <= 0) break; got += r; } return got; }
static int write_full(int fd, const void *b, int n) { const u8 *p = b; int put = 0;
    while (put < n) { int r = write(fd, p + put, n - put); if (r <= 0) return -1; put += r; } return put; }

/* ---------------------------------------------------------------- the stack */
/* A pixel of it is the mean of each colour in sixteenths, 20 bits, three of them in two words, and how many pictures are in it: less
 * than half of what sums would take, in one place instead of three, and nothing has to be divided to look at it. What a step
 * of the mean loses is rounded by chance, up as often as down, so a stack of thousands still gets better. */
#define M0(p) ((p)[0] & 0xfffff)
#define M1(p) ((p)[0] >> 20 | (p)[1] >> 20 << 12)
#define M2(p) ((p)[1] & 0xfffff)
static inline void pack(u32 *p, u32 a, u32 b, u32 c) { p[0] = a | b << 20; p[1] = c | b >> 12 << 20; }
static inline u32 toward(u32 mean, int v, int inv, u32 chance) { return mean + (int)(((s64)((v << 4) - (int)mean) * inv + chance) >> 32); }
static inline u32 dice(u32 r) { return r * 1664525u + 1013904223u; }
static int stack_px(int c, int i) { const u32 *p = S.px + 2 * i; return (int)((c == 0 ? M0(p) : c == 1 ? M1(p) : M2(p)) + 8) >> 4; }

/* ---------------------------------------------------------------- memory */
/* Large pieces all begin at the same place of a 4 KB page, and rows of ten of them would then fight for the same lines of the small
 * cache: so each gets a place of its own */
static void *whole[8];
static void *grab(int k, int bytes, int place) { char *p = whole[k] = malloc(bytes + 2 * 8192); return p ? (void *)((((unsigned long)p + 8191) & ~8191ul) + place) : 0; }
static void free_lines(void) { for (int k = 0; k < CREW; k++) { free(hand[k].line); hand[k].line = 0; } linecap = 0; }
static int get_lines(int full) {                      /* full: pixels in a whole raw row, margins included */
    if (linecap >= full + 64) return LS_OK;
    free_lines(); for (int k = 0; k < CREW; k++) if (!(hand[k].line = malloc((full + 64) * 2))) { free_lines(); return LS_E_MEM; }
    linecap = full + 64; return LS_OK;
}
static void free_planes(void) {
    for (int k = 0; k < 8; k++) { free(whole[k]); whole[k] = 0; }
    for (int c = 0; c < 3; c++) { S.cur[c] = 0; free(S.dark[c]); S.dark[c] = 0; for (int k = 0; k < CREW; k++) hand[k].acc[c] = 0; }
    S.px = 0; S.cnt = 0; free_lines(); free(iobuf); iobuf = 0; iocap = 0; S.w = S.h = 0; S.darkOn = S.darkN = 0;
}
static void build_places(void);
int ls_init(int bin) {
    ls_free(); memset(&S, 0, sizeof S); S.bin = bin == 8 || bin == 2 ? bin : 4; S.wbR = 589; S.wbB = 410;
    curve = malloc(4096 * 2); tone = malloc(4096 * 6); if (!curve || !tone) return LS_E_MEM;
    toneCut[0] = tone + 4096; toneCut[1] = tone + 8192; build_places(); for (int i = 0; i < 256; i++) over[i] = (1 << 22) / (256 + i);
    for (u32 n = 2; n <= MAXFRAMES + 1; n++) S.inv[n] = n == 2 ? 0x7fffffff : (int)(0xffffffffu / n);
    return LS_OK;
}
static u16 *chr; static int chrN;
void ls_free(void) { free_planes(); unjpeg_free(); ls_flat_clear(); free(chr); chr = 0; chrN = 0; free(curve); curve = 0; free(tone); tone = 0; free(fbuf); fbuf = 0; fbufN = 0; }
static int alloc_planes(int rw, int rh, int full, int scale) {
    int w = rw / scale, h = rh / scale, n = w * h;
    if (S.w == w && S.h == h && S.rw == rw) return get_lines(full);
    if (S.w && (S.nframes || S.darkOn || S.darkN)) return LS_E_SIZE;
    free_planes();
    if (w < 64 || h < 64 || w > MAXW || h > CELL * MAXCY) return LS_E_FORMAT;
    for (int c = 0; c < 3; c++) S.cur[c] = grab(c, n * 2, c * 2720);
    S.px = grab(3, n * 8, 1360); S.cnt = grab(4, n * 2, 4064); u32 *a = grab(5, CREW * 3 * w * 4, 0);
    if (!S.cur[0] || !S.cur[1] || !S.cur[2] || !S.px || !S.cnt || !a || get_lines(full)) { free_planes(); return LS_E_MEM; }
    for (int k = 0; k < CREW; k++) for (int c = 0; c < 3; c++) hand[k].acc[c] = a + (k * 3 + c) * w;
    S.w = w; S.h = h; S.rw = rw; S.rh = rh; S.scale = scale; int run = S.darkRun; ls_reset(); S.darkRun = run; return LS_OK;
}
/* nothing is read from the stack before the first frame is in it, which writes all of it */
void ls_reset(void) { S.drawn = S.shown = 0; if (FL.kind == 2) ls_flat_clear(); S.darkRun = 0; S.nframes = S.total = S.liveN = S.nrej = S.nref = S.haveLast = S.matched = S.darkN = S.sigma1 = S.quiet10 = 0; }

/* ---------------------------------------------------------------- ARW */
typedef struct { int w, h, comp, bps; u32 off, len; int black; int cx, cy, cw, ch; int phase; int wb[4]; u16 tc[4]; int haveTc; } Raw;
static u32 g2(const u8 *p) { return p[0] | p[1] << 8; }
static u32 g4(const u8 *p) { return p[0] | p[1] << 8 | p[2] << 16 | (u32)p[3] << 24; }
static int pread_(int fd, u32 off, void *b, int n) { if (lseek(fd, (long)off, 0) < 0) return -1; return read_full(fd, b, n); }
static u8 win[8192]; static u32 winAt; static int winN;
static int hread(int fd, u32 off, void *b, int n) {       /* header reads go through a window: every read is a round trip to the card */
    if (off < winAt || off + n > winAt + winN) { winAt = off; winN = pread_(fd, off, win, sizeof win); if (winN < n) { int got = winN; winN = 0; return got; } }
    memcpy(b, win + (off - winAt), n); return n; }

static void parse_ifd(int fd, u32 off, Raw *best, u32 *subs, int *nsubs, u32 *next) {
    u8 hd[2], e[12], v[64]; Raw r; memset(&r, 0, sizeof r); r.black = -1; r.phase = 0;
    *next = 0;
    if (hread(fd, off, hd, 2) != 2) return;
    int n = g2(hd); if (n > 256) return;
    for (int i = 0; i < n; i++) {
        if (hread(fd, off + 2 + i * 12, e, 12) != 12) return;
        u32 tag = g2(e), type = g2(e + 2), cnt = g4(e + 4), val;
        int sz = type == 3 || type == 8 ? 2 : type == 4 || type == 9 ? 4 : 1;
        if (cnt > 100000) continue;
        const u8 *p = e + 8; int bytes = sz * (int)cnt;
        if (bytes > 4) { if (bytes > 64) bytes = 64; if (hread(fd, g4(e + 8), v, bytes) != bytes) continue; p = v; }
        val = sz == 2 ? g2(p) : sz == 4 ? g4(p) : p[0];
        switch (tag) {
        case 256: r.w = val; break;      case 257: r.h = val; break;
        case 258: r.bps = val; break;    case 259: r.comp = val; break;
        case 273: r.off = val; break;    case 279: r.len = val; break;
        case 330: for (u32 k = 0; k < cnt && k < 8 && *nsubs < 8; k++) subs[(*nsubs)++] = g4(p + 4 * k); break;
        case 33422: r.phase = p[0] == 0 ? 0 : p[1] == 0 ? 1 : p[2] == 0 ? 2 : 3; break;   /* where R sits */
        case 0x7010: if (cnt >= 4 && sz == 2) { for (int k = 0; k < 4; k++) r.tc[k] = g2(p + 2 * k); r.haveTc = 1; } break;
        case 0x7310: if (sz == 2) r.black = val; break;
        case 0x7313: if (cnt >= 4 && sz == 2) for (int k = 0; k < 4; k++) r.wb[k] = g2(p + 2 * k); break;
        case 0x74c7: if (cnt >= 2 && sz == 4) { r.cx = g4(p); r.cy = g4(p + 4); } break;
        case 0x74c8: if (cnt >= 2 && sz == 4) { r.cw = g4(p); r.ch = g4(p + 4); } break;
        }
    }
    u8 nx[4]; if (hread(fd, off + 2 + n * 12, nx, 4) == 4) *next = g4(nx);
    if (r.off && r.w > 1000 && r.h > 1000 && (r.comp == 32767 || (r.comp == 1 && r.bps >= 12)) && r.w > best->w) {
        if (r.bps == 16 || r.bps == 14 || r.bps == 12 || r.bps == 8) *best = r;
    }
}
static int parse_arw(int fd, Raw *r) {
    u8 h[8]; u32 q[8], next; int nq = 0; memset(r, 0, sizeof *r);
    winN = 0; if (hread(fd, 0, h, 8) != 8) return LS_E_SHORT;
    if (h[0] != 'I' || h[1] != 'I' || g2(h + 2) != 42) return LS_E_FORMAT;
    u32 off = g4(h + 4); int guard = 0;
    while (off && guard++ < 4) { parse_ifd(fd, off, r, q, &nq, &next); off = next; }
    for (int i = 0; i < nq; i++) parse_ifd(fd, q[i], r, q, &nq, &next);
    if (!r->w) return LS_E_FORMAT;
    if (r->black < 0 || r->black > 2000) r->black = 512;
    return LS_OK;
}
static void build_curve(const Raw *r) {                 /* index: 12-bit, value: 14-bit */
    int k[6] = { 0, 0, 0, 0, 0, 4095 };
    if (r->haveTc) for (int i = 0; i < 4; i++) k[i + 1] = (r->tc[i] >> 2) & 0xfff;
    else { k[1] = 2000; k[2] = 2600; k[3] = 3100; k[4] = 3600; }
    int v = 0; curve[0] = 0;
    for (int i = 0; i < 5; i++) for (int j = k[i] + 1; j <= k[i + 1]; j++) { v += 1 << i; curve[j] = v > 16383 ? 16383 : v; }
    for (int i = 0; i < 4096; i++) tone[i] = curve[(i > 2047 ? 2047 : i) << 1];
    /* Green burns out first. Where it does, red and blue that go on rising would turn the edge of a bright star pink once pixels are
     * summed: so they stop there at what is as white as the green */
    for (int c = 0; c < 2; c++) { int lim = r->black + (16383 - r->black) * 256 / (c ? S.wbB : S.wbR); for (int i = 0; i < 4096; i++) toneCut[c][i] = tone[i] > lim ? lim : tone[i]; }
}
/* Sony cRAW: 16 bytes hold 16 same-parity pixels of a 32-pixel group: an 11-bit maximum and minimum, their places,
 * and 14 differences of 7 bits. Columns of block maxima that stand out are noted for the hot-pixel test. */
static u8 place[256][16];         /* for each pair of places (maximum, minimum << 4): where the differences go, the minimum, the maximum; in bytes of a row */
static void build_places(void) {
    for (int q = 0; q < 256; q++) { int hi = q & 15, lo = q >> 4, n = 0; if (lo == hi) lo = hi == 15 ? 14 : 15;
        for (int i = 0; i < 16; i++) if (i != hi && i != lo) place[q][n++] = i * 4;
        place[q][14] = lo * 4; place[q][15] = hi * 4; } }
/* cut0, cut1: what to read the pixels of each parity with when the ones between them burn out */
static void decode_craw(Hand *H, const u32 *src, int width, int thr, const u16 *cut0, const u16 *cut1) {
    u8 *out = (u8 *)H->line; u16 *cand = H->cand; int groups = width >> 5, ncand = 0;
    for (int g = 0; g < groups; g++, out += 64)
        for (int par = 0; par < 2; par++, src += 4) {
            u32 a = src[0], b = src[1], c = src[2], d = src[3]; int mx = a & 0x7ff, mn = (a >> 11) & 0x7ff, sh = 0, rg = mx - mn;
            const u16 *T = tone; if (T[(par ? src[-4] : src[4]) & 0x7ff] >= 16200) T = par ? cut1 : cut0;
            while (sh < 4 && (0x80 << sh) <= rg) sh++;
            const u16 *M = T + mn; const u8 *at = place[(a >> 22) & 255]; u8 *o = out + par * 2;
#define PUT(i, v) *(u16 *)(o + at[i]) = M[((v) & 127) << sh];
            PUT(0, a >> 30 | b << 2) PUT(1, b >> 5) PUT(2, b >> 12) PUT(3, b >> 19) PUT(4, b >> 26 | c << 6) PUT(5, c >> 1) PUT(6, c >> 8)
            PUT(7, c >> 15) PUT(8, c >> 22) PUT(9, c >> 29 | d << 3) PUT(10, d >> 4) PUT(11, d >> 11) PUT(12, d >> 18) PUT(13, d >> 25)
            int top = T[mx], low = T[mn]; *(u16 *)(o + at[14]) = low; *(u16 *)(o + at[15]) = top;
            if (top - low > thr && ncand < 1024) cand[ncand++] = g * 32 + (at[15] >> 1) + par;
        }
    H->ncand = ncand;
}
/* isolated hits: one pixel far above all its neighbours in the row */
static int hot_px(u16 *L, int x, int thr) {
    int p = L[x]; if (p <= L[x - 2] + thr || p <= L[x + 2] + thr) return 0;
    int base = (L[x - 2] + L[x + 2]) >> 1, e = (p - base) >> 3;
    if (L[x - 1] - L[x - 3] >= e || L[x + 1] - L[x + 3] >= e) return 0;
    L[x] = base; return 1;
}

/* The red pixels of a block have their middle half a pixel of the sensor to one side of the block's, the blue ones to the other.
 * Small stars show that as a red and a blue edge, and a sky full of them as colour noise that no stacking removes. So both are
 * read between two blocks, where the middle is: odd = 0 when theirs is before the block's, 1 when after. Along the rows while they
 * are made, then down the columns. */
static inline u32 between(u32 a, u32 b) {             /* 3a + b, 7a + b or 15a + b, divided, of two pixels; what is burnt out stays so */
    u32 v = mean2(a, mean2(a, b)); if (S.bin > 2) v = mean2(a, v);
    if (S.bin > 4) v = mean2(a, v);
    return burnt2(a, v); }
static void centre_row(u16 *q, int w, int odd) {      /* w is even, and q at a whole word */
    u32 *p = (u32 *)q; int n = w >> 1;
    if (!odd) { for (int i = 0; i < n - 1; i++) p[i] = between(p[i], p[i] >> 16 | p[i + 1] << 16); p[n - 1] = between(p[n - 1], p[n - 1] >> 16 | (p[n - 1] & 0xffff0000u)); }
    else { for (int i = n - 1; i > 0; i--) p[i] = between(p[i], p[i] << 16 | p[i - 1] >> 16); p[0] = between(p[0], p[0] << 16 | (p[0] & 0xffff)); }
}
#define STRIPE 128
static void centre_job(void *arg, int i, int who) {
    int w = S.w, h = S.h, c = i & 1 ? 2 : 0, odd = *(int *)arg ^ (i & 1), a = (i >> 1) * STRIPE, n = (w - a < STRIPE ? w - a : STRIPE) >> 1, next = w >> 1;
    if (!odd) for (int y = 0; y < h - 1; y++) { u32 *q = (u32 *)(S.cur[c] + y * w + a); for (int x = 0; x < n; x++) q[x] = between(q[x], q[x + next]); }
    else for (int y = h - 1; y > 0; y--) { u32 *q = (u32 *)(S.cur[c] + y * w + a); for (int x = 0; x < n; x++) q[x] = between(q[x], q[x - next]); }
}

/* row y of the frame in hand made even */
static void even_row(Hand *H, int y) {
    int w = S.w, B = S.scale, per = NODE / B, last = FL.w - 1, at = ((2 * y + 1) * B << 7) / NODE, j = at >> 8, f = at & 255; if (j > FL.h - 2) { j = FL.h - 2; f = 255; }
    for (int c = 0; c < 3; c++) {
        const u16 *a = FL.g + (c * FL.h + j) * FL.w, *b = a + FL.w; int *e = H->even[c]; u16 *o = S.cur[c] + y * w; for (int i = 0; i <= last; i++) e[i] = a[i] * (256 - f) + b[i] * f;
        for (int i = 0, x = 0; x < w; i++) { int k = i < last ? i : last, n = k < last ? k + 1 : last, d = (e[n] - e[k]) / per, g = e[k] + d / 2; for (int q = x + per < w ? x + per : w; x < q; x++, g += d) {
                int v = o[x]; if (v < FULL) o[x] = cut16(PED + ((v - PED) * (g >> 8) >> 12)); } } }
}
static void even_job(void *arg, int i, int who) { int b = (i + 1) * 16 < S.h ? (i + 1) * 16 : S.h; for (int y = i * 16; y < b; y++) even_row(hand + who, y); }

/* One of the crew reads the next piece of the file while the others turn the one before into rows of the picture */
#define PIECE 64                                      /* raw rows */
static struct { int fd, craw, width, stride, x0, y0, rx, ry, rows, thr, black4, hot, bad, tRead; u32 off; u8 *buf, *ahead; int y, n, nextN; } L;
static void read_rows(int y, int n, u8 *to) {         /* what n rows of the picture from y on are made of; fast: the upper half of each block */
    int t = ls_ms(), whole_ = L.rows == S.bin, bytes = L.rows * L.stride * (whole_ ? n : 1);
    for (int k = 0; k < (whole_ ? 1 : n); k++, to += bytes) if (pread_(L.fd, L.off + (u32)(L.y0 + (y + k) * S.bin) * L.stride, to, bytes) != bytes) { L.bad = 1; break; }
    L.tRead += ls_ms() - t;
}
static void load_job(void *arg, int i, int who) {
    if (!i) { if (L.nextN) read_rows(L.y + L.n, L.nextN, L.ahead); return; }
    Hand *H = hand + who; int B = S.bin, w = S.w, W = S.rw, j = i - 1, y = L.y + j, rx = L.rx, hot = 0, thr = L.thr;
    u32 *pa = H->acc[0], *pb = H->acc[2], *g = H->acc[1];      /* bin 4: two 16-bit sums to a word, red rows in pa, blue in pb */
    u16 *o0 = S.cur[0] + y * w, *o1 = S.cur[1] + y * w, *o2 = S.cur[2] + y * w; int dark = S.darkOn && S.dark[0], less = L.black4 - PED, quick = B == 2 && !dark;
    if (!quick) { memset(pa, 0, w * 4); memset(pb, 0, w * 4); memset(g, 0, w * 4); }
    for (int k = 0; k < L.rows; k++) {
        const u8 *src = L.buf + (j * L.rows + k) * L.stride; u16 *Q = H->line + L.x0; int yr = (k & 1) == L.ry;           /* row holding red */
        if (L.craw) { const u16 *cut = toneCut[yr ? 0 : 1]; int even = (yr ? rx : rx ^ 1) == (L.x0 & 1); decode_craw(H, (const u32 *)src, L.width, thr, even ? cut : tone, even ? tone : cut);
            for (int q = 0; q < H->ncand; q++) { int x = H->cand[q] - L.x0; if (x >= 4 && x < W - 4) hot += hot_px(Q, x, thr); }
        } else {
            const u16 *q = (const u16 *)src; for (int x = 0; x < L.width; x++) H->line[x] = q[x] & 0x3fff;
            for (int x = 4; x < W - 4; x++) hot += hot_px(Q, x, thr);
        }
        if (B == 4) { u32 *o = yr ? pa : pb; const u32 *q = (const u32 *)Q;       /* at most 4 samples of 14 bits in each half */
            for (int x = 0; x < w; x++, q += 2) o[x] += q[0] + q[1];
            continue; }
        const u16 *q = Q; int off = yr ? rx : rx ^ 1; u32 *side = yr ? pa : pb;
        if (quick) { u16 *o = yr ? o0 : o2; const u16 *e = q + (off ^ 1); q += off;
            if (!k) for (int x = 0; x < w; x++) { o[x] = cut16((q[2 * x] << 2) - less); g[x] = e[2 * x]; }
            else for (int x = 0; x < w; x++) { o[x] = cut16((q[2 * x] << 2) - less); o1[x] = cut16((int)((g[x] + e[2 * x]) << 1) - less); }
            continue; }
        if (B == 2) { for (int x = 0; x < w; x++, q += 2) { side[x] = (u32)q[off] << 4; g[x] += (u32)q[off ^ 1] << 4; } continue; }      /* to the sums of 8x8 */
        for (int x = 0; x < w; x++) { u32 s = 0, t = 0;
            for (int j = 0; j < B; j += 2) { s += q[j + off]; t += q[j + (off ^ 1)]; }
            side[x] += s; g[x] += t; q += B; }
    }
    if (B == 4) { int ra = rx * 16, ga = 16 - ra;              /* red on column rx: red rows are R G, blue rows G B, or swapped */
        for (int x = 0; x < w; x++) { u32 a = pa[x], b = pb[x]; pa[x] = (a >> ra) & 0xffff; g[x] = ((a >> ga) & 0xffff) + ((b >> ra) & 0xffff); pb[x] = (b >> ga) & 0xffff; } }
    for (int c = 0; c < 3 && !quick; c++) { u16 *o = c == 0 ? o0 : c == 1 ? o1 : o2; const u32 *a = H->acc[c]; int up = L.rows < B, sh = (B == 4 ? 0 : 2) + (c == 1);
        if (dark) { const u16 *d = S.dark[c] + y * w; for (int x = 0; x < w; x++) o[x] = cut16((int)((a[x] << up) >> sh) - d[x] + PED); }
        else for (int x = 0; x < w; x++) o[x] = cut16((int)((a[x] << up) >> sh) - less); }
    if (FL.kind && !S.darkRun) even_row(H, y);
    if (!S.darkRun) { centre_row(o0, w, rx); centre_row(o2, w, rx ^ 1); }
    __atomic_fetch_add(&L.hot, hot, __ATOMIC_RELAXED);
}

int ls_load(const char *path, int fast) {
    Raw r; ls_phase = "open"; int fd = open(path, O_RD); if (fd < 0) return LS_E_OPEN;
    ls_phase = "header";
    int rc = parse_arw(fd, &r); if (rc) { close(fd); return rc; }
    int craw = r.comp == 32767 && r.bps == 8, stride;
    if (!craw && r.comp == 32767) craw = 1;
    stride = craw ? r.w : r.w * 2; if (craw && (r.w & 31)) { close(fd); return LS_E_FORMAT; }
    long end = lseek(fd, 0, 2);
    if (end < (long)(r.off + (u32)stride * r.h)) { close(fd); return LS_E_SHORT; }
    if (r.w > 12000 || r.h > 9000) { close(fd); return LS_E_FORMAT; }
    if (r.cw < 1000 || r.ch < 600 || r.cx < 0 || r.cy < 0 || r.cx + r.cw > r.w || r.cy + r.ch > r.h) { r.cx = r.cy = 0; r.cw = r.w; r.ch = r.h; }
    int B = S.bin; ls_phase = "memory"; rc = alloc_planes(r.cw / (2 * B) * 2 * B, r.ch / B * B, r.w, B); if (rc) { close(fd); return rc; }
    if (S.live) { S.live = 0; S.wbR = 589; S.wbB = 410; }
    ls_phase = "decode"; S.lastN = 1;
    if (r.wb[1] > 0 && r.wb[0] > r.wb[1] / 2 && r.wb[3] > r.wb[1] / 2) {
        S.wbR = clampi(r.wb[0] * 256 / r.wb[1], 128, 1280); S.wbB = clampi(r.wb[3] * 256 / r.wb[1], 128, 1280); }
    if (FL.kind && (S.rw - FL.rw >= NODE || FL.rw - S.rw >= NODE || S.rh - FL.rh >= NODE || FL.rh - S.rh >= NODE)) ls_flat_clear();      /* of another part of the sensor */
    build_curve(&r);
    int piece = PIECE * stride;
    if (iocap < 2 * piece) { free(iobuf); iobuf = malloc(2 * piece); iocap = iobuf ? 2 * piece : 0; if (!iobuf) { close(fd); return LS_E_MEM; } }

    L.fd = fd; L.craw = craw; L.width = r.w; L.stride = stride; L.off = r.off; L.x0 = r.cx & ~1; L.y0 = r.cy & ~1; L.rx = r.phase & 1; L.ry = r.phase >> 1; L.hot = L.bad = L.tRead = 0;
    L.rows = fast && B > 2 ? B / 2 : B;               /* at 2x2 half of the rows would have no blue */
    L.thr = 600; if (S.sigma[1]) L.thr = clampi(S.sigma[1] * 4 / 16, 256, 3000);      /* hot pixels are well above the noise, that of the previous frame */
    S.black4 = L.black4 = r.black * 4;
    int h = S.h, most = PIECE / B, t0 = ls_ms(); L.buf = iobuf; L.ahead = iobuf + piece; L.y = 0; L.n = h < most ? h : most; read_rows(0, L.n, L.buf);
    while (L.n && !L.bad) {
        int left = h - L.y - L.n; L.nextN = left < most ? left : most;
        par(load_job, 0, 1 + L.n);
        L.y += L.n; L.n = L.nextN; u8 *t = L.buf; L.buf = L.ahead; L.ahead = t;
    }
    close(fd); if (L.bad) return LS_E_SHORT;
    if (!S.darkRun) par(centre_job, &L.ry, (S.w + STRIPE - 1) / STRIPE * 2);
    S.hot = L.hot; S.nstar = 0; S.tRead = L.tRead; S.tDecode = ls_ms() - t0 - L.tRead;
    return LS_OK;
}

/* ---------------------------------------------------------------- live view */
/* 8-bit sRGB -> linear, an eighth of full scale so that eight of them fit into 16 bits; tools/dev/srgb.py */
static const u16 LINEAR8[256] = {
#include "srgb.inc"
};
static struct { const u8 *p; int stride; u32 k; } V;
#define TILE 16                                       /* rows at a time */
static void live_job(void *arg, int i, int who) { int w = S.w, b = (i + 1) * TILE < S.h ? (i + 1) * TILE : S.h;
    for (int y = i * TILE; y < b; y++) { const u8 *p = V.p + y * V.stride; u16 *r = S.cur[0] + y * w, *g = S.cur[1] + y * w, *b_ = S.cur[2] + y * w;
        for (int x = 0; x < w; x++, p += 4) { r[x] += LINEAR8[p[0]] + LIVE_OFF; g[x] += LINEAR8[p[1]] + LIVE_OFF; b_[x] += LINEAR8[p[2]] + LIVE_OFF; } } }
int ls_live_add(const u8 *p, int w, int h) {
    if (S.liveN >= LS_LIVE_MAX) return LS_E_SIZE;
    V.p = p; V.stride = w * 4; w &= ~3; ls_phase = "live";        /* whole 4x4 blocks across */
    int rc = alloc_planes(w, h, w, 1); if (rc) return rc;
    S.live = 1; S.wbR = S.wbB = 256; S.hot = S.tRead = S.tDecode = 0;
    if (!S.liveN++) for (int c = 0; c < 3; c++) memset(S.cur[c], 0, w * h * 2);
    par(live_job, 0, (h + TILE - 1) / TILE); return LS_OK;
}
/* the same from the JPEG, as it comes from the camera: bin 1, or 2 by 2 pixels to one */
int ls_live_jpeg(const u8 *p, int n, int bin) {
    if (S.liveN >= LS_LIVE_MAX) return LS_E_SIZE;
    int w, h; ls_phase = "live"; int rc = unjpeg(p, n, &w, &h); if (rc) return rc == 1 ? LS_E_FORMAT : LS_E_SHORT;
    if (bin != 2) bin = 1;
    w = w / (4 * bin) * 4 * bin; rc = alloc_planes(w / bin, h / bin, w / bin, 1); if (rc) return rc;
    S.live = 1; S.wbR = S.wbB = 256; S.hot = S.tRead = S.tDecode = 0;
    if (!S.liveN++) for (int c = 0; c < 3; c++) memset(S.cur[c], 0, S.w * S.h * 2);
    unjpeg_add(S.cur, bin, w); return LS_OK;
}
static void mean_job(void *arg, int i, int who) { int w = S.w, b = (i + 1) * TILE < S.h ? (i + 1) * TILE : S.h; u32 k = V.k;
    for (int c = 0; c < 3; c++) { u16 *o = S.cur[c]; for (int q = i * TILE * w; q < b * w; q++) { u32 v = ((o[q] * k + 32768) >> 16) + PED - 8 * LIVE_OFF; o[q] = v > 65535 ? 65535 : v; } } }
int ls_live_end(void) {
    int N = S.liveN; if (!N) return LS_E_FORMAT;
    V.k = (8 * 65536) / N; par(mean_job, 0, (S.h + TILE - 1) / TILE); if (FL.kind == 2) par(even_job, 0, (S.h + 15) / 16); else ls_flat_clear();
    S.lastN = N; S.liveN = 0; S.nstar = 0; return LS_OK;
}

/* ---------------------------------------------------------------- background + stars */
static int src_px(int stack, int c, int i) { return stack ? stack_px(c, i) : S.cur[c][i]; }

/* cell medians (low quantile keeps nebula out), global level and noise */
static struct { int stack, every, *bg, *sigma; } G;
static void bg_job(void *arg, int c, int who) {
    static u16 smps[3][1024], devs[3][MAXCX * MAXCY * 16], meds[3][MAXCX * MAXCY]; u16 *smp = smps[c], *dev = devs[c], *med = meds[c];
    int w = S.w, h = S.h, nd = 0, nm = 0, stack = G.stack, every = G.every;
    for (int j = 0; j < S.cy; j++) for (int i = 0; i < S.cx; i++) {
        int xa = i * w / S.cx, xb = (i + 1) * w / S.cx, ya = j * h / S.cy, yb = (j + 1) * h / S.cy, n = 0;
        for (int y = ya + 1; y < yb; y += every) for (int x = xa + 1; x < xb; x += every) {
            int k = y * w + x; if (stack && S.cnt[k] * 2 < S.nframes) continue;
            if (n < 1024) smp[n++] = src_px(stack, c, k); }
        if (n < 20) { S.mesh[c][j][i] = 0; continue; }
        int m = kth(smp, n, n * 2 / 5); S.mesh[c][j][i] = m; med[nm++] = m;
        for (int k = 0; k < 16; k++) { int d = smp[(k * 61) % n] - m; dev[nd++] = d < 0 ? -d : d; }
    }
    if (!nm) { G.bg[c] = PED; G.sigma[c] = 16 * 16; return; }
    G.bg[c] = kth(med, nm, nm / 2); G.sigma[c] = clampi(kth(dev, nd, nd / 2) * 24, 16, 1 << 20);
    for (int j = 0; j < S.cy; j++) for (int i = 0; i < S.cx; i++) if (!S.mesh[c][j][i]) S.mesh[c][j][i] = G.bg[c];
}
static void measure_bg(int stack, int bg[3], int sigma[3], int every) {
    S.cx = (S.w + CELL / 2) / CELL; S.cy = (S.h + CELL / 2) / CELL; if (S.cx < 1) S.cx = 1; if (S.cy < 1) S.cy = 1;
    G.stack = stack; G.every = every; G.bg = bg; G.sigma = sigma; par(bg_job, 0, 3);
}
/* the brightest ones, in order, none within 6 pixels of another */
static int keep(Star *to, int n, Star s) {
    if (n == MAXSTAR && to[n - 1].flux >= s.flux) return n;
    int k; for (k = 0; k < n; k++) { int ax = to[k].qx - s.qx, ay = to[k].qy - s.qy; if (ax * ax + ay * ay < 36 * 64) break; }
    if (k < n) { if (to[k].flux >= s.flux) return n;
        for (; k < n - 1; k++) to[k] = to[k + 1];
        n--; }
    k = n < MAXSTAR ? n++ : n - 1;
    while (k > 0 && to[k - 1].flux < s.flux) { to[k] = to[k - 1]; k--; }
    to[k] = s; return n;
}
#define PARTS 12
static struct { Star s[MAXSTAR]; int n; } part[PARTS];
static void star_job(void *arg, int i, int who) {
    int w = S.w, h = S.h; const u16 *g = S.cur[1]; int sg = S.sigma[1]; part[i].n = 0;
    /* 3x3 sums have 3 sigma of noise per sigma; ask for 7 of those, plus a visible peak */
    int t1 = (sg * 5 / 2) >> 4, t9 = (sg * 21) >> 4; if (t1 < 8) t1 = 8; if (t9 < 60) t9 = 60;
    int edge[MAXCX + 1]; for (int c = 0; c <= S.cx; c++) edge[c] = c * w / S.cx;
    for (int y = 4 + (h - 8) * i / PARTS; y < 4 + (h - 8) * (i + 1) / PARTS; y++) {
        const u16 *p = g + y * w; const u16 *row = S.mesh[1][y * S.cy / h];
        for (int ci = 0; ci < S.cx; ci++) {
            int bg = row[ci], xa = edge[ci], xb = edge[ci + 1], lim = bg + t1;
            if (xa < 4) xa = 4;
            if (xb > w - 4) xb = w - 4;
            for (int x = xa; x < xb; x++) {
                int v = p[x]; if (v < lim) continue;
                if (v < p[x - 1] || v <= p[x + 1] || v < p[x - w] || v <= p[x + w] ||
                    v < p[x - w - 1] || v < p[x - w + 1] || v <= p[x + w - 1] || v <= p[x + w + 1]) continue;
                int s9 = p[x-w-1] + p[x-w] + p[x-w+1] + p[x-1] + v + p[x+1] + p[x+w-1] + p[x+w] + p[x+w+1] - 9 * bg;
                if (s9 < t9) continue;
                int sx = 0, sy = 0, st = 0;            /* 7x7 centroid above background */
                for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) {
                    int q = p[x + dy * w + dx] - bg - (t1 >> 1); if (q <= 0) continue;
                    st += q; sx += q * dx; sy += q * dy; }
                if (st <= 0 || (part[i].n == MAXSTAR && part[i].s[MAXSTAR - 1].flux >= st)) continue;
                int hv = bg + (v - bg) / 2, ring = 0;  /* satellite / aircraft trails stay bright out to the box edge */
                for (int d = -3; d <= 3; d++) { ring += p[x + d - 3 * w] > hv; ring += p[x + d + 3 * w] > hv;
                    if (d > -3 && d < 3) { ring += p[x - 3 + d * w] > hv; ring += p[x + 3 + d * w] > hv; } }
                if (ring >= 2) continue;
                Star s; s.x = x + (float)sx / st; s.y = y + (float)sy / st; s.flux = st; s.peak = v - bg; s.qx = x * 8 + sx * 8 / st; s.qy = y * 8 + sy * 8 / st;
                part[i].n = keep(part[i].s, part[i].n, s);
            }
        }
    }
}
static void find_stars(void) {
    static u16 fw[MAXSTAR]; int n = 0, m = 0; par(star_job, 0, PARTS);
    for (int i = 0; i < PARTS; i++) for (int k = 0; k < part[i].n; k++) n = keep(S.star, n, part[i].s[k]);
    S.nstar = n;
    for (int i = 0; i < n && m < 30; i++) if (S.star[i].peak + S.bg[1] < 50000) {
        float a = (float)S.star[i].flux / (S.star[i].peak > 0 ? S.star[i].peak : 1); fw[m++] = (u16)(fsqrt_(a) * 9.4f * S.scale); }
    S.fwhm10 = m ? kth(fw, m, m / 2) : 0;
}

/* ---------------------------------------------------------------- registration */
/* pairs within tol under xf; least-squares similarity over them */
static int refine(Xf *xf, float tol, float *fluxratio) {
    static u16 used[MAXSTAR]; static float ratio[MAXSTAR];
    int pr[MAXSTAR], pc[MAXSTAR], m = 0;
    memset(used, 0, sizeof used);
    for (int i = 0; i < S.nref; i++) {
        float x = xf->a * S.ref[i].x - xf->b * S.ref[i].y + xf->tx, y = xf->b * S.ref[i].x + xf->a * S.ref[i].y + xf->ty;
        int best = -1; float bd = tol * tol;
        for (int k = 0; k < S.nstar; k++) if (!used[k]) { float dx = S.star[k].x - x, dy = S.star[k].y - y, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = k; } }
        if (best >= 0) { used[best] = 1; pr[m] = i; pc[m] = best; ratio[m] = (float)S.star[best].flux / S.ref[i].flux; m++; }
    }
    if (m < 3) return m;
    float mx = 0, my = 0, nx = 0, ny = 0;
    for (int i = 0; i < m; i++) { mx += S.ref[pr[i]].x; my += S.ref[pr[i]].y; nx += S.star[pc[i]].x; ny += S.star[pc[i]].y; }
    mx /= m; my /= m; nx /= m; ny /= m;
    float sa = 0, sb = 0, sq = 0;
    for (int i = 0; i < m; i++) { float px = S.ref[pr[i]].x - mx, py = S.ref[pr[i]].y - my, qx = S.star[pc[i]].x - nx, qy = S.star[pc[i]].y - ny;
        sa += px * qx + py * qy; sb += px * qy - py * qx; sq += px * px + py * py; }
    if (sq < 1) return 0;
    /* rigid: same optics, so scale is fixed at 1 */
    float nrm = fsqrt_(sa * sa + sb * sb); if (nrm <= 0) return 0;
    xf->a = sa / nrm; xf->b = sb / nrm;
    xf->tx = nx - (xf->a * mx - xf->b * my); xf->ty = ny - (xf->b * mx + xf->a * my);
    if (fluxratio) { for (int i = 1; i < m; i++) { float v = ratio[i]; int k = i; while (k && ratio[k - 1] > v) { ratio[k] = ratio[k - 1]; k--; } ratio[k] = v; }
        *fluxratio = ratio[m / 2]; }
    return m;
}

typedef struct { u16 r1, r2; u8 i, j, k, s; } Tri;     /* sides sorted; vertices opposite long, mid, short side */
#define NT 18
#define MAXTRI (NT * (NT - 1) * (NT - 2) / 6)
static int triangles(const Star *s, int n, Tri *t) {
    int m = 0; if (n > NT) n = NT;
    for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) for (int c = b + 1; c < n; c++) {
        float dx, dy; int v[3] = { a, b, c }; float d[3];
        dx = s[b].x - s[c].x; dy = s[b].y - s[c].y; d[0] = dx * dx + dy * dy;
        dx = s[a].x - s[c].x; dy = s[a].y - s[c].y; d[1] = dx * dx + dy * dy;
        dx = s[a].x - s[b].x; dy = s[a].y - s[b].y; d[2] = dx * dx + dy * dy;
        for (int p = 0; p < 2; p++) for (int q = 0; q < 2 - p; q++) if (d[q] < d[q + 1]) { float f = d[q]; d[q] = d[q + 1]; d[q + 1] = f; int g = v[q]; v[q] = v[q + 1]; v[q + 1] = g; }
        if (d[0] < 900 || d[2] < 100) continue;
        float L = fsqrt_(d[0]); Tri z; z.r1 = (u16)(fsqrt_(d[1]) / L * 8192); z.r2 = (u16)(fsqrt_(d[2]) / L * 8192);
        if (z.r1 > 8110 || z.r1 - z.r2 < 60) continue;   /* near-isosceles: vertex order is not stable */
        z.i = v[0]; z.j = v[1]; z.k = v[2];
        float cr = (s[v[1]].x - s[v[0]].x) * (s[v[2]].y - s[v[0]].y) - (s[v[1]].y - s[v[0]].y) * (s[v[2]].x - s[v[0]].x);
        z.s = cr > 0; t[m++] = z;
    }
    for (int gap = m / 2; gap > 0; gap /= 2) for (int i = gap; i < m; i++) { Tri z = t[i]; int k = i;
        while (k >= gap && t[k - gap].r1 > z.r1) { t[k] = t[k - gap]; k -= gap; }
        t[k] = z; }
    return m;
}
static int from_pair(Xf *x, const Star *r0, const Star *r1, const Star *c0, const Star *c1) {
    float px = r1->x - r0->x, py = r1->y - r0->y, qx = c1->x - c0->x, qy = c1->y - c0->y, d = px * px + py * py;
    if (d < 400) return 0;
    float a = (px * qx + py * qy) / d, b = (px * qy - py * qx) / d, n = fsqrt_(a * a + b * b);
    if (n < .97f || n > 1.03f) return 0;
    a /= n; b /= n; x->a = a; x->b = b;
    float mx = (r0->x + r1->x) / 2, my = (r0->y + r1->y) / 2;
    x->tx = (c0->x + c1->x) / 2 - (a * mx - b * my); x->ty = (c0->y + c1->y) / 2 - (b * mx + a * my); return 1;
}
static int count_in(const Xf *xf, float tol) { int m = 0;
    for (int i = 0; i < S.nref; i++) { float x = xf->a * S.ref[i].x - xf->b * S.ref[i].y + xf->tx, y = xf->b * S.ref[i].x + xf->a * S.ref[i].y + xf->ty;
        for (int k = 0; k < S.nstar; k++) if (fabs_(S.star[k].x - x) < tol && fabs_(S.star[k].y - y) < tol) { m++; break; } }
    return m; }
static int blind_match(Xf *out) {
    static Tri tr[MAXTRI], tc[MAXTRI]; static u16 vote[NT][NT]; memset(vote, 0, sizeof vote);
    int nr = triangles(S.ref, S.nref, tr), nc = triangles(S.star, S.nstar, tc), lo = 0;
    for (int i = 0; i < nr; i++) { while (lo < nc && tc[lo].r1 + 40 < tr[i].r1) lo++;
        for (int k = lo; k < nc && tc[k].r1 <= tr[i].r1 + 40; k++) { int d = tc[k].r2 - tr[i].r2;
            if (d < -40 || d > 40 || tc[k].s != tr[i].s) continue;
            vote[tr[i].i][tc[k].i]++; vote[tr[i].j][tc[k].j]++; vote[tr[i].k][tc[k].k]++; } }
    int pr[8], pc[8], np = 0;
    while (np < 8) { int bv = 1, bi = -1, bk = -1;
        for (int i = 0; i < NT; i++) for (int k = 0; k < NT; k++) if (vote[i][k] > bv) { bv = vote[i][k]; bi = i; bk = k; }
        if (bi < 0) break;
        pr[np] = bi; pc[np++] = bk; for (int i = 0; i < NT; i++) vote[bi][i] = vote[i][bk] = 0; }
    int best = 0;
    for (int a = 0; a < np; a++) for (int b = a + 1; b < np; b++) { Xf x;
        if (!from_pair(&x, &S.ref[pr[a]], &S.ref[pr[b]], &S.star[pc[a]], &S.star[pc[b]])) continue;
        int m = count_in(&x, 3.f); if (m > best) { best = m; *out = x; } }
    return best;
}
static int need_matches(void) { int m = S.nref < S.nstar ? S.nref : S.nstar; m = m / 4; return clampi(m, 4, 12); }

/* ---------------------------------------------------------------- even brightness */
static float fln(float x) { if (x <= 1e-30f) return -69; union { float f; u32 i; } u; u.f = x; int e = (int)(u.i >> 23) - 127; u.i = (u.i & 0x7fffff) | 0x3f800000; float m = u.f; if (m > 1.41421356f) { m *= .5f; e++; }
    float t = (m - 1) / (m + 1), q = t * t; return e * .69314718f + 2 * t * (1 + q * (.33333333f + q * (.2f + q * .14285714f))); }
static float fexp(float x) { if (x < -60) return 0; if (x > 60) x = 60; int n = (int)(x * 1.44269504f + (x < 0 ? -.5f : .5f)); float r = x - n * .69314718f; union { float f; u32 i; } u; u.i = (u32)(n + 127) << 23;
    return u.f * (1 + r * (1 + r * (.5f + r * (.16666667f + r * (.04166667f + r * .00833333f))))); }
static int flat_alloc(int w, int h, int rw, int rh) { ls_flat_clear(); FL.g = malloc(w * h * 6); if (!FL.g) return LS_E_MEM; FL.w = w; FL.h = h; FL.rw = rw; FL.rh = rh; return LS_OK; }
void ls_flat_clear(void) { free(FL.g); memset(&FL, 0, sizeof FL); S.corner10 = 0; }
static void flat_done(int kind) { FL.kind = kind; int m = 0; const u16 *g = FL.g + FL.w * FL.h; static const u8 at[4][2] = { { 0, 0 }, { 1, 0 }, { 0, 1 }, { 1, 1 } };
    for (int k = 0; k < 4; k++) { int v = g[at[k][1] * (FL.h - 1) * FL.w + at[k][0] * (FL.w - 1)]; if (v > m) m = v; }
    S.corner10 = m * 10 >> 12; }

/* from the pictures of a run of ls_dark_add: the mean around each node, against that of the brightest ones. Each colour for itself, so the colour of the light does not matter */
static struct { int *sum; } FJ;
static void node_job(void *arg, int i, int who) {
    int c = i % 3, j = i / 3, B = S.scale, r = NODE / 2 / B, yc = j * NODE / B, ya = clampi(yc - r, 0, S.h - 1), yb = clampi(yc + r, ya + 1, S.h);
    for (int k = 0; k < FL.w; k++) { int xc = k * NODE / B, xa = clampi(xc - r, 0, S.w - 1), xb = clampi(xc + r, xa + 1, S.w), n = 0; u32 s = 0;
        for (int y = ya; y < yb; y++) for (int x = xa; x < xb; x++) { s += stack_px(c, y * S.w + x); n++; }
        FJ.sum[(c * FL.h + j) * FL.w + k] = (int)(s / n) - PED; } }
int ls_flat_level(void) { static u16 v[2048]; int n = S.w * S.h, step = n / 2048, m = 0; if (!step) return 0;
    for (int i = step / 2; i < n && m < 2048; i += step) v[m++] = S.cur[1][i];
    int top = kth(v, m, m - 1 - m / 50); return top >= FULL ? 1000 : top <= PED ? 0 : (top - PED) * 10 / 615; }
int ls_flat_end(void) {
    if (!S.w || !S.darkN) return LS_E_FORMAT;
    int w = S.rw / NODE + 1, h = S.rh / NODE + 1, n = w * h, rc = flat_alloc(w, h, S.rw, S.rh); u16 *v = malloc(n * 2); FJ.sum = malloc(n * 12); if (rc || !v || !FJ.sum) rc = LS_E_MEM;
    if (!rc) { ls_phase = "flat"; par(node_job, 0, h * 3);
        for (int c = 0; c < 3 && !rc; c++) { const int *s = FJ.sum + c * n; u16 *g = FL.g + c * n; for (int i = 0; i < n; i++) v[i] = clampi(s[i], 0, 65535); int top = kth(v, n, n - 1 - n / 50);
            if (top + PED > 56000) rc = LS_E_BRIGHT; else if (top < 1500) rc = LS_E_DIM;
            else for (int i = 0; i < n; i++) { int q = s[i] * MOSTGAIN <= top ? MOSTGAIN << 12 : (int)(((u32)top << 12) / (u32)s[i]); g[i] = clampi(q, 2048, MOSTGAIN * 4096 - 1); } } }
    free(v); free(FJ.sum); FJ.sum = 0; if (rc) ls_flat_clear(); else flat_done(1);
    ls_reset(); return rc;
}
int ls_flat_save(const char *path, int tag) { if (FL.kind != 1) return LS_E_FORMAT;
    int fd = open(path, O_WRCT, 0666); if (fd < 0) return LS_E_OPEN; int hd[6] = { 0x3146534c, FL.w, FL.h, FL.rw, FL.rh, tag }, rc = write_full(fd, hd, 24);
    if (rc > 0) rc = write_full(fd, FL.g, FL.w * FL.h * 6);
    close(fd); return rc > 0 ? LS_OK : LS_E_SHORT; }
int ls_flat_load(const char *path, int tag) {
    int hd[6], fd = open(path, O_RD), rc; if (fd < 0) return LS_E_OPEN;
    if (read_full(fd, hd, 24) != 24 || hd[0] != 0x3146534c || hd[1] < 4 || hd[2] < 4 || hd[1] > 1024 || hd[2] > 1024 || hd[3] / NODE + 1 != hd[1] || hd[4] / NODE + 1 != hd[2]) { close(fd); return LS_E_FORMAT; }
    if (hd[5] != tag) { close(fd); return LS_E_SIZE; }
    rc = flat_alloc(hd[1], hd[2], hd[3], hd[4]); if (!rc && read_full(fd, FL.g, hd[1] * hd[2] * 6) != hd[1] * hd[2] * 6) rc = LS_E_SHORT;
    close(fd); if (rc) ls_flat_clear(); else { for (int i = 0; i < FL.w * FL.h * 3; i++) if (FL.g[i] >= MOSTGAIN * 4096) FL.g[i] = MOSTGAIN * 4096 - 1;
        flat_done(1); } return rc;
}

/* The logarithms of 16 rings, outwards, as a falling curve: top - a r2 - b r2^2 - c r2^4 - d r2^8, with none of a to d below 0. Smooth enough to
 * pass under a nebula in the middle of the picture, and rings that do not fit count for little. V: the curve itself, 1 in the middle */
#define RINGS 16
static void fall_of(const float *y, float *V) {
    float f[RINGS][5], k[5] = { y[0], 0, 0, 0, 0 }, w[RINGS]; for (int i = 0; i < RINGS; i++) { float r = (i + .5f) / RINGS, q = r * r; f[i][0] = 1; f[i][1] = -r; f[i][2] = -q; f[i][3] = -q * q; f[i][4] = -q * q * q * q; w[i] = 1; }
    for (int round = 0; round < 4; round++) {
        float e[RINGS], ss = 0; for (int i = 0; i < RINGS; i++) { e[i] = y[i]; for (int m = 0; m < 5; m++) e[i] -= k[m] * f[i][m]; }
        for (int it = 0; it < 60; it++) for (int m = 0; m < 5; m++) { float a = 0, b = 0; for (int i = 0; i < RINGS; i++) { a += w[i] * f[i][m] * e[i]; b += w[i] * f[i][m] * f[i][m]; }
            float d = a / b; if (m && k[m] + d < 0) d = -k[m];
            k[m] += d; for (int i = 0; i < RINGS; i++) e[i] -= d * f[i][m]; }
        for (int i = 0; i < RINGS; i++) ss += fabs_(e[i]);
        ss = ss / RINGS + .004f; for (int i = 0; i < RINGS; i++) { float q = e[i] / ss; w[i] = 1 / (1 + q * q); } }
    for (int i = 0; i < RINGS; i++) { float s = 0; for (int m = 1; m < 5; m++) s += k[m] * f[i][m]; V[i] = fexp(s); }
}

/* Without a flat: the sky in the frame is taken to be a slope (in proportion: city light, a moon) times what the lens lets through, which
 * is the same all round the middle and gets less outwards. In rings around the middle the brighter cells say how much that is, as hills and
 * trees are only ever darker; the slope is fitted to the cells that are like sky. */
void ls_vignette(int on) { S.even = on; }
static int evens[3]; static float falls[3][RINGS];       /* each colour for itself: lenses take more of one than of another at the edge */
static void even_measure(void *arg, int C_, int who) {
    static struct { u16 v[MAXCX * MAXCY]; float lg[MAXCY][MAXCX], d[MAXCY][MAXCX]; u8 ring[MAXCY][MAXCX]; } own[3];
    float *V = falls[C_]; u16 *v = own[C_].v; float (*lg)[MAXCX] = own[C_].lg, (*d)[MAXCX] = own[C_].d; u8 (*ring)[MAXCX] = own[C_].ring; evens[C_] = 0; int nx = S.cx, ny = S.cy; if (nx < 8 || ny < 5) return;
    float b = 0, c = 0, a2 = (float)nx * nx, h2 = (float)ny * ny; for (int k = 0; k < RINGS; k++) V[k] = 1;
    for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { int q = S.mesh[C_][j][i] - PED; lg[j][i] = fln(q < 1 ? 1 : q); }
#define XY float x = (2.f * i + 1) / nx - 1, y = (2.f * j + 1) / ny - 1
#define ROUND float r = (x * x * a2 + y * y * h2) / (a2 + h2) * RINGS
    for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { XY; ROUND; ring[j][i] = clampi((int)r, 0, RINGS - 1); }
    for (int it = 0; it < 6; it++) {
        float R[RINGS]; for (int k = 0; k < RINGS; k++) { int n = 0; for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) if (ring[j][i] == k) { XY; v[n++] = (u16)(fexp(lg[j][i] - b * x - c * y) + .5f); }
            R[k] = n ? fln(kth(v, n, n * 7 / 10) + .5f) : k ? R[k - 1] : 0; }
        fall_of(R, V);
        /* the slope: least squares over the cells that are within half an e-fold of the middle one, and then within two sigma */
        int n = 0; for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { XY; ROUND; float q = r - .5f; int k = clampi((int)q, 0, RINGS - 2); q -= k; if (q < 0) q = 0; if (q > 1) q = 1;
            d[j][i] = lg[j][i] - fln(V[k] + (V[k + 1] - V[k]) * q); v[n++] = (u16)clampi((int)(d[j][i] * 4096), 0, 65535); }
        float mid = kth(v, n, n / 2) / 4096.f, p0 = mid, p1 = 0, p2 = 0, lim = .5f;
        for (int pass = 0; pass < 5; pass++) { float m[3][4]; memset(m, 0, sizeof m); float ss = 0, was0 = p0, was1 = p1, was2 = p2; int ns = 0;
            for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { XY; float e = d[j][i] - p0 - p1 * x - p2 * y; if (e >= lim || e <= -lim) continue; float f[4] = { 1, x, y, d[j][i] }; for (int a = 0; a < 3; a++) for (int q = 0; q < 4; q++) m[a][q] += f[a] * f[q]; ns++; }
            if (ns < nx * ny / 4) return;
            for (int a = 0; a < 3; a++) { if (fabs_(m[a][a]) < 1e-3f) return; for (int q = 0; q < 3; q++) if (q != a) { float z = m[q][a] / m[a][a]; for (int u = a; u < 4; u++) m[q][u] -= z * m[a][u]; } }
            p0 = m[0][3] / m[0][0]; p1 = m[1][3] / m[1][1]; p2 = m[2][3] / m[2][2];
            for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { XY; float w = d[j][i] - was0 - was1 * x - was2 * y, e = d[j][i] - p0 - p1 * x - p2 * y; if (w < lim && w > -lim) ss += e * e; }
            lim = 2 * fsqrt_(ss / ns); if (lim < .04f) lim = .04f; }
        b = p1; c = p2;
    }
    evens[C_] = V[RINGS - 1] < .97f ? 2 : 1;
}
static void even_out(void) {
    par(even_measure, 0, 3); if (evens[1] < 2) return;
    int w = S.rw / NODE + 1, h = S.rh / NODE + 1, n = w * h; if (flat_alloc(w, h, S.rw, S.rh)) return;
    float cx = S.rw * .5f / NODE, cy = S.rh * .5f / NODE, all = (cx * cx + cy * cy) / RINGS;
    for (int c = 0; c < 3; c++) { const float *V = falls[evens[c] ? c : 1]; for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) { float x = i - cx, y = j - cy, q = (x * x + y * y) / all - .5f; int k = clampi((int)q, 0, RINGS - 2); q -= k; if (q < 0) q = 0; if (q > 1) q = 1;
        int g = clampi((int)(4096 / (V[k] + (V[k + 1] - V[k]) * q + 1e-6f)), 4096, MOSTGAIN * 4096 - 1); FL.g[c * n + j * w + i] = g; } }
    flat_done(2); par(even_job, 0, (S.h + 15) / 16);
}

/* ---------------------------------------------------------------- stacking */
/* where the frame is, in 1/65536 pixel, its background against that of the first, and from where on a pixel is left out */
static struct { int a, b, tx, ty, off[3], lim[3], clip, first, plain, seed; } A;      /* plain: it has not moved */
static inline int blend(const u16 *q, int w, u32 w00, u32 w10, u32 w01, u32 w11, int off) {
    /* 16-bit samples times weights that sum to 65536: at most 65535 << 16, fits u32 */
    int t = (q[0] * w00 + q[1] * w10 + q[w] * w01 + q[w + 1] * w11) >> 16; if (t >= FULL) return 65535;      /* what is burnt out stays so */
    return cut16(t + off); }
static inline int lift(int t, int off) { return t >= FULL ? 65535 : cut16(t + off); }
static inline u32 mix(u32 *p, u16 *n, int v0, int v1, int v2, u32 r) {
    u32 m0 = M0(p), m1 = M1(p), m2 = M2(p); int N = *n + 1;
    if (A.clip && N > 3) {                             /* far above the mean: a satellite, an aircraft */
        int e0 = m0 >> 4, e1 = m1 >> 4, e2 = m2 >> 4, s0 = e0 - S.refbg[0], s1 = e1 - S.refbg[1], s2 = e2 - S.refbg[2];
        if (v0 - e0 > A.lim[0] + (s0 > 0 ? s0 >> 1 : 0) || v1 - e1 > A.lim[1] + (s1 > 0 ? s1 >> 1 : 0) || v2 - e2 > A.lim[2] + (s2 > 0 ? s2 >> 1 : 0)) return r; }
    int by = S.inv[N]; r = dice(r); *n = N;
    pack(p, toward(m0, v0, by, r), toward(m1, v1, by, r), toward(m2, v2, by, r)); return r;
}
#define WIDTH 1072                                    /* two rows of three colours and one of the stack fit into the small cache at this width, and the second row is there for the next */
static void add_job(void *arg, int i, int who) {
    int w = S.w, h = S.h, a = A.a, b = A.b, end = (i + 1) * TILE < h ? (i + 1) * TILE : h;
    for (int left = 0; left < w; left += WIDTH) { int right = left + WIDTH < w ? left + WIDTH : w; for (int y = i * TILE; y < end; y++) {
        u32 *p = S.px + 2 * (y * w + left), r = dice((u32)(y + left * 7 + A.seed) * 2654435761u); u16 *n = S.cnt + y * w;
        if (A.plain) { const u16 *q0 = S.cur[0] + y * w, *q1 = S.cur[1] + y * w, *q2 = S.cur[2] + y * w;
            if (A.first) for (int X = left; X < right; X++, p += 2) { if (!(X & 15)) { __builtin_prefetch(q0 + X + 48); __builtin_prefetch(q1 + X + 48); __builtin_prefetch(q2 + X + 48); }
                pack(p, q0[X] << 4, q1[X] << 4, q2[X] << 4); n[X] = 1; }
            else for (int X = left; X < right; X++, p += 2) { if (!(X & 3)) __builtin_prefetch(p + 24);
                r = mix(p, n + X, lift(q0[X], A.off[0]), lift(q1[X], A.off[1]), lift(q2[X], A.off[2]), r); }
            continue; }
        int sx = a * left - b * y + A.tx, sy = b * left + a * y + A.ty;
        for (int X = left; X < right; X++, p += 2, sx += a, sy += b) {
            if (!(X & 3)) __builtin_prefetch(p + 24);
            int ix = sx >> 16, iy = sy >> 16;
            if ((unsigned)ix >= (unsigned)(w - 1) || (unsigned)iy >= (unsigned)(h - 1)) continue;
            u32 fx = (sx >> 8) & 255, fy = (sy >> 8) & 255; int k = iy * w + ix;
            if (!(X & 15)) { __builtin_prefetch(S.cur[0] + k + w + 48); __builtin_prefetch(S.cur[1] + k + w + 48); __builtin_prefetch(S.cur[2] + k + w + 48); }
            u32 w11 = fx * fy, w10 = (fx << 8) - w11, w01 = (fy << 8) - w11, w00 = 65536 - w11 - w10 - w01;
            r = mix(p, n + X, blend(S.cur[0] + k, w, w00, w10, w01, w11, A.off[0]), blend(S.cur[1] + k, w, w00, w10, w01, w11, A.off[1]), blend(S.cur[2] + k, w, w00, w10, w01, w11, A.off[2]), r);
        }
    } }
}
/* the green that add_job brings to this place, where it does */
static int brought(int X, int y) {
    if (A.plain) return lift(S.cur[1][y * S.w + X], A.off[1]);
    int sx = -A.b * y + A.tx + A.a * X, sy = A.a * y + A.ty + A.b * X, ix = sx >> 16, iy = sy >> 16; if ((unsigned)ix >= (unsigned)(S.w - 1) || (unsigned)iy >= (unsigned)(S.h - 1)) return 0;
    u32 fx = (sx >> 8) & 255, fy = (sy >> 8) & 255, w11 = fx * fy, w10 = (fx << 8) - w11, w01 = (fy << 8) - w11; return blend(S.cur[1] + iy * S.w + ix, S.w, 65536 - w11 - w10 - w01, w10, w01, w11, A.off[1]); }

/* ---- how much noise is left */
/* At some thousand places two half stacks are kept beside the stack, of the difference of two near pixels (lamps that flicker and
 * passing haze change both alike). What the halves do not agree on is noise and nothing else, whatever is in the picture, and half
 * of that is the noise of the whole stack. */
#define NS 4096
static struct { int sum[2][NS]; u16 cnt[NS], n[2][NS]; float one; } N;
static int noise_at(int k) { int step = S.w * S.h / NS; return k * step + (int)((u32)k * 7919u % step); }
static int noise_count(int i) { return S.cnt[i] == S.cnt[i + 2] ? S.cnt[i] : 0; }
static void noise_step(void) {
    static u16 dev[NS]; int first = S.nframes == 1, m = 0, size = S.w * S.h; if (size < NS) return;
    for (int k = 0; k < NS; k++) {
        int i = noise_at(k), y = i / S.w, x = i - y * S.w; if (x + 2 >= S.w) { N.cnt[k] = 0; N.n[1][k] = 0; continue; }
        int had = N.cnt[k]; N.cnt[k] = noise_count(i);
        if (first) { N.sum[0][k] = S.cur[1][i] - S.cur[1][i + 2]; N.n[0][k] = 1; N.sum[1][k] = N.n[1][k] = 0; continue; }
        if (had && N.cnt[k] == had + 1) { int h = N.n[0][k] > N.n[1][k]; N.sum[h][k] += brought(x, y) - brought(x + 2, y); N.n[h][k]++; }
        int a = N.n[0][k], b = N.n[1][k], level = stack_px(1, i); if (!b || level < PED + 12 || level > 64000) continue;      /* cut off at black, or burnt out */
        int d = N.sum[0][k] * 8 / a - N.sum[1][k] * 8 / b; if (d < 0) d = -d;
        dev[m++] = d > 65535 ? 65535 : d; }
    if (first) { N.one = 0; S.quiet10 = 0; return; }
    if (m < 400) { S.quiet10 = 0; return; }
    int lim = kth(dev, m, m / 2) * 5 + 8, n = 0; u32 t = 0; for (int k = 0; k < m; k++) if (dev[k] <= lim) { t += dev[k]; n++; }
    float d = (float)t / n; int a = (S.nframes + 1) / 2, b = S.nframes / 2;      /* the mean instead of the middle: the live view has coarse steps */
    if (N.one <= 0) { if (S.nframes > 2) return; N.one = d * .7071f; }
    float now = d * fsqrt_((float)a * b) / (a + b); S.quiet10 = now > 0 ? clampi((int)(N.one / now * 10 + .5f), 10, 9999) : 0;
}
static void noise_halve(void) { if (S.w * S.h < NS) return;      /* with the stack, when that is full */
    for (int k = 0; k < NS; k++) { int i = noise_at(k); if (i % S.w + 2 >= S.w) continue;
        for (int h = 0; h < 2; h++) { int n = N.n[h][k]; if (n > 1) { N.sum[h][k] = N.sum[h][k] / n * (n / 2); N.n[h][k] = n / 2; } }
        N.cnt[k] = noise_count(i); } }

static void add(void) { A.seed += 7919; par(add_job, 0, (S.h + TILE - 1) / TILE); }
int ls_stack(int flags) {
    S.drawn = 0;
    if (!S.w || !S.cur[0]) return LS_E_FORMAT;
    if (S.nframes >= MAXFRAMES) {                          /* full: what is there counts half from now on, so it can go on for ever */
        int n = S.w * S.h; for (int i = 0; i < n; i++) if (S.cnt[i] > 1) S.cnt[i] >>= 1;
        S.nframes = MAXFRAMES / 2; noise_halve(); }
    int t0 = ls_ms(), t1; ls_phase = "background"; measure_bg(0, S.bg, S.sigma, 4); if (!S.nframes && S.even && !FL.kind) { even_out(); if (FL.kind) measure_bg(0, S.bg, S.sigma, 4); }
    t1 = ls_ms(); S.tBg = t1 - t0; ls_phase = "stars"; find_stars(); t0 = ls_ms(); S.tStars = t0 - t1; S.tMatch = S.tAdd = 0; ls_phase = "match";
    if (!S.nframes) S.loose = (flags & LS_AUTOALIGN) && S.nstar < 10;
    int align = !(flags & LS_NOALIGN) && !S.loose; if (align && S.nstar < 5) { S.nrej++; return LS_R_STARS; }
    if (S.nframes == 0) {
        for (int i = 0; i < S.nstar; i++) S.ref[i] = S.star[i];
        S.nref = S.nstar; S.last.a = 1; S.last.b = S.last.tx = S.last.ty = 0; S.haveLast = 1; S.matched = S.nstar;
        for (int c = 0; c < 3; c++) S.refbg[c] = S.bg[c];
        ls_phase = "add"; A.first = A.plain = 1; add(); S.tAdd = ls_ms() - t0; S.nframes = 1; S.total = S.lastN; S.sigma1 = S.sigma[1]; noise_step(); return LS_OK;
    }
    if (align && S.nref < 5) { for (int i = 0; i < S.nstar; i++) S.ref[i] = S.star[i];      /* begun without stars: line up from here on */
        S.nref = S.nstar; S.last.a = 1; S.last.b = S.last.tx = S.last.ty = 0; }
    Xf x = S.last; int need = need_matches(), m = 0; float fr = 1;
    if (!align) { x.a = 1; x.b = x.tx = x.ty = 0; m = need; }
    else if (S.haveLast) { m = refine(&x, 6.f, 0); if (m >= need) { refine(&x, 2.5f, 0); m = refine(&x, 1.5f, &fr); } }
    if (m < need) { m = blind_match(&x);
        if (m >= 4) { refine(&x, 3.f, 0); refine(&x, 2.f, 0); m = refine(&x, 1.5f, &fr); } }
    S.matched = m; t1 = ls_ms(); S.tMatch = t1 - t0;
    if (m < need) { S.nrej++; return LS_R_MATCH; }
    S.last = x; S.haveLast = 1;
    if (fr < .35f) { S.nrej++; return LS_R_CLOUD; }

    A.a = (int)(x.a * 65536.f); A.b = (int)(x.b * 65536.f); A.tx = (int)(x.tx * 65536.f); A.ty = (int)(x.ty * 65536.f); A.first = 0; A.plain = !align; A.clip = (flags & LS_CLIP) && S.nframes >= 3;
    for (int c = 0; c < 3; c++) { A.off[c] = S.refbg[c] - S.bg[c]; A.lim[c] = (S.sigma[c] * 4) >> 4; }
    ls_phase = "add"; add(); S.tAdd = ls_ms() - t1; S.nframes++; S.total += S.lastN; noise_step(); return LS_OK;
}

/* ---------------------------------------------------------------- dark */
int ls_dark_begin(void) { S.darkOn = 0; ls_reset(); ls_flat_clear(); S.darkRun = 1; return LS_OK; }
int ls_dark_add(void) { if (!S.w) return LS_E_FORMAT;
    if (S.darkN >= MAXFRAMES) return LS_E_SIZE;
    A.first = !S.darkN; A.plain = 1; A.clip = A.off[0] = A.off[1] = A.off[2] = 0; add(); return ++S.darkN; }
static void dark_job(void *arg, int i, int who) { int b = (i + 1) * TILE < S.h ? (i + 1) * TILE : S.h;      /* as the level in the file, black included: what ls_load takes off before it adds PED */
    for (int c = 0; c < 3; c++) for (int k = i * TILE * S.w; k < b * S.w; k++) S.dark[c][k] = clampi(stack_px(c, k) - PED + S.black4, 0, 65535); }
int ls_dark_end(void) {
    int n = S.w * S.h; if (!S.darkN) return LS_E_FORMAT;
    for (int c = 0; c < 3; c++) if (!S.dark[c] && !(S.dark[c] = malloc(n * 2))) { ls_dark_clear(); ls_reset(); return LS_E_MEM; }
    par(dark_job, 0, (S.h + TILE - 1) / TILE); ls_reset(); S.darkOn = 1; return LS_OK;
}
void ls_dark_clear(void) { for (int c = 0; c < 3; c++) { free(S.dark[c]); S.dark[c] = 0; } S.darkOn = 0; }
int ls_dark_save(const char *path, int tag) { if (!S.darkOn) return LS_E_FORMAT;
    int fd = open(path, O_WRCT, 0666); if (fd < 0) return LS_E_OPEN; int hd[4] = { 0x3144534c, S.w, S.h, tag }, rc = write_full(fd, hd, 16);
    for (int c = 0; c < 3 && rc > 0; c++) rc = write_full(fd, S.dark[c], S.w * S.h * 2);
    close(fd); return rc > 0 ? LS_OK : LS_E_SHORT; }
int ls_dark_load(const char *path, int tag) {
    int hd[4], fd = open(path, O_RD); if (fd < 0) return LS_E_OPEN;
    if (read_full(fd, hd, 16) != 16 || hd[0] != 0x3144534c || hd[1] < 64 || hd[2] < 64 || hd[1] > MAXW || hd[2] > CELL * MAXCY) { close(fd); return LS_E_FORMAT; }
    if (hd[3] != tag) { close(fd); return LS_E_SIZE; }
    if (alloc_planes(hd[1] * S.bin, hd[2] * S.bin, hd[1] * S.bin, S.bin) != LS_OK) { close(fd); return LS_E_SIZE; }
    int n = S.w * S.h * 2, rc = LS_OK;
    for (int c = 0; c < 3 && !rc; c++) { if (!S.dark[c]) S.dark[c] = malloc(n);
        if (!S.dark[c]) rc = LS_E_MEM; else if (read_full(fd, S.dark[c], n) != n) rc = LS_E_SHORT; }
    close(fd); if (rc) ls_dark_clear(); else S.darkOn = 1; return rc;
}

/* ---------------------------------------------------------------- info */
static int rot_mdeg(float a, float b) {              /* atan2 in 1/1000 degree, good to 0.01 degree */
    float x = fabs_(a), y = fabs_(b), t = y > x ? x / y : y / x, t2 = t * t;
    float r = t * (57295.8f * (.99997726f + t2 * (-.33262347f + t2 * (.19354346f + t2 * (-.11643287f + t2 * (.05265332f - t2 * .01172120f))))));
    if (y > x) r = 90000 - r;
    if (a < 0) r = 180000 - r;
    return (int)(b < 0 ? -r : r);
}
void ls_info(int *o) {
    memset(o, 0, I_COUNT * 4); o[I_FRAMES] = S.total; o[I_REJECTED] = S.nrej; o[I_STARS] = S.nstar; o[I_MATCHED] = S.matched; o[I_FWHM10] = S.fwhm10;
    if (S.haveLast) { float cx = S.w * .5f, cy = S.h * .5f;
        o[I_DX10] = (int)((S.last.a * cx - S.last.b * cy + S.last.tx - cx) * 10 * S.scale); o[I_DY10] = (int)((S.last.b * cx + S.last.a * cy + S.last.ty - cy) * 10 * S.scale);
        o[I_ROTMDEG] = rot_mdeg(S.last.a, S.last.b); }
    o[I_BG] = S.bg[1] - PED; o[I_SIGMA10] = S.sigma[1] * 10 / 16; o[I_W] = S.w; o[I_H] = S.h; o[I_DARK] = S.darkOn; o[I_HOT] = S.hot; o[I_TREAD] = S.tRead; o[I_TDECODE] = S.tDecode; o[I_RAWW] = S.rw; o[I_RAWH] = S.rh; o[I_LOOSE] = S.loose; o[I_QUIET10] = S.quiet10;
    o[I_TBG] = S.tBg; o[I_TSTARS] = S.tStars; o[I_TMATCH] = S.tMatch; o[I_TADD] = S.tAdd; o[I_TMESH] = S.tMesh; o[I_TMAP] = S.tMap; o[I_TDRAW] = S.tDraw; o[I_FLAT] = FL.kind; o[I_CORNER10] = S.corner10;
}
void ls_test_transform(int *o) { o[0] = (int)(S.last.a * 65536); o[1] = (int)(S.last.b * 65536); o[2] = (int)(S.last.tx * 65536); o[3] = (int)(S.last.ty * 65536); }

/* ---------------------------------------------------------------- render */
/* camera RGB (white balanced) -> linear sRGB, Q10; see tools/dev/matrix.py */
static const int CAMERA[3][3] = {
#include "matrix.inc"
}, SRGB[3][3] = { { 1024, 0, 0 }, { 0, 1024, 0 }, { 0, 0, 1024 } };        /* live view is sRGB already */
static float mtf(float m, float x) { if (x <= 0) return 0; if (x >= 1) return 1; return (m - 1) * x / ((2 * m - 1) * x - m); }

#define TOP 4080                                      /* 255 and four bits below */
static struct { float m, range, gain; } U;
static void lut_job(void *arg, int i, int who) {
    int t = i >> 3; for (int k = (i & 7) * 512, n = k + 512; k < n; k++) {
        float y = mtf(U.m, (t ? k * 16 : k) * U.gain / U.range); (t ? S.pre2 : S.pre1)[k] = (u8)(y * (LS_BINS - .01f)); (t ? S.lut2 : S.lut1)[k] = (u16)(y * TOP + .5f); } }
/* spread: how far the sky itself goes up and down from one part of the picture to another, as light pollution over a landscape does. A stretch
 * for the noise alone would show that as all black beside all white. floor: the signal of no light at all lies so far below the background */
static int build_lut(int sigma16, int spread, int floor, int white, const int *p) {
    /* input: signal above background (G units), shifted by sh */
    static const float target[11] = { 0, .06f, .08f, .10f, .125f, .15f, .18f, .22f, .26f, .31f, .37f };
    float noise = sigma16 / 16.f, step = S.live ? 14 : 1.5f; if (noise < step) noise = step;      /* of the live view: what its JPEG rounds to, blocks of it, which no stacking takes away */
    float sg = spread > noise ? fsqrt_(noise * noise + (float)spread * spread) : noise;
    int stretch = p[P_STRETCH]; float down = 4.5f - .4f * clampi(p[P_BLACK], 0, 10), sh = sg * down, least = floor + noise * down; if (sh > least) sh = least;
    float range = white + sh, xb = sh / range, m = .5f;
    if (stretch > 0) { m = mtf(target[clampi(stretch, 1, 10)], xb); }     /* mtf(m, xb) == target */
    static const float third[3] = { 1, 1.259921f, 1.587401f };
    int g = clampi(p[P_GAIN], -12, 18) + 12; U.m = m; U.range = range; U.gain = third[g % 3] * (1 << g / 3) / 16;
    par(lut_job, 0, 16);
    /* The sliders move the brightness, and the colour goes along in proportion. Each colour for itself, a raised black would take the weaker
     * colours away and leave glaring ones */
    int lo = clampi(p[P_LOW], 0, 98), hi = clampi(p[P_HIGH], lo + 1, 100), mid = clampi(p[P_MID], 1, 99); S.levels = lo > 0 || hi < 100 || mid != 50;
    if (S.levels) for (int k = 0; k < 1024; k++) { float x = (k * 4 + 2) / (float)TOP, y = mtf(mid / 100.f, (x * 100 - lo) / (hi - lo)), a = y / x; S.level[k] = (u16)(y * TOP + .5f); S.along[k] = (u16)((a > 8 ? 8 : a) * 1024); }
    return (int)sh;
}
/* Light-pollution gradient: a quadratic surface through the cell medians, fitted with the
 * bright side rejected so that a nebula does not get subtracted. Replaces S.mesh by the model. */
static void fit_job(void *sigma, int c, int who) {
    float k[6]; int nx = S.cx, ny = S.cy; static u8 uses[3][MAXCY][MAXCX]; u8 (*use)[MAXCX] = uses[c]; float tol = ((int *)sigma)[c] / 16.f * .5f + 6; memset(use, 1, sizeof uses[0]);
    if (nx * ny < 24) return;
    for (int it = 0; it < 6; it++) {
        float m[6][7]; for (int a = 0; a < 6; a++) for (int b = 0; b < 7; b++) m[a][b] = 0;
        int n = 0;
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) if (use[j][i]) { float x = 2.f * i / (nx - 1) - 1, y = 2.f * j / (ny - 1) - 1;
            float f[7] = { 1, x, y, x * x, x * y, y * y, (float)S.mesh[c][j][i] - PED }; n++;
            for (int a = 0; a < 6; a++) for (int b = 0; b < 7; b++) m[a][b] += f[a] * f[b]; }
        if (n < 20) return;
        for (int a = 0; a < 6; a++) { int pv = a; for (int r = a + 1; r < 6; r++) if (fabs_(m[r][a]) > fabs_(m[pv][a])) pv = r;
            if (fabs_(m[pv][a]) < 1e-3f) return;
            for (int b = 0; b < 7; b++) { float t = m[a][b]; m[a][b] = m[pv][b]; m[pv][b] = t; }
            for (int r = 0; r < 6; r++) if (r != a) { float q = m[r][a] / m[a][a]; for (int b = a; b < 7; b++) m[r][b] -= q * m[a][b]; } }
        for (int a = 0; a < 6; a++) k[a] = m[a][6] / m[a][a];
        float ss = 0; int ns = 0;
        for (int pass = 0; pass < 2; pass++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) { float x = 2.f * i / (nx - 1) - 1, y = 2.f * j / (ny - 1) - 1;
            float v = k[0] + k[1] * x + k[2] * y + k[3] * x * x + k[4] * x * y + k[5] * y * y, d = S.mesh[c][j][i] - PED - v;
            if (pass == 0) { if (use[j][i]) { ss += d * d; ns++; } }
            else { float s = fsqrt_(ss / (ns ? ns : 1)); if (s < tol * .2f) s = tol * .2f; use[j][i] = d < 1.2f * s && d > -3.f * s;
                if (it == 5) S.mesh[c][j][i] = clampi((int)(v + PED + .5f), PED - 64, 65535); } }
    }
}

/* ---- display. The camera's processor has no floating point, no fast division and a small cache, so the picture is made a
 * source row at a time, and whatever is the same along a row or a column is worked out beforehand. */
static void mean_rows(int stack, int y, int x0, int x1, u16 *a, u16 *b, u16 *c) {      /* one row, [x0..x1), in the three colours */
    int o = y * S.w, n = (x1 - x0) * 2; if (!stack) { memcpy(a + x0, S.cur[0] + o + x0, n); memcpy(b + x0, S.cur[1] + o + x0, n); memcpy(c + x0, S.cur[2] + o + x0, n); return; }
    const u32 *p = S.px + 2 * (o + x0); for (int x = x0; x < x1; x++, p += 2) { a[x] = (M0(p) + 8) >> 4; b[x] = (M1(p) + 8) >> 4; c[x] = (M2(p) + 8) >> 4; }
}

/* Where the signal is near the noise, colour comes from a map of a quarter of the size, blurred: the eye does not miss fine colour
 * there, and the red/blue speckle goes away. Stars are left out of it: they would colour the sky around them. */
static int chrStrong; static struct { int stack, lim, strong, may; } C;
static volatile int stopping;                         /* ls_stop */
void ls_stop(int on) { stopping = on; }

#define PT(n) 0xffffffffu / (n) + 1
static const u32 part16[16] = { 0, 0xffffffffu, PT(2), PT(3), PT(4), PT(5), PT(6), PT(7), PT(8), PT(9), PT(10), PT(11), PT(12), PT(13), PT(14), PT(15) };      /* 2^32 / n, rounded up */
static void chroma_job(void *arg, int i, int who) {
    int w = S.w / 4, h = S.h / 4, n = w * h, lim = C.lim, end = (i + 1) * 4 < h ? (i + 1) * 4 : h; u16 (*row)[RING][MAXW] = hand[who].rows; if (C.may && stopping) return;
    for (int y = i * 4; y < end; y++) {
        for (int j = 0; j < 4; j++) mean_rows(C.stack, y * 4 + j, 0, w * 4, row[0][j], row[1][j], row[2][j]);
        u16 *o = chr + y * w;
        for (int x = 0; x < w; x++) { int L[16], k = 0, least = 1 << 20, most = 0, a = 0, s0 = 0, s1 = 0, s2 = 0;
            for (int j = 0; j < 4; j++) { const u16 *r = row[0][j] + x * 4, *g = row[1][j] + x * 4, *b = row[2][j] + x * 4;
                for (int i = 0; i < 4; i++) { int v = r[i] + 2 * g[i] + b[i]; L[k++] = v; if (v < least) least = v;
                    if (v > most) most = v; } }
            int top = least + 4 * lim; if (most > top + 16 * lim) top -= lim;        /* the darkest of 16 is about 2 sigma down; bright stars have wide skirts */
            for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) if (L[j * 4 + i] <= top) { s0 += row[0][j][x * 4 + i]; s1 += row[1][j][x * 4 + i]; s2 += row[2][j][x * 4 + i]; a++; }
            if (a == 16) { o[x] = s0 >> 4; o[n + x] = s1 >> 4; o[2 * n + x] = s2 >> 4; } else { u32 v = part16[a]; o[x] = (u64)s0 * v >> 32; o[n + x] = (u64)s1 * v >> 32; o[2 * n + x] = (u64)s2 * v >> 32; } }
    }
}
static void blur_job(void *arg, int c, int who) {
    static u16 blurs[3][2][MAXW / 4]; u16 (*blur)[MAXW / 4] = blurs[c]; int w = S.w / 4, h = S.h / 4; u16 *o = chr + c * w * h;
    for (int pass = 0; pass <= C.strong; pass++) {             /* 1 2 1 both ways, in place with two rows in hand */
        for (int y = 1; y < h - 1; y++) { u16 *b = blur[y & 1]; const u16 *q = o + y * w;
            for (int x = 1; x < w - 1; x++) b[x] = (q[x-w-1] + q[x-w+1] + q[x+w-1] + q[x+w+1] + 2 * (q[x-w] + q[x+w] + q[x-1] + q[x+1]) + 4 * q[x]) >> 4;
            if (y > 1) memcpy(o + (y - 1) * w + 1, blur[~y & 1] + 1, (w - 2) * 2); }
        memcpy(o + (h - 2) * w + 1, blur[h & 1] + 1, (w - 2) * 2);
    }
}
static int build_chroma(int stack, int lim, int strong, int may) {
    int w = S.w / 4, h = S.h / 4, n = w * h;
    if (chrN < n) { free(chr); chr = malloc(n * 6); chrN = chr ? n : 0; if (!chr) return 0; }
    chrStrong = C.strong = strong; C.stack = stack; C.lim = lim; C.may = may; par(chroma_job, 0, (h + 3) / 4); par(blur_job, 0, 3); return 1;
}
/* background at source column x of a row whose cells are in rc (value * 256) */
static int bg_at(const u32 *rc, int cell, int frac) { return (rc[cell] * (256 - frac) + rc[cell + 1] * frac) >> 16; }

#define PRE(v) ((v) <= 0 ? 0 : (v) < 4096 ? S.pre1[v] : S.pre2[((v) > 65535 ? 65535 : (v)) >> 4])
void ls_histogram(int *o) { memcpy(o, S.hist, sizeof S.hist); }

/* a picture that is being drawn: what is the same for all of it, for its columns, and then row by row */
static struct {
    u16 *dst; int w, h, dw, dh, stack, may, draft, night, low, step, x0, y0, K, H, W, kdiv, hdiv, mode, cw, ch, cn, nz, nzk, top, useChr, white, sh, sat, dx0, dx1, sx0, sx1, m0, m1;
    int bg[3], gain[3], burnt[3], ky[3]; const int (*CM)[3];
    u16 xs[MAXW], hxs[MAXW], lxs[MAXW]; u8 cellOf[MAXW], fracOf[MAXW], lfs[MAXW];
} D;
/* 64 * a / b without a division, for a < b * 8 and 2^17: from the first nine bits of b */
static inline int ratio(int a, int b) { if (a <= 0 || b <= 0) return 0;
    int z = 23 - __builtin_clz(b); u32 m = z >= 0 ? (u32)b >> z : (u32)b << -z; return (int)((u32)a * over[m - 256] >> (16 + z)); }
/* the background along the row sy of the stack, and where the first colour burns out there */
static int bg_row(int sy, u32 rc[3][MAXCX + 1]) {
    if (D.mode != 2) { for (int c = 0; c < 3; c++) for (int i = 0; i <= S.cx; i++) rc[c][i] = (u32)(D.mode == 0 ? PED : D.bg[c]) << 8;
        return D.white; }
    int my = clampi((int)(((sy * S.cy) << 8) / D.h) - 128, 0, (S.cy - 1) << 8), mj = my >> 8, f = my & 255, mj1 = mj + 1 < S.cy ? mj + 1 : mj, top = D.white;
    for (int c = 0; c < 3; c++) { for (int i = 0; i < S.cx; i++) { rc[c][i] = S.mesh[c][mj][i] * (256 - f) + S.mesh[c][mj1][i] * f; int t = (65535 - (int)(rc[c][i] >> 8)) * (D.gain[c] >> 2) >> 6; if (t < top) top = t; }
        rc[c][S.cx] = rc[c][S.cx - 1]; }
    return top < 4096 ? 4096 : top;
}
/* one row, into d for the screen or into px, 0xRRGGBB, for a JPEG */
static void draw_row(Hand *F, int y, u16 *d, u32 *px) {
    static const u8 bayer[4][4] = { { 0, 8, 2, 10 }, { 12, 4, 14, 6 }, { 3, 11, 1, 9 }, { 15, 7, 13, 5 } };
    int w = D.w, h = D.h, dw = D.dw, dx0 = D.dx0, dx1 = D.dx1, sx0 = D.sx0, sx1 = D.sx1, draft = D.draft, K = D.K, H = D.H, W = D.W, kdiv = D.kdiv, hdiv = D.hdiv, useChr = D.useChr, nz = D.nz, nzk = D.nzk, top = D.top, sh = D.sh, sat = D.sat, levels = S.levels;
    const int (*CM)[3] = D.CM, *gain = D.gain, *ky = D.ky; const u32 (*rc)[MAXCX + 1] = (const u32 (*)[MAXCX + 1])F->rc;
    int syq = D.y0 + y * D.step, sy = syq >> 12;
    if (px) memset(px, 0, dw * 4);
    if (draft && y + 1 < D.dh) memset(d + dw, 0, dw * 2);
    if (syq < 0 || sy >= h || dx1 <= dx0) { if (!px) memset(d, 0, dw * 2); return; }
    if (!px) { if (dx0) memset(d, 0, dx0 * 2);
        if (dx1 < dw) memset(d + dx1, 0, (dw - dx1) * 2); }
    int ya = clampi(sy - (K - 1) / 2, 0, h - K), yh = clampi(ya - H, 0, h - W);
    for (int k = yh; k < yh + W; k++) if (F->have[k % RING] != k) { int i = k % RING; F->have[i] = k; mean_rows(D.stack, k, sx0, sx1, F->rows[0][i], F->rows[1][i], F->rows[2][i]);
        for (int c = 0; c < 3; c++) { u16 *o = F->rows[c][i]; int t = D.burnt[c]; if (t < 65535) for (int x = sx0; x < sx1; x++) if (o[x] > t) o[x] = t; } }
    if (sy != F->lastSy) { if (F->lastSy < 0 || D.mode == 2) F->top3 = bg_row(sy, F->rc);
        F->lastSy = sy; }
    int top3 = F->top3, v = clampi((2 * ya + K - 4) * 32, 0, (D.ch - 1) * 256 - 1);
    if (useChr && v != F->lastV) { F->lastV = v; int ly = v >> 8, f = v & 255;       /* colour minus brightness of the map, between the two rows of it this one is between */
        for (int k = ly; k < ly + 2; k++) if (F->lastLy[k & 1] != k) { F->lastLy[k & 1] = k; const u16 *q = chr + k * D.cw; int (*to)[3] = F->chroma[k & 1]; u32 rk[3][MAXCX + 1]; int topk = bg_row(k * 4 + 2, rk);
            for (int x = D.m0; x < D.m1; x++) { int t[3], mx = clampi(((x * 4 + 2) * S.cx << 8) / w - 128, 0, (S.cx - 1) << 8);
                for (int c = 0; c < 3; c++) t[c] = clampi((q[c * D.cn + x] - bg_at(rk[c], mx >> 8, mx & 255)) * gain[c] >> 8, -8192, topk);
                int a = (CM[0][0] * t[0] + CM[0][1] * t[1] + CM[0][2] * t[2]) >> 10, b = (CM[1][0] * t[0] + CM[1][1] * t[1] + CM[1][2] * t[2]) >> 10,
                    e = (CM[2][0] * t[0] + CM[2][1] * t[1] + CM[2][2] * t[2]) >> 10, Y = (a * 77 + b * 150 + e * 29) >> 8;
                to[x][0] = (a - Y) * sat >> 8; to[x][1] = (b - Y) * sat >> 8; to[x][2] = (e - Y) * sat >> 8; } }
        const int (*a)[3] = (const int (*)[3])F->chroma[ly & 1], (*b)[3] = (const int (*)[3])F->chroma[~ly & 1];
        for (int x = D.m0; x < D.m1; x++) for (int c = 0; c < 3; c++) F->tint[x][c] = a[x][c] + (((b[x][c] - a[x][c]) >> 4) * f >> 4); }
    const u16 *R[4], *G[4], *B[4], *hr[3][RING]; for (int k = 0; k < K; k++) { int i = (ya + k) % RING; R[k] = F->rows[0][i]; G[k] = F->rows[1][i]; B[k] = F->rows[2][i]; }
    for (int k = 0; k < W; k++) for (int c = 0; c < 3; c++) hr[c][k] = F->rows[c][(yh + k) % RING];
    const u8 *dith = bayer[(y >> draft) & 3]; int night = D.night, low = D.low, count = !(y & 3);
    for (int x = dx0; x < dx1; x += 1 + draft) {
        int xa = D.xs[x], t0, t1, t2;
        if (K == 1) { t0 = R[0][xa]; t1 = G[0][xa]; t2 = B[0][xa]; }
        else if (K == 2) { t0 = (R[0][xa] + R[0][xa + 1] + R[1][xa] + R[1][xa + 1]) >> 2; t1 = (G[0][xa] + G[0][xa + 1] + G[1][xa] + G[1][xa + 1]) >> 2;
            t2 = (B[0][xa] + B[0][xa + 1] + B[1][xa] + B[1][xa + 1]) >> 2; }
        else { u32 a = 0, b = 0, e = 0; for (int k = 0; k < K; k++) for (int q = xa; q < xa + K; q++) { a += R[k][q]; b += G[k][q]; e += B[k][q]; }
            t0 = (int)((u64)a * kdiv >> 16); t1 = (int)((u64)b * kdiv >> 16); t2 = (int)((u64)e * kdiv >> 16); }
        int ce = D.cellOf[x], f = D.fracOf[x], b0 = bg_at(rc[0], ce, f), b1 = bg_at(rc[1], ce, f), b2 = bg_at(rc[2], ce, f); t0 -= b0; t1 -= b1; t2 -= b2;
        int r, g, bl, Y = (ky[0] * (t0 >> 2) + ky[1] * (t1 >> 2) + ky[2] * (t2 >> 2)) >> 8, co[3];
        if (useChr && Y < top) { const int *a = F->tint[D.lxs[x]], *b = a + 3; int q = D.lfs[x]; for (int c = 0; c < 3; c++) co[c] = a[c] + (((b[c] - a[c]) >> 4) * q >> 4); }
        if (useChr && Y <= nz) { r = Y + co[0]; g = Y + co[1]; bl = Y + co[2]; }          /* most of the sky */
        else {
            if (H) { u32 a = 0, b = 0, e = 0; int q = D.hxs[x];                      /* colour from a wider place, in proportion to the brightness of this one */
                for (int k = 0; k < W; k++) { const u16 *i = hr[0][k] + q, *j = hr[1][k] + q, *l = hr[2][k] + q; for (int n = 0; n < W; n++) { a += i[n]; b += j[n]; e += l[n]; } }
                t0 = (int)((u64)a * hdiv >> 16) - b0; t1 = (int)((u64)b * hdiv >> 16) - b1; t2 = (int)((u64)e * hdiv >> 16) - b2; }
            t0 = t0 * gain[0] >> 8; t2 = t2 * gain[2] >> 8; if (t0 > top3) t0 = top3;
            if (t1 > top3) t1 = top3;
            if (t2 > top3) t2 = top3;
            r = (CM[0][0] * t0 + CM[0][1] * t1 + CM[0][2] * t2) >> 10; g = (CM[1][0] * t0 + CM[1][1] * t1 + CM[1][2] * t2) >> 10;
            bl = (CM[2][0] * t0 + CM[2][1] * t1 + CM[2][2] * t2) >> 10; int y3 = (r * 77 + g * 150 + bl * 29) >> 8;
            r = (r - y3) * sat >> 8; g = (g - y3) * sat >> 8; bl = (bl - y3) * sat >> 8;
            if (!H) Y = y3;
            else if (y3 * 8 <= Y) { int q = y3 * 64 <= Y ? 0 : 8; r *= q; g *= q; bl *= q; }
            else { int q = ratio(Y, y3); r = (r >> 2) * q >> 4; g = (g >> 2) * q >> 4; bl = (bl >> 2) * q >> 4; }
            if (useChr && Y < top) { int a = clampi((Y - nz) * nzk >> 8, 0, 256), b = 256 - a;      /* 0 in the noise, 256 well above it */
                r = (co[0] * b + r * a) >> 8; g = (co[1] * b + g * a) >> 8; bl = (co[2] * b + bl * a) >> 8; }
            r += Y; g += Y; bl += Y;
        }
        r += sh; g += sh; bl += sh;
        if (count && !(x & 3)) { int i0 = PRE(r), i1 = PRE(g), i2 = PRE(bl); F->hist[0][i0]++; F->hist[1][i1]++; F->hist[2][i2]++; F->hist[3][(i0 * 77 + i1 * 150 + i2 * 29) >> 8]++; }
        r = r <= 0 ? 0 : r < 4096 ? S.lut1[r] : S.lut2[(r > 65535 ? 65535 : r) >> 4];
        g = g <= 0 ? 0 : g < 4096 ? S.lut1[g] : S.lut2[(g > 65535 ? 65535 : g) >> 4];
        bl = bl <= 0 ? 0 : bl < 4096 ? S.lut1[bl] : S.lut2[(bl > 65535 ? 65535 : bl) >> 4];
        if (levels) { int L = (r * 77 + g * 150 + bl * 29) >> 8, to = S.level[L >> 2], a = S.along[L >> 2], most;
            r = to + ((r - L) * a >> 10); g = to + ((g - L) * a >> 10); bl = to + ((bl - L) * a >> 10);
            most = r > g ? r : g; if (bl > most) most = bl;
            if (most > TOP) { int q = ratio(TOP - to, most - to); r = to + ((r - to) * q >> 6); g = to + ((g - to) * q >> 6); bl = to + ((bl - to) * q >> 6); }      /* paler, not another colour */
            if (r < 0) r = 0;
            if (g < 0) g = 0;
            if (bl < 0) bl = 0; }
        r = (r + 8) >> 4; g = (g + 8) >> 4; bl = (bl + 8) >> 4;
        if (night) { r = (r * 77 + g * 150 + bl * 29) >> 8; g = bl = 0; }
        if (px) { px[x] = (u32)r << 16 | g << 8 | bl; continue; }
        int di = dith[(x >> draft) & 3]; u32 to;
        if (low) {                                     /* the camera's RGBA4444 framebuffer: dither to 4 bits here */
            r += di; g += di; bl += di; r = r > 255 ? 15 : r >> 4; g = g > 255 ? 15 : g >> 4; bl = bl > 255 ? 15 : bl >> 4;
            if (night) g = bl = 0;
            to = (r << 1 | r >> 3) << 11 | (g << 2 | g >> 2) << 5 | (bl << 1 | bl >> 3);
        } else {
            r += di >> 1; g += di >> 2; bl += di >> 1;
            if (r > 255) r = 255;
            if (g > 255) g = 255;
            if (bl > 255) bl = 255;
            to = (r >> 3) << 11 | (g >> 2) << 5 | bl >> 3; }
        d[x] = to;
        if (draft && x + 1 < dx1) d[x + 1] = to;
    }
    if (draft && y + 1 < D.dh) memcpy(d + dw, d, dw * 2);
}
static void draw_begin(void) {                        /* nothing of this picture is in anyone's hands yet */
    memset(S.hist, 0, sizeof S.hist);
    for (int k = 0; k < CREW; k++) { Hand *F = hand + k; for (int i = 0; i < RING; i++) F->have[i] = -1;
        F->lastLy[0] = F->lastLy[1] = F->lastV = F->lastSy = -1; memset(F->hist, 0, sizeof F->hist); }
}
static void draw_end(void) { for (int k = 0; k < CREW; k++) for (int c = 0; c < LS_HISTS; c++) for (int i = 0; i < LS_BINS; i++) S.hist[c][i] += hand[k].hist[c][i]; }
static void draw_job(void *arg, int i, int who) { int end = (i + 1) * TILE < D.dh ? (i + 1) * TILE : D.dh; if (D.may && stopping) return;
    for (int y = i * TILE; y < end; y += 1 + D.draft) draw_row(hand + who, y, D.dst + y * D.dw, 0); }

/* how far the medians of the cells, in green, are from the background that is taken from them: 0.74 times the median distance, half of a sigma */
static int spread_of(u16 was[MAXCY][MAXCX], int mode, int bg) {
    static u16 d[MAXCX * MAXCY]; int n = 0; for (int j = 0; j < S.cy; j++) for (int i = 0; i < S.cx; i++) { int v = was[j][i] - (mode == 2 ? S.mesh[1][j][i] : bg); d[n++] = v < 0 ? -v : v; }
    return n < 24 ? 0 : kth(d, n, n / 2) * 47 >> 6; }
/* may: may be given up. A coarse picture takes the background and the colours of the last one, though frames have come since: it is there to follow a slider */
static int draw_setup(int dw, int dh, const int *p, int source, int may) {
    int w = S.w, h = S.h, stack = source == 0; if (!w || dw > MAXW || (stack && !S.nframes)) return LS_E_FORMAT;
    const int (*CM)[3] = S.live ? SRGB : CAMERA; int *bg = D.bg, *gain = D.gain;
    ls_phase = "render"; static int sg[3], fitted; static u16 cells[3][MAXCY][MAXCX], was[MAXCY][MAXCX]; int t0 = ls_ms(), t1;
    int late = stack && !S.drawn && S.shown && p[P_DRAFT] && fitted == (p[P_BG] == 2), same = stack && (S.drawn || late) && fitted == (p[P_BG] == 2);
    if (!same) measure_bg(stack, bg, sg, 5); else memcpy(S.mesh, cells, sizeof cells);
    gain[0] = S.wbR * clampi(p[P_RGAIN], 20, 300) / 100; gain[1] = 256; gain[2] = S.wbB * clampi(p[P_BGAIN], 20, 300) / 100;
    /* white: where the first colour burns out. Cutting all three there keeps burnt-out parts white instead of pink */
    int white = 61439; for (int c = 0; c < 3; c++) { int t = (65535 - bg[c]) * (gain[c] >> 2) >> 6; if (t < white) white = t; }
    if (white < 4096) white = 4096;
    for (int c = 0; c < 3; c++) D.burnt[c] = clampi(bg[c] + (int)(((u32)white << 8) / (gain[c] > 0 ? gain[c] : 1)), 0, 65535);      /* and before pixels are averaged */
    /* A stretch that follows the noise shows ever fainter light and always the same grain; one that stays shows the grain go */
    int ref = sg[1], hold = stack ? p[P_HOLD] : 0; if (hold && S.sigma1 > ref) ref = hold > 1 ? S.sigma1 : (int)fsqrt_((float)ref * S.sigma1);
    if (!same) { memcpy(was, S.mesh[1], sizeof was); if (p[P_BG] == 2) par(fit_job, sg, 3);
        memcpy(cells, S.mesh, sizeof cells); fitted = p[P_BG] == 2; }
    S.tMesh = ls_ms() - t0; if (may && stopping) { if (!same) S.drawn = S.shown = 0; return LS_E_STOP; }
    D.sh = build_lut(ref, spread_of(was, p[P_BG], bg[1]), p[P_BG] ? bg[1] - PED : 0, white, p); D.sat = clampi(p[P_SAT], 0, 10) * 64;            /* Q8, 4 = natural */
    int step, x0, y0, K, zoom = p[P_ZOOM];
    if (zoom == 0) { int s1 = (w << 12) / dw, s2 = (h << 12) / dh; step = s1 > s2 ? s1 : s2; x0 = ((w << 12) - dw * step) / 2; y0 = ((h << 12) - dh * step) / 2; }
    else { step = zoom == 1 ? 4096 : zoom == 2 ? 2048 : 1024; x0 = p[P_PANX] * (w << 2) - dw * step / 2; y0 = p[P_PANY] * (h << 2) - dh * step / 2;
        /* pan is 0..1024 of the frame: 1024 << 2 == 1 << 12 */
        int mx = (w << 12) - dw * step, my = (h << 12) - dh * step; x0 = mx < 0 ? mx / 2 : clampi(x0, 0, mx); y0 = my < 0 ? my / 2 : clampi(y0, 0, my); }
    K = clampi(p[P_NR], 0, 2) + clampi((step + 1900) >> 12, 1, 4); if (zoom > 1 && K < 2) K = 2;      /* averages K x K, at least all that falls on a pixel of the screen */
    if (p[P_NR] >= 3 || K > 4) K = 4;
    /* colour noise: 0 as it is, 1 the sky from the map, 2 also one colour for each star, from all of it, 3 more of both */
    int level = clampi(p[P_COLOUR], 0, 3), H = level < 2 ? 0 : level - 1; if (K + 2 * H > RING) H = (RING - K) / 2;
    if (K + 2 * H > w || K + 2 * H > h) H = 0;
    int W = K + 2 * H, mode = p[P_BG], cw = w / 4, ch = h / 4, nz = (sg[1] >> 4) * 2 + 4; if (level == 3) nz += nz >> 1;
    t1 = ls_ms(); D.useChr = level == 0 ? 0 : (S.drawn || late) && stack && chr && chrStrong == (level == 3) ? 1 : build_chroma(stack, (sg[1] >> 4) * 3 + 6, level == 3, may);
    S.tMap = ls_ms() - t1; if (may && stopping) { S.drawn = S.shown = 0; chrStrong = -1; return LS_E_STOP; }
    if (level == 0 && !same) chrStrong = -1;           /* the map is of another stack */
    if (!late) S.drawn = stack;
    S.shown = stack; D.may = may;
    /* camera RGB to brightness in one step: luminance weights x colour matrix x gains, Q10 */
    for (int c = 0; c < 3; c++) D.ky[c] = (((CM[0][c] * 77 + CM[1][c] * 150 + CM[2][c] * 29) >> 8) * gain[c]) >> 8;

    int dx0 = dw, dx1 = 0, sx1 = 0, sx0 = w;           /* the columns that fall on the picture */
    for (int x = 0; x < dw; x++) { int sxq = x0 + x * step, sx = sxq >> 12; if (sxq < 0 || sx >= w) continue;
        if (x < dx0) dx0 = x;
        dx1 = x + 1; int xa = clampi(sx - (K - 1) / 2, 0, w - K), xh = clampi(xa - H, 0, w - W); D.xs[x] = xa; D.hxs[x] = xh;
        int u = clampi((2 * xa + K - 4) * 32, 0, (cw - 1) * 256 - 1); D.lxs[x] = u >> 8; D.lfs[x] = u & 255;      /* between which two of the map, in 1/256 */
        if (xh < sx0) sx0 = xh;
        if (xh + W > sx1) sx1 = xh + W;
        int mx = clampi(((sx * S.cx) << 8) / w - 128, 0, (S.cx - 1) << 8); D.cellOf[x] = mx >> 8; D.fracOf[x] = mx & 255; }
    D.m0 = clampi((sx0 >> 2) - 1, 0, cw); D.m1 = clampi((sx1 >> 2) + 2, 0, cw);       /* and of the map */
    D.w = w; D.h = h; D.dw = dw; D.dh = dh; D.stack = stack; D.draft = p[P_DRAFT] != 0; D.night = p[P_NIGHT]; D.low = p[P_DEPTH4]; D.step = step; D.x0 = x0; D.y0 = y0;
    D.K = K; D.H = H; D.W = W; D.kdiv = 65536 / (K * K); D.hdiv = 65536 / (W * W); D.mode = mode; D.cw = cw; D.ch = ch; D.cn = cw * ch; D.nz = nz; D.nzk = (256 << 8) / (nz * 3); D.top = nz * 4 + 2;
    D.white = white; D.CM = CM; D.dx0 = dx0; D.dx1 = dx1; D.sx0 = sx0; D.sx1 = sx1; draw_begin(); return LS_OK;
}
int ls_render(uint16_t *dst, int dw, int dh, const int *p, int source) {
    int may = !p[P_DRAFT], rc = dst ? draw_setup(dw, dh, p, source, may) : LS_E_FORMAT; if (rc) return rc;
    int t = ls_ms(); D.dst = dst; par(draw_job, 0, (dh + TILE - 1) / TILE); draw_end(); S.tDraw = ls_ms() - t; return may && stopping ? LS_E_STOP : LS_OK;
}

/* A JPEG in strips of one row of blocks each, which are drawn and packed side by side and then put into the file in their order */
#define STRIPS 4
static struct { Jpeg *j; u8 *buf; int first, rows, cap, n[STRIPS]; } P;
static void strip_job(void *arg, int i, int who) {
    int y = (P.first + i) * P.rows, n = D.dh - y < P.rows ? D.dh - y : P.rows; u32 *px = hand[who].strip; for (int k = 0; k < n; k++) draw_row(hand + who, y + k, 0, px + k * D.dw);
    P.n[i] = jpeg_strip(P.j, px, D.dw, n, P.buf + i * P.cap, P.cap); }
int ls_jpeg(const char *path, uint8_t *out, int cap, int w, int h, int quality, int half, const int *p) {
    static u8 buf[1024]; Jpeg j; if (!S.w || !S.nframes || w < 16 || h < 16 || w > MAXW || h > 8000) return LS_E_FORMAT;
    int q[P_COUNT]; memcpy(q, p, sizeof q); q[P_NIGHT] = q[P_DEPTH4] = q[P_DRAFT] = 0; q[P_ZOOM] = w == S.w && h == S.h; q[P_PANX] = q[P_PANY] = 512;
    int rows = half ? 16 : 8, n = w * rows; u32 *strips = malloc(CREW * n * 4); u8 *packed = malloc(STRIPS * (n * 4 + 1024)); int rc = strips && packed ? draw_setup(w, h, q, 0, 0) : LS_E_MEM, fd = -1;
    if (!rc && path && (fd = open(path, O_WRCT, 0666)) < 0) rc = LS_E_OPEN;
    if (!rc) {
        for (int k = 0; k < CREW; k++) hand[k].strip = strips + k * n;
        jpeg_begin(&j, w, h, quality, half, fd, path ? buf : out, path ? (int)sizeof buf : cap); P.j = &j; P.buf = packed; P.rows = rows; P.cap = n * 4 + 1024;
        int all = (h + rows - 1) / rows; for (P.first = 0; P.first < all && !j.bad; P.first += STRIPS) { int k = all - P.first < STRIPS ? all - P.first : STRIPS;
            par(strip_job, 0, k); for (int i = 0; i < k; i++) jpeg_add(&j, P.buf + i * P.cap, P.n[i], P.first + i == all - 1); }
        rc = jpeg_end(&j); draw_end(); if (rc < 0) rc = path ? LS_E_SHORT : LS_E_MEM;
    }
    free(strips); free(packed); if (fd >= 0 && close(fd) < 0 && rc > 0) rc = LS_E_SHORT;
    return rc;
}

/* ---------------------------------------------------------------- focus */
/* Size of the stars: twice the mean distance of their light from its centre, in pixels of the live view; the middle one of the
 * brightest few. Sharpness, for everything else: the steepness of the edges in the middle of the picture over its brightness. */
#define FR 12
int ls_focus(const u8 *p, int w, int h, int *o) {
    static u16 smp[2048]; static int keepX, keepY; int n = w * h, fresh = fbufN != n; memset(o, 0, F_COUNT * 4);
    if (w < 64 || h < 64) return LS_E_SIZE;
    if (fresh) { free(fbuf); fbuf = malloc(n * 2); fbufN = fbuf ? n : 0; keepX = keepY = -99; if (!fbuf) return LS_E_MEM; }
    ls_phase = "focus"; u16 *f = fbuf;
    for (int i = 0; i < n; i++, p += 4) { int v = p[0] * 77 + p[1] * 150 + p[2] * 29; f[i] = fresh ? v : (f[i] + v + 1) >> 1; }
    int m = 0, step = n / 2048; for (int i = step / 2; i < n && m < 2048; i += step) smp[m++] = f[i];
    int bg = kth(smp, m, m / 2); for (int i = 0; i < m; i++) { int d = smp[i] - bg; smp[i] = d < 0 ? -d : d; }
    int mad = kth(smp, m, m / 2), lim = bg + clampi(mad * 9, 10 << 8, 120 << 8);

    enum { MOST = 24 }; struct { int x, y, v; } s[MOST]; int ns = 0;      /* the highest peaks, none within reach of a higher one */
    for (int y = FR + 1; y < h - FR - 1; y++) { const u16 *r = f + y * w; for (int x = FR + 1; x < w - FR - 1; x++) {
        int v = r[x]; if (v < lim || v < r[x - 1] || v <= r[x + 1] || v < r[x - w] || v <= r[x + w] || v < r[x - w - 1] || v < r[x - w + 1] || v <= r[x + w - 1] || v <= r[x + w + 1]) continue;
        int k = 0, near = -1; for (; k < ns; k++) { int dx = s[k].x - x, dy = s[k].y - y; if (dx * dx + dy * dy < FR * FR) { near = k; if (s[k].v >= v) break; } }
        if (near >= 0 && k < ns) continue;
        for (k = 0; k < ns; ) { int dx = s[k].x - x, dy = s[k].y - y; if (dx * dx + dy * dy < FR * FR) s[k] = s[--ns]; else k++; }
        if (ns < MOST) k = ns++; else { k = 0; for (int i = 1; i < ns; i++) if (s[i].v < s[k].v) k = i; if (s[k].v >= v) continue; }
        s[k].x = x; s[k].y = y; s[k].v = v; } }
    u16 size[MOST]; int good = 0, bx = -1, by = -1, bv = 0, kept = 0;
    for (int k = 0; k < ns; k++) {
        const u16 *c = f + s[k].y * w + s[k].x; u16 ring[8 * FR]; int nr = 0;
        for (int d = -FR; d < FR; d++) { ring[nr++] = c[d - FR * w]; ring[nr++] = c[FR + d * w]; ring[nr++] = c[-d + FR * w]; ring[nr++] = c[-FR - d * w]; }
        int base = kth(ring, nr, nr / 2), high = kth(ring, nr, nr * 9 / 10), top = s[k].v - base; if (top < (8 << 8) || (high - base) * 4 > top) continue;      /* not a star, but part of something */
        int cut = top / 12 > mad * 3 ? top / 12 : mad * 3; u32 t = 0; int sx = 0, sy = 0;
        for (int dy = 1 - FR; dy < FR; dy++) for (int dx = 1 - FR; dx < FR; dx++) { int v = (c[dy * w + dx] - base) >> 4; if (dx * dx + dy * dy >= FR * FR || v * 16 < cut) continue; t += v; sx += v * dx; sy += v * dy; }
        if (!t) continue;
        float cx = (float)sx / t, cy = (float)sy / t, q = 0;
        for (int dy = 1 - FR; dy < FR; dy++) for (int dx = 1 - FR; dx < FR; dx++) { int v = (c[dy * w + dx] - base) >> 4; if (dx * dx + dy * dy >= FR * FR || v * 16 < cut) continue;
            float ex = dx - cx, ey = dy - cy; q += v * fsqrt_(ex * ex + ey * ey); }
        int hfd = (int)(200 * q / t + .5f); if (hfd > 1500) continue;
        size[good++] = hfd; int dx = s[k].x - keepX, dy = s[k].y - keepY, same = dx * dx + dy * dy < 100;      /* the same star as before, as long as it is there */
        if (same > kept || (same == kept && s[k].v > bv)) { bx = s[k].x; by = s[k].y; bv = s[k].v; kept = same; } }
    if (good) { o[F_STARS] = good; o[F_SIZE100] = kth(size, good, good / 2); keepX = o[F_X] = bx; keepY = o[F_Y] = by; } else { keepX = keepY = -99; o[F_X] = w / 2; o[F_Y] = h / 2; }

    /* noise of a gradient from its middle value, which edges hardly touch; then only what is well above it counts */
    int xa = w / 4, xb = w - xa, ya = h / 4, yb = h - ya, na = (xb - xa) * (yb - ya); m = 0; step = na / 2048;
    for (int i = step / 2; i < na && m < 2048; i += step) { const u16 *c = f + (ya + i / (xb - xa)) * w + xa + i % (xb - xa); int d = c[1] - c[-1]; smp[m++] = d < 0 ? -d : d; }
    int thr = (kth(smp, m, m / 2) * 6 >> 4) + 24, wide = xb - xa; thr *= thr; u32 e = 0, t = 0;      /* sums of row means: they fit */
    for (int y = ya; y < yb; y++) { const u16 *r = f + y * w; u32 row = 0, edge = 0; for (int x = xa; x < xb; x++) { row += r[x];
        int gx = (r[x + 1] - r[x - 1]) >> 4, gy = (r[x + w] - r[x - w]) >> 4, g = gx * gx + gy * gy; if (g > thr) edge += g >> 4; }
        t += row / wide; e += edge / wide; }
    float mean = (float)t / (yb - ya) / 16 + 32; o[F_SHARP] = (int)(1000 * fsqrt_((float)e / (yb - ya) * 16) / mean); return LS_OK;
}

/* ---------------------------------------------------------------- FITS (16-bit, 3 planes, linear) */
static void card(char *blk, int n, const char *key, const char *val) {
    char *p = blk + n * 80; int i = 0; for (; key[i]; i++) p[i] = key[i];
    if (val) { p[8] = '='; int len = 0; while (val[len]) len++;
        int at = val[0] == '\'' ? 10 : 30 - len; for (i = 0; i < len; i++) p[at + i] = val[i]; } }
static const char *num(char *b, int v) { char t[12]; int n = 0, k = 0; unsigned u = v < 0 ? -v : v; do { t[n++] = '0' + u % 10; u /= 10; } while (u);
    if (v < 0) b[k++] = '-';
    while (n) b[k++] = t[--n];
    b[k] = 0; return b; }
int ls_save_fits(const char *path, int ms, int iso) {
    if (!S.nframes) return LS_E_FORMAT;
    static char blk[2880]; static u8 row[CELL * MAXCX * 2]; char b[16]; int fd = open(path, O_WRCT, 0666), rc, k = 0; if (fd < 0) return LS_E_OPEN;
    memset(blk, ' ', 2880);
    card(blk, k++, "SIMPLE", "T"); card(blk, k++, "BITPIX", "16"); card(blk, k++, "NAXIS", "3");
    card(blk, k++, "NAXIS1", num(b, S.w)); card(blk, k++, "NAXIS2", num(b, S.h)); card(blk, k++, "NAXIS3", "3");
    card(blk, k++, "BZERO", "32768"); card(blk, k++, "BSCALE", "1"); card(blk, k++, "PEDESTAL", num(b, PED));
    card(blk, k++, "STACKCNT", num(b, S.total)); card(blk, k++, "EXPMS", num(b, ms)); card(blk, k++, "ISOSPEED", num(b, iso));
    card(blk, k++, "XBINNING", num(b, S.scale)); card(blk, k++, "ROWORDER", "'TOP-DOWN'"); card(blk, k++, "INSTRUME", "'ILCE-7S '"); card(blk, k++, "CREATOR", "'AlphaLiveStack'");
    if (FL.kind) card(blk, k++, "FLATCOR", FL.kind == 1 ? "'FLAT    '" : "'AUTO    '");
    card(blk, k++, "END", 0);
    rc = write_full(fd, blk, 2880); long total = 0;
    for (int c = 0; c < 3 && rc > 0; c++) for (int y = 0; y < S.h && rc > 0; y++) {
        for (int x = 0; x < S.w; x++) { int v = stack_px(c, y * S.w + x) - 32768; row[2 * x] = (v >> 8) & 255; row[2 * x + 1] = v & 255; }
        rc = write_full(fd, row, S.w * 2); total += S.w * 2; }
    memset(blk, 0, 2880); if (rc > 0 && total % 2880) rc = write_full(fd, blk, 2880 - total % 2880);
    if (close(fd) < 0) rc = -1;
    return rc > 0 ? LS_OK : LS_E_SHORT;
}

/* ---------------------------------------------------------------- a shot for a computer */
/* As a FITS file (or the RAW itself) in base64, made while it is sent: nothing of this size fits into an Android 2.3 app.
 * One long line, as the INDI server sends it. Shares the decoder's buffers, so no ls_load in between. */
static struct { int fd, bin, x, y, w, h, row, plane, pad, have, at, have0, haveN, stride; u32 off; u8 *buf; } T = { .fd = -1 };
int ls_raw_size(const char *path, int *o) { Raw r; int fd = open(path, O_RD); if (fd < 0) return LS_E_OPEN;
    int rc = parse_arw(fd, &r); close(fd); if (rc) return rc;
    if (r.cw < 1000 || r.ch < 600 || r.cx + r.cw > r.w || r.cy + r.ch > r.h) { r.cw = r.w; r.ch = r.h; }
    o[0] = r.cw & ~1; o[1] = r.ch & ~1; return LS_OK; }
void ls_send_end(void) { if (T.fd >= 0) close(T.fd); T.fd = -1; free(T.buf); T.buf = 0; }
/* bin 1: the pixels of the sensor as they are, 2, 4 or 8 (that of ls_init): the three colours of the current frame, 0: the file.
 * x y w h: the part wanted, in those pixels. head: the finished header of the FITS file. Bytes of the file, or an error */
int ls_send_begin(const char *path, int bin, int x, int y, int w, int h, const u8 *head, int nhead) {
    ls_send_end(); memset(&T, 0, sizeof T); T.fd = -1; T.bin = bin; T.have0 = -1; ls_phase = "send"; int full = 0;
    if (nhead < 0 || nhead > 28800) return LS_E_SIZE;
    if (bin <= 1) { if ((T.fd = open(path, O_RD)) < 0) return LS_E_OPEN; }
    if (bin == 0) { long n = lseek(T.fd, 0, 2); lseek(T.fd, 0, 0); if (n <= 0 || n > 200000000 || !(T.buf = malloc(8192 + 4))) { ls_send_end(); return LS_E_SHORT; } T.h = (int)n; return (int)n; }
    if (bin == 1) { Raw r; int rc = parse_arw(T.fd, &r), craw = r.comp == 32767; if (rc) { ls_send_end(); return rc; }
        if (r.cw < 1000 || r.ch < 600 || r.cx < 0 || r.cy < 0 || r.cx + r.cw > r.w || r.cy + r.ch > r.h) { r.cx = r.cy = 0; r.cw = r.w; r.ch = r.h; }
        T.stride = craw ? r.w : r.w * 2; T.off = r.off; full = r.w; T.pad = craw;
        if ((craw && (r.w & 31)) || r.w > 12000) { ls_send_end(); return LS_E_FORMAT; }
        if (lseek(T.fd, 0, 2) < (long)(r.off + (u32)T.stride * r.h)) { ls_send_end(); return LS_E_SHORT; }
        if (x < 0 || y < 0 || w < 2 || h < 2 || x + w > r.cw || y + h > r.ch) { ls_send_end(); return LS_E_SIZE; }
        x += r.cx & ~1; y += r.cy & ~1; build_curve(&r); S.haveLast = 0;
        if (iocap < 32 * T.stride) { free(iobuf); iobuf = malloc(32 * T.stride); iocap = iobuf ? 32 * T.stride : 0; }
        if (get_lines(full) || !iobuf) { ls_send_end(); return LS_E_MEM; }
    } else if (!S.w || S.bin != bin || x < 0 || y < 0 || w < 2 || h < 2 || x + w > S.w || y + h > S.h) return LS_E_SIZE;
    T.x = x; T.y = y; T.w = w; T.h = h; T.haveN = 0;
    if (!(T.buf = malloc((nhead > w * 2 ? nhead : w * 2) + 2880 + 4))) { ls_send_end(); return LS_E_MEM; }
    memcpy(T.buf, head, nhead); T.have = nhead; int n = w * h * (bin == 1 ? 2 : 6);
    return nhead + (n + 2879) / 2880 * 2880;
}
/* more bytes of the file behind the up to two that are left: 0 at its end, or an error */
static int send_more(void) {
    int left = T.have - T.at; for (int i = 0; i < left; i++) T.buf[i] = T.buf[T.at + i];
    T.at = 0; T.have = left; u8 *o = T.buf + left;
    if (T.bin == 0) { int n = T.h - T.row; if (n <= 0) return 0; if (n > 8192) n = 8192; if (read_full(T.fd, o, n) != n) return LS_E_SHORT; T.row += n; T.have += n; return n; }
    int planes = T.bin == 1 ? 1 : 3; if (T.plane == planes) { int n = (int)((u32)(T.w * planes * 2) * (u32)T.h % 2880); T.plane++; if (!n) return 0; n = 2880 - n; memset(o, 0, n); T.have += n; return n; }
    if (T.plane > planes) return 0;
    const u16 *q; int y = T.y + T.row;
    if (T.bin > 1) q = S.cur[T.plane] + y * S.w + T.x;
    else { if (T.have0 < 0 || y >= T.have0 + T.haveN) { T.have0 = y; T.haveN = T.y + T.h - y < 32 ? T.y + T.h - y : 32; int n = T.haveN * T.stride;
            if (pread_(T.fd, T.off + (u32)y * T.stride, iobuf, n) != n) return LS_E_SHORT; }
        const u8 *src = iobuf + (y - T.have0) * T.stride; if (T.pad) { decode_craw(hand, (const u32 *)src, T.stride, 1 << 20, tone, tone); q = hand[0].line + T.x; } else q = (const u16 *)src + T.x; }
    for (int i = 0; i < T.w; i++) { int v = q[i] ^ 0x8000; o[2 * i] = v >> 8; o[2 * i + 1] = v; }      /* less 32768, the high byte first */
    if (++T.row == T.h) { T.row = 0; T.plane++; }
    T.have += T.w * 2; return T.w * 2;
}
/* the next piece: characters written, 0 when all is sent, or an error */
int ls_send_next(u8 *out, int cap) {
    static const char A[65] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; int n = 0; ls_phase = "send";
    if (!T.buf) return 0;
    while (n + 4 <= cap) {
        if (T.have - T.at < 3) { int r = send_more(); if (r < 0) return r;
            if (!r) { int k = T.have - T.at; if (k > 0) { u32 v = T.buf[T.at] << 16 | (k > 1 ? T.buf[T.at + 1] << 8 : 0); out[n++] = A[v >> 18]; out[n++] = A[(v >> 12) & 63]; out[n++] = k > 1 ? A[(v >> 6) & 63] : '='; out[n++] = '='; }
                ls_send_end(); return n; }
            continue; }
        const u8 *p = T.buf + T.at; int k = (T.have - T.at) / 3; if (k * 4 > cap - n) k = (cap - n) / 4;
        T.at += k * 3;
        for (; k; k--, p += 3, n += 4) { u32 v = p[0] << 16 | p[1] << 8 | p[2]; out[n] = A[v >> 18]; out[n + 1] = A[(v >> 12) & 63]; out[n + 2] = A[(v >> 6) & 63]; out[n + 3] = A[v & 63]; }
    }
    return n;
}

/* ---------------------------------------------------------------- how fast this processor and its memory are, for the log */
#define BIG (4 << 20)
static struct { u32 *p; int what; u32 to; } M;
static void mem_job(void *arg, int i, int who) {
    u32 *p = M.p + i * (BIG / 16), n = BIG / 16, s = 0;
    if (M.what == 0) for (u32 k = 0; k < n; k += 8) s += p[k] + p[k + 1] + p[k + 2] + p[k + 3] + p[k + 4] + p[k + 5] + p[k + 6] + p[k + 7];
    else if (M.what == 1) for (u32 k = 0; k < n; k += 8) { __builtin_prefetch(p + k + 32); s += p[k] + p[k + 1] + p[k + 2] + p[k + 3] + p[k + 4] + p[k + 5] + p[k + 6] + p[k + 7]; }
    else if (M.what == 2) for (u32 k = 0; k < n; k += 8) p[k] = p[k + 1] = p[k + 2] = p[k + 3] = p[k + 4] = p[k + 5] = p[k + 6] = p[k + 7] = k;
    else for (u32 k = 0; k < 3000000; k++) s = s * 1664525u + k;
    __atomic_fetch_add(&M.to, s, __ATOMIC_RELAXED); }
/* ms for: reading 4 MB; the same asked for ahead; writing 4 MB; reading with all cores; 12 million multiplications; the same with all cores */
int ls_bench(int *o) {
    M.p = malloc(BIG); if (!M.p) return LS_E_MEM;
    memset(M.p, 1, BIG); static const int what[6] = { 0, 1, 2, 0, 3, 3 }, all[6] = { 0, 0, 0, 1, 0, 1 };
    for (int k = 0; k < 6; k++) { int t = ls_ms(); M.what = what[k]; if (all[k]) par(mem_job, 0, 4); else for (int i = 0; i < 4; i++) mem_job(0, i, 0);
        o[k] = ls_ms() - t; }
    free(M.p); return LS_OK;
}
