package com.junkski.livestack;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.List;

/**
 * A film out of JPEGs: QuickTime with "Photo - JPEG", which Macs, iPhones, VLC and every editor know, and which costs the camera
 * nothing but copying. The camera's file system refuses to change the length of an open file (EBUSY), so everything is only ever
 * added at the end: each picture as an atom of its own, and the index when the film is closed. A film without one, because the
 * battery ended the work, gets it from repair() the next time the app starts.
 */
final class Movie {
    static final int MOST = 9000, SCALE = 600;
    private static final int HEAD = 20 + 16;                   // ftyp; free with our mark and the pictures a second
    private static final int MARK = 0x414c5331, END = 0x414c5345;
    private static final long LARGEST = 3900L << 20;           // the cards' file system ends at 4 GB

    final File file;
    private final int fps;
    private final FileOutputStream f;
    private final int[] at = new int[MOST], size = new int[MOST];
    private int w, h;
    private long end;
    private boolean closed, cut, syncs = true;
    int frames;

    Movie(File to, int perSecond) throws IOException {
        this(to, perSecond, false);
        o = new byte[HEAD];
        atom("ftyp"); text("qt  "); i32(0); text("qt  "); done();
        atom("free"); i32(MARK); i32(fps); done();
        put(o, HEAD);
    }

    private Movie(File to, int perSecond, boolean goOn) throws IOException {
        file = to;
        fps = perSecond;
        f = new FileOutputStream(to, goOn);
    }

    private void put(byte[] b, int n) throws IOException {
        cut = true;                                            // until all of it is there
        f.write(b, 0, n);
        cut = false;
        end += n;
    }

    /** false when it does not fit: another size than the first, or no more room */
    boolean add(byte[] jpeg, int n) throws IOException {
        int s = size(jpeg, n);
        if (s == 0 || !room(s, n)) return false;
        o = new byte[8];
        p = 0;
        i32(n + 8); text("mdat");
        put(o, 8);
        put(jpeg, n);
        note(s, end - n, n);
        if (frames % 10 == 1 && syncs) try { f.getFD().sync(); } catch (IOException e) { syncs = false; Card.log("film: sync: " + e); }
        return true;
    }

    private boolean room(int s, int n) { return frames < MOST && end + n < LARGEST && (frames == 0 || s == (w << 16 | h)); }

    private void note(int s, long where, int n) {
        w = s >>> 16;
        h = s & 0xffff;
        at[frames] = (int) where;                              // read without a sign
        size[frames++] = n;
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

    private byte[] index() {
        o = new byte[1200 + 8 * frames];
        p = 0;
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
        atom("free"); i32(END); i32((int) end); done();        // the last bytes of a film that is whole
        return o;
    }

    void close() {
        if (closed) return;
        closed = true;
        boolean mend = cut;                                    // the card is full, or gone
        try { if (frames > 0 && !cut) { index(); put(o, p); } } catch (IOException e) { Card.log("film: " + e); }
        o = null;
        try { f.close(); } catch (IOException e) { Card.log("film: " + e); }
        if (frames == 0) { if (!file.delete()) Card.log("film: the empty file stays"); }
        else if (mend) try { repair(file); } catch (IOException e) { Card.log("film: " + e); }      // else when the app starts next
    }

    // ---- films that were not closed

    /** gives each its index; empty ones go. The last that can be played now and could not before, or null */
    static Movie repair(List<File> films) {
        Movie last = null;
        for (File f : films) try { Movie m = repair(f); if (m != null) last = m; } catch (IOException e) { Card.log("film: " + f.getName() + ": " + e); }
        return last;
    }

    private static Movie repair(File file) throws IOException {
        long length = file.length();
        if (length == 0) { Card.log("film: " + file.getName() + " is empty, deleted " + file.delete()); return null; }
        RandomAccessFile r = new RandomAccessFile(file, "r");
        Movie m = null;
        byte[] rest = null;
        try {
            if (length < HEAD) return null;
            r.seek(length - 16);
            if (r.readInt() == 16 && r.readInt() == 0x66726565 && r.readInt() == END) return null;
            r.seek(28);
            if (r.readInt() != MARK) return null;             // not one of these
            int fps = r.readInt();
            if (fps < 1 || fps > SCALE) return null;
            m = new Movie(file, fps, true);
            long at = HEAD;
            int s = 0;
            while (at + 8 <= length) {
                r.seek(at);
                int n = r.readInt();
                if (n < 8 || r.readInt() != 0x6d646174 || at + n > length) break;
                if (at == HEAD) {                              // the others are of the same size
                    byte[] j = new byte[Math.min(256 * 1024, n - 8)];
                    r.readFully(j);
                    s = size(j, j.length);
                }
                if (s == 0 || !m.room(s, n)) break;
                m.end = at + n;
                m.note(s, at + 8, n - 8);
                at += n;
            }
            m.end = length;
            if (at < length && m.frames > 0) rest = m.fill(r, at, length);
        } catch (IOException e) {
            if (m != null) m.f.close();
            throw e;
        } finally { r.close(); }
        if (m.frames == 0) { m.close(); Card.log("film: " + file.getName() + " had no picture yet"); return null; }
        if (rest != null) m.put(rest, rest.length);
        m.close();
        Card.log("film: " + file.getName() + " was not closed: " + m.frames + " pictures, index added");
        return m;
    }

    /** what makes a whole atom of the last one, which was cut off: a player steps over it */
    private byte[] fill(RandomAccessFile r, long from, long length) throws IOException {
        int have = (int) Math.min(8, length - from);
        byte[] b = new byte[8];
        r.seek(from);
        r.readFully(b, 0, have);
        boolean zero = true;
        for (int i = 0; i < have && i < 4; i++) zero &= b[i] == 0;
        if (have < 4 && zero) b[3] = 8;
        for (int i = Math.max(have, 4); i < 8; i++) b[i] = (byte) "mdat".charAt(i - 4);
        long n = (b[0] & 255L) << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255, more = Math.max(8, n) - (length - from);
        if (more < 0 || more > 32 << 20) throw new IOException("cannot be mended");
        byte[] out = new byte[(int) more];
        System.arraycopy(b, have, out, 0, Math.min(8 - have, out.length));
        return out;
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
