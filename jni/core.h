/* AlphaLiveStack core: ARW decode, star registration, stacking, rendering.
 * Freestanding C (only a few libc calls), integer hot loops: the camera's
 * Cortex-A5 is driven with the soft-float ABI, so no VFP/NEON is assumed. */
#ifndef LS_CORE_H
#define LS_CORE_H
#include <stdint.h>

#define LS_OK          0
#define LS_E_OPEN     -1
#define LS_E_FORMAT   -2   /* not an ARW we can read */
#define LS_E_SHORT    -3   /* file not complete yet */
#define LS_E_MEM      -4
#define LS_E_SIZE     -5   /* size differs from the current stack */
#define LS_E_STOP     -6   /* given up, see ls_stop */
#define LS_E_BRIGHT   -7   /* these pictures are no flat: burnt out ... */
#define LS_E_DIM      -8   /* ... or too dark */
#define LS_R_STARS    10   /* rejected: not enough stars */
#define LS_R_MATCH    11   /* rejected: could not align */
#define LS_R_CLOUD    12   /* rejected: transparency dropped */

#define LS_CLIP        1   /* leave out pixels far above the mean: satellites, aircraft */
#define LS_NOALIGN     2   /* stack as it is: no stars needed */
#define LS_AUTOALIGN   4   /* on the stars if the first frame has enough, else as LS_NOALIGN */
#define LS_LIVE_MAX    8

/* pedestal in 16-bit units, keeps noise below black from clipping */
#define PED 4096

enum { P_STRETCH, P_BLACK, P_SAT, P_RGAIN, P_BGAIN, P_BG, P_NR, P_ZOOM,
       P_PANX, P_PANY, P_NIGHT, P_DEPTH4,
       P_GAIN,                    /* of the view, in thirds of a stop */
       P_LOW, P_MID, P_HIGH,      /* levels, 0..100 of the histogram: what becomes black, middle grey and white */
       P_DRAFT,                   /* every second pixel both ways, to follow a slider */
       P_HOLD,                    /* the stretch follows the noise of the stack (0), of its first frame (2), or what is between (1) */
       P_COLOUR,                  /* against colour noise: 0 none, 1 in the sky, 2 also in the stars, 3 strong */
       P_COUNT };
#define LS_BINS 128               /* of each histogram */
#define LS_HISTS 4                /* red, green, blue, brightness */

enum { I_FRAMES, I_REJECTED, I_STARS, I_MATCHED, I_FWHM10, I_DX10, I_DY10,
       I_ROTMDEG, I_BG, I_SIGMA10, I_W, I_H, I_DARK, I_HOT, I_TREAD, I_TDECODE, I_RAWW, I_RAWH, I_LOOSE,
       I_QUIET10,                 /* how many times less noise than in the first frame, measured, x 10; 0: not known */
       I_TBG, I_TSTARS, I_TMATCH, I_TADD, I_TMESH, I_TMAP, I_TDRAW,      /* ms: the parts of ls_stack; those of ls_render */
       I_FLAT,                    /* 1: the frames are made even with a flat, 2: with what the first one looked like */
       I_CORNER10,                /* ... and the darkest corner became so many times brighter, x 10 */
       I_COUNT };

enum { F_STARS, F_SIZE100, F_X, F_Y, F_SHARP, F_COUNT };     /* ls_focus */

extern const char *volatile ls_phase;        /* what the engine is doing, for the crash report */
void ls_crash_init(const char *file);
int  ls_ms(void);                             /* a clock in milliseconds */
int  ls_threads(int n);                      /* cores to use, 0 for all there are; how many it became */
int  ls_init(int bin);                       /* 2, 4 or 8 pixels of the sensor both ways become one */
void ls_free(void);
void ls_reset(void);
int  ls_load(const char *path, int fast);    /* decode + bin into the current frame */
int  ls_stack(int flags);                    /* register the current frame and add it; LS_CLIP, LS_NOALIGN */
int  ls_live_add(const uint8_t *rgba, int w, int h);  /* up to LS_LIVE_MAX live-view pictures, 8 bits sRGB, averaged into ... */
int  ls_live_jpeg(const uint8_t *jpeg, int n, int bin);      /* the same from the JPEG itself, better; bin 2: 2 by 2 pixels to one */
int  ls_live_end(void);                      /* ... the current frame */
int  ls_dark_begin(void);
int  ls_dark_add(void);                      /* add the current frame (loaded w/o dark) to the master dark */
int  ls_dark_end(void);
void ls_dark_clear(void);
/* A flat: pictures of something evenly bright, taken and added as for a dark. What each place of them lacks against the brightest is
 * given back to the frames from then on, whatever size they are stacked at */
int  ls_flat_end(void);
int  ls_flat_level(void);                    /* how bright the current frame is, in thousandths of what the sensor can take: 300 to 700 is good for a flat */
int  ls_flat_save(const char *path, int tag);
int  ls_flat_load(const char *path, int tag);
void ls_flat_clear(void);
void ls_vignette(int on);                    /* without a flat: even out what gets darker towards the corners, as the first frame shows it */
void ls_stop(int on);                        /* from any thread: ls_render gives up where it is, unless it only draws coarsely */
void ls_cores(int *out3);                    /* how many the processor has; which the app was given, a bit for each; which its work goes to, 0: the same */
int  ls_dark_save(const char *path, int tag);
int  ls_dark_load(const char *path, int tag);
void ls_info(int *out);
int  ls_bench(int *out);
int  ls_render(uint16_t *dst565, int dw, int dh, const int *p, int source); /* source 0 stack, 1 current frame */
/* the stack as a JPEG, as large as it is or reduced: into a file, or into memory when path is 0. half: colour at half the resolution. Bytes, or an error */
int  ls_jpeg(const char *path, uint8_t *out, int cap, int w, int h, int quality, int half, const int *p);
void ls_histogram(int *out);                  /* LS_HISTS * LS_BINS: of the last ls_render, before the levels */
int  ls_focus(const uint8_t *rgba, int w, int h, int *out);   /* a live-view picture: star sizes and the sharpness of the middle, F_* */
int  ls_save_fits(const char *path, int exptime_ms, int iso);
/* a shot for a computer, in base64: see core.c */
int  ls_raw_size(const char *path, int *out2);
int  ls_send_begin(const char *path, int bin, int x, int y, int w, int h, const uint8_t *head, int nhead);
int  ls_send_next(uint8_t *out, int cap);
void ls_send_end(void);
void ls_test_transform(int *out4);           /* a,b (Q16), tx,ty (Q16) of the last match */
#endif
