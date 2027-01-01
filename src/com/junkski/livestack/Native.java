package com.junkski.livestack;

import java.nio.ByteBuffer;

/** jni/core.c. Everything here runs on the engine thread only: the native side keeps one global state. */
final class Native {
    static { System.loadLibrary("livestack"); }
    private Native() {}

    static final int OK = 0, E_OPEN = -1, E_FORMAT = -2, E_SHORT = -3, E_MEM = -4, E_SIZE = -5;
    static final int R_STARS = 10, R_MATCH = 11, R_CLOUD = 12;
    // indexes into render()'s parameters
    static final int P_STRETCH = 0, P_BLACK = 1, P_SAT = 2, P_RGAIN = 3, P_BGAIN = 4, P_BG = 5, P_NR = 6, P_ZOOM = 7,
            P_PANX = 8, P_PANY = 9, P_NIGHT = 10, P_DEPTH4 = 11, P_GAIN = 12, P_LOW = 13, P_MID = 14, P_HIGH = 15, P_DRAFT = 16, P_COUNT = 17, BINS = 128;
    // indexes into info()'s result
    static final int I_FRAMES = 0, I_REJECTED = 1, I_STARS = 2, I_MATCHED = 3, I_FWHM10 = 4, I_DX10 = 5, I_DY10 = 6,
            I_ROT = 7, I_BG = 8, I_SIGMA10 = 9, I_W = 10, I_H = 11, I_DARK = 12, I_HOT = 13, I_TREAD = 14, I_TDECODE = 15, I_RAWW = 16, I_RAWH = 17, I_LOOSE = 18, I_COUNT = 19;

    /** where a report goes if the native code crashes */
    static native void crashFile(String path);
    static native int init(int bin);
    static native void free();
    static native void reset();
    static native int load(String path, int fast);
    static final int CLIP = 1, NOALIGN = 2, AUTOALIGN = 4, LIVE_MAX = 8;

    /** CLIP, NOALIGN */
    static native int stack(int flags);
    /** a live-view picture, 8 bits RGBA: up to LIVE_MAX of them are averaged into the current frame by liveEnd() */
    static native int liveAdd(ByteBuffer rgba, int w, int h);
    static native int liveEnd();
    static native int darkBegin();
    static native int darkAdd();
    static native int darkEnd();
    static native void darkClear();
    static native int darkSave(String path, int tag);
    static native int darkLoad(String path, int tag);
    static native int saveFits(String path, int exposureMs, int iso);
    static native void info(int[] out);
    /** 3 * BINS: red, green, blue of the last picture drawn, before the levels */
    static native void histogram(int[] out);
    static native int render(ByteBuffer rgb565, int w, int h, int[] params, int source);
}
