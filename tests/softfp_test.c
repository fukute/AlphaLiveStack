/* jni/softfp.c against the computer's own floating point: random bit patterns and the awkward values */
#define SF_TEST
#define SF(n) sf_##n
#ifndef __arm__
#define pcs(x) unused
#endif
#include "../jni/softfp.c"
#include <stdio.h>
static u32 seed = 1; static u32 rnd(void) { seed ^= seed << 13; seed ^= seed >> 17; seed ^= seed << 5; return seed; }
static u32 fl(u32 u) { return (u & ~SIGN) < 0x800000 ? u & SIGN : u; }                      /* subnormal -> 0 */
static int same(float x, float y) { u32 a = bits(x), b = bits(y); if ((a & ~SIGN) > INF && (b & ~SIGN) > INF) return 1;
    b = fl(b); return a == b || ((bits(y) & ~SIGN) == 0x800000 && (a & ~SIGN) == 0); }       /* rounded up out of the subnormals */
static long bad; static void ck(int ok, const char *n, u32 a, u32 b) { if (!ok && bad++ < 10) printf("%s %08x %08x\n", n, a, b); }
int main(void) {
    static const u32 sp[] = { 0, SIGN, INF, INF | SIGN, QNAN, 0x3f800000, 0xbf800000, 0x7f7fffff, 0x00800000, 0x3fffffff, 0x4b7fffff, 0x4effffff, 0xcf000000, 0x4f000000, 1, 7, 0xffffffff, 0x7fffffff };
    int ns = sizeof sp / 4; long N = 20000000;
    for (long i = 0; i < N; i++) {
        u32 a = rnd(), b = rnd(); if (i < ns * ns) { a = sp[i / ns]; b = sp[i % ns]; }
        else if (i & 1) b = (b & ~INF) | ((((a >> 23) + (rnd() % 60) - 30) & 255) << 23);     /* close exponents */
        volatile float x = mk(fl(a)), y = mk(fl(b)); float p = x, q = y;
        ck(same(sf_fadd(p, q), x + y), "add", a, b); ck(same(sf_fsub(p, q), x - y), "sub", a, b);
        ck(same(sf_fmul(p, q), x * y), "mul", a, b); ck(same(sf_fdiv(p, q), x / y), "div", a, b);
        ck(sf_fcmplt(p, q) == (x < y) && sf_fcmple(p, q) == (x <= y) && sf_fcmpgt(p, q) == (x > y) && sf_fcmpge(p, q) == (x >= y) && sf_fcmpeq(p, q) == (x == y), "cmp", a, b);
        if (x > -2147483648.f && x < 2147483648.f) ck(sf_f2iz(p) == (int)x, "f2iz", a, 0);
        if (x >= 0 && x < 4294967296.f) ck(sf_f2uiz(p) == (u32)x, "f2uiz", a, 0);
        ck(same(sf_i2f((s32)a), (float)(s32)a), "i2f", a, 0); ck(same(sf_ui2f(a), (float)a), "ui2f", a, 0);
        u32 d = b >> (a & 31); if (d) { u64 r = sf_uidivmod(a, d); ck((u32)r == a / d && (u32)(r >> 32) == a % d && sf_uidiv(a, d) == a / d, "udiv", a, d);
            if (!(a == SIGN && d == ~0u)) { s32 n = (s32)a, m = (s32)d; r = sf_idivmod(n, m); ck((s32)(u32)r == n / m && (s32)(u32)(r >> 32) == n % m && sf_idiv(n, m) == n / m, "idiv", a, d); } }
    }
    printf("softfp: %ld cases, %ld wrong\n", N, bad); return bad != 0;
}
