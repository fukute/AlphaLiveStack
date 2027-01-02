package com.junkski.livestack;

import java.nio.ByteBuffer;

/** jni/core.c. Everything here runs on the engine thread only: the native side keeps one global state. */
final class Native {
    static { System.loadLibrary("livestack"); }
    private Native() {}

    static final int OK = 0, E_OPEN = -1, E_FORMAT = -2, E_SHORT = -3, E_MEM = -4, E_SIZE = -5, E_STOP = -6, E_BRIGHT = -7, E_DIM = -8;
    static final int R_STARS = 10, R_MATCH = 11, R_CLOUD = 12;
    // indexes into render()'s parameters
    static final int P_STRETCH = 0, P_BLACK = 1, P_SAT = 2, P_RGAIN = 3, P_BGAIN = 4, P_BG = 5, P_NR = 6, P_ZOOM = 7,
            P_PANX = 8, P_PANY = 9, P_NIGHT = 10, P_DEPTH4 = 11, P_GAIN = 12, P_LOW = 13, P_MID = 14, P_HIGH = 15, P_DRAFT = 16, P_HOLD = 17, P_COLOUR = 18, P_COUNT = 19, BINS = 128, HISTS = 4;
    // indexes into info()'s result
    static final int I_FRAMES = 0, I_REJECTED = 1, I_STARS = 2, I_MATCHED = 3, I_FWHM10 = 4, I_DX10 = 5, I_DY10 = 6,
            I_ROT = 7, I_BG = 8, I_SIGMA10 = 9, I_W = 10, I_H = 11, I_DARK = 12, I_HOT = 13, I_TREAD = 14, I_TDECODE = 15, I_RAWW = 16, I_RAWH = 17, I_LOOSE = 18, I_QUIET10 = 19,
            I_TBG = 20, I_TSTARS = 21, I_TMATCH = 22, I_TADD = 23, I_TMESH = 24, I_TMAP = 25, I_TDRAW = 26, I_FLAT = 27, I_CORNER10 = 28, I_COUNT = 29;
    // indexes into focus()'s result
    static final int F_STARS = 0, F_SIZE100 = 1, F_X = 2, F_Y = 3, F_SHARP = 4, F_COUNT = 5;

    /** where a report goes if the native code crashes */
    static native void crashFile(String path);
    /** how many cores to work with, 0 for all there are: how many it is now */
    static native int threads(int n);
    /** how fast the processor and its memory are: six times in ms, see ls_bench() */
    static native int bench(int[] to);
    static native int init(int bin);
    static native void free();
    static native void reset();
    static native int load(String path, int fast);
    static final int CLIP = 1, NOALIGN = 2, AUTOALIGN = 4, LIVE_MAX = 8;

    /** CLIP, NOALIGN */
    static native int stack(int flags);
    /** a live-view picture, 8 bits RGBA: up to LIVE_MAX of them are averaged into the current frame by liveEnd() */
    static native int liveAdd(ByteBuffer rgba, int w, int h);
    /** the same from the JPEG itself, which keeps what is fainter than a step of 8 bits; bin 2: 2 by 2 pixels to one. E_FORMAT when it is not a kind this reads */
    static native int liveJpeg(ByteBuffer jpeg, int length, int bin);
    static native int liveEnd();
    static native int darkBegin();
    static native int darkAdd();
    static native int darkEnd();
    static native void darkClear();
    static native int darkSave(String path, int tag);
    static native int darkLoad(String path, int tag);
    /** brightness of the current frame in thousandths of what the sensor takes */
    static native int flatLevel();
    /** the pictures since darkBegin() are a flat: from then on frames are made even with it. E_BRIGHT, E_DIM: they are no good for that */
    static native int flatEnd();
    static native int flatSave(String path, int tag);
    static native int flatLoad(String path, int tag);
    static native void flatClear();
    /** without a flat: as the first frame of each stack shows that it gets darker towards the corners */
    static native void vignette(boolean on);
    /** from any thread: a picture that is being drawn finely is given up, as another one is wanted already */
    static native void stop(boolean on);
    /** how many cores there are; those the app was given, a bit for each; those its work goes to */
    static native void cores(int[] out);
    static native int saveFits(String path, int exposureMs, int iso);
    static native void info(int[] out);
    /** HISTS * BINS: red, green, blue, brightness of the last picture drawn, before the levels */
    static native void histogram(int[] out);
    /** a live-view picture, 8 bits RGBA: how large its stars are and how sharp its middle is, F_*; no stack is touched */
    static native int focus(ByteBuffer rgba, int w, int h, int[] out);
    static native int render(ByteBuffer rgb565, int w, int h, int[] params, int source);
    /** the whole stack as a JPEG of that size, into a file or, without a path, into the buffer; half: colour at half the resolution. Bytes, or an error */
    static native int jpeg(String path, ByteBuffer to, int w, int h, int quality, int half, int[] params);

    /** width and height of the pictures of a RAW file */
    static native int rawSize(String path, int[] wh);
    /**
     * A shot for a computer, in base64, made while it is read with sendNext(): bin 1 the pixels of the sensor, 2, 4, 8 (that of init())
     * the colours of the frame loaded, 0 the file itself. The buffer begins with a FITS header of so many bytes. Bytes of the whole, or an error
     */
    static native int sendBegin(String path, int bin, int x, int y, int w, int h, ByteBuffer head, int headLength);
    /** characters put into the buffer; 0 when all of it is through */
    static native int sendNext(ByteBuffer out);
    static native void sendEnd();
}
