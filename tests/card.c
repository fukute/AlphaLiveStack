/* The camera's card, for tests/app.sh on Linux (LD_PRELOAD): its file system refuses to change the length of an open file, and whether it
 * lets what is written be written again is not known, so in the app's folder both end as on the camera: "Device or resource busy". */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
static int ours(int fd) { char l[40], p[500]; snprintf(l, sizeof l, "/proc/self/fd/%d", fd); ssize_t n = readlink(l, p, sizeof p - 1); if (n <= 0) return 0;
    p[n] = 0; return strstr(p, "/LIVESTK/") != 0; }
static int no(const char *what) { fprintf(stderr, "FAIL the card refuses: %s\n", what); errno = EBUSY; return -1; }
int ftruncate64(int fd, off64_t n) { if (ours(fd)) return no("another length"); int (*f)(int, off64_t) = dlsym(RTLD_NEXT, "ftruncate64"); return f(fd, n); }
int ftruncate(int fd, off_t n) { return ftruncate64(fd, n); }
ssize_t write(int fd, const void *b, size_t n) { static ssize_t (*f)(int, const void *, size_t); if (!f) f = dlsym(RTLD_NEXT, "write");
    int e = errno; struct stat s; if (fd > 2 && !fstat(fd, &s) && S_ISREG(s.st_mode) && ours(fd) && !(fcntl(fd, F_GETFL) & O_APPEND) && lseek(fd, 0, SEEK_CUR) != s.st_size) return no("writing in the middle");
    errno = e; return f(fd, b, n); }
