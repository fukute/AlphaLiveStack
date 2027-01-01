package com.junkski.livestack;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.View;

/** The stacked picture and everything written over it. Drawn by hand on the 640x480 the camera gives apps. */
final class Osd extends View {
    static final class Row { final int id; final String name, value; Row(int i, String n, String v) { id = i; name = n; value = v; } }

    static final class Slider {
        final String name, value;
        final float at;                // along its way, 0..1
        final float mark;              // place in the histogram, -1 for none
        Slider(String n, String v, float a, float m) { name = n; value = v; at = a; mark = m; }
    }

    private final Engine engine;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(), picture = new Paint(Paint.FILTER_BITMAP_FLAG),
            photoPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Rect dst = new Rect(), src = new Rect();
    boolean showPicture, showText = true, night;
    float aspect = 4 / 3f;             // of the screen all this is stretched over
    int imageW, imageH;                // of the stack
    boolean browsing;                  // a saved picture in place of the stack:
    Bitmap photo;
    int zoom, panX = 512, panY = 512;
    String top = "", bottom = "", centre = "", hint = "", message = "";
    int quality;                       // 0 neutral, 1 good, 2 rejected
    float progress = -1;               // of the exposure under way
    Row[] menu;
    int menuAt;
    String menuTitle = "";             // of a page under the main one
    /** view gain, black, middle, white: the sliders under the histogram, or null */
    Slider[] sliders;
    int sliderAt;
    /** how to get onto the Wi-Fi: a title and two columns of a QR code with lines under it, or null */
    String cardTitle;
    final boolean[][][] codes = new boolean[2][][];
    final String[][] cardLines = new String[2][];
    private final int[] bars = new int[3 * Native.BINS];

    Osd(Context c, Engine e) {
        super(c);
        engine = e;
        try { text.setTypeface(Typeface.createFromAsset(c.getAssets(), "font.ttf")); } catch (Throwable t) { Card.log("font: " + t); }
    }

    private int ink(int day) { return night ? Color.rgb(210, 40, 30) : day; }

    private void say(Canvas c, String s, float x, float y, float size, int colour, Paint.Align a) {
        text.setTextSize(size);
        text.setTextAlign(a);
        text.setColor(Color.BLACK);
        c.drawText(s, x + 1, y + 1, text);
        text.setColor(ink(colour));
        c.drawText(s, x, y, text);
    }

    /** part of a picture, as large as fits, in its true shape on a screen of any shape */
    private void place(Canvas c, Bitmap b, int sx, int sy, int sw, int sh, int w, int h, Paint p) {
        float shape = (float) sw / sh;
        int dw = shape >= aspect ? w : Math.round(w * shape / aspect), dh = shape >= aspect ? Math.round(h * aspect / shape) : h;
        src.set(sx, sy, sx + sw, sy + sh);
        dst.set((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        c.drawBitmap(b, src, dst, p);
    }

    /** the size at which a line fits into a width: long lines shrink instead of running off the screen */
    private float fit(String s, float size, float width) {
        text.setTextSize(size);
        float w = text.measureText(s);
        return w <= width ? size : size * width / w;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        if (browsing) {
            c.drawColor(Color.BLACK);
            if (photo != null) {
                int pw = photo.getWidth(), ph = photo.getHeight(), sw = pw, sh = ph;
                if (zoom > 0) { sw = Math.min(pw, 640 / zoom); sh = Math.min(ph, Math.round(640 / zoom / aspect)); }
                int x = Math.max(0, Math.min(pw - sw, pw * panX / 1024 - sw / 2)), y = Math.max(0, Math.min(ph - sh, ph * panY / 1024 - sh / 2));
                place(c, photo, x, y, sw, sh, w, h, photoPaint);
            }
        } else if (showPicture) {
            c.drawColor(Color.BLACK);
            synchronized (engine.bitmap) {
                if (Math.abs(aspect - 4 / 3f) < .01f) { dst.set(0, 0, w, h); c.drawBitmap(engine.bitmap, null, dst, picture); }        // pixel for pixel
                else {                                         // a television: without the engine's own bars above and below
                    int sh = zoom > 0 || imageW <= 0 ? Engine.H : Math.min(Engine.H, Engine.W * imageH / imageW);
                    place(c, engine.bitmap, 0, (Engine.H - sh) / 2, Engine.W, sh, w, h, picture);
                }
            }
        }
        c.save();
        c.scale(w / 640f, h / 480f);
        if (showText || menu != null || sliders != null) {
            fill.setColor(0xb0000000);
            c.drawRect(0, 0, 640, 27, fill);
            c.drawRect(0, 453, 640, 480, fill);
            say(c, top, 10, 20, fit(top, 17, 618), Color.WHITE, Paint.Align.LEFT);
            text.setTextSize(15);
            say(c, bottom, 10, 473, fit(bottom, 17, 608 - text.measureText(hint)), quality == 2 ? 0xffff9060 : quality == 1 ? 0xffa0e0a0 : Color.WHITE, Paint.Align.LEFT);
            say(c, hint, 630, 473, 15, 0xffb0b0b0, Paint.Align.RIGHT);
            if (progress >= 0) {
                fill.setColor(ink(0xff60a0ff));
                c.drawRect(0, 27, 640 * Math.min(1, progress), 30, fill);
            }
        }
        if (sliders != null && menu == null) drawLevels(c);
        if (centre.length() > 0 && menu == null && sliders == null) say(c, centre, 320, 235, 24, Color.WHITE, Paint.Align.CENTER);
        if (message.length() > 0) {
            int up = sliders != null && menu == null ? 82 : 0;
            float size = fit(message, 19, 606), tw;
            text.setTextSize(size);
            tw = text.measureText(message);
            fill.setColor(0xd0000000);
            c.drawRect(320 - tw / 2 - 14, 402 - up, 320 + tw / 2 + 14, 436 - up, fill);
            say(c, message, 320, 426 - up, size, 0xffffe080, Paint.Align.CENTER);
        }
        if (cardTitle != null && menu == null) drawCard(c);
        if (menu != null) drawMenu(c);
        c.restore();
    }

    /** the histogram of the picture with the places of black, middle and white in it, and the sliders that move them */
    private void drawLevels(Canvas c) {
        // the histogram on the left, the sliders beside it: most of the picture stays in view
        final int x0 = 14, x1 = 312, base = 446, tall = 78, n = Native.BINS;
        fill.setColor(0xb0000000);
        c.drawRect(0, 362, 640, 453, fill);
        synchronized (engine.bitmap) { System.arraycopy(engine.histogram, 0, bars, 0, bars.length); }
        int most = 1;
        for (int i = 3; i < bars.length; i++) if (i % n != 0 && i % n != n - 1) most = Math.max(most, bars[i]);      // not the ends, where what is cut off piles up
        double scale = tall / Math.log(1 + most);
        for (int i = 0; i < n; i++) {
            float xa = x0 + (x1 - x0) * i / (float) n, xb = x0 + (x1 - x0) * (i + 1) / (float) n;
            int r = (int) Math.min(tall, Math.log(1 + bars[i]) * scale), g = (int) Math.min(tall, Math.log(1 + bars[n + i]) * scale), b = (int) Math.min(tall, Math.log(1 + bars[2 * n + i]) * scale);
            int low = Math.min(r, Math.min(g, b)), high = Math.max(r, Math.max(g, b)), middle = r + g + b - low - high;
            bar(c, xa, xb, base, 0, low, 0xffb0b0b0);
            bar(c, xa, xb, base, low, middle, (r > low ? 0xffc00000 : 0xff000000) | (g > low ? 0xff00a000 : 0) | (b > low ? 0xff2040f0 : 0));
            bar(c, xa, xb, base, middle, high, r == high ? 0xffc03030 : g == high ? 0xff30a030 : 0xff3050f0);
        }
        fill.setColor(ink(0xff808080));
        c.drawRect(x0, base, x1, base + 1, fill);
        for (int i = 0; i < sliders.length; i++) {
            Slider s = sliders[i];
            boolean on = i == sliderAt;
            int y = 381 + i * 21;
            if (s.mark >= 0) {
                float x = x0 + (x1 - x0) * s.mark;
                fill.setColor(ink(on ? 0xffffe080 : 0xffe0e0e0));
                c.drawRect(x - (on ? 1 : .5f), base - tall, x + (on ? 1 : .5f), base, fill);
            }
            if (on) { fill.setColor(night ? 0xff501010 : 0xff24508c); c.drawRect(322, y - 15, 636, y + 5, fill); }
            say(c, s.name, 328, y, fit(s.name, 15, 108), Color.WHITE, Paint.Align.LEFT);
            say(c, s.value, 631, y, 15, 0xffffe080, Paint.Align.RIGHT);
            fill.setColor(ink(0xff909090));
            c.drawRect(446, y - 6, 578, y - 4, fill);
            float x = 446 + 132 * s.at;
            fill.setColor(ink(on ? 0xffffe080 : 0xffe0e0e0));
            c.drawRect(x - 3, y - 12, x + 3, y + 2, fill);
        }
    }

    int[] engineHistogram() { synchronized (engine.bitmap) { return engine.histogram.clone(); } }      // for the tests

    private void bar(Canvas c, float xa, float xb, int base, int from, int to, int colour) {
        if (to <= from) return;
        fill.setColor(night ? Color.rgb(140, 20, 15) : colour);
        c.drawRect(xa, base - to, xb, base - from, fill);
    }

    private void drawCard(Canvas c) {
        fill.setColor(0xff000000);
        c.drawRect(0, 28, 640, 453, fill);
        say(c, cardTitle, 320, 58, fit(cardTitle, 19, 600), 0xff90c0ff, Paint.Align.CENTER);
        for (int k = 0; k < 2; k++) {
            int x = 160 + 320 * k, y = 86;
            String[] l = cardLines[k];
            if (l == null) continue;
            say(c, l[0], x, y, fit(l[0], 16, 304), Color.WHITE, Paint.Align.CENTER);
            boolean[][] q = codes[k];
            if (q != null) {
                int n = q.length, px = 220 / (n + 8), all = (n + 8) * px, left = x - all / 2, up = y + 12;
                fill.setColor(ink(Color.WHITE));
                c.drawRect(left, up, left + all, up + all, fill);
                fill.setColor(Color.BLACK);
                for (int r = 0; r < n; r++) for (int i = 0, j; i < n; i = j + 1) {
                    for (j = i; j < n && q[r][j]; j++) { /* to the end of the dark run */ }
                    if (j > i) c.drawRect(left + (i + 4) * px, up + (r + 4) * px, left + (j + 4) * px, up + (r + 5) * px, fill);
                }
                y = up + all;
            } else y += 90;
            for (int i = 1; i < l.length; i++) say(c, l[i], x, y + 2 + i * 26, fit(l[i], 19, 304), 0xffffe080, Paint.Align.CENTER);
        }
    }

    private void drawMenu(Canvas c) {
        int top = menuTitle.length() > 0 ? 1 : 0, rowH = 25, rows = 15 - top, first = Math.max(0, Math.min(menuAt - rows / 2, menu.length - rows)), x = 296;
        fill.setColor(0xd0000000);
        c.drawRect(x, 30, 640, 450, fill);
        if (top > 0) { say(c, menuTitle, x + 12, 54, 17, 0xff90c0ff, Paint.Align.LEFT); fill.setColor(ink(0xff406080)); c.drawRect(x + 8, 60, 632, 61, fill); }
        for (int i = first; i < menu.length && i < first + rows; i++) {
            int y = 36 + (i - first + top) * rowH + 18;
            if (i == menuAt) { fill.setColor(night ? 0xff501010 : 0xff24508c); c.drawRect(x, y - 19, 640, y + 6, fill); }
            say(c, menu[i].name, x + 12, y, 17, Color.WHITE, Paint.Align.LEFT);
            String v = menu[i].value;
            say(c, i == menuAt && v.length() > 0 && !v.startsWith("[") ? "< " + v + " >" : v, 628, y, 17, 0xffffe080, Paint.Align.RIGHT);
        }
        say(c, Text.get("menu.help"), 628, 440, fit(Text.get("menu.help"), 14, 320), 0xffb0b0b0, Paint.Align.RIGHT);
    }
}
