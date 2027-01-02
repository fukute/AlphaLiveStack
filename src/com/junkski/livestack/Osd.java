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
    /** of the value in hand, of that row or slider, or of entry: the letter that is being changed, ALL of it, or NONE */
    static final int NONE = -1, ALL = -2;
    int editAt = NONE;
    /** a number to be entered, in the middle of the screen, or null */
    String entry, entryTitle = "";
    /** ms it took to draw this, in all, at most, and how often */
    int drawMs, drawMost, draws;
    /** view gain, black, middle, white: the sliders under the histogram, or null */
    Slider[] sliders;
    int sliderAt;
    /** how to get onto the Wi-Fi: a title and two columns of a QR code with lines under it, or null */
    String cardTitle;
    final boolean[][][] codes = new boolean[2][][];
    final String[][] cardLines = new String[2][];
    private final int[] bins = new int[Native.HISTS * Native.BINS];
    /** of the histogram: the three colours, the brightness, or one colour */
    static final int RGB = 0, LIGHT = 1, RED = 2;
    int channel;
    /** a name being typed, or null */
    Typing typing;
    /** the focus meter over the live view, or null, and what it looks at, enlarged */
    Focus focus;
    Bitmap spot;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), pixels = new Paint();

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
        long t = android.os.SystemClock.uptimeMillis();
        drawAll(c);
        int ms = (int) (android.os.SystemClock.uptimeMillis() - t);
        drawMs += ms;
        drawMost = Math.max(drawMost, ms);
        draws++;
    }

    /** text that ends at x, with what is being changed of it marked */
    private void value(Canvas c, String s, float x, float y, float size, int at) {
        text.setTextSize(size);
        float w = text.measureText(s);
        if (at != NONE) {
            float a = at < 0 || at >= s.length() ? 0 : text.measureText(s, 0, at), b = at < 0 || at >= s.length() ? w : text.measureText(s, 0, at + 1);
            boolean one = at >= 0 && at < s.length();
            if (one) say(c, s, x - w, y, size, 0xffffe080, Paint.Align.LEFT);
            fill.setColor(night ? 0xffa03020 : 0xffffe080);
            c.drawRect(x - w + a - (one ? 0 : 2), y - size * .95f, x - w + b + (one ? 1 : 2), y + size * .25f, fill);
            if (one) {
                text.setColor(Color.BLACK);
                c.drawText(s, at, at + 1, x - w + a, y, text);
            } else { text.setTextAlign(Paint.Align.LEFT); text.setColor(Color.BLACK); c.drawText(s, x - w, y, text); }
        } else say(c, s, x, y, size, 0xffffe080, Paint.Align.RIGHT);
    }

    private void drawEntry(Canvas c) {
        fill.setColor(0xe0000000);
        c.drawRect(150, 170, 490, 290, fill);
        say(c, entryTitle, 320, 200, fit(entryTitle, 17, 320), 0xff90c0ff, Paint.Align.CENTER);
        text.setTextSize(40);
        value(c, entry, 320 + text.measureText(entry) / 2, 262, 40, editAt);
    }

    private void drawAll(Canvas c) {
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
        if (showText || menu != null || sliders != null || typing != null) {
            fill.setColor(0xb0000000);
            c.drawRect(0, 0, 640, 27, fill);
            c.drawRect(0, 453, 640, 480, fill);
            say(c, top, 10, 20, fit(top, 17, 618), Color.WHITE, Paint.Align.LEFT);
            text.setTextSize(15);
            say(c, bottom, 10, 473, fit(bottom, 17, 608 - text.measureText(hint)), quality == 2 ? 0xffff9060 : quality == 1 ? 0xffa0e0a0 : Color.WHITE, Paint.Align.LEFT);
            say(c, hint, 630, 473, fit(hint, 15, 620), 0xffb0b0b0, Paint.Align.RIGHT);
            if (progress >= 0) {
                fill.setColor(ink(0xff60a0ff));
                c.drawRect(0, 27, 640 * Math.min(1, progress), 30, fill);
            }
        }
        if (sliders != null && menu == null) drawLevels(c);
        if (focus != null && menu == null) drawFocus(c);
        if (centre.length() > 0 && menu == null && sliders == null) say(c, centre, 320, 235, 24, Color.WHITE, Paint.Align.CENTER);
        if (cardTitle != null && menu == null) drawCard(c);
        if (menu != null) drawMenu(c);
        if (entry != null) drawEntry(c);
        if (typing != null) drawTyping(c);
        if (message.length() > 0) {
            int up = typing != null ? 374 : menu != null ? 24 : sliders != null || focus != null ? 82 : 0;
            float size = fit(message, 19, 606), tw;
            text.setTextSize(size);
            tw = text.measureText(message);
            fill.setColor(menu == null && typing == null ? 0xd0000000 : 0xff000000);
            c.drawRect(320 - tw / 2 - 14, 402 - up, 320 + tw / 2 + 14, 436 - up, fill);
            say(c, message, 320, 426 - up, size, 0xffffe080, Paint.Align.CENTER);
        }
        c.restore();
    }

    /** the histogram of the picture with the places of black, middle and white in it, and the sliders that move them */
    private void drawLevels(Canvas c) {
        // the histogram on the left, the sliders beside it: most of the picture stays in view
        final int x0 = 14, x1 = 312, base = 446, tall = 78, n = Native.BINS;
        fill.setColor(0xb0000000);
        c.drawRect(0, 362, 640, 453, fill);
        synchronized (engine.bitmap) { System.arraycopy(engine.histogram, 0, bins, 0, bins.length); }
        int first = channel == RGB ? 0 : channel == LIGHT ? 3 : channel - RED, last = channel == RGB ? 2 : first, most = 1;
        for (int k = first; k <= last; k++) for (int i = 1; i < n - 1; i++) most = Math.max(most, bins[k * n + i]);      // not the ends, where what is cut off piles up
        double scale = tall / Math.log(1 + most);
        for (int k = last; k >= first; k--) {
            line.setColor(night ? Color.rgb(210, 40 + 30 * k, 30) : k == 0 ? 0xffff5050 : k == 1 ? 0xff50e050 : k == 2 ? 0xff6090ff : 0xffe8e8e8);
            line.setStrokeWidth(1.6f);
            float px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                float x = x0 + (x1 - x0) * (i + .5f) / n, y = base - (float) Math.min(tall, Math.log(1 + bins[k * n + i]) * scale);
                if (i > 0) c.drawLine(px, py, x, y, line);
                px = x;
                py = y;
            }
        }
        fill.setColor(ink(0xff808080));
        c.drawRect(x0, base, x1, base + 1, fill);
        for (int i = 0; i < sliders.length; i++) {
            Slider s = sliders[i];
            boolean on = i == sliderAt;
            float y = 377 + i * 17.5f;
            if (s.mark >= 0) {
                float x = x0 + (x1 - x0) * s.mark;
                fill.setColor(ink(on ? 0xffffe080 : 0xffe0e0e0));
                c.drawRect(x - (on ? 1 : .5f), base - tall, x + (on ? 1 : .5f), base, fill);
            }
            if (on) { fill.setColor(night ? 0xff501010 : 0xff24508c); c.drawRect(322, y - 13, 636, y + 4, fill); }
            say(c, s.name, 328, y, fit(s.name, 14, 108), Color.WHITE, Paint.Align.LEFT);
            value(c, s.at < 0 && on && editAt == NONE ? "< " + s.value + " >" : s.value, 631, y, 14, on ? editAt : NONE);
            if (s.at < 0) continue;                            // a choice, not a slider
            fill.setColor(ink(0xff909090));
            c.drawRect(446, y - 6, 578, y - 4, fill);
            float x = 446 + 132 * s.at;
            fill.setColor(ink(on ? 0xffffe080 : 0xffe0e0e0));
            c.drawRect(x - 3, y - 11, x + 3, y + 1, fill);
        }
    }

    /** the last 20 seconds as a line that runs against the best so far, the numbers, and the star itself */
    private void drawFocus(Canvas c) {
        final int x0 = 14, x1 = 312, base = 446, tall = 76, n = Focus.KEEP, have = focus.count();
        fill.setColor(0xb0000000);
        c.drawRect(0, 362, 640, 453, fill);
        fill.setColor(ink(0xff606060));
        for (int k = 0; k <= 4; k++) c.drawRect(x0, base - tall * k / 4f, x1, base - tall * k / 4f + 1, fill);
        line.setColor(ink(0xffffe080));
        line.setStrokeWidth(2);
        float px = 0, py = -1;
        for (int i = have - 1; i >= 0; i--) {
            float q = focus.quality(i), x = x1 - (x1 - x0) * i / (float) (n - 1), y = base - tall * q;
            if (q < 0) { py = -1; continue; }
            if (py >= 0) c.drawLine(px, py, x, y, line);
            px = x;
            py = y;
        }
        float q = focus.quality(0);
        int colour = q >= .95f ? 0xffa0e0a0 : Color.WHITE;
        String name = Text.get(focus.stars ? "focus.star" : "focus.scene"), best = Text.get("focus.best", focus.text(focus.best()));
        say(c, name, 326, 382, fit(name, 15, 200), 0xffb0b0b0, Paint.Align.LEFT);
        if (q < 0) { String s = Text.get("focus.none"); say(c, s, 326, 410, fit(s, 17, 206), 0xffff9060, Paint.Align.LEFT); }
        else {
            say(c, focus.text(focus.now()), 326, 412, 27, colour, Paint.Align.LEFT);
            say(c, Math.round(q * 100) + "%", 532, 412, 20, colour, Paint.Align.RIGHT);
        }
        fill.setColor(ink(0xff404040));
        c.drawRect(326, 419, 532, 427, fill);
        if (q > 0) { fill.setColor(ink(colour)); c.drawRect(326, 419, 326 + 206 * q, 427, fill); }
        say(c, best, 326, 445, fit(best, 15, 206), 0xffffe080, Paint.Align.LEFT);
        if (spot != null) {
            src.set(0, 0, spot.getWidth(), spot.getHeight());
            dst.set(546, 365, 630, 449);
            c.drawBitmap(spot, src, dst, pixels);
        }
    }

    int[] engineHistogram() { synchronized (engine.bitmap) { return engine.histogram.clone(); } }      // for the tests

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

    private void drawTyping(Canvas c) {
        final String[][] k = typing.keys;
        final int rows = k.length, cols = k[0].length, top = 106, high = Math.min(50, 296 / rows), wide = 608 / cols;
        final float size = typing.page == 0 ? 16 : 22;
        fill.setColor(0xff000000);
        c.drawRect(0, 28, 640, 453, fill);
        say(c, Text.get(typing.of < 0 ? "keys.title" : "keys.rename"), 18, 52, 17, 0xff90c0ff, Paint.Align.LEFT);
        say(c, typing.text.length() + " / " + Typing.MOST, 622, 52, 15, 0xffb0b0b0, Paint.Align.RIGHT);
        fill.setColor(night ? 0xff300c0c : 0xff202830);
        c.drawRect(16, 60, 624, 96, fill);
        String s = typing.text.toString();
        float fits = fit(s, 23, 584), end;
        say(c, s, 24, 86, fits, Color.WHITE, Paint.Align.LEFT);
        text.setTextSize(fits);
        end = 26 + text.measureText(s);
        fill.setColor(ink(0xffffe080));
        c.drawRect(end, 66, end + 2, 90, fill);
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) if (k[j][i].length() > 0)
            cell(c, k[j][i], 16 + i * wide, top + j * high, wide, high, size, j == typing.row && i == typing.col, 0xff101418);
        String[] b = { Text.get("keys.space"), Text.get("keys.erase"), Text.get("keys.name." + (typing.page + 1) % Typing.PAGES), Text.get("keys.done") };
        for (int i = 0; i < b.length; i++) cell(c, b[i], 16 + i * 152, 412, 152, 36, 17, typing.row == rows && i == typing.col, 0xff283440);
    }

    private void cell(Canvas c, String s, int x, int y, int w, int h, float size, boolean on, int back) {
        fill.setColor(on ? night ? 0xff702020 : 0xff2f68b8 : night ? 0xff200808 : back);
        c.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        size = fit(s, size, w - 10);
        say(c, s, x + w / 2, y + h / 2 + size * .36f, size, on ? 0xffffe080 : Color.WHITE, Paint.Align.CENTER);
    }

    private void drawMenu(Canvas c) {
        int top = menuTitle.length() > 0 ? 1 : 0, rowH = 25, rows = 15 - top, first = Math.max(0, Math.min(menuAt - rows / 2, menu.length - rows)), x = 296;
        fill.setColor(0xd0000000);
        c.drawRect(x, 30, 640, 450, fill);
        if (top > 0) { say(c, menuTitle, x + 12, 54, 17, 0xff90c0ff, Paint.Align.LEFT); fill.setColor(ink(0xff406080)); c.drawRect(x + 8, 60, 632, 61, fill); }
        for (int i = first; i < menu.length && i < first + rows; i++) {
            int y = 36 + (i - first + top) * rowH + 18;
            if (i == menuAt) { fill.setColor(night ? 0xff501010 : 0xff24508c); c.drawRect(x, y - 19, 640, y + 6, fill); }
            String v = menu[i].value;
            if (i == menuAt && editAt == NONE && v.length() > 0 && !v.startsWith("[") && !MainActivity.onlyTells(menu[i].id)) v = "< " + v + " >";
            text.setTextSize(17);
            say(c, menu[i].name, x + 12, y, fit(menu[i].name, 17, v.length() == 0 ? 320 : 312 - text.measureText(v)), Color.WHITE, Paint.Align.LEFT);
            value(c, v, 628, y, 17, i == menuAt ? editAt : NONE);
        }
        String help = help();
        say(c, help, 628, 440, fit(help, 14, 324), 0xffb0b0b0, Paint.Align.RIGHT);
    }

    /** what the keys do in the menu */
    String help() { return Text.get(editAt == NONE ? "menu.help" : editAt == ALL ? "edit.choice" : "edit.digits"); }
}
