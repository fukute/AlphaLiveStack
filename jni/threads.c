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
extern int setpriority(int, int, int);
#endif

static struct { Job f; void *arg; int n, next, busy, turn; } J;
static int made, used = 1, born[CREW];        /* helpers there are; who works, the caller included; the turn each began at */

static void work(int who) { for (int i; (i = __atomic_fetch_add(&J.next, 1, __ATOMIC_RELAXED)) < J.n; ) J.f(J.arg, i, who); }

static void *helper(void *p) {
    int who = (int)(long)p;
#if !__STDC_HOSTED__
    setpriority(0, 0, 5);                     /* of this thread alone: what the camera itself has to do comes first */
#endif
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
int ls_threads(int n) {
    if (n <= 0) n = processors();
    if (n > CREW) n = CREW;
    pthread_mutex_lock(&lock);
    while (made < n - 1) { Thread t; born[made + 1] = J.turn; if (pthread_create(&t, 0, helper, (void *)(long)(made + 1))) break; made++; }
    used = n <= made + 1 ? n : made + 1; n = used;
    pthread_mutex_unlock(&lock);
    return n;
}
