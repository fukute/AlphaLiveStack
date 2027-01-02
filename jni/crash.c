/* Writes LIVESTK/CRASH.TXT when the native code dies, then lets Android's own handler (debuggerd, logcat) have its turn.
 * System calls are made directly: in a signal handler little else is safe, and the library keeps its short import list. */
#include "core.h"
const char *volatile ls_phase = "idle";
#ifdef __arm__
typedef struct { void *handler; unsigned long mask, flags; void *restorer; } KAct;       /* the kernel's layout for call 67 */
typedef struct { unsigned long flags, link, stack[3], trap, error, oldmask, r[16], cpsr, fault; } UCtx;
static const int SIGS[] = { 4, 6, 7, 8, 11 };                                             /* ILL ABRT BUS FPE SEGV */
static KAct old[5]; static char path[160]; static volatile int busy;
extern const char __ehdr_start __attribute__((visibility("hidden")));

static long sc(long n, long a, long b, long c) {
    register long r0 __asm__("r0") = a, r1 __asm__("r1") = b, r2 __asm__("r2") = c, r7 __asm__("r7") = n;
    __asm__ volatile("svc 0" : "+r"(r0) : "r"(r1), "r"(r2), "r"(r7) : "memory", "cc"); return r0; }
static char *str(char *p, const char *s) { while (*s) *p++ = *s++; return p; }
static char *hex(char *p, unsigned long v) { for (int i = 28; i >= 0; i -= 4) *p++ = "0123456789abcdef"[(v >> i) & 15]; return p; }

static void on_signal(int sig, void *info, UCtx *u) {
    static char b[1400]; char *p = b; unsigned long base = (unsigned long)&__ehdr_start;
    int was = 0; if (!__atomic_compare_exchange_n(&busy, &was, 1, 0, __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST)) {       /* another core got here first: the report is to be finished before this one ends it all */
        long t[2] = { 0, 10000000 }; for (int i = 0; i < 300 && busy != 2; i++) sc(162, (long)t, 0, 0);
    } else {
        p = str(p, "signal "); p = hex(p, sig); p = str(p, " phase "); p = str(p, ls_phase); p = str(p, "\r\nfault "); p = hex(p, u->fault);
        p = str(p, " code "); p = hex(p, ((unsigned long *)info)[2]); p = str(p, " lib "); p = hex(p, base);
        p = str(p, "\r\npc-lib "); p = hex(p, u->r[15] - base); p = str(p, " lr-lib "); p = hex(p, u->r[14] - base); p = str(p, " cpsr "); p = hex(p, u->cpsr);
        for (int i = 0; i < 16; i++) { p = str(p, i % 4 ? " r" : "\r\nr"); *p++ = "0123456789abcdef"[i]; *p++ = ' '; p = hex(p, u->r[i]); }
        p = str(p, "\r\nstack");                                                        /* words that point into this library */
        unsigned long *s = (unsigned long *)(u->r[13] & ~3ul);
        if (sig == 11 && u->fault - u->r[13] + 4096 < 8192) p = str(p, " overflow?");
        else for (int i = 0, n = 0; i < 400 && n < 24; i++) if (s[i] - base < 0x20000) { *p++ = ' '; p = hex(p, s[i] - base); n++; }
        p = str(p, "\r\n");
        long fd = sc(5, (long)path, 1 | 0100 | 02000, 0666); if (fd >= 0) { sc(4, fd, (long)b, p - b); sc(6, fd, 0, 0); }
        for (int i = 0; i < 5; i++) sc(67, SIGS[i], (long)&old[i], 0);
        busy = 2;
    }
}   /* returning runs the failing instruction again, now with the previous handlers */
void ls_crash_init(const char *file) {
    int i = 0; for (; file[i] && i < (int)sizeof path - 1; i++) path[i] = file[i];
    path[i] = 0;
    static int done; if (done) return;
    done = 1; KAct a = { (void *)on_signal, 0, 4 /* SA_SIGINFO */, 0 };
    for (int k = 0; k < 5; k++) sc(67, SIGS[k], (long)&a, (long)&old[k]);
}
int ls_ms(void) { long t[2] = { 0, 0 }; sc(263, 1, (long)t, 0); return (int)(t[0] * 1000 + t[1] / 1000000); }
#else
#include <time.h>
int ls_ms(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return (int)(t.tv_sec * 1000 + t.tv_nsec / 1000000); }
void ls_crash_init(const char *file) { (void)file; }
#endif
