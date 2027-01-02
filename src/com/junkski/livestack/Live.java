package com.junkski.livestack;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;

import com.sony.scalar.hardware.CameraEx;
import com.sony.scalar.hardware.CameraSequence;
import com.sony.scalar.hardware.DeviceBuffer;
import com.sony.scalar.hardware.DeviceMemory;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/**
 * The pictures of the live view, which the camera hands to an app as JPEG (the way Sony's Smart Remote Control gets them).
 * Everything here happens on one thread, and the camera takes no shots until {@link #close()}.
 */
final class Live {
    private static final int WAIT = 3000, MAX = 1 << 20;
    /** the settings that gave pictures, tried first the next time */
    private static int good = 3;
    private static final int WAYS = 4;
    /** bits of those during which the camera restarted: never again */
    static int avoid;
    private static boolean kept;

    private CameraSequence seq;
    private ByteBuffer buf;
    private byte[] jpeg = new byte[0];
    private long last;                     // checksum of the picture before, to tell a new one from the same one again
    private int errors;
    private final int exposureMs;
    /** for the log: pictures asked for, and new ones */
    int asked, fresh, bytes, readMs, decodeMs;

    Live(int exposureMs) { this.exposureMs = exposureMs; }

    interface Wanted { boolean still(); }

    /** Tries the settings known to work on other bodies until pictures come. */
    boolean open(CameraEx ex, int width, Wanted w) {
        for (int i = 0; i < WAYS && w.still(); i++) {
            int way = (good + i) % WAYS;
            if ((avoid & 1 << way) != 0 || way == 3 && width <= 640) continue;
            try {
                Card.logNow("live: open, way " + way + ", width " + width);
                seq = CameraSequence.open(ex);
                CameraSequence.Options o = new CameraSequence.Options();
                if (way == 2) {
                    o.setOption("EXPOSURE_COUNT", 1);
                    o.setOption("RECORD_COUNT", 1);
                    o.setOption("INTERIM_PRE_REVIEW_ENABLED", false);
                    o.setOption("AUTO_RELEASE_LOCK_ENABLED", false);
                } else {
                    o.setOption("PREVIEW_FRAME_FORMAT", 256);              // ImageFormat.JPEG
                    o.setOption("PREVIEW_FRAME_MAX_NUM", 1);
                    o.setOption("JPEG_COMPRESS_MAX_SIZE", way == 3 ? 1024 : width > 640 ? 512 : 256);
                    o.setOption("JPEG_COMPRESS_RATE_DENOM", way == 3 ? 2 : 5);      // 3: less of it, for the faint; whether the camera does that shows in the log, by the bytes
                }
                o.setOption("PREVIEW_FRAME_RATE", way == 1 ? 5000 : 30000);
                o.setOption("PREVIEW_FRAME_WIDTH", way == 0 || way == 3 ? width : 640);
                o.setOption("PREVIEW_FRAME_HEIGHT", way == 1 ? 480 : 0);   // 0: whatever belongs to the width
                if (way == 2) seq.setReleaseLock(false);
                seq.startPreviewSequence(o);
                for (long t = SystemClock.uptimeMillis(); w.still() && errors < 5 && SystemClock.uptimeMillis() - t < WAIT + (way == 3 ? 0 : exposureMs); SystemClock.sleep(30)) {
                    Bitmap b = next();
                    if (b == null) continue;
                    Card.logNow("live: pictures of " + b.getWidth() + "x" + b.getHeight() + ", " + bytes + " bytes, after " + (SystemClock.uptimeMillis() - t) + " ms");
                    b.recycle();
                    good = way;
                    return true;
                }
                Card.logNow("live: no pictures");
            } catch (Throwable t) { Card.logNow("live: way " + way + ": " + t); }
            if (way == 3 && w.still()) avoid |= 1 << way;      // it was worth a try, once
            close();
        }
        return false;
    }

    /** the picture of now; null when it is the same as before or there is none */
    Bitmap next() {
        int n = grab();
        if (n == 0) return null;
        long t = SystemClock.uptimeMillis();
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, n, o);
            if (b == null) throw new IllegalStateException("JPEG of " + n + " bytes not understood");
            decodeMs += (int) (SystemClock.uptimeMillis() - t);
            return b;
        } catch (Throwable e) {
            if (errors++ < 5) Card.logNow("live: " + e);
            return null;
        }
    }

    /** the JPEG that grab() got */
    ByteBuffer data() { return buf; }

    /** the same as it comes, into data(): its bytes, 0 for none */
    int grab() {
        DeviceMemory[] f = null;
        asked++;
        long t0 = SystemClock.uptimeMillis();
        try {
            f = seq.getPreviewSequenceFrames(1);
            if (f == null || f.length == 0 || f[0] == null) return 0;
            DeviceBuffer d = (DeviceBuffer) f[0];
            int n = d.getSize();
            if (n < 4 || n > MAX) throw new IllegalStateException(n + " bytes");
            if (buf == null || buf.capacity() < n) buf = ByteBuffer.allocateDirect(Math.max(n + n / 4, 128 * 1024));
            if (jpeg.length < n) jpeg = new byte[buf.capacity()];
            buf.clear();
            d.read(buf, n, 0);
            buf.clear();
            buf.get(jpeg, 0, n);
            if (jpeg[0] != (byte) 0xff || jpeg[1] != (byte) 0xd8) throw new IllegalStateException("not a JPEG: " + jpeg[0] + " " + jpeg[1]);
            long t1 = SystemClock.uptimeMillis();
            CRC32 c = new CRC32();
            c.update(jpeg, 0, Math.min(n, 24000));
            if (c.getValue() == last) return 0;
            last = c.getValue();
            bytes = n;
            fresh++;
            readMs += (int) (t1 - t0);
            if (!kept) { kept = true; keep(n); }
            return n;
        } catch (Throwable t) {
            if (errors++ < 5) Card.logNow("live: " + t);
            return 0;
        } finally {
            if (f != null) for (DeviceMemory m : f) if (m != null) try { m.release(); } catch (Throwable t) { /* gone already */ }
        }
    }

    boolean broken() { return errors >= 30; }

    /** one picture as it came, to see what the app works with */
    private void keep(int n) {
        try {
            FileOutputStream o = new FileOutputStream(new File(Card.dir(), "LIVEVIEW.JPG"));
            o.write(jpeg, 0, n);
            o.close();
        } catch (Throwable t) { Card.log("live: keep: " + t); }
    }

    void close() {
        if (seq == null) return;
        try { seq.stopPreviewSequence(); } catch (Throwable t) { Card.log("live: stop: " + t); }
        try { seq.release(); } catch (Throwable t) { Card.log("live: release: " + t); }
        seq = null;
        errors = 0;
        Card.logNow("live: closed, asked " + asked + " new " + fresh);
    }
}
