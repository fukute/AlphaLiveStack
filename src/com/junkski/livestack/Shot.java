package com.junkski.livestack;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** What a RAW file says about its shot, and where the pictures for looking at it are in the file. */
final class Shot {
    /** the exposure as the camera writes it, n/d seconds; d is 0 when the file does not tell */
    int n, d, iso;
    /** aperture x 100, as in Cam; 0 for a lens that does not tell */
    int aperture;
    /** focal length x 10 and the name of the lens; 0 and empty for one that does not tell */
    int focal10;
    String lens = "";
    /** "2027:01-02 09:20:31", or empty */
    String time = "";
    /** JPEGs of 160x120 and 1616x1080: where, and how many bytes; 0 for none */
    int thumbAt, thumbSize, previewAt, previewSize;

    private static final int HEAD = 4096, MOST = 8 << 20;
    private byte[] b = new byte[HEAD];
    private int have;

    /** never null: an empty one when the file cannot be read */
    static Shot read(File f) {
        Shot s = new Shot();
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(f, "r");
            s.fill(r, 0);
            if (s.u16(0) != 0x4949 || s.u16(2) != 42) return s;
            int exif = 0, at = s.i32(4), next = 0, c = s.entries(at);
            for (int i = 0; i < c; i++) {
                int e = at + 2 + 12 * i, tag = s.u16(e);
                if (tag == 0x201) s.previewAt = s.i32(e + 8);
                else if (tag == 0x202) s.previewSize = s.i32(e + 8);
                else if (tag == 0x8769) exif = s.i32(e + 8);
            }
            if (c > 0) next = s.i32(at + 2 + 12 * c);
            c = exif > 0 ? s.entries(exif) : 0;
            for (int i = 0; i < c; i++) {
                int e = exif + 2 + 12 * i, tag = s.u16(e), v = s.i32(e + 8);
                if (tag == 0x829a) { s.n = s.i32(v); s.d = s.i32(v + 4); }
                else if (tag == 0x829d && s.i32(v + 4) > 0) s.aperture = (int) Math.round(100.0 * s.i32(v) / s.i32(v + 4));
                else if (tag == 0x920a && s.i32(v + 4) > 0) s.focal10 = (int) Math.round(10.0 * s.i32(v) / s.i32(v + 4));
                else if (tag == 0xa434) s.lens = s.word(s.i32(e + 4) <= 4 ? e + 8 : v, s.i32(e + 4));
                else if (tag == 0x8827) s.iso = s.u16(e + 8);
                else if (tag == 0x9003 && v > 0 && v + 19 <= s.have) s.time = new String(s.b, v, 19, "US-ASCII");
            }
            if (s.n <= 0 || s.d <= 0) s.n = s.d = 0;
            if (next > 0 && next < MOST) {                     // the directory of the small one is further on
                s.fill(r, next);
                c = s.entries(0);
                for (int i = 0; i < c; i++) {
                    int e = 2 + 12 * i, tag = s.u16(e);
                    if (tag == 0x201) s.thumbAt = s.i32(e + 8);
                    else if (tag == 0x202) s.thumbSize = s.i32(e + 8);
                }
            }
        } catch (Throwable t) { Card.log("shot: " + f + ": " + t); }
        finally { s.b = null; if (r != null) try { r.close(); } catch (IOException e) { /* read only */ } }
        return s;
    }

    private void fill(RandomAccessFile r, long at) throws IOException {
        have = 0;
        r.seek(at);
        for (int k; have < HEAD && (k = r.read(b, have, HEAD - have)) > 0; ) have += k;
    }

    private String word(int o, int n) {
        StringBuilder w = new StringBuilder();
        for (int i = o; i >= 0 && i < o + n && i < have && b[i] != 0; i++) w.append((char) (b[i] & 127));
        String t = w.toString().trim();
        return t.startsWith("--") ? "" : t;
    }

    /** whose flat it is: what makes the corners dark is the lens, its focal length and its aperture */
    int flatTag() { return Names.flatTag(lens, focal10, aperture); }
    String optics() { return (lens.length() > 0 ? lens : "?") + (focal10 > 0 ? "  " + (focal10 + 5) / 10 + " mm" : "") + (aperture > 0 ? "  " + Names.aperture(aperture) : ""); }

    private int u16(int o) { return o < 0 || o + 2 > have ? 0 : b[o] & 255 | (b[o + 1] & 255) << 8; }
    private int i32(int o) { return u16(o) | u16(o + 2) << 16; }
    private int entries(int o) { int c = u16(o); return o < 0 || c > 200 || o + 2 + 12 * c + 4 > have ? 0 : c; }

    /** milliseconds, at least 1; 0 when not known */
    int ms() { return d == 0 ? 0 : (int) Math.max(1, Math.min(Integer.MAX_VALUE, 1000L * n / d)); }

    private static final int PAUSE = 30;                       // minutes between two shots of one series

    /** the same settings, and taken soon after (or before) the other */
    boolean belongsTo(Shot o) {
        if (ms() != o.ms() || iso != o.iso || aperture != o.aperture) return false;
        int a = minutes(), b = o.minutes();
        return a < 0 || b < 0 || Math.abs(a - b) <= PAUSE + Math.max(ms(), o.ms()) / 60000;
    }

    private int minutes() {
        if (time.length() != 19) return -1;
        try {
            int[] v = new int[5];
            for (int i = 0; i < 5; i++) v[i] = Integer.parseInt(i == 0 ? time.substring(2, 4) : time.substring(2 + 3 * i, 4 + 3 * i));
            return (((v[0] * 12 + v[1]) * 31 + v[2]) * 24 + v[3]) * 60 + v[4];
        } catch (NumberFormatException e) { return -1; }
    }

    String text() {
        if (d == 0) return "";
        return Names.shutter(n, d) + (iso > 0 ? "  ISO " + iso : "") + (aperture > 0 ? "  " + Names.aperture(aperture) : "") + (time.length() == 19 ? "   " + time.substring(5, 7) + "/" + time.substring(8, 16) : "");
    }

    static byte[] part(File f, int at, int size) throws IOException {
        if (at <= 0 || size <= 0 || size > MOST) return null;
        RandomAccessFile r = new RandomAccessFile(f, "r");
        try { byte[] p = new byte[size]; r.seek(at); r.readFully(p); return p; }
        finally { r.close(); }
    }
}
