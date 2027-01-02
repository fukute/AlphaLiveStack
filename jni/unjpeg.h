/* reads a JPEG of the camera's live view and adds it up in linear light */
#ifndef LS_UNJPEG_H
#define LS_UNJPEG_H
#include <stdint.h>
#define LIVE_OFF 32                           /* what a picture in the sum has on top, so that there is room below black */
#define LIVE_TOP (7679 + LIVE_OFF)             /* white, as in srgb.inc */
int  unjpeg(const uint8_t *p, int n, int *w, int *h);      /* 0: read; 1: not a kind this reads; 2: damaged */
/* the one read last, to three planes, bin 1 or 2 pixels both ways to one; w: pixels to take of each row, a multiple of bin. White is LIVE_TOP */
void unjpeg_add(uint16_t *to[3], int bin, int w);
void unjpeg_free(void);
#endif
