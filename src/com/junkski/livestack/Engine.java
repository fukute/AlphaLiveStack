package com.junkski.livestack;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Two background threads: one waits for the shots to appear on the card, the other owns the native engine.
 * Results are handed to the {@link Listener} on the UI thread.
 */
final class Engine {
    interface Listener {
        /** totalMs: light gathered so far */
        void onFrame(int result, int[] info, int ms, int totalMs);
        /** the live view gave no pictures */
        void onNoLive();
        /** Native.F_* of a live-view picture, and the part of it that was looked at, which is the listener's to recycle */
        void onFocus(int[] found, Bitmap spot);
        void onImage();
        void onDark(int done, int total, boolean ok);
        /** a shot for a flat: how bright it is in thousandths, whether it is one of the good ones, how many of those there are, and with the last of them a result of Native */
        void onFlat(int level, boolean good, int done, int result);
        void onMessage(String text);
    }

    /** who gets each shot as it is, when that is the job. On the engine thread */
    interface Taker {
        void take(File f, Shot s);
        void nothing();
    }

    /** what becomes of the shots: a stack, a film of the camera's own pictures, of each shot as it is drawn here or of the stack as it grows, or they are sent away */
    static final int STACKING = 0, FILM_CAMERA = 1, FILM_EACH = 2, FILM_GROWING = 3, SENDING = 4;

    static final int W = 640, H = 480, DARK_SHOTS = 10, FLAT_SHOTS = 8;
    /** a flat is no good when it is darker or brighter than this, in thousandths of what the sensor takes */
    static final int FLAT_LOW = 250, FLAT_HIGH = 700, FLAT_AIM = 450;

    private final Handler ui = new Handler();
    private final Handler find, work;
    private final HandlerThread findThread, workThread;
    private final Listener listener;
    private final int[] params = new int[Native.P_COUNT];
    private final ByteBuffer pixels = ByteBuffer.allocateDirect(W * H * 2).order(ByteOrder.nativeOrder());
    /** drawn by the UI thread, written by the engine thread: hold the bitmap's lock */
    final Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565);
    /** of that picture, before the levels; the same lock */
    final int[] histogram = new int[Native.HISTS * Native.BINS];

    private volatile int generation, pending;
    private volatile int stack;           // goes up with every begin(); UI thread
    private int inStack;                  // the one the work thread is at
    private volatile boolean fast, clip = true;
    /** ALIGN_* */
    private volatile int align;
    private volatile int wantedBin, liveBin = 1;
    private volatile Taker taker;
    static final int ALIGN_AUTO = 0, ALIGN_STARS = 1, ALIGN_NONE = 2;
    private File last;                    // find thread only
    private long drawn;
    /** against corners that are darker: nothing, as the first frame shows them, or with the flat for the lens */
    static final int EVEN_OFF = 0, EVEN_AUTO = 1, EVEN_FLAT = 2;
    private volatile int even;
    void setEven(int e) { even = e; }
    private boolean flatRun, evened;      // work thread: the run of darks is one for a flat; the stack has been told about its corners
    private boolean ready, darkRun;       // work thread only, like the rest of the native state
    private int totalMs, lastIso, darkCount, bin, job, seen, saved;      // saved: pictures in the stack when it was last saved
    private volatile int shot, storedShot;      // counts shots taken, and the last of them the camera reported as saved
    private volatile boolean reports;     // whether it reports that at all

    /** the engine of the app's last run in this process: it may still be saving, and the native code is there only once */
    private static Thread previous;      // UI thread

    Engine(Listener l, final int binning, final boolean allCores) {
        listener = l;
        final Thread before = previous;
        findThread = new HandlerThread("finder");
        findThread.start();
        find = new Handler(findThread.getLooper());
        workThread = new HandlerThread("engine", android.os.Process.THREAD_PRIORITY_DEFAULT);
        previous = workThread;
        workThread.start();
        work = new Handler(workThread.getLooper());
        work.post(new Runnable() { public void run() {
            try {
                if (before != null && before.isAlive()) {
                    long t = SystemClock.uptimeMillis();
                    say(Text.get("msg.finishing"));
                    before.join(90000);
                    Card.logNow("engine: waited " + (SystemClock.uptimeMillis() - t) + " ms for the run before" + (before.isAlive() ? ", which does not end" : ""));
                    if (before.isAlive()) throw new IllegalStateException("two at once");
                }
                Native.crashFile(new File(Card.dir(), "CRASH.TXT").getPath());
                int[] c = new int[3];
                int n = Native.threads(allCores ? 0 : 1);
                Native.cores(c);
                Card.log("engine: " + n + " of " + c[0] + " cores; the app was given " + Integer.toBinaryString(c[1]) + (c[2] == 0 ? "" : ", its work goes to " + Integer.toBinaryString(c[2])));
                bin = wantedBin = binning;
                ready = Native.init(bin) == Native.OK;
            } catch (Throwable t) { Card.log("engine: " + t); }
            if (!ready) say(Text.get("msg.engine"));
            try {                                              // a film the battery cut short
                Movie m = Movie.repair(Card.movies());
                if (m != null) say(Text.get("msg.mended", m.file.getName(), m.frames));
            } catch (Throwable t) { Card.log("film: " + t); }
        } });
    }

    int pending() { return pending; }
    void setOptions(boolean fastRead, boolean reject, int alignment) { fast = fastRead; clip = reject; align = alignment; }
    private int flags() { return (clip ? Native.CLIP : 0) | (align == ALIGN_NONE ? Native.NOALIGN : align == ALIGN_AUTO ? Native.AUTOALIGN : 0); }

    /** so many pixels of the sensor both ways become one: 2, 4 or 8; empties the stack */
    void setBinning(final int b) {
        generation++;
        wantedBin = b;
        work.post(new Runnable() { public void run() { if (ready) useBin(b); } });
    }

    /** the same for the live view: 1 or 2, from the next picture on */
    void setLiveBinning(int b) { liveBin = b; }

    private void useBin(int b) { bin = b; ready = Native.init(b) == Native.OK; Card.log("engine: binning " + b); }

    void setTaker(Taker t) { taker = t; }

    /** the camera says a shot is on the card */
    void stored(int status, String folder, String file) { reports = true; storedShot = shot; Card.log("camera: stored " + folder + "/" + file + " status " + status); }

    /** for a Taker, on the engine thread: the shot in the three colours of blocks of so many pixels, without a dark */
    boolean load(File f, int b) {
        if (bin != b) useBin(b);
        if (!ready) return false;
        Native.reset();
        Native.darkClear();
        int r = Native.load(f.getPath(), 0);
        if (r != Native.OK) Card.log("engine: load " + f.getName() + " at " + b + " = " + r);
        return r == Native.OK;
    }

    private void say(final String s) { Card.log("ui: " + s); ui.post(new Runnable() { public void run() { listener.onMessage(s); } }); }
    private synchronized void addPending(int v) { pending += v; }

    // ---- finding the shots

    /** remembers the newest RAW on the card, then runs {@code then} on the UI thread: shots are looked for from there */
    void markNewest(final Runnable then) { find.post(new Runnable() { public void run() {
        last = Card.newest();
        Card.log("finder: newest is " + last);
        ui.post(then);
    } }); }

    /** one shot was taken: wait for its file and stack it (or add it to the dark) */
    void expect(final int exposureMs, final int iso, final boolean dark) {
        final int gen = generation;
        final int n = shot;
        addPending(1);
        find.post(new Runnable() { public void run() {
            waitUntilStored(n, gen);
            final File f = gen == generation ? waitForFile(gen) : null;
            if (f == null) {
                addPending(-1);
                if (gen != generation) return;
                say(Text.get("msg.nofile"));
                work.post(new Runnable() { public void run() { Taker t = taker; if (job == SENDING && t != null) t.nothing(); } });
                return;
            }
            last = f;
            waitUntilWhole(f, gen);
            process(f, exposureMs, iso, dark, gen);
        } });
    }

    private File waitForFile(int gen) {
        long start = SystemClock.uptimeMillis(), scan = start + 1500;
        while (gen == generation && SystemClock.uptimeMillis() - start < 30000) {
            if (last != null) {
                String next = Names.next(last.getName());
                if (next != null) { File f = new File(last.getParentFile(), next); if (f.length() > 0) return f; }
            }
            if (last == null || SystemClock.uptimeMillis() > scan) {      // a gap in the numbers, or a new folder
                for (File f : Card.newestRaws(4)) if (f.length() > 0 && (last == null || newer(f, last))) return f;
                scan = SystemClock.uptimeMillis() + 3000;
            }
            SystemClock.sleep(150);
        }
        return null;
    }

    /** call before each shot */
    void shooting() { shot++; }

    /** the card is left alone while the camera writes to it: wait for its word, or a while when it gives none */
    private void waitUntilStored(int n, int gen) {
        long start = SystemClock.uptimeMillis();
        while (gen == generation && storedShot < n && SystemClock.uptimeMillis() - start < (reports ? 6000 : 3000)) SystemClock.sleep(50);
    }

    /** RAW and JPEG come one after the other, and a length can be there before the contents */
    private void waitUntilWhole(File f, int gen) {
        long start = SystemClock.uptimeMillis(), n = -1, now;
        while (gen == generation && (now = f.length()) != n && SystemClock.uptimeMillis() - start < 15000) { n = now; SystemClock.sleep(200); }
        Card.log("finder: " + f + " " + n + " bytes, waited " + (SystemClock.uptimeMillis() - start) + " ms");
    }

    private static boolean newer(File a, File b) {
        int fa = Names.folder(a.getParentFile().getName()), fb = Names.folder(b.getParentFile().getName());
        return fa != fb ? fa > fb : Names.number(a.getName()) > Names.number(b.getName());
    }

    // ---- processing

    /** the newest shots already on the card, as if they were taken now */
    void replay(final File first, final int count) {
        final int gen = generation;
        find.post(new Runnable() { public void run() {
            List<File> l;
            boolean cut = false;
            if (first != null) {                               // as chosen
                l = Card.raws();
                int a = l.indexOf(first);
                l = a < 0 ? new ArrayList<File>() : l.subList(a, Math.min(l.size(), a + count));
            } else {                                           // the newest, as far back as they belong together
                l = Card.newestRaws(count);
                int i = l.size() - 1;
                if (i > 0) { Shot s = Shot.read(l.get(i)), b; for (; i > 0 && gen == generation && (b = Shot.read(l.get(i - 1))).belongsTo(s); i--) s = b; }
                if (i > 0) { cut = true; l = l.subList(i, l.size()); }
            }
            if (gen != generation) return;
            if (l.isEmpty()) { say(Text.get("msg.noraw")); return; }
            say(Text.get(cut ? "msg.replay.same" : "msg.replay", l.size()));
            final Shot s = Shot.read(l.get(0));
            Card.log("replay: " + l.get(0).getName() + " to " + l.get(l.size() - 1).getName() + ", " + l.size() + ", " + s.text());
            work.post(new Runnable() { public void run() { if (gen == generation && ready) { fit(s.ms(), s.iso, false); loadDark(s.ms(), s.iso); } } });
            for (File f : l) { addPending(1); process(f, FROM_FILE, 0, false, gen); }
            work.post(new Runnable() { public void run() { if (gen == generation) closeFilm(); } });
        } });
    }
    private static final int FROM_FILE = -1;                   // exposure and ISO as the file says

    private void process(final File f, final int exposureMs, final int iso, final boolean dark, final int gen) {
        work.post(new Runnable() { public void run() {
            try { if (gen == generation && ready) processNow(f, exposureMs, iso, dark, gen); }
            catch (Throwable t) { Card.log("engine: " + t); }
            finally { addPending(-1); }
        } });
    }

    /** While the user moves a slider the picture follows that, and frames that wait go on waiting. */
    private void attend() {
        long t = SystemClock.uptimeMillis();
        while (redraw || SystemClock.uptimeMillis() - changed < 700) {
            if (redraw) renderNow(true); else SystemClock.sleep(20);
            if (SystemClock.uptimeMillis() - t > 8000) break;
        }
    }

    private void processNow(File f, int exposureMs, int iso, boolean dark, int gen) {
        attend();
        if (gen != generation) return;
        if (!dark && (job == FILM_CAMERA || job == SENDING)) { photo(f, exposureMs, gen); return; }
        if (exposureMs == FROM_FILE) { Shot s = Shot.read(f); exposureMs = s.ms(); iso = s.iso; }
        long t0 = SystemClock.uptimeMillis();
        if (job == FILM_EACH && !dark) Native.reset();
        fit(exposureMs, iso, dark);
        if (!dark && !evened) evenOut(f);
        int r = Native.E_SHORT;
        boolean talk = seen++ < 3;                                       // the first frames step by step: this is where a run dies
        if (talk) Card.log("> load " + f.getName() + Diag.memory());
        for (int i = 0; i < 60 && gen == generation; i++) {              // the camera may still be writing it
            r = Native.load(f.getPath(), fast ? 1 : 0);
            if (r != Native.E_SHORT && r != Native.E_OPEN && (r != Native.E_FORMAT || i >= 8)) break;
            SystemClock.sleep(250);
        }
        while (r == Native.E_MEM && bin < 8 && ready) {                  // little memory left: half the resolution
            Card.log("engine: out of memory");
            coarser(exposureMs, iso, dark);
            if (!dark) evenOut(f);
            r = Native.load(f.getPath(), fast ? 1 : 0);
        }
        long t1 = SystemClock.uptimeMillis();
        if (gen != generation) return;
        if (r != Native.OK) { Card.log("engine: load " + f + " = " + r); frame(r, 0); return; }
        if (dark) { addDark(f, exposureMs, iso); return; }
        if (redraw) renderNow(true);                                     // the keys do not wait for all of it
        if (talk) Card.log("> stack" + Diag.memory());
        r = Native.stack(job == FILM_EACH ? Native.NOALIGN : flags());
        long t2 = SystemClock.uptimeMillis();
        if (r == Native.OK) { totalMs += exposureMs; lastIso = iso; }
        if (r == Native.OK && (job == FILM_EACH || job == FILM_GROWING)) film();
        frame(r, (int) (t2 - t0));
        if (redraw) renderNow(true);
        if (talk) Card.log("> render");
        boolean skip = pending > 1 && t2 - drawn < 12000 && !redraw && changed < drawn;      // behind: count the next frame first, draw later
        if (!skip) { renderNow(); drawn = SystemClock.uptimeMillis(); }
        webNow();
        int[] in = info();
        Card.log("frame " + f.getName() + " = " + r + " n " + in[0] + " rej " + in[1] + " stars " + in[2] + " match " + in[3] + " fwhm/10 " + in[4]
                + " d " + in[5] + "," + in[6] + " rot " + in[7] + " bg " + in[8] + " sg/10 " + in[9] + " noise /" + in[Native.I_QUIET10] / 10f + " hot " + in[13] + (in[Native.I_FLAT] == 0 ? "" : " even " + in[Native.I_FLAT] + " x" + in[Native.I_CORNER10] / 10f)
                + " raw " + in[Native.I_RAWW] + "x" + in[Native.I_RAWH] + " | load " + (t1 - t0) + " (read " + in[Native.I_TREAD] + " decode " + in[Native.I_TDECODE] + ") stack " + (t2 - t1) + " (bg " + in[Native.I_TBG] + " stars " + in[Native.I_TSTARS] + " match " + in[Native.I_TMATCH]
                + " add " + in[Native.I_TADD] + ") render " + (SystemClock.uptimeMillis() - t2) + (skip ? "" : " (mesh " + in[Native.I_TMESH] + " map " + in[Native.I_TMAP] + " draw " + in[Native.I_TDRAW] + ")") + " ms" + (talk || in[0] % 20 == 0 ? Diag.memory() : ""));
    }

    /** before the first frame of a stack is read */
    private void evenOut(File f) {
        evened = true;
        int e = even, r = Native.E_OPEN;
        Native.flatClear();
        if (e == EVEN_FLAT) {
            Shot s = Shot.read(f);
            File flat = Card.flat(s.flatTag());
            if (flat.exists()) r = Native.flatLoad(flat.getPath(), s.flatTag());
            Card.log("engine: flat for " + s.optics() + ", " + flat.getName() + ": " + r);
            if (r != Native.OK) say(Text.get("msg.noflat", s.optics()));
        }
        Native.vignette(e == EVEN_AUTO || e == EVEN_FLAT && r != Native.OK);
    }

    /** how fast the camera's processor and memory are: once for each version, for the log */
    void measure() { work.post(new Runnable() { public void run() {
        int[] t = new int[6];
        if (!ready || Native.bench(t) != Native.OK) return;
        Card.log("speed: 4 MB read " + t[0] + " ms, asked for ahead " + t[1] + ", written " + t[2] + ", read by all cores " + t[3] + "; 12 million sums " + t[4] + ", by all cores " + t[5]);
    } }); }

    private static int[] info() { int[] i = new int[Native.I_COUNT]; Native.info(i); return i; }

    /** Before the first frame: about 51 and 14 MB for a whole α7S frame at 2x2 and 4x4, 18 and 5 for its dark, and some to spare. What a stack before had is still there */
    private void fit(int exposureMs, int iso, boolean dark) {
        while (bin < 8) {
            int[] in = info();
            if (in[Native.I_FRAMES] > 0 || in[Native.I_RAWW] > 2000) return;
            int kb = Diag.availableKb(), need = bin == 2 ? 66000 : 22000;
            if (!dark && Card.dark(Names.darkTag(exposureMs, iso, bin)).exists()) need += bin == 2 ? 18000 : 5000;
            if (kb < 0 || kb >= need) return;
            Card.log("engine: only " + kb + " KB available, " + need + " wanted");
            coarser(exposureMs, iso, dark);
        }
    }

    private void coarser(int exposureMs, int iso, boolean dark) {
        useBin(bin * 2);
        say(Text.get("msg.lowmemory"));
        if (dark) Native.darkBegin(); else loadDark(exposureMs, iso);
    }

    // ---- shots that are not stacked

    private int photos, photoW, photoH;            // since begin()
    private byte[] photo;                          // the camera's picture of the last one
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** a shot goes into the film, or away, as the camera made it */
    private void photo(File f, int exposureMs, int gen) {
        long t0 = SystemClock.uptimeMillis();
        Shot s = null;
        byte[] j = null;
        for (int i = 0; i < 40 && gen == generation && j == null; i++) {  // the camera may still be writing it
            s = Shot.read(f);
            try { if (s.previewSize > 0 && f.length() >= (long) s.previewAt + s.previewSize) j = Shot.part(f, s.previewAt, s.previewSize); } catch (Exception e) { Card.log("photo: " + e); }
            if (j != null && Movie.size(j, j.length) == 0) { Card.log("photo: " + f.getName() + " has no picture to use"); break; }
            if (j == null) SystemClock.sleep(250);
        }
        if (gen != generation || s == null) return;
        int size = j == null ? 0 : Movie.size(j, j.length);
        long t1 = SystemClock.uptimeMillis(), t2;
        Taker t = taker;
        if (job == SENDING) { if (t != null) t.take(f, s); } else if (size != 0) film(j, j.length);
        t2 = SystemClock.uptimeMillis();
        if (size == 0 && job == FILM_CAMERA) { frame(Native.E_FORMAT, 0); return; }
        totalMs += exposureMs == FROM_FILE ? s.ms() : exposureMs;
        photos++;
        if (size != 0) { photo = j; photoW = size >>> 16; photoH = size & 0xffff; }
        frame(Native.OK, (int) (t2 - t0));
        if (size != 0 && (pending <= 1 || t2 - drawn > 4000)) { show(j); drawn = SystemClock.uptimeMillis(); }
        webNow();
        if (photos < 4 || photos % 20 == 0) Card.log("photo " + photos + " " + f.getName() + " " + photoW + "x" + photoH + " | read " + (t1 - t0) + " use " + (t2 - t1) + " show " + (SystemClock.uptimeMillis() - t2) + " ms");
    }

    private void show(byte[] j) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        for (o.inSampleSize = 1; photoW / o.inSampleSize > 1200; ) o.inSampleSize *= 2;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap b = null;
        try { b = BitmapFactory.decodeByteArray(j, 0, j.length, o); } catch (Throwable t) { Card.log("photo: " + t); }
        if (b == null) return;
        int h = Math.min(H, W * b.getHeight() / b.getWidth()), w = Math.min(W, H * b.getWidth() / b.getHeight());
        synchronized (bitmap) {
            Canvas c = new Canvas(bitmap);
            c.drawColor(Color.BLACK);
            c.drawBitmap(b, null, new Rect((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2), smooth);
        }
        b.recycle();
        ui.post(new Runnable() { public void run() { listener.onImage(); } });
    }

    // ---- films

    private volatile int perSecond = 24;
    private Movie film;                            // work thread only
    private int lost, filmTries;                   // pictures left out; files begun in this run that came to nothing

    /** pictures a second, for films that begin from now on */
    void setFilm(int fps) { perSecond = fps; }

    /** the stack as it is drawn */
    private void film() {
        int[] in = info();
        int w = in[Native.I_W], h = in[Native.I_H];
        while (w > 1400) { w /= 2; h /= 2; }
        int n = jpeg(w & ~1, h & ~1, 90, true);
        if (n <= 0) { Card.log("film: picture " + n); lost++; return; }
        byte[] b = new byte[n];
        jpegs.rewind();
        jpegs.get(b);
        film(b, n);
    }

    private void film(byte[] j, int n) {
        if (filmTries >= 3) { lost++; say(Text.get("msg.nofilm")); return; }
        try {
            if (film == null) { filmTries++; film = new Movie(Card.nextMovie(), perSecond); lost = 0; Card.log("film: " + film.file.getName() + " at " + perSecond); }
            if (film.add(j, n)) { filmTries = 0; return; }
            if (Movie.size(j, n) != (film.width() << 16 | film.height())) { lost++; return; }
            closeFilm();                                       // full: on with the next one
            film = new Movie(Card.nextMovie(), perSecond);
            film.add(j, n);
        } catch (Exception e) { Card.log("film: " + e); closeFilm(); say(Text.get("msg.nofilm")); }
    }

    private void closeFilm() {
        Movie m = film;
        film = null;
        if (m == null) return;
        m.close();
        if (m.frames > 0) say(Text.get("msg.film", m.file.getName(), m.frames, Math.round(m.seconds() * 10) / 10f));
        Card.log("film: " + m.frames + " pictures of " + m.width() + "x" + m.height() + ", " + m.file.length() + " bytes, " + lost + " left out");
    }

    /** once the shots taken so far are in it */
    void endFilm() { find.post(new Runnable() { public void run() { work.post(new Runnable() { public void run() { closeFilm(); } }); } }); }

    private void frame(final int r, final int ms) {
        final int[] in = info();
        if (job == FILM_CAMERA || job == SENDING) { in[Native.I_FRAMES] = photos; in[Native.I_W] = photoW; in[Native.I_H] = photoH; }
        else if (job == FILM_EACH && film != null) in[Native.I_FRAMES] = film.frames;
        final int total = totalMs;
        if (r == Native.OK) { content++; webSoon(); }
        final int of = inStack;
        ui.post(new Runnable() { public void run() { if (of == stack) listener.onFrame(r, in, ms, total); } });      // not the last frame of a stack that is over
    }

    private void renderNow() { renderNow(false); }

    private void renderNow(boolean draft) {
        redraw = false;
        Native.stop(false);
        int[] p;
        synchronized (params) { p = params.clone(); }
        p[Native.P_DRAFT] = draft ? 1 : 0;
        if (Native.render(pixels, W, H, p, 0) != Native.OK) return;      // also when render() below has given it up
        synchronized (bitmap) { pixels.rewind(); bitmap.copyPixelsFromBuffer(pixels); Native.histogram(histogram); }
        ui.post(new Runnable() { public void run() { listener.onImage(); } });
    }

    private final Runnable coarse = new Runnable() { public void run() { if (ready && redraw) renderNow(true); } },
            fine = new Runnable() { public void run() { if (ready) renderNow(); } };
    private volatile long changed;

    /** new display settings: drawn coarsely at once, to follow the keys, and finely when they rest */
    void render(int[] p) {
        synchronized (params) { System.arraycopy(p, 0, params, 0, params.length); }
        redraw = true;
        if (ready) Native.stop(true);
        content++;
        changed = SystemClock.uptimeMillis();
        webSoon();
        work.removeCallbacks(coarse);
        work.removeCallbacks(fine);
        work.post(coarse);
        work.postDelayed(fine, 500);
    }

    /** drops what is queued and starts an empty stack, with the dark for these settings when there is one */
    void begin(final int exposureMs, final int iso, final boolean live, final int what) {
        generation++;
        final int number = ++stack;
        work.post(new Runnable() { public void run() {
            closeFilm();
            filmTries = 0;
            inStack = number;
            if (!ready) return;
            job = what;
            photos = photoW = photoH = 0;
            photo = null;
            if (bin != wantedBin) useBin(wantedBin);           // there was too little memory last time, or a computer wanted another one
            darkRun = flatRun = evened = false;
            totalMs = saved = 0;
            content++;
            Native.reset();
            Native.darkClear();
            Native.flatClear();
            Native.vignette(live && even != EVEN_OFF);
            if (live) { lastIso = iso; Card.log("engine: new stack of the live view, " + exposureMs + " ms iso " + iso); return; }
            if (exposureMs == 0) { Card.log("engine: new stack of files"); return; }
            if (what != FILM_CAMERA && what != SENDING) fit(exposureMs, iso, false);
            Card.log("engine: new stack, " + exposureMs + " ms iso " + iso + ", dark " + loadDark(exposureMs, iso));
        } });
    }

    /** the dark for these settings, when there is one; before the first frame of a stack */
    private int loadDark(int exposureMs, int iso) {
        int tag = Names.darkTag(exposureMs, iso, bin);
        File f = Card.dark(tag);
        int r = f.exists() ? Native.darkLoad(f.getPath(), tag) : Native.E_OPEN;
        if (r != Native.OK) Native.darkClear();
        return r;
    }

    /** nothing queued is processed any more; the stack stays */
    void cancel() { generation++; }

    // ---- the live view, stacked as it comes

    private volatile boolean liveWanted, liveOpen, redraw, hidden;
    private Live live;                     // work thread only, like all of it
    private Cam liveCam;
    private int liveMs, liveWidth, liveLog;
    private ByteBuffer livePixels;

    /** starts, or goes on with the stack there is */
    void startLive(final Cam cam, final int width, final int exposureMs) {
        liveWanted = liveOpen = true;
        work.post(new Runnable() { public void run() {
            takeLive(cam, width, exposureMs);
            liveLog = 0;
            liveStep.run();
        } });
    }

    /** reads the live view to measure its focus; ended by stopLive(), or by a stack that takes over */
    void startFocus(final Cam cam, final int width, final int exposureMs) {
        liveWanted = liveOpen = true;
        work.post(new Runnable() { public void run() {
            takeLive(cam, width, exposureMs);
            focusLast = SystemClock.uptimeMillis();
            focusStep.run();
        } });
    }

    private void takeLive(Cam cam, int width, int exposureMs) {
        work.removeCallbacks(liveStep);
        work.removeCallbacks(focusStep);
        if (live != null && width != liveWidth) { live.close(); live = null; }
        liveCam = cam;
        liveWidth = width;
        liveMs = Math.max(1, exposureMs);
    }

    void stopLive() { liveWanted = false; }
    /** the camera is still handing out live-view pictures: no shots until it has stopped */
    boolean liveOpen() { return liveOpen; }
    /** it is open, or about to be, and not to be closed soon */
    boolean liveOn() { return liveWanted; }
    /** waits for that; the step under way has to end first */
    void awaitLiveClosed() {
        long t = SystemClock.uptimeMillis();
        while (liveOpen && SystemClock.uptimeMillis() - t < 4000) SystemClock.sleep(20);
        if (liveOpen) Card.logNow("live: still open");
    }
    /** nobody is looking at the stack: do not draw it */
    void setHidden(boolean on) { hidden = on; }

    private final Live.Wanted wanted = new Live.Wanted() { public boolean still() { return liveWanted; } };

    /** One round: about a second of pictures averaged (that much does not drift), lined up with the stack, added and drawn. */
    private final Runnable liveStep = new Runnable() { public void run() {
        try {
            if (!liveWanted || !ready) { closeLive(); return; }
            if (!openLive()) return;
            long t0 = SystemClock.uptimeMillis(), last = t0;
            int n = 0, r = Native.OK;
            while (liveWanted && n < Native.LIVE_MAX && (n == 0 || SystemClock.uptimeMillis() - t0 < 900)) {
                if (redraw && !hidden) renderNow(true);
                int got = live.grab();
                if (got == 0) {
                    if (live.broken() || SystemClock.uptimeMillis() - last > 8000 + 3 * liveMs) { Card.logNow("live: pictures stopped"); liveWanted = false; closeLive(); noLive(); return; }
                    SystemClock.sleep(10);
                    continue;
                }
                last = SystemClock.uptimeMillis();
                r = Native.liveJpeg(live.data(), got, liveBin);
                live.decodeMs += (int) (SystemClock.uptimeMillis() - last);
                if (r == Native.E_SHORT) { r = Native.OK; continue; }      // damaged: there is another one soon
                if (r != Native.OK) break;
                n++;
            }
            if (n > 0 && r == Native.OK) {
                long t1 = SystemClock.uptimeMillis();
                Native.liveEnd();
                r = Native.stack(flags());
                if (r == Native.OK) totalMs += (int) Math.min((long) n * liveMs, t1 - t0);
                long t2 = SystemClock.uptimeMillis();
                frame(r, (int) (t2 - t0));
                int[] in = info();
                boolean draw = !hidden && ((in[Native.I_FRAMES] <= 3 * Native.LIVE_MAX || t2 - drawn > 2L * renderMs) && t2 - changed > 500);      // most of the time is for the light
                if (draw) { renderNow(); drawn = SystemClock.uptimeMillis(); renderMs = drawn - t2; }
                webNow();
                if (liveLog < 8 || liveLog % 30 == 0) Card.log("live " + n + " = " + r + " n " + in[0] + " rej " + in[1] + " stars " + in[2] + " match " + in[3] + " fwhm/10 " + in[4] + " d " + in[5] + "," + in[6]
                        + " rot " + in[7] + " bg " + in[8] + " sg/10 " + in[9] + " noise /" + in[Native.I_QUIET10] / 10f + " | pictures " + (t1 - t0) + " stack " + (t2 - t1) + " render " + (draw ? renderMs : 0) + " ms, read " + live.readMs + " decode " + live.decodeMs + " in all, jpeg " + live.bytes + ", asked " + live.asked + " new " + live.fresh + (liveLog < 3 ? Diag.memory() : ""));
                liveLog++;
            } else if (r != Native.OK) { Card.log("live: add " + r + " of " + live.bytes + " bytes"); liveWanted = false; frame(r, 0); closeLive(); return; }
            if (!liveWanted) { if (!hidden) renderNow(); closeLive(); return; }
            work.post(this);
        } catch (Throwable t) { Card.logNow("live: " + t); liveWanted = false; closeLive(); noLive(); }
    } };
    private long renderMs;

    private boolean openLive() {
        if (live != null) return true;
        live = new Live(liveMs);
        if (live.open(liveCam.ex(), liveWidth, wanted)) return true;
        boolean failed = liveWanted;
        closeLive();
        if (failed) noLive();
        return false;
    }

    private void copyLive(Bitmap b) {
        int need = b.getWidth() * b.getHeight() * 4;
        if (livePixels == null || livePixels.capacity() < need) livePixels = ByteBuffer.allocateDirect(need).order(ByteOrder.nativeOrder());
        livePixels.clear();
        b.copyPixelsToBuffer(livePixels);
    }

    static final int SPOT = 28;            // pixels of the live view across the part that is shown enlarged
    private long focusLast;
    private int focusLog;
    private final Runnable focusStep = new Runnable() { public void run() {
        try {
            if (!liveWanted || !ready) { closeLive(); return; }
            if (!openLive()) return;
            Bitmap b = live.next();
            if (b == null) {
                if (live.broken() || SystemClock.uptimeMillis() - focusLast > 8000 + 3 * liveMs) { Card.logNow("focus: pictures stopped"); liveWanted = false; closeLive(); noLive(); return; }
                work.postDelayed(this, 10);
                return;
            }
            focusLast = SystemClock.uptimeMillis();
            copyLive(b);
            final int[] f = new int[Native.F_COUNT];
            int r = Native.focus(livePixels, b.getWidth(), b.getHeight(), f), w = b.getWidth(), hh = b.getHeight();
            final Bitmap spot = Bitmap.createBitmap(b, Math.max(0, Math.min(w - SPOT, f[Native.F_X] - SPOT / 2)), Math.max(0, Math.min(hh - SPOT, f[Native.F_Y] - SPOT / 2)), SPOT, SPOT);
            b.recycle();
            if (focusLog++ < 6 || focusLog % 60 == 0) Card.log("focus: " + r + " stars " + f[0] + " size/100 " + f[1] + " at " + f[2] + "," + f[3] + " sharp " + f[4] + " of " + w + "x" + hh + " in " + (SystemClock.uptimeMillis() - focusLast) + " ms, magnifier " + liveCam.magnifierText());
            ui.post(new Runnable() { public void run() { listener.onFocus(f, spot); } });
            work.post(this);
        } catch (Throwable t) { Card.logNow("focus: " + t); liveWanted = false; closeLive(); noLive(); }
    } };

    private void closeLive() {
        if (live != null) live.close();
        live = null;
        liveCam = null;
        livePixels = null;
        if (!liveWanted) liveOpen = false;
    }

    private void noLive() { liveWanted = liveOpen = false; ui.post(new Runnable() { public void run() { listener.onNoLive(); } }); }

    // ---- dark
    void beginDark() {
        generation++;
        work.post(new Runnable() { public void run() { if (ready) { Native.darkBegin(); darkCount = 0; darkRun = true; flatRun = false; } } });
    }

    /** the same for a flat; the listener hears of each shot, and then says how the next one is to be */
    void beginFlat() {
        generation++;
        work.post(new Runnable() { public void run() { if (ready) { Native.darkBegin(); darkCount = 0; darkRun = flatRun = true; } } });
    }

    private void addFlat(File f) {
        final int level = Native.flatLevel();
        final boolean good = level >= FLAT_LOW && level <= FLAT_HIGH;
        int r = Native.OK;
        if (good) { Native.darkAdd(); darkCount++; }
        if (darkCount >= FLAT_SHOTS) {
            darkRun = flatRun = false;
            Shot s = Shot.read(f);
            r = Native.flatEnd();
            if (r == Native.OK) r = Native.flatSave(Card.flat(s.flatTag()).getPath(), s.flatTag());
            Card.log("engine: flat " + r + " for " + s.optics() + ", corners x" + info()[Native.I_CORNER10] / 10f);
        } else Card.log("engine: flat, level " + level + (good ? "" : ": not used"));
        final int n = darkCount, result = r;
        ui.post(new Runnable() { public void run() { listener.onFlat(level, good, n, result); } });
    }

    private void addDark(File f, int exposureMs, int iso) {
        if (!darkRun) return;
        if (flatRun) { addFlat(f); return; }
        Native.darkAdd();
        darkCount++;
        boolean ok = true;
        if (darkCount >= DARK_SHOTS) {
            darkRun = false;
            int tag = Names.darkTag(exposureMs, iso, bin);
            int r = Native.darkEnd();
            if (r == Native.OK) r = Native.darkSave(Card.dark(tag).getPath(), tag);
            ok = r == Native.OK;
            Card.log("engine: dark " + r);
        }
        final int n = darkCount;
        final boolean good = ok;
        ui.post(new Runnable() { public void run() { listener.onDark(n, DARK_SHOTS, good); } });
    }

    // ---- saving
    void save(final boolean quiet) {
        work.post(new Runnable() { public void run() {
            if (!ready || quiet && job != STACKING && job != FILM_GROWING) return;
            int[] in = info();
            if (in[Native.I_FRAMES] == 0) { if (!quiet) say(Text.get("msg.nothing")); return; }
            if (quiet && in[Native.I_FRAMES] == saved) return;          // nothing new since
            File base = Card.nextResult();
            int r = Native.saveFits(base.getPath() + ".FIT", totalMs, lastIso);
            if (r == Native.OK) saved = in[Native.I_FRAMES];
            int n = Native.jpeg(base.getPath() + ".JPG", null, in[Native.I_W], in[Native.I_H], 95, 0, look());
            if (n <= 0) Card.log("jpeg: " + n);
            say(r == Native.OK ? Text.get("msg.saved", base.getName() + (n > 0 ? " (FITS+JPEG)" : " (FITS)")) : Text.get("msg.notsaved"));
        } });
    }

    private int[] look() { synchronized (params) { return params.clone(); } }

    /** the stack as a JPEG in jpegs: its length, or an error */
    private int jpeg(int w, int h, int quality, boolean half) {
        if (jpegs == null) jpegs = ByteBuffer.allocateDirect(1200000);
        int n = Native.E_MEM;
        for (; n == Native.E_MEM && quality > 40; quality -= 20) n = Native.jpeg(null, jpegs, w, h, quality, half ? 1 : 0, look());      // too large for the buffer: only ever with noise all over
        return n;
    }
    private ByteBuffer jpegs;

    // ---- for browsers on the Wi-Fi

    private volatile boolean web;
    private volatile int content, webNumber, webFrames;      // content: goes up with everything that changes the picture
    private volatile long webAsked = -1000000, webMade, webCost;
    private volatile byte[] webJpeg;
    private int webOf = -1, webCount;
    private final AtomicBoolean webQueued = new AtomicBoolean();

    void setWeb(boolean on) {
        web = on;
        if (!on) { webJpeg = null; webNumber = 0; }
    }

    byte[] webJpeg() { return webJpeg; }
    /** of the picture there is: how many frames are in it, and how many seconds it is old */
    int webFrames() { return webFrames; }
    int webAge() { return (int) ((SystemClock.uptimeMillis() - webMade) / 1000); }

    /** the number of the picture there is; somebody is looking, so newer ones are made. Any thread */
    int webPicture() {
        webAsked = SystemClock.uptimeMillis();
        if (webOf != content) webSoon();
        return webNumber;
    }

    /** at most a quarter of the time goes into these, and none when nobody looks */
    private boolean webWanted() { return web && SystemClock.uptimeMillis() - webAsked < 12000; }
    private long webWait() { return Math.max(0, webMade + Math.max(2000, 4 * webCost) - SystemClock.uptimeMillis()); }

    /** for when nothing else is going on. What is queued stays where it is: put back to the end each time, it never had its turn while frames kept coming */
    private void webSoon() { if (webWanted() && webQueued.compareAndSet(false, true)) work.postDelayed(webMake, webWait()); }

    private final Runnable webMake = new Runnable() { public void run() {
        webQueued.set(false);
        if (webWait() > 0) webSoon(); else webNow();
    } };

    /** between two frames, however many are waiting */
    private void webNow() {
        int c = content;
        if (!webWanted() || !ready || webOf == c || webWait() > 0) return;
        int[] in = info();
        long t = SystemClock.uptimeMillis();
        if (photo != null) webJpeg = photo;
        else if (in[Native.I_FRAMES] == 0) { webOf = c; webJpeg = null; webNumber = 0; return; }
        else {
            int w = in[Native.I_W], h = in[Native.I_H], n;
            while (w > 1400) { w /= 2; h /= 2; }
            n = jpeg(w, h, 88, false);
            if (n <= 0) { webCost = 5000; webMade = t; return; }
            byte[] b = new byte[n];
            jpegs.rewind();
            jpegs.get(b);
            webJpeg = b;
        }
        webOf = c;
        webFrames = photo != null ? photos : job == FILM_EACH ? 1 : in[Native.I_FRAMES];
        webNumber = ++webCount;
        webMade = SystemClock.uptimeMillis();
        webCost = webMade - t;
        if (webCount < 4 || webCount % 50 == 0) Card.log("web: picture " + webCount + " of " + webFrames + " frames, " + webJpeg.length + " bytes in " + webCost + " ms");
    }

    void quit() {
        generation++;
        liveWanted = false;
        find.post(new Runnable() { public void run() { findThread.getLooper().quit(); } });
        work.post(new Runnable() { public void run() { closeFilm(); if (ready) Native.free(); ready = false; workThread.getLooper().quit(); } });
    }
}
