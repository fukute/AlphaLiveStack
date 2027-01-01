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
        if (showText || menu != null) {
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
        if (centre.length() > 0 && menu == null) say(c, centre, 320, 235, 24, Color.WHITE, Paint.Align.CENTER);
        if (message.length() > 0) {
            float size = fit(message, 19, 606), tw;
            text.setTextSize(size);
            tw = text.measureText(message);
            fill.setColor(0xd0000000);
            c.drawRect(320 - tw / 2 - 14, 402, 320 + tw / 2 + 14, 436, fill);
            say(c, message, 320, 426, size, 0xffffe080, Paint.Align.CENTER);
        }
        if (menu != null) drawMenu(c);
        c.restore();
    }

    private void drawMenu(Canvas c) {
        int rowH = 25, rows = 15, first = Math.max(0, Math.min(menuAt - rows / 2, menu.length - rows)), x = 296;
        fill.setColor(0xd0000000);
        c.drawRect(x, 30, 640, 450, fill);
        for (int i = first; i < menu.length && i < first + rows; i++) {
            int y = 36 + (i - first) * rowH + 18;
            if (i == menuAt) { fill.setColor(night ? 0xff501010 : 0xff24508c); c.drawRect(x, y - 19, 640, y + 6, fill); }
            say(c, menu[i].name, x + 12, y, 17, Color.WHITE, Paint.Align.LEFT);
            String v = menu[i].value;
            say(c, i == menuAt && v.length() > 0 && !v.startsWith("[") ? "< " + v + " >" : v, 628, y, 17, 0xffffe080, Paint.Align.RIGHT);
        }
        say(c, Text.get("menu.help"), 628, 440, fit(Text.get("menu.help"), 14, 320), 0xffb0b0b0, Paint.Align.RIGHT);
    }
}
