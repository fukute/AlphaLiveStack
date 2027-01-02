/* The camera's processor has four cores. Long loops are cut into pieces, which whoever is free takes next. */
#ifndef LS_THREADS_H
#define LS_THREADS_H
#define CREW 4                                /* at most: the caller and its helpers */
typedef void (*Job)(void *arg, int i, int who);
void par(Job f, void *arg, int n);            /* f(arg, 0..n-1, who) in any order; who: 0..CREW-1, no two at a time. Returns when all are done */
#endif
