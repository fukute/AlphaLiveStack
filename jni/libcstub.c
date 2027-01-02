/* link-time stand-in for the camera's /system/lib/libc.so: names only, never shipped */
#define X(n) void n(void) {}
X(malloc) X(free) X(memset) X(memcpy) X(open) X(close) X(read) X(write) X(lseek)
X(pthread_create) X(pthread_mutex_lock) X(pthread_mutex_unlock) X(pthread_cond_wait) X(pthread_cond_broadcast) X(setpriority) X(syscall)
