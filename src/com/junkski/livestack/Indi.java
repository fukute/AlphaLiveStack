package com.junkski.livestack;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * The camera as an INDI device: server and driver in one, so that KStars/Ekos, CCDciel and other clients reach it over the
 * network without anything installed beside them. Protocol 1.7 (docs.indilib.org/protocol) with the property names of the
 * INDI library's CCD class. It knows one camera, and its properties are all there is to it.
 */
final class Indi implements Engine.Taker {
    static final int PORT = 7624;
    static final String DEVICE = "AlphaLiveStack";
    private static final int LONGEST = 30;                     // seconds; the camera has no longer one without bulb

    /** the camera and the app around it; called from any thread */
    interface Body {
        int[] isos();
        int iso();
        /** one shot of about this long. Answers with started(), exposed() and a picture, or with failed() */
        void expose(int ms);
        void abort();
        void setIso(int v);
        /** clients came or went */
        void onClients(int n, String from);
        String version();
        String model();
    }

    private final Body body;
    private final Engine engine;
    private ServerSocket server;
    private final List<Client> clients = new ArrayList<Client>();

    Indi(Body b, Engine e) { body = b; engine = e; describe(); }

    // ------------------------------------------------------------------ properties

    private static final String IDLE = "Idle", OK = "Ok", BUSY = "Busy", ALERT = "Alert";
    private static final String MAIN = "Main Control", IMAGE = "Image Settings", INFO = "Image Info", GENERAL = "General Info", OPTIONS = "Options";

    private static final class El {
        final String name, label, format;
        final double min, max, step;
        String text = "";
        double value;
        boolean on;
        El(String n, String l, String f, double a, double b, double s) { name = n; label = l; format = f; min = a; max = b; step = s; }
    }

    private static final class Prop {
        final String kind, name, label, group, perm, rule;
        final List<El> els = new ArrayList<El>();
        String state = IDLE;
        Prop(String k, String n, String l, String g, String p, String r) { kind = k; name = n; label = l; group = g; perm = p; rule = r; }
        Prop text(String n, String l, String v) { El e = new El(n, l, null, 0, 0, 0); e.text = v; els.add(e); return this; }
        Prop number(String n, String l, String f, double min, double max, double step, double v) { El e = new El(n, l, f, min, max, step); e.value = v; els.add(e); return this; }
        Prop choice(String n, String l, boolean on) { El e = new El(n, l, null, 0, 0, 0); e.on = on; els.add(e); return this; }
        El at(String n) { for (El e : els) if (e.name.equals(n)) return e; return null; }
        double value(int i) { return els.get(i).value; }
        /** the one that is on, -1 for none */
        int chosen() { for (int i = 0; i < els.size(); i++) if (els.get(i).on) return i; return -1; }
        void choose(int k) { for (int i = 0; i < els.size(); i++) els.get(i).on = i == k; }
    }

    private final Map<String, Prop> all = new LinkedHashMap<String, Prop>();
    private Prop connection, exposure, abort, frame, type, binning, chip, iso, format, upload, header, blob;
    private final Map<String, String[]> keywords = new LinkedHashMap<String, String[]>();      // what clients want in the FITS header
    private int rawW = 4288, rawH = 2848;                      // an α7S; corrected by the first shot

    private Prop add(String kind, String name, String label, String group, String perm, String rule) { Prop p = new Prop(kind, name, label, group, perm, rule); all.put(name, p); return p; }

    private void describe() {
        connection = add("Switch", "CONNECTION", "Connection", MAIN, "rw", "OneOfMany").choice("CONNECT", "Connect", false).choice("DISCONNECT", "Disconnect", true);
        add("Text", "DRIVER_INFO", "Driver Info", GENERAL, "ro", null).text("DRIVER_NAME", "Name", DEVICE).text("DRIVER_EXEC", "Exec", "alphalivestack").text("DRIVER_VERSION", "Version", body.version()).text("DRIVER_INTERFACE", "Interface", "2");
        exposure = add("Number", "CCD_EXPOSURE", "Expose", MAIN, "rw", null).number("CCD_EXPOSURE_VALUE", "Duration (s)", "%.4f", .000125, LONGEST, 0, 1);
        abort = add("Switch", "CCD_ABORT_EXPOSURE", "Abort", MAIN, "rw", "AtMostOne").choice("ABORT", "Abort", false);
        iso = add("Switch", "CCD_ISO", "ISO", IMAGE, "rw", "OneOfMany");
        int[] l = body.isos();
        for (int i = 0; i < l.length; i++) iso.choice("ISO" + i, "" + l[i], l[i] == body.iso());
        frame = add("Number", "CCD_FRAME", "Frame", IMAGE, "rw", null).number("X", "Left", "%.0f", 0, rawW - 2, 2, 0).number("Y", "Top", "%.0f", 0, rawH - 2, 2, 0)
                .number("WIDTH", "Width", "%.0f", 2, rawW, 2, rawW).number("HEIGHT", "Height", "%.0f", 2, rawH, 2, rawH);
        add("Switch", "CCD_FRAME_RESET", "Frame Values", IMAGE, "wo", "OneOfMany").choice("RESET", "Reset", false);
        type = add("Switch", "CCD_FRAME_TYPE", "Type", IMAGE, "rw", "OneOfMany").choice("FRAME_LIGHT", "Light", true).choice("FRAME_BIAS", "Bias", false).choice("FRAME_DARK", "Dark", false).choice("FRAME_FLAT", "Flat", false);
        binning = add("Number", "CCD_BINNING", "Binning", IMAGE, "rw", null).number("HOR_BIN", "X", "%.0f", 1, 8, 1, 1).number("VER_BIN", "Y", "%.0f", 1, 8, 1, 1);
        chip = add("Number", "CCD_INFO", "CCD Information", INFO, "ro", null).number("CCD_MAX_X", "Max. Width", "%.0f", 1, 16000, 0, rawW).number("CCD_MAX_Y", "Max. Height", "%.0f", 1, 16000, 0, rawH)
                .number("CCD_PIXEL_SIZE", "Pixel size (um)", "%.2f", 1, 40, 0, 8.4).number("CCD_PIXEL_SIZE_X", "Pixel size X", "%.2f", 1, 40, 0, 8.4).number("CCD_PIXEL_SIZE_Y", "Pixel size Y", "%.2f", 1, 40, 0, 8.4)
                .number("CCD_BITSPERPIXEL", "Bits per pixel", "%.0f", 8, 64, 0, 16);
        add("Text", "CCD_CFA", "Bayer Info", INFO, "ro", null).text("CFA_OFFSET_X", "X Offset", "0").text("CFA_OFFSET_Y", "Y Offset", "0").text("CFA_TYPE", "Filter", "RGGB");
        format = add("Switch", "CCD_TRANSFER_FORMAT", "Encode", IMAGE, "rw", "OneOfMany").choice("FORMAT_FITS", "FITS", true).choice("FORMAT_NATIVE", "Native", false);
        upload = add("Switch", "UPLOAD_MODE", "Upload", OPTIONS, "rw", "OneOfMany").choice("UPLOAD_CLIENT", "Client", true).choice("UPLOAD_LOCAL", "Local", false).choice("UPLOAD_BOTH", "Both", false);
        add("Switch", "CCD_COMPRESSION", "Compression", IMAGE, "rw", "OneOfMany").choice("INDI_ENABLED", "Enabled", false).choice("INDI_DISABLED", "Disabled", true);
        header = add("Text", "FITS_HEADER", "FITS Header", INFO, "wo", null).text("KEYWORD_NAME", "Name", "").text("KEYWORD_VALUE", "Value", "").text("KEYWORD_COMMENT", "Comment", "");
        blob = add("BLOB", "CCD1", "Image Data", INFO, "ro", null);
        blob.els.add(new El("CCD1", "Image", null, 0, 0, 0));
    }

    private boolean connected() { return connection.els.get(0).on; }
    /** without a connection there are only these two */
    private boolean there(Prop p) { return p == connection || p.name.equals("DRIVER_INFO") || connected(); }

    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"); }
    private static String number(double v) { return v == Math.rint(v) ? "" + (long) v : String.format(Locale.US, "%.6f", v); }

    private static String stamp() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static String define(Prop p) {
        StringBuilder b = new StringBuilder("<def" + p.kind + "Vector device='" + DEVICE + "' name='" + p.name + "' label='" + esc(p.label) + "' group='" + esc(p.group) + "' state='" + p.state + "' perm='" + p.perm + "'"
                + (p.rule == null ? "" : " rule='" + p.rule + "'") + " timeout='60' timestamp='" + stamp() + "'>\n");
        for (El e : p.els) {
            b.append("<def").append(p.kind).append(" name='").append(e.name).append("' label='").append(esc(e.label)).append('\'');
            if (e.format != null) b.append(" format='").append(e.format).append("' min='").append(number(e.min)).append("' max='").append(number(e.max)).append("' step='").append(number(e.step)).append('\'');
            if (p.kind.equals("BLOB")) b.append("/>\n"); else b.append(">\n").append(content(p, e)).append("\n</def").append(p.kind).append(">\n");
        }
        return b.append("</def").append(p.kind).append("Vector>\n").toString();
    }

    private static String content(Prop p, El e) { return p.kind.equals("Switch") ? e.on ? "On" : "Off" : p.kind.equals("Number") ? number(e.value) : esc(e.text); }

    private static String tell(Prop p, String message) {
        StringBuilder b = new StringBuilder("<set" + p.kind + "Vector device='" + DEVICE + "' name='" + p.name + "' state='" + p.state + "' timeout='60' timestamp='" + stamp() + "'" + (message == null ? "" : " message='" + esc(message) + "'") + ">\n");
        for (El e : p.els) b.append("<one").append(p.kind).append(" name='").append(e.name).append("'>\n").append(content(p, e)).append("\n</one").append(p.kind).append(">\n");
        return b.append("</set").append(p.kind).append("Vector>\n").toString();
    }

    private void all(String s) { synchronized (clients) { for (Client c : clients) if (c.knows && c.blobs != ONLY) c.send(s); } }
    private void set(Prop p, String state, String message) { p.state = state; if (there(p)) all(tell(p, message)); }

    // ------------------------------------------------------------------ what clients ask for

    private synchronized void handle(Client c, Xml x) {
        String d = x.get("device"), name = x.get("name");
        if (x.name.equals("getProperties")) {
            if (d != null && !d.equals(DEVICE)) return;
            c.knows = true;
            for (Prop p : all.values()) if (there(p) && (name == null || name.equals(p.name))) c.send(define(p));
            return;
        }
        if (x.name.equals("enableBLOB")) {
            if (d != null && !d.equals(DEVICE) || name != null && !name.equals(blob.name)) return;
            String how = x.text.toString().trim();
            c.blobs = how.equals("Also") ? ALSO : how.equals("Only") ? ONLY : NEVER;
            return;
        }
        if (!x.name.startsWith("new") || !DEVICE.equals(d)) return;
        Prop p = all.get(name);
        if (p == null || p.perm.equals("ro") || !there(p) || !x.name.equals("new" + p.kind + "Vector")) return;
        Map<String, String> v = new HashMap<String, String>();
        for (Xml k : x.kids) if (k.get("name") != null && p.at(k.get("name")) != null) v.put(k.get("name"), k.text.toString().trim());
        try { change(p, v); } catch (NumberFormatException e) { set(p, ALERT, "not a number"); }
    }

    private static int on(Prop p, Map<String, String> v) { for (int i = 0; i < p.els.size(); i++) if ("On".equals(v.get(p.els.get(i).name))) return i; return -1; }
    private static double num(Prop p, Map<String, String> v, int i) { String s = v.get(p.els.get(i).name); double d = s == null ? p.value(i) : Double.parseDouble(s); if (Double.isNaN(d)) throw new NumberFormatException(); return d; }
    private static int within(double v, int lo, int hi) { return (int) Math.max(lo, Math.min(hi, Math.round(v))); }

    private void change(Prop p, Map<String, String> v) {
        int k = p.kind.equals("Switch") ? on(p, v) : -1;
        if (p == connection) {
            if (k < 0) return;
            boolean was = connected();
            p.choose(k);
            p.state = k == 0 ? OK : IDLE;
            all(tell(p, null));
            if (was == connected()) return;
            if (connected()) { for (Prop q : all.values()) if (q != connection && !q.name.equals("DRIVER_INFO")) all(define(q)); }
            else { stop(null); for (Prop q : all.values()) if (!there(q)) all("<delProperty device='" + DEVICE + "' name='" + q.name + "' timestamp='" + stamp() + "'/>\n"); }
        } else if (p == exposure) {
            double s = num(p, v, 0);
            if (BUSY.equals(p.state)) { set(p, BUSY, "the last exposure is not through yet"); return; }
            if (!(s > 0) || s > LONGEST + .5) { set(p, ALERT, "exposures of up to " + LONGEST + " seconds"); return; }
            asked = s;
            p.els.get(0).value = s;
            set(p, BUSY, null);
            body.expose((int) Math.max(1, Math.round(s * 1000)));
        } else if (p == abort) {
            if (k == 0) { stop(null); body.abort(); }
            set(p, OK, null);
        } else if (p == iso) {
            if (k < 0) return;
            p.choose(k);
            body.setIso(Integer.parseInt(p.els.get(k).label));
            set(p, OK, null);
        } else if (p == frame) {
            int x = within(num(p, v, 0), 0, rawW - 2) & ~1, y = within(num(p, v, 1), 0, rawH - 2) & ~1;      // even, so that the colours of the pixels stay in order
            whole(x, y, within(num(p, v, 2), 2, rawW - x) & ~1, within(num(p, v, 3), 2, rawH - y) & ~1);
            set(p, OK, null);
        } else if (p == binning) {
            int b = within(num(p, v, 0), 1, 8);
            b = b >= 8 ? 8 : b >= 4 ? 4 : b >= 2 ? 2 : 1;
            p.els.get(0).value = p.els.get(1).value = b;
            set(p, OK, null);
        } else if (p == header) {
            String n = v.get("KEYWORD_NAME");
            if (n != null && n.toUpperCase(Locale.US).matches("[A-Z0-9_-]{1,8}") && keywords.size() < 40 && v.get("KEYWORD_VALUE") != null) keywords.put(n.toUpperCase(Locale.US), new String[] { v.get("KEYWORD_VALUE"), v.get("KEYWORD_COMMENT") });
            else if ("INDI_CLEAR".equals(n)) keywords.clear();
            set(p, OK, null);
        } else if (p.name.equals("CCD_FRAME_RESET")) { whole(0, 0, rawW, rawH); set(frame, OK, null); set(p, OK, null); }
        else if (p.name.equals("CCD_COMPRESSION")) set(p, OK, null);       // it stays off
        else if (k >= 0) { p.choose(k); set(p, OK, null); }
    }

    private void whole(int x, int y, int w, int h) { int[] v = { x, y, w, h }; for (int i = 0; i < 4; i++) frame.els.get(i).value = v[i]; }

    /** the exposure is over without a picture */
    private void stop(String why) { if (BUSY.equals(exposure.state)) { exposure.els.get(0).value = 0; set(exposure, why == null ? IDLE : ALERT, why); } }

    // ------------------------------------------------------------------ what happens to the camera

    private double asked;
    private int shown;

    /** the light is being gathered: so many milliseconds are left */
    synchronized void exposing(int left) {
        int s = (left + 999) / 1000;
        if (!BUSY.equals(exposure.state) || s == shown && left > 0) return;
        shown = s;
        exposure.els.get(0).value = left / 1000.0;
        set(exposure, BUSY, null);
    }

    synchronized void failed(String why) { Card.log("indi: failed, " + why); stop(why); }

    synchronized void isoChanged(int v) {
        for (int i = 0; i < iso.els.size(); i++) if (iso.els.get(i).label.equals("" + v)) { if (iso.chosen() != i) { iso.choose(i); set(iso, OK, null); } return; }
    }

    public void nothing() { failed("no file from the camera"); }

    private final ByteBuffer out = ByteBuffer.allocateDirect(48 * 1024);

    /** Engine.Taker: the shot is on the card */
    public void take(File f, Shot s) {
        int b, x, y, w, h;
        boolean file;
        List<Blob> to = new ArrayList<Blob>();
        int[] size = new int[2];
        int r = Native.rawSize(f.getPath(), size);
        synchronized (this) {
            if (r == Native.OK && size[0] > 1000 && (size[0] != rawW || size[1] != rawH)) {      // another body, or its APS-C crop
                boolean full = frame.value(2) == rawW && frame.value(3) == rawH;
                rawW = size[0];
                rawH = size[1];
                chip.els.get(0).value = rawW;
                chip.els.get(1).value = rawH;
                set(chip, OK, null);
                if (full) whole(0, 0, rawW, rawH); else whole((int) Math.min(frame.value(0), rawW - 2), (int) Math.min(frame.value(1), rawH - 2), (int) Math.min(frame.value(2), rawW - Math.min(frame.value(0), rawW - 2)), (int) Math.min(frame.value(3), rawH - Math.min(frame.value(1), rawH - 2)));
                set(frame, OK, null);
            }
            file = format.chosen() == 1;
            b = (int) binning.value(0);
            x = (int) frame.value(0) / b;
            y = (int) frame.value(1) / b;
            w = Math.min((int) frame.value(2) / b, rawW / b - x);
            h = Math.min((int) frame.value(3) / b, rawH / b - y);
            if (upload.chosen() != 1) synchronized (clients) { for (Client c : clients) if (c.blobs != NEVER) to.add(new Blob(c)); }
        }
        if (to.isEmpty()) { finished(r == Native.OK ? null : "the camera's file cannot be read"); return; }
        if (!file && b > 1 && !engine.load(f, b)) { finished("the camera's file cannot be read"); return; }
        byte[] head = file ? new byte[0] : header(s, b, x, y, w, h);
        out.clear();
        if (head.length > out.capacity()) { finished("too many keywords"); return; }
        out.put(head);
        int n = Native.sendBegin(f.getPath(), file ? 0 : b, x, y, w, h, out, head.length);
        if (n <= 0) { Card.log("indi: send " + n + " bin " + b + " " + x + "," + y + " " + w + "x" + h); finished("the picture cannot be made: " + n); return; }
        long t = System.currentTimeMillis();
        // as the INDI server writes it; with the attribute enclen the library's clients take the picture for twice as long
        byte[] first = ("<setBLOBVector device='" + DEVICE + "' name='CCD1' state='Ok' timeout='60' timestamp='" + stamp() + "'>\n<oneBLOB name='CCD1' size='" + n + "' format='" + (file ? ".arw" : ".fits") + "' len='" + n + "'>\n").getBytes();
        for (Blob k : to) { k.put(first); k.client.send(k); }
        int got;
        while ((got = Native.sendNext(out)) > 0) {
            byte[] piece = new byte[got];
            out.rewind();
            out.get(piece);
            boolean any = false;
            for (Blob k : to) any |= k.put(piece);
            if (!any) break;                                   // nobody is left
        }
        Native.sendEnd();
        boolean good = got == 0;
        byte[] last = "\n</oneBLOB>\n</setBLOBVector>\n".getBytes();
        for (Blob k : to) { if (good) k.put(last); else if (got < 0) k.client.close(); k.put(Blob.END); }
        Card.log("indi: " + f.getName() + (file ? "" : " bin " + b + " " + w + "x" + h) + ", " + n + " bytes to " + to.size() + " in " + (System.currentTimeMillis() - t) + " ms" + (good ? "" : ", broken off: " + got));
        finished(good || got > 0 ? null : "the camera's file cannot be read");
    }

    private synchronized void finished(String why) {
        if (!BUSY.equals(exposure.state)) return;
        exposure.els.get(0).value = why == null ? 0 : asked;
        set(exposure, why == null ? OK : ALERT, why);
    }

    // ---- the header of a FITS file

    private static void card(StringBuilder b, String key, String value, String comment) {
        StringBuilder c = new StringBuilder(key);
        while (c.length() < 8) c.append(' ');
        if (value != null) { c.append("= "); if (value.charAt(0) != '\'') for (int i = value.length(); i < 20; i++) c.append(' '); c.append(value); if (comment != null && comment.length() > 0) c.append(" / ").append(comment); }
        c.setLength(Math.min(80, c.length()));
        while (c.length() < 80) c.append(' ');
        b.append(c);
    }
    private static String quoted(String s) { s = s.replaceAll("[^ -~]", "?").replace("'", "''"); if (s.length() > 66) s = s.substring(0, 66); while (s.length() < 8) s += ' '; return "'" + s + "'"; }

    private byte[] header(Shot s, int b, int x, int y, int w, int h) {
        StringBuilder c = new StringBuilder();
        double seconds = s.d > 0 ? (double) s.n / s.d : asked;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        card(c, "SIMPLE", "T", null); card(c, "BITPIX", "16", null); card(c, "NAXIS", b > 1 ? "3" : "2", null); card(c, "NAXIS1", "" + w, null); card(c, "NAXIS2", "" + h, null);
        if (b > 1) card(c, "NAXIS3", "3", "red, green, blue");
        card(c, "BZERO", "32768", null); card(c, "BSCALE", "1", null);
        card(c, "EXPTIME", String.format(Locale.US, "%.6f", seconds), "seconds");
        card(c, "DATE-OBS", quoted(f.format(new Date(System.currentTimeMillis() - (long) (seconds * 1000) - 2000))), "UTC by the camera's clock, about the beginning");
        if (s.time.length() == 19) card(c, "DATE-LOC", quoted(s.time.substring(0, 10).replace(':', '-') + "T" + s.time.substring(11)), "the camera's clock at the shot");
        if (s.iso > 0) card(c, "ISOSPEED", "" + s.iso, null);
        if (s.aperture > 0) card(c, "APERTURE", String.format(Locale.US, "%.1f", s.aperture / 100.0), null);
        String pixel = String.format(Locale.US, "%.2f", chip.value(2) * b);
        card(c, "XPIXSZ", pixel, "um, binning included"); card(c, "YPIXSZ", pixel, null); card(c, "XBINNING", "" + b, null); card(c, "YBINNING", "" + b, null);
        synchronized (this) {
            String t = type.els.get(Math.max(0, type.chosen())).label;
            card(c, "FRAME", quoted(t), null); card(c, "IMAGETYP", quoted(t + " Frame"), null);
            for (Map.Entry<String, String[]> k : keywords.entrySet()) if (c.indexOf(k.getKey()) % 80 != 0) {
                String v = k.getValue()[0];
                card(c, k.getKey(), v.matches("[-+]?[0-9]+(\\.[0-9]*)?([eE][-+]?[0-9]+)?|[TF]") ? v : quoted(v), k.getValue()[1]);
            }
        }
        if (b == 1) { card(c, "BAYERPAT", quoted("RGGB"), null); card(c, "XBAYROFF", "0", null); card(c, "YBAYROFF", "0", null); }
        else card(c, "PEDESTAL", "4096", "added to every pixel");
        card(c, "ROWORDER", quoted("TOP-DOWN"), null); card(c, "INSTRUME", quoted(body.model()), null); card(c, "CREATOR", quoted("AlphaLiveStack " + body.version()), null);
        card(c, "END", null, null);
        while (c.length() % 2880 != 0) c.append(' ');
        try { return c.toString().getBytes("US-ASCII"); } catch (IOException e) { return new byte[0]; }
    }

    // ------------------------------------------------------------------ the network

    private static final int NEVER = 0, ALSO = 1, ONLY = 2;

    boolean start() {
        try {
            final ServerSocket s = new ServerSocket(PORT, 8);
            server = s;
            new Thread("indi") { public void run() {
                while (!s.isClosed()) try {
                    Client c = new Client(s.accept());
                    synchronized (clients) { if (clients.size() >= 6) { c.close(); continue; } clients.add(c); }
                    c.start();
                    Card.log("indi: client " + c.from);
                    count(c.from);
                } catch (Throwable t) { if (!s.isClosed()) { Card.log("indi: " + t); try { sleep(200); } catch (InterruptedException e) { return; } } }
            } }.start();
            return true;
        } catch (Throwable t) { Card.log("indi: " + t); return false; }
    }

    void stop() {
        if (server != null) try { server.close(); } catch (IOException e) { Card.log("indi: " + e); }
        server = null;
        List<Client> l;
        synchronized (clients) { l = new ArrayList<Client>(clients); }
        for (Client c : l) c.close();
    }

    private void count(String from) { int n = 0; List<String> seen = new ArrayList<String>(); synchronized (clients) { for (Client c : clients) if (!seen.contains(c.from)) { seen.add(c.from); n++; } } body.onClients(n, from); }

    /** a picture on its way: pieces of it wait here while the network is slower than the camera */
    private static final class Blob {
        static final byte[] END = new byte[0];
        final Client client;
        final BlockingQueue<byte[]> pieces = new ArrayBlockingQueue<byte[]>(6);
        Blob(Client c) { client = c; }
        /** false when this one is not listening any more */
        boolean put(byte[] b) {
            if (client.gone || client.deaf) return false;
            try { if (pieces.offer(b, 25, TimeUnit.SECONDS)) return true; } catch (InterruptedException e) { /* given up */ }
            Card.log("indi: " + client.from + " does not take the picture");
            client.close();
            return false;
        }
    }

    private final class Client {
        final Socket socket;
        final String from;
        final BlockingQueue<Object> mail = new LinkedBlockingQueue<Object>(400);
        volatile boolean knows, gone, deaf;
        volatile int blobs = NEVER;

        Client(Socket s) { socket = s; from = s.getInetAddress().getHostAddress(); }

        void start() {
            new Thread("indi reads") { public void run() {
                try { socket.setKeepAlive(true); Xml.Reader r = new Xml.Reader(new BufferedInputStream(socket.getInputStream(), 4096)); for (Xml x; (x = r.next()) != null; ) handle(Client.this, x); }
                catch (Throwable t) { if (!gone) Card.log("indi: " + from + ": " + t); }
                close();
            } }.start();
            new Thread("indi writes") { public void run() {
                try {
                    socket.setSendBufferSize(256 * 1024);
                    OutputStream o = socket.getOutputStream();
                    while (!gone) {
                        Object m = mail.take();
                        if (m instanceof Blob) { Blob b = (Blob) m; for (byte[] p; !gone; o.write(p)) { p = b.pieces.poll(30, TimeUnit.SECONDS); if (p == null) { Card.log("indi: the picture stopped"); close(); return; } if (p == Blob.END) break; } }
                        else o.write((byte[]) m);
                        o.flush();
                    }
                } catch (IOException e) {                      // it does not listen any more, but what it said last may still be on the way
                    if (!gone) Card.log("indi: to " + from + ": " + e);
                    deaf = true;
                    mail.clear();
                } catch (InterruptedException e) { close(); }
            } }.start();
        }

        void send(String s) { try { send(s.getBytes("UTF-8")); } catch (IOException e) { close(); } }
        void send(Object o) { if (!gone && !deaf && !mail.offer(o)) { Card.log("indi: " + from + " does not listen"); close(); } }

        void close() {
            if (gone) return;
            gone = true;
            try { socket.close(); } catch (IOException e) { /* as good as closed */ }
            mail.offer(new byte[0]);                           // wakes the writer
            synchronized (clients) { clients.remove(this); }
            Card.log("indi: " + from + " has gone");
            count(from);
        }
    }

    /** as much of XML as the protocol has: elements with attributes and text, one after the other without end */
    static final class Xml {
        final String name;
        final Map<String, String> attributes = new HashMap<String, String>();
        final List<Xml> kids = new ArrayList<Xml>();
        final StringBuilder text = new StringBuilder();
        Xml(String n) { name = n; }
        String get(String k) { return attributes.get(k); }

        static final class Reader {
            private final InputStream in;
            Reader(InputStream i) { in = i; }

            private int read() throws IOException { int c = in.read(); if (c < 0) throw new IOException("closed"); return c; }

            /** the next whole element; null at the end */
            Xml next() throws IOException {
                List<Xml> open = new ArrayList<Xml>();
                StringBuilder text = new StringBuilder();
                int size = 0;
                while (true) {
                    int c = open.isEmpty() ? in.read() : read();
                    if (c < 0) return null;
                    if (++size > 65536 && !open.isEmpty()) throw new IOException("too long");
                    if (c != '<') { if (!open.isEmpty()) text.append((char) c); continue; }
                    StringBuilder t = new StringBuilder();
                    for (int q = 0; (c = read()) != '>' || q != 0; ) {
                        if (q == 0 && (c == '"' || c == '\'')) q = c; else if (c == q) q = 0;
                        t.append((char) c);
                        if (t.length() > 8192) throw new IOException("too long");
                    }
                    String s = t.toString().trim();
                    if (s.startsWith("?") || s.startsWith("!")) continue;
                    Xml top = open.isEmpty() ? null : open.get(open.size() - 1);
                    if (top != null) { top.text.append(plain(text.toString())); text.setLength(0); }
                    if (s.startsWith("/")) {
                        if (top == null) continue;
                        if (!s.substring(1).trim().equals(top.name)) throw new IOException("</" + top.name + "> expected");
                        open.remove(open.size() - 1);
                        if (open.isEmpty()) return top;
                        continue;
                    }
                    boolean whole = s.endsWith("/");
                    Xml x = parse(whole ? s.substring(0, s.length() - 1) : s);
                    if (top != null) top.kids.add(x);
                    if (whole) { if (top == null) return x; } else { open.add(x); if (open.size() > 8) throw new IOException("too deep"); }
                }
            }

            private static Xml parse(String s) throws IOException {
                int n = s.length(), i = 0;
                while (i < n && s.charAt(i) > ' ') i++;
                Xml x = new Xml(s.substring(0, i));
                while (true) {
                    while (i < n && s.charAt(i) <= ' ') i++;
                    if (i >= n) return x;
                    int e = s.indexOf('=', i), q = e + 1;
                    while (e > 0 && q < n && s.charAt(q) <= ' ') q++;
                    int z = e < 0 || q >= n ? -1 : s.indexOf(s.charAt(q), q + 1);
                    if (z < 0 || s.charAt(q) != '"' && s.charAt(q) != '\'') throw new IOException("attribute of " + x.name);
                    x.attributes.put(s.substring(i, e).trim(), plain(s.substring(q + 1, z)));
                    i = z + 1;
                }
            }

            private static String plain(String s) { return s.indexOf('&') < 0 ? s : s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&"); }
        }
    }
}
