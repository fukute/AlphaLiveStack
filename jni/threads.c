#include "threads.h"
#include "core.h"
#if __STDC_HOSTED__
#include <pthread.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
typedef pthread_t Thread;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER; static pthread_cond_t start = PTHREAD_COND_INITIALIZER, done = PTHREAD_COND_INITIALIZER;
#else                                          /* Android 2.3's own, by name: all zero is their initial state */
typedef long Thread;
static union { long a[16]; } lock, start, done;
extern int pthread_create(Thread *, const void *, void *(*)(void *), void *);
extern int pthread_mutex_lock(void *); extern int pthread_mutex_unlock(void *);
extern int pthread_cond_wait(void *, void *); extern int pthread_cond_broadcast(void *);
extern int open(const char *, int, ...); extern int close(int); extern int read(int, void *, __SIZE_TYPE__);
extern int setpriority(int, int, int); extern long syscall(long, ...);
#endif

/* Sony's Android keeps every app to the last of the four processors (dalvikvm: "cpumask=0x8"), however many threads it has: helpers
 * there take turns with the one they help, and with the keys and the screen. So whoever calculates asks for the others, and leaves
 * that one to the rest of the app. */
static int homes, granted;                    /* the processors the app was given, a bit for each; those its work goes to now */
static int ask(int who, int mask) {           /* who: 0 to look only. The processors the calling thread may use after that, or 0 */
    unsigned long m[4] = { 0, 0, 0, 0 };
#if !__STDC_HOSTED__
    if (who) { m[0] = mask; if (syscall(241, 0, sizeof m, m) < 0) return 0; }      /* sched_setaffinity, for this thread */
    m[0] = 0; if (syscall(242, 0, sizeof m, m) < 0) return 0;                        /* sched_getaffinity */
    return (int)(m[0] & 255);
#else
    return 0;
#endif
}
static void rank(int nice) {
#if !__STDC_HOSTED__
    setpriority(0, 0, nice);                  /* of this thread alone: what the camera itself has to do comes first */
#endif
}

static struct { Job f; void *arg; int n, next, busy, turn; } J;
static int made, used = 1, born[CREW];        /* helpers there are; who works, the caller included; the turn each began at */

static void work(int who) { for (int i; (i = __atomic_fetch_add(&J.next, 1, __ATOMIC_RELAXED)) < J.n; ) J.f(J.arg, i, who); }

static void *helper(void *p) {
    int who = (int)(long)p;
    rank(5); if (granted && who == CREW - 1) { ask(1, homes); rank(10); }      /* the last one works beside the keys and the screen, and gives way to them */
    pthread_mutex_lock(&lock); int seen = born[who];
    for (;;) {
        while (J.turn == seen) pthread_cond_wait(&start, &lock);
        seen = J.turn;
        if (who >= used) continue;
        pthread_mutex_unlock(&lock); work(who); pthread_mutex_lock(&lock);
        if (!--J.busy) pthread_cond_broadcast(&done);
    }
    return 0;
}

void par(Job f, void *arg, int n) {
    if (used < 2 || n < 2) { for (int i = 0; i < n; i++) f(arg, i, 0); return; }
    pthread_mutex_lock(&lock);
    J.f = f; J.arg = arg; J.n = n; J.next = 0; J.busy = used - 1; J.turn++;
    pthread_cond_broadcast(&start); pthread_mutex_unlock(&lock);
    work(0);
    pthread_mutex_lock(&lock);
    while (J.busy) pthread_cond_wait(&done, &lock);
    pthread_mutex_unlock(&lock);
}

static int processors(void) {                 /* as /proc/cpuinfo counts them: "processor\t: 0", ... */
    static char b[4096]; int n = 0, got = 0, fd = open("/proc/cpuinfo", 0); if (fd < 0) return 1;
    for (int r; got < (int)sizeof b && (r = (int)read(fd, b + got, sizeof b - got)) > 0; ) got += r;
    close(fd);
    for (int i = 0; i + 10 < got; i++) { const char *w = "processor"; int k = 0; while (k < 9 && b[i + k] == w[k]) k++;
        if (k == 9 && (i == 0 || b[i - 1] == '\n')) n++; }
    return n < 1 ? 1 : n;
}
/* n: how many work, 0: as many as it can be. The calling thread is the one that will call par() */
int ls_threads(int n) {
    int all = processors(), now = ask(0, 0);
    if (now && !granted) homes = now;
    if (n <= 0) n = all;
    if (n > CREW) n = CREW;
    if (homes && all > 1) {
        int others = ((1 << all) - 1) & ~homes, free_ = 0; for (int i = 0; i < all; i++) free_ += others >> i & 1;
        if (n < 2 || !free_) ask(1, homes);
        else { granted = ask(1, others); if (granted & others) rank(5); else granted = 0; if (!granted && !(homes & (homes - 1))) n = 1; }      /* kept on one: helpers would only be in the way */
    }
    pthread_mutex_lock(&lock);
    while (made < n - 1) { Thread t; born[made + 1] = J.turn; if (pthread_create(&t, 0, helper, (void *)(long)(made + 1))) break; made++; }
    used = n <= made + 1 ? n : made + 1; n = used;
    pthread_mutex_unlock(&lock);
    return n;
}
void ls_cores(int *o) { o[0] = processors(); o[1] = homes; o[2] = granted; }
