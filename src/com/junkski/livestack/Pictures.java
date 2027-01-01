package com.junkski.livestack;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.HandlerThread;

import java.io.File;
import java.io.FileInputStream;
import java.util.List;
import java.util.Locale;

/** The stacks saved on the card, one at a time. */
final class Pictures {
    interface Listener { void onPicture(); }

    private final Handler ui = new Handler();
    private final Listener listener;
    private HandlerThread thread;
    private Handler work;
    private List<File> files;              // the thread's
    private volatile int wanted;

    // for the UI thread, set before onPicture()
    Bitmap bitmap;
    String name = "";
    int at, count = -1, frames, ms, iso;

    Pictures(Listener l) { listener = l; }

    /** from the newest */
    void open() {
        thread = new HandlerThread("pictures");
        thread.start();
        work = new Handler(thread.getLooper());
        count = -1;
        final int w = ++wanted;
        work.post(new Runnable() { public void run() { files = Card.results(); show(files.size() - 1, w); } });
    }

    void step(final int d) {
        if (count < 2) return;
        final int to = (at + d + count) % count, w = ++wanted;
        at = to;
        work.post(new Runnable() { public void run() { show(to, w); } });
    }

    private void show(final int i, final int w) {
        if (w != wanted) return;                                           // a later key press is waiting
        final File f = i < 0 ? null : files.get(i);
        final int n = files.size(), head[] = { 0, 0, 0 };
        Bitmap b = null;
        if (f != null) try {
            header(new File(f.getPath().substring(0, f.getPath().length() - 4) + ".FIT"), head);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            o.inSampleSize = Math.max(1, Math.max((o.outWidth + 1599) / 1600, (o.outHeight + 1199) / 1200));
            o.inJustDecodeBounds = false;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            b = BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) { Card.log("pictures: " + f + ": " + t); }
        final Bitmap got = b;
        ui.post(new Runnable() { public void run() {
            if (w != wanted) { if (got != null) got.recycle(); return; }
            if (bitmap != null) bitmap.recycle();
            bitmap = got;
            at = i;
            count = n;
            name = f == null ? "" : f.getName().substring(0, f.getName().length() - 4);
            frames = head[0];
            ms = head[1];
            iso = head[2];
            listener.onPicture();
        } });
    }

    /** how many pictures, how long, which ISO: from the FITS file beside the JPEG */
    private static void header(File f, int[] out) {
        String[] keys = { "STACKCNT=", "EXPMS   =", "ISOSPEED=" };
        FileInputStream in = null;
        try {
            byte[] b = new byte[2880];
            in = new FileInputStream(f);
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            String s = new String(b, 0, n, "US-ASCII").toUpperCase(Locale.US);
            for (int c = 0; c + 80 <= n; c += 80) for (int k = 0; k < keys.length; k++)
                if (s.startsWith(keys[k], c)) out[k] = Integer.parseInt(s.substring(c + 9, c + 30).trim());
        } catch (Throwable t) { Card.log("pictures: " + t); }
        finally { if (in != null) try { in.close(); } catch (Exception e) { /* read only */ } }
    }

    void close() {
        if (work == null) return;
        wanted++;
        thread.getLooper().quit();
        work = null;
        if (bitmap != null) bitmap.recycle();
        bitmap = null;
        name = "";
    }
}
