/* A small baseline JPEG writer: the camera's own one keeps a quarter of the colour of a picture (stars lose theirs), takes it from
 * a bitmap of 5 and 6 bits a colour, and needs the whole of it in the little memory of the app. This one is fed rows. */
#ifndef LS_JPEG_H
#define LS_JPEG_H
#include <stdint.h>
typedef struct {
    int w, h, half;                    /* half: colour at half the resolution both ways, as in most films */
    int fd; uint8_t *out; int cap, n;  /* to a file through a buffer, or into the buffer alone when fd < 0 */
    int total, bad;
    uint32_t bits; int nbits, dc[3]; uint32_t rec[2][64];
} Jpeg;
void jpeg_begin(Jpeg *j, int w, int h, int quality, int half, int fd, uint8_t *out, int cap);
/* the next 8 rows (16 with half): pixels of 0xRRGGBB, stride apart; the last ones may be fewer */
void jpeg_rows(Jpeg *j, const uint32_t *px, int stride, int rows);
int jpeg_end(Jpeg *j);                 /* bytes, or -1 */
#endif
