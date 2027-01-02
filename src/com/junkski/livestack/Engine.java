package com.junkski.livestack;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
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
        void onMessage(String text);
    }

    static final int W = 640, H = 480, DARK_SHOTS = 10;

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
    static final int ALIGN_AUTO = 0, ALIGN_STARS = 1, ALIGN_NONE = 2;
    private File last;                    // find thread only
    private long drawn;
    private boolean ready, darkRun;       // work thread only, like the rest of the native state
    private int totalMs, lastIso, darkCount, bin, seen, saved;      // saved: pictures in the stack when it was last saved
    private volatile int shot, storedShot;      // counts shots taken, and the last of them the camera reported as saved
    private volatile boolean reports;     // whether it reports that at all

    /** the engine of the app's last run in this process: it may still be saving, and the native code is there only once */
    private static Thread previous;      // UI thread

    Engine(Listener l, final int binning) {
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
                bin = binning;
                ready = Native.init(bin) == Native.OK;
            } catch (Throwable t) { Card.log("engine: " + t); }
            if (!ready) say(Text.get("msg.engine"));
        } });
    }

    int pending() { return pending; }
    void setOptions(boolean fastRead, boolean reject, int alignment) { fast = fastRead; clip = reject; align = alignment; }
    private int flags() { return (clip ? Native.CLIP : 0) | (align == ALIGN_NONE ? Native.NOALIGN : align == ALIGN_AUTO ? Native.AUTOALIGN : 0); }

    /** 4 or 8; empties the stack */
    void setBinning(final int b) {
        generation++;
        work.post(new Runnable() { public void run() { if (ready) { bin = b; ready = Native.init(b) == Native.OK; Card.log("engine: binning " + b); } } });
    }

    /** the camera says a shot is on the card */
    void stored(int status, String folder, String file) { reports = true; storedShot = shot; Card.log("camera: stored " + folder + "/" + file + " status " + status); }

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
            if (f == null) { addPending(-1); if (gen == generation) say(Text.get("msg.nofile")); return; }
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
            work.post(new Runnable() { public void run() { if (gen == generation && ready) loadDark(s.ms(), s.iso); } });
            for (File f : l) { addPending(1); process(f, FROM_FILE, 0, false, gen); }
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
        if (exposureMs == FROM_FILE) { Shot s = Shot.read(f); exposureMs = s.ms(); iso = s.iso; }
        long t0 = SystemClock.uptimeMillis();
        if (bin == 4 && info()[Native.I_FRAMES] == 0) {                  // about 20 MB for a whole α7S frame
            int kb = Diag.availableKb();
            if (kb >= 0 && kb < 26000) { bin = 8; Native.init(8); say(Text.get("msg.lowmemory")); Card.log("engine: only " + kb + " KB available"); }
        }
        int r = Native.E_SHORT;
        boolean talk = seen++ < 3;                                       // the first frames step by step: this is where a run dies
        if (talk) Card.log("> load " + f.getName() + Diag.memory());
        for (int i = 0; i < 60 && gen == generation; i++) {              // the camera may still be writing it
            r = Native.load(f.getPath(), fast ? 1 : 0);
            if (r != Native.E_SHORT && r != Native.E_OPEN && (r != Native.E_FORMAT || i >= 8)) break;
            SystemClock.sleep(250);
        }
        if (r == Native.E_MEM && bin == 4) {                             // little memory left: half the resolution
            Card.log("engine: out of memory, binning 8x8");
            bin = 8;
            Native.init(8);
            r = Native.load(f.getPath(), fast ? 1 : 0);
        }
        long t1 = SystemClock.uptimeMillis();
        if (gen != generation) return;
        if (r != Native.OK) { Card.log("engine: load " + f + " = " + r); frame(r, 0); return; }
        if (dark) { addDark(exposureMs, iso); return; }
        if (talk) Card.log("> stack" + Diag.memory());
        r = Native.stack(flags());
        long t2 = SystemClock.uptimeMillis();
        if (r == Native.OK) { totalMs += exposureMs; lastIso = iso; }
        frame(r, (int) (t2 - t0));
        if (talk) Card.log("> render");
        boolean skip = pending > 1 && t2 - drawn < 12000 && !redraw && changed < drawn;      // behind: count the next frame first, draw later
        if (!skip) { renderNow(); drawn = SystemClock.uptimeMillis(); }
        webNow();
        int[] in = info();
        Card.log("frame " + f.getName() + " = " + r + " n " + in[0] + " rej " + in[1] + " stars " + in[2] + " match " + in[3] + " fwhm/10 " + in[4]
                + " d " + in[5] + "," + in[6] + " rot " + in[7] + " bg " + in[8] + " sg/10 " + in[9] + " noise /" + in[Native.I_QUIET10] / 10f + " hot " + in[13]
                + " raw " + in[Native.I_RAWW] + "x" + in[Native.I_RAWH] + " | load " + (t1 - t0) + " (read " + in[Native.I_TREAD] + " decode " + in[Native.I_TDECODE] + ") stack " + (t2 - t1) + " render " + (SystemClock.uptimeMillis() - t2) + " ms");
    }

    private static int[] info() { int[] i = new int[Native.I_COUNT]; Native.info(i); return i; }

    private void frame(final int r, final int ms) {
        final int[] in = info();
        final int total = totalMs;
        if (r == Native.OK) { content++; webSoon(); }
        final int of = inStack;
        ui.post(new Runnable() { public void run() { if (of == stack) listener.onFrame(r, in, ms, total); } });      // not the last frame of a stack that is over
    }

    private void renderNow() { renderNow(false); }

    private void renderNow(boolean draft) {
        redraw = false;
        int[] p;
        synchronized (params) { p = params.clone(); }
        p[Native.P_DRAFT] = draft ? 1 : 0;
        if (Native.render(pixels, W, H, p, 0) != Native.OK) return;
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
        content++;
        changed = SystemClock.uptimeMillis();
        webSoon();
        work.removeCallbacks(coarse);
        work.removeCallbacks(fine);
        work.post(coarse);
        work.postDelayed(fine, 500);
    }

    /** drops what is queued and starts an empty stack, with the dark for these settings when there is one */
    void begin(final int exposureMs, final int iso, final boolean live) {
        generation++;
        final int number = ++stack;
        work.post(new Runnable() { public void run() {
            inStack = number;
            if (!ready) return;
            darkRun = false;
            totalMs = saved = 0;
            content++;
            Native.reset();
            Native.darkClear();
            if (live) { lastIso = iso; Card.log("engine: new stack of the live view, " + exposureMs + " ms iso " + iso); return; }
            if (exposureMs == 0) { Card.log("engine: new stack of files"); return; }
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
                Bitmap b = live.next();
                if (b == null) {
                    if (live.broken() || SystemClock.uptimeMillis() - last > 8000 + 3 * liveMs) { Card.logNow("live: pictures stopped"); liveWanted = false; closeLive(); noLive(); return; }
                    SystemClock.sleep(10);
                    continue;
                }
                last = SystemClock.uptimeMillis();
                copyLive(b);
                r = Native.liveAdd(livePixels, b.getWidth(), b.getHeight());
                b.recycle();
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
            } else if (r != Native.OK) { Card.log("live: add " + r); liveWanted = false; frame(r, 0); closeLive(); return; }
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
        work.post(new Runnable() { public void run() { if (ready) { Native.darkBegin(); darkCount = 0; darkRun = true; } } });
    }

    private void addDark(int exposureMs, int iso) {
        if (!darkRun) return;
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
            if (!ready) return;
            int[] in = info();
            if (in[Native.I_FRAMES] == 0) { if (!quiet) say(Text.get("msg.nothing")); return; }
            if (quiet && in[Native.I_FRAMES] == saved) return;          // nothing new since
            File base = Card.nextResult();
            int r = Native.saveFits(base.getPath() + ".FIT", totalMs, lastIso);
            if (r == Native.OK) saved = in[Native.I_FRAMES];
            boolean jpg = saveJpeg(new File(base.getPath() + ".JPG"), in[Native.I_W], in[Native.I_H]);
            say(r == Native.OK ? Text.get("msg.saved", base.getName() + (jpg ? " (FITS+JPEG)" : " (FITS)")) : Text.get("msg.notsaved"));
        } });
    }

    private boolean saveJpeg(File f, int w, int h) {
        FileOutputStream o = null;
        try {
            o = new FileOutputStream(f);
            return jpeg(o, 95, w, h);
        } catch (Throwable t) { Card.log("jpeg: " + t); return false; }
        finally { if (o != null) try { o.close(); } catch (Exception e) { Card.log("jpeg: " + e); } }
    }

    /** the whole stack, pixel for pixel, with the settings of the display */
    private boolean jpeg(OutputStream o, int quality, int w, int h) {
        Bitmap b = null;
        try {
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 2).order(ByteOrder.nativeOrder());
            int[] p;
            synchronized (params) { p = params.clone(); }
            p[Native.P_ZOOM] = 1;
            p[Native.P_PANX] = p[Native.P_PANY] = 512;
            p[Native.P_NIGHT] = p[Native.P_DEPTH4] = p[Native.P_DRAFT] = 0;
            if (Native.render(buf, w, h, p, 0) != Native.OK) return false;
            b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
            b.copyPixelsFromBuffer(buf);
            return b.compress(Bitmap.CompressFormat.JPEG, quality, o);
        } catch (Throwable t) { Card.log("jpeg: " + t); return false; }
        finally { if (b != null) b.recycle(); }
    }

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
        if (in[Native.I_FRAMES] == 0) { webOf = c; webJpeg = null; webNumber = 0; return; }
        long t = SystemClock.uptimeMillis();
        ByteArrayOutputStream o = new ByteArrayOutputStream(300000);
        if (!jpeg(o, 88, in[Native.I_W], in[Native.I_H])) { webCost = 5000; webMade = t; return; }
        webJpeg = o.toByteArray();
        webOf = c;
        webFrames = in[Native.I_FRAMES];
        webNumber = ++webCount;
        webMade = SystemClock.uptimeMillis();
        webCost = webMade - t;
        if (webCount < 4 || webCount % 50 == 0) Card.log("web: picture " + webCount + " of " + webFrames + " frames, " + webJpeg.length + " bytes in " + webCost + " ms");
    }

    void quit() {
        generation++;
        liveWanted = false;
        find.post(new Runnable() { public void run() { findThread.getLooper().quit(); } });
        work.post(new Runnable() { public void run() { if (ready) Native.free(); ready = false; workThread.getLooper().quit(); } });
    }
}
