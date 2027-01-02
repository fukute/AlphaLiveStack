package com.junkski.livestack;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * A film out of JPEGs: QuickTime with "Photo - JPEG", which Macs, iPhones, VLC and every editor know, and which costs the camera
 * nothing but copying. The index has its place at the beginning and is brought up to date every few pictures, so that what
 * is there plays even if the battery ends the work.
 */
final class Movie {
    static final int MOST = 9000, SCALE = 600;
    private static final int FTYP = 20, INDEX = 1200 + 8 * MOST, DATA = FTYP + INDEX;
    private static final long LARGEST = 3900L << 20;           // the cards' file system ends at 4 GB

    final File file;
    private final int fps;
    private final RandomAccessFile f;
    private final int[] at = new int[MOST], size = new int[MOST];
    private int w, h, written;
    private long end = DATA + 8;
    int frames;

    Movie(File to, int perSecond) throws IOException {
        file = to;
        fps = perSecond;
        f = new RandomAccessFile(to, "rw");
        f.setLength(0);
    }

    /** false when it does not fit: another size than the first, or no more room */
    boolean add(byte[] jpeg, int n) throws IOException {
        int s = size(jpeg, n);
        if (s == 0 || frames > 0 && s != (w << 16 | h) || frames >= MOST || end + n > LARGEST) return false;
        w = s >>> 16;
        h = s & 0xffff;
        f.seek(end);
        f.write(jpeg, 0, n);
        at[frames] = (int) end;                                // read without a sign
        size[frames] = n;
        end += n;
        if (++frames == 1 || frames - written >= 10) index();
        return true;
    }

    /** width << 16 | height of a baseline JPEG, 0 when it is none */
    static int size(byte[] b, int n) {
        if (n < 4 || (b[0] & 255) != 0xff || (b[1] & 255) != 0xd8) return 0;
        for (int i = 2; i + 9 < n; ) {
            if ((b[i] & 255) != 0xff) return 0;
            int m = b[i + 1] & 255, l = (b[i + 2] & 255) << 8 | b[i + 3] & 255;
            if (m == 0xff) { i++; continue; }
            if (m == 0xc0 || m == 0xc1) return ((b[i + 7] & 255) << 8 | b[i + 8] & 255) << 16 | (b[i + 5] & 255) << 8 | b[i + 6] & 255;
            if (m == 0xda || m == 0xc2) return 0;
            i += 2 + l;
        }
        return 0;
    }

    int width() { return w; }
    int height() { return h; }
    float seconds() { return (float) frames / fps; }
    private boolean closed;

    /** what there is can be played from now on */
    void index() throws IOException {
        if (closed || frames == 0 || written == frames) return;
        byte[] b = new byte[DATA + 8];
        o = b;
        p = 0;
        atom("ftyp"); text("qt  "); i32(0); text("qt  "); done();
        int long1 = frames * (SCALE / fps);
        atom("moov");
        atom("mvhd"); i32(0); i32(0); i32(0); i32(SCALE); i32(long1); i32(0x10000); i16(0x100); skip(10); matrix(); skip(24); i32(2); done();
        atom("trak");
        atom("tkhd"); i32(15); i32(0); i32(0); i32(1); i32(0); i32(long1); skip(16); matrix(); i32(w << 16); i32(h << 16); done();
        atom("mdia");
        atom("mdhd"); i32(0); i32(0); i32(0); i32(SCALE); i32(long1); i32(0); done();
        atom("hdlr"); i32(0); text("mhlrvide"); skip(12); o[p++] = 0; done();
        atom("minf");
        atom("vmhd"); i32(1); i16(0x40); i16(0x8000); i16(0x8000); i16(0x8000); done();
        atom("hdlr"); i32(0); text("dhlralis"); skip(12); o[p++] = 0; done();
        atom("dinf"); atom("dref"); i32(0); i32(1); atom("alis"); i32(1); done(); done(); done();
        atom("stbl");
        atom("stsd"); i32(0); i32(1);
        atom("jpeg"); skip(6); i16(1); i32(0); text("appl"); i32(0); i32(512); i16(w); i16(h); i32(72 << 16); i32(72 << 16); i32(0); i16(1);
        o[p++] = 12; text("Photo - JPEG"); skip(19); i16(24); i16(-1); done(); done();
        atom("stts"); i32(0); i32(1); i32(frames); i32(SCALE / fps); done();
        atom("stsc"); i32(0); i32(1); i32(1); i32(1); i32(1); done();
        atom("stsz"); i32(0); i32(0); i32(frames); for (int i = 0; i < frames; i++) i32(size[i]); done();
        atom("stco"); i32(0); i32(frames); for (int i = 0; i < frames; i++) i32(at[i]); done();
        done(); done(); done(); done(); done();
        atom("free"); p = DATA; done();
        i32((int) (end - DATA)); text("mdat");
        f.seek(0);
        f.write(b);
        f.getFD().sync();
        written = frames;
        o = null;
    }

    void close() {
        if (closed) return;
        try { index(); } catch (IOException e) { Card.log("film: " + e); }
        closed = true;
        try { f.close(); } catch (IOException e) { Card.log("film: " + e); }
        if (frames == 0 && !file.delete()) Card.log("film: the empty file stays");
    }

    // ---- writing the index
    private byte[] o;
    private int p, depth;
    private final int[] open = new int[16];
    private void atom(String type) { open[depth++] = p; i32(0); text(type); }
    private void done() { int q = p; p = open[--depth]; i32(q - p); p = q; }
    private void text(String s) { for (int i = 0; i < s.length(); i++) o[p++] = (byte) s.charAt(i); }
    private void skip(int n) { p += n; }
    private void i16(int v) { o[p++] = (byte) (v >> 8); o[p++] = (byte) v; }
    private void i32(int v) { i16(v >> 16); i16(v); }
    private void matrix() { i32(0x10000); skip(12); i32(0x10000); skip(12); i32(0x40000000); }
}
