package com.junkski.livestack;

/** What the focus meter found lately, and the best of it. UI thread only. */
final class Focus {
    static final int KEEP = 120;                 // about 20 seconds
    private static final int STARS = 0, SCENE = 1, KINDS = 2, BLEND = 3;

    private final float[][] seen = new float[KINDS][KEEP];
    private final float[] best = new float[KINDS];
    private int count, starry;
    private boolean chosen;
    /** the stars are measured; otherwise the edges in the middle of the picture */
    boolean stars = true;

    void forget() { count = starry = 0; best[STARS] = best[SCENE] = 0; }

    void other() { stars = !stars; chosen = true; }

    void add(int[] f) {
        seen[STARS][count % KEEP] = f[Native.F_STARS] > 0 ? f[Native.F_SIZE100] / 100f : 0;
        seen[SCENE][count % KEEP] = f[Native.F_SHARP];
        count++;
        if (f[Native.F_STARS] >= 3) starry++;
        if (!chosen && count >= 5) { chosen = true; stars = starry * 2 > count; }
        if (count <= BLEND) return;                                       // the first pictures after a change are still a blend with the ones before
        float a = value(STARS, 0), b = value(SCENE, 0);
        if (a > 0 && (best[STARS] == 0 || a < best[STARS])) best[STARS] = a;
        best[SCENE] = Math.max(best[SCENE], b);
    }

    int count() { return Math.min(count, KEEP); }

    /** the mean of the last few, so many pictures ago; 0 when there was nothing to measure */
    private float value(int kind, int ago) {
        float t = 0;
        int n = 0;
        for (int i = count - 1 - ago; i >= Math.max(0, Math.max(count - KEEP, count - BLEND - ago)); i--) if (seen[kind][i % KEEP] > 0) { t += seen[kind][i % KEEP]; n++; }
        return n == 0 ? 0 : t / n;
    }

    float now() { return value(stars ? STARS : SCENE, 0); }
    float best() { return best[stars ? STARS : SCENE]; }

    /** 1 as good as the best so far, towards 0 the further from it; -1 not known */
    float quality(int ago) {
        float v = value(stars ? STARS : SCENE, ago), b = best();
        return v <= 0 || b <= 0 ? -1 : Math.min(1, stars ? b / v : v / b);
    }

    String text(float v) { return v <= 0 ? "--" : stars ? Math.round(v * 100) / 100f + " px" : "" + Math.round(v); }
}
