package com.junkski.livestack;

import java.util.Comparator;
import java.util.Locale;

/** DCF names and exposure arithmetic. */
final class Names {
    private Names() {}

    /** 1234 for DSC01234.ARW, -1 when the name has no number */
    static int number(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 4) return -1;
        try { return Integer.parseInt(name.substring(dot - 4, dot)); } catch (NumberFormatException e) { return -1; }
    }

    /** 100 for 100MSDCF, 0 when it is not a DCF folder */
    static int folder(String name) {
        if (name.length() != 8) return 0;
        try { int n = Integer.parseInt(name.substring(0, 3)); return n >= 100 ? n : 0; } catch (NumberFormatException e) { return 0; }
    }

    /** the name the camera gives the shot after this one, in the same folder; null at 9999 */
    static String next(String name) {
        int n = number(name), dot = name.lastIndexOf('.');
        if (n < 0 || n >= 9999) return null;
        return name.substring(0, dot - 4) + String.format(Locale.US, "%04d", n + 1) + name.substring(dot);
    }

    static final Comparator<String> BY_NUMBER = new Comparator<String>() {
        public int compare(String a, String b) { int d = number(a) - number(b); return d != 0 ? d : a.compareTo(b); }
    };

    static int exposureMs(int n, int d) { return d <= 0 ? 0 : (int) ((long) n * 1000 / d); }

    static String shutter(int n, int d) {
        if (n <= 0 || d <= 0) return "--";
        if (n == 65535) return "BULB";
        if (n * 10L / d >= 3) { int t = (int) (n * 10L / d); return t % 10 == 0 ? t / 10 + "\"" : t / 10 + "." + t % 10 + "\""; }
        return "1/" + Math.round((float) d / n);
    }

    /** from hundredths */
    static String aperture(int f) { return f <= 0 ? "--" : f >= 1000 ? "F" + f / 100 : "F" + f / 100 + "." + f % 100 / 10; }

    /** identifies the settings a master dark belongs to */
    static int darkTag(int exposureMs, int iso, int bin) { return ((exposureMs / 10) * 4099 + iso / 50 + bin * 1000003) & 0xffffff; }

    /** and a flat: the lens, its focal length in tenths of a millimetre, the aperture x 100. A lens that tells nothing is always the same one */
    static int flatTag(String lens, int focal10, int aperture) { return (lens.hashCode() * 31 + (focal10 + 5) / 10) * 31 + aperture & 0xffffff; }

    static String time(int s) {
        return s < 60 ? Text.get("time.s", s) : s < 3600 ? Text.get("time.m", s / 60, s % 60) : Text.get("time.h", s / 3600, s / 60 % 60);
    }
}
