package com.junkski.livestack;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.io.File;
import java.util.List;

/** The RAW files on the card, one at a time, to choose where a stack of them begins and ends. */
final class Raws {
    interface Listener { void onRaw(); }

    private final Handler ui = new Handler();
    private final Listener listener;
    private HandlerThread thread;
    private volatile Handler work;
    private volatile List<File> files;
    private volatile int wanted;

    // for the UI thread, set before onRaw()
    Bitmap bitmap;
    Shot shot;
    /** where the viewer is, of how many (-1: not known yet), and where the stack is to begin (-1: not chosen) */
    int at, count = -1, from = -1;
    boolean searching;

    Raws(Listener l) { listener = l; }

    /** at this file, or at the newest */
    void open(final File first) {
        thread = new HandlerThread("raws");
        thread.start();
        work = new Handler(thread.getLooper());
        count = from = -1;
        at = 0;
        shot = null;
        final int w = ++wanted;
        work.post(new Runnable() { public void run() {
            final List<File> l = Card.raws();
            files = l;
            int i = first == null ? -1 : l.indexOf(first);
            final int to = i < 0 ? l.size() - 1 : i;
            ui.post(new Runnable() { public void run() { if (w == wanted) { count = l.size(); at = Math.max(0, to); listener.onRaw(); } } });
            show(to, w);
        } });
    }

    File file(int i) { return files.get(i); }
    String name(int i) { String n = files == null || i < 0 || i >= files.size() ? "" : files.get(i).getName(); return n.length() > 4 ? n.substring(0, n.length() - 4) : n; }

    void step(int d) { go(Math.max(Math.max(0, from), Math.min(count - 1, at + d))); }

    /** to the one with this number, or the next there is; of several folders the nearest */
    void find(int number) {
        int best = -1, least = Integer.MAX_VALUE;
        for (int i = Math.max(0, from); i < count; i++) {
            int n = Names.number(files.get(i).getName()), off = n < number ? 2 * (number - n) + 1 : 2 * (n - number);
            if (off < least || off == least && Math.abs(i - at) < Math.abs(best - at)) { least = off; best = i; }
        }
        if (best >= 0) go(best);
    }

    private void go(final int to) {
        if (count < 1 || to == at && !searching) return;
        searching = false;
        at = to;
        final int w = ++wanted;
        work.post(new Runnable() { public void run() { show(to, w); } });
        listener.onRaw();
    }

    /** The stack begins here. The viewer goes on to the last of the shots that follow with the same settings. */
    void begin() {
        if (count < 1 || from >= 0) return;
        final int a = from = at, w = ++wanted;
        searching = true;
        listener.onRaw();
        work.post(new Runnable() { public void run() {
            long t = SystemClock.uptimeMillis();
            Shot s = Shot.read(files.get(a)), b;
            int i = a;
            for (; w == wanted && i + 1 < files.size() && SystemClock.uptimeMillis() - t < 15000 && (b = Shot.read(files.get(i + 1))).belongsTo(s); i++) s = b;
            final int to = i;
            ui.post(new Runnable() { public void run() { if (w == wanted) { at = -1; go(to); } } });
        } });
    }

    /** back to choosing the first */
    void unbegin() { int a = from; from = -1; at = -1; go(a); }

    private void show(final int i, final int w) {
        if (w != wanted || i < 0) return;                      // a later key press is waiting
        final File f = files.get(i);
        final Shot s = Shot.read(f);
        put(decode(f, s.thumbAt, s.thumbSize, 1), s, i, w);
        final Handler h = work;                                // null when the viewer was closed meanwhile
        if (h != null) h.postDelayed(new Runnable() { public void run() {  // the large one once the keys rest
            if (w == wanted && s.previewSize > 0) put(decode(f, s.previewAt, s.previewSize, 2), s, i, w);
        } }, 300);
    }

    private static Bitmap decode(File f, int at, int size, int sample) {
        try {
            byte[] p = Shot.part(f, at, size);
            if (p == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(p, 0, p.length, o);
        } catch (Throwable t) { Card.log("raws: " + f + ": " + t); return null; }
    }

    private void put(final Bitmap b, final Shot s, final int i, final int w) {
        ui.post(new Runnable() { public void run() {
            if (w != wanted) { if (b != null) b.recycle(); return; }
            if (bitmap != null) bitmap.recycle();
            bitmap = b;
            shot = s;
            at = i;
            listener.onRaw();
        } });
    }

    void close() {
        if (work == null) return;
        wanted++;
        thread.getLooper().quit();
        work = null;
        if (bitmap != null) bitmap.recycle();
        bitmap = null;
        searching = false;
    }
}
