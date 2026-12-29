/* The ARM run-time ABI helpers clang calls for float and division when no VFP may be used. Written here so that
 * the library needs nothing but a clang and ld.lld: the NDK's own run-time library contains VFP instructions.
 * Round to nearest even like IEEE 754; subnormal numbers count as zero, which the engine never gets near.
 * tests/softfp_test.c compares every function with hardware floating point. */
#include <stdint.h>
typedef uint32_t u32; typedef int32_t s32; typedef uint64_t u64;
typedef union { float f; u32 u; } F;
#define ABI __attribute__((pcs("aapcs"), used))
#ifndef SF
#define SF(n) __aeabi_##n
#endif
#define SIGN 0x80000000u
#define INF 0x7f800000u
#define QNAN 0x7fc00000u

static inline float mk(u32 u) { F v; v.u = u; return v.f; }
static inline u32 bits(float f) { F v; v.f = f; return v.u; }
/* m has its leading one at bit 26 (three bits below the fraction: guard, round, sticky) */
static inline float pack(u32 sign, int e, u32 m) {
    u32 r = m & 7; m >>= 3;
    if (r > 4 || (r == 4 && (m & 1))) { if (++m == 0x1000000) { m >>= 1; e++; } }
    if (e >= 255) return mk(sign | INF);
    if (e <= 0) return mk(sign);
    return mk(sign | (u32)e << 23 | (m & 0x7fffff));
}

static float add(u32 a, u32 b) {
    if ((a & ~SIGN) < (b & ~SIGN)) { u32 t = a; a = b; b = t; }          /* |a| >= |b| */
    int ea = (a >> 23) & 255, eb = (b >> 23) & 255; u32 s = a & SIGN;
    if (ea == 255) { if ((a & 0x7fffff) || (eb == 255 && ((a ^ b) & SIGN))) return mk(QNAN); return mk(a); }
    if (!ea) return mk(a & b & SIGN);
    if (!eb) return mk(a);
    u32 ma = ((a & 0x7fffff) | 0x800000) << 3, mb = ((b & 0x7fffff) | 0x800000) << 3; int d = ea - eb;
    if (d) mb = d > 26 ? 1 : (mb >> d) | ((mb << (32 - d)) != 0);
    if ((a ^ b) & SIGN) {
        ma -= mb; if (!ma) return mk(0);
        while (!(ma & (1u << 26))) { ma <<= 1; ea--; }
    } else { ma += mb; if (ma & (1u << 27)) { ma = (ma >> 1) | (ma & 1); ea++; } }
    return pack(s, ea, ma);
}
ABI float SF(fadd)(float a, float b) { return add(bits(a), bits(b)); }
ABI float SF(fsub)(float a, float b) { return add(bits(a), bits(b) ^ SIGN); }

ABI float SF(fmul)(float fa, float fb) {
    u32 a = bits(fa), b = bits(fb), s = (a ^ b) & SIGN; int ea = (a >> 23) & 255, eb = (b >> 23) & 255;
    if (ea == 255 || eb == 255) {
        if ((ea == 255 && (a & 0x7fffff)) || (eb == 255 && (b & 0x7fffff)) || !ea || !eb) return mk(QNAN);
        return mk(s | INF); }
    if (!ea || !eb) return mk(s);
    u64 p = (u64)((a & 0x7fffff) | 0x800000) * ((b & 0x7fffff) | 0x800000); int e = ea + eb - 127;      /* one at bit 46 or 47 */
    if (p >> 47) { e++; p = (p >> 1) | (p & 1); }
    return pack(s, e, (u32)(p >> 20) | ((p & 0xfffff) != 0));
}
ABI float SF(fdiv)(float fa, float fb) {
    u32 a = bits(fa), b = bits(fb), s = (a ^ b) & SIGN; int ea = (a >> 23) & 255, eb = (b >> 23) & 255;
    if ((ea == 255 && (a & 0x7fffff)) || (eb == 255 && (b & 0x7fffff)) || (ea == 255 && eb == 255) || (!ea && !eb)) return mk(QNAN);
    if (ea == 255 || !eb) return mk(s | INF);
    if (!ea || eb == 255) return mk(s);
    u32 n = (a & 0x7fffff) | 0x800000, d = (b & 0x7fffff) | 0x800000, q = 0; int e = ea - eb + 127;
    if (n < d) { n <<= 1; e--; }
    for (int i = 0; i < 27; i++) { q <<= 1; if (n >= d) { n -= d; q |= 1; } n <<= 1; }
    return pack(s, e, q | (n != 0));
}

static int lt(u32 a, u32 b, int orequal) {
    if ((a & ~SIGN) > INF || (b & ~SIGN) > INF) return 0;                /* NaN: false */
    if ((a & ~SIGN) < 0x800000) a = 0;
    if ((b & ~SIGN) < 0x800000) b = 0;
    s32 x = a & SIGN ? -(s32)(a & ~SIGN) : (s32)a, y = b & SIGN ? -(s32)(b & ~SIGN) : (s32)b;
    return orequal ? x <= y : x < y;
}
ABI int SF(fcmplt)(float a, float b) { return lt(bits(a), bits(b), 0); }
ABI int SF(fcmple)(float a, float b) { return lt(bits(a), bits(b), 1); }
ABI int SF(fcmpgt)(float a, float b) { return lt(bits(b), bits(a), 0); }
ABI int SF(fcmpge)(float a, float b) { return lt(bits(b), bits(a), 1); }
ABI int SF(fcmpeq)(float a, float b) { return lt(bits(a), bits(b), 1) && lt(bits(b), bits(a), 1); }
ABI int SF(fcmpun)(float a, float b) { return (bits(a) & ~SIGN) > INF || (bits(b) & ~SIGN) > INF; }

static u32 mag(u32 a, u32 max) { int e = (int)((a >> 23) & 255) - 127; u32 m = (a & 0x7fffff) | 0x800000;
    if (e < 0) return 0;
    if (e > 31) return max;
    m = e > 23 ? m << (e - 23) : m >> (23 - e); return m > max ? max : m; }
ABI int SF(f2iz)(float f) { u32 a = bits(f); if ((a & ~SIGN) > INF) return 0;
    return a & SIGN ? (int)-mag(a, SIGN) : (int)mag(a, 0x7fffffff); }
ABI u32 SF(f2uiz)(float f) { u32 a = bits(f); return (a & SIGN) || (a & ~SIGN) > INF ? 0 : mag(a, 0xffffffffu); }
static float fromu(u32 s, u32 v) { int e = 127 + 26; if (!v) return mk(0);
    while (v >> 27) { v = (v >> 1) | (v & 1); e++; }
    while (!(v >> 26)) { v <<= 1; e--; }
    return pack(s, e, v); }
ABI float SF(ui2f)(u32 v) { return fromu(0, v); }
ABI float SF(i2f)(s32 v) { return v < 0 ? fromu(SIGN, 0u - (u32)v) : fromu(0, (u32)v); }

/* ---- integer division (the Cortex-A5 has no instruction for it); x / 0 gives 0. r0 = quotient, r1 = remainder */
static inline u64 udm(u32 n, u32 d) {
    u32 q = 0; if (!d) return (u64)n << 32;
    if (n >= d) for (int i = __builtin_clz(d) - __builtin_clz(n); i >= 0; i--) if ((n >> i) >= d) { n -= d << i; q |= 1u << i; }
    return (u64)n << 32 | q;
}
ABI u64 SF(uidivmod)(u32 n, u32 d) { return udm(n, d); }
ABI u32 SF(uidiv)(u32 n, u32 d) { return (u32)udm(n, d); }
static inline u64 sdm(s32 n, s32 d) { u64 r = udm(n < 0 ? 0u - (u32)n : (u32)n, d < 0 ? 0u - (u32)d : (u32)d); u32 q = (u32)r, m = (u32)(r >> 32);
    if ((n ^ d) < 0) q = 0u - q;
    if (n < 0) m = 0u - m;
    return (u64)m << 32 | q; }
ABI u64 SF(idivmod)(s32 n, s32 d) { return sdm(n, d); }
ABI s32 SF(idiv)(s32 n, s32 d) { return (s32)(u32)sdm(n, d); }

#ifndef SF_TEST
/* some clang versions prefer these names to memcpy / memset */
#include <stddef.h>
extern void *memset(void *, int, size_t); extern void *memcpy(void *, const void *, size_t);
void __aeabi_memcpy(void *d, const void *s, size_t n) { memcpy(d, s, n); }
void __aeabi_memcpy4(void *d, const void *s, size_t n) { memcpy(d, s, n); }
void __aeabi_memcpy8(void *d, const void *s, size_t n) { memcpy(d, s, n); }
void __aeabi_memset(void *d, size_t n, int c) { memset(d, c, n); }
void __aeabi_memset4(void *d, size_t n, int c) { memset(d, c, n); }
void __aeabi_memset8(void *d, size_t n, int c) { memset(d, c, n); }
void __aeabi_memclr(void *d, size_t n) { memset(d, 0, n); }
void __aeabi_memclr4(void *d, size_t n) { memset(d, 0, n); }
void __aeabi_memclr8(void *d, size_t n) { memset(d, 0, n); }
#endif
