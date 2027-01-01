package com.junkski.livestack;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;

import com.sony.scalar.sysutil.ScalarInput;

import java.util.ArrayList;
import java.util.List;

/** Screens, keys and the shooting loop. */
public class MainActivity extends Activity implements SurfaceHolder.Callback, Cam.Events, Engine.Listener, Screen.Listener, Pictures.Listener {
    /** what is on the screen: the live view to aim and focus, a stack, darks being taken, saved pictures */
    private static final int LIVE = 0, STACK = 1, DARK = 2, BROWSE = 3;
    /** what the shutter button starts: a stack of shots, of RAWs already on the card, of the live view itself */
    private static final int SHOTS = 0, STORAGE = 1, VIEW = 2, MODES = 3;
    private static final int[] INTERVALS = { 0, 5, 10, 20, 30, 60 }, REPLAYS = { 10, 20, 50, 100, 200 };
    private static final int MAX_PENDING = 3, MIN_FREE_MB = 100;

    // menu rows, in the order of the menu
    static final int M_MODE = 0, M_START = 1, M_STRETCH = 2, M_BLACK = 3, M_SAT = 4, M_RED = 5, M_BLUE = 6, M_BG = 7, M_NR = 8, M_CLIP = 9, M_ALIGN = 10,
            M_FAST = 11, M_LIGHT = 12, M_AREA = 13, M_FORMAT = 14, M_SILENT = 15, M_INTERVAL = 16, M_DARK = 17, M_REPLAY = 18, M_WIDTH = 19, M_SLOW = 20,
            M_NIGHT = 21, M_DEPTH = 22, M_SCREEN = 23, M_SAVE = 24, M_BROWSE = 25, M_LANGUAGE = 26, M_EXIT = 27;

    private final Handler h = new Handler();
    private Engine engine;
    private Cam cam;
    private Osd osd;
    private SurfaceHolder holder;
    private SharedPreferences prefs;
    private Screen screen;
    private Pictures pictures;
    private int state = LIVE, before, mode = SHOTS;      // before: the state to go back to from the saved pictures
    private boolean surface, menuOpen, resumed;

    private final int[] view = { 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 1 };      // Native.P_*
    private boolean clip, align, fast, silent, light, rawOnly, wide, slow;
    private boolean through;                                 // the live view itself, while it is being stacked
    private int interval, replay, area;

    // shooting loop
    private boolean shooting, exposing, everStacked, between;      // between: a shot is over, the next has not begun
    private long earliest;
    private int failures, darkShots, stackedMs;
    private long shotAt;
    private int[] info = new int[Native.I_COUNT];
    private int lastResult, lastMs;

    // ------------------------------------------------------------------ life cycle
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Card.uiThread();
        Diag.catchExceptions();
        boolean bad = Diag.endedBadly(), shot = bad && Diag.diedShooting();
        Card.log("---- AlphaLiveStack 0.6, heap " + (Runtime.getRuntime().maxMemory() >> 10) + " KB, api " + android.os.Build.VERSION.SDK);
        Card.updateFree();
        int way = bad ? Diag.diedLive() : -1;
        Diag.report(bad);
        Text.load(getAssets());
        prefs = getPreferences(MODE_PRIVATE);
        Live.avoid = prefs.getInt("liveavoid", 0);
        if (way >= 0 && way < 3) {
            Live.avoid |= 1 << way;
            prefs.edit().putInt("liveavoid", Live.avoid).commit();
            Card.log("the camera restarted on opening the live view: way " + way + " is not used any more");
        }
        String[] keys = { "stretch", "black", "sat", "red", "blue", "bg", "nr" };
        for (int i = 0; i < keys.length; i++) view[i] = prefs.getInt(keys[i], view[i]);
        view[Native.P_NIGHT] = prefs.getInt("night", 0);
        clip = prefs.getBoolean("clip", true);
        align = prefs.getBoolean("align", true);
        wide = prefs.getBoolean("wide", false);
        slow = prefs.getBoolean("slow", true);
        mode = prefs.getInt("mode", SHOTS) % MODES;
        fast = prefs.getBoolean("fast", false);
        silent = prefs.getBoolean("silent", true);
        interval = prefs.getInt("interval", 0) % INTERVALS.length;
        replay = prefs.getInt("replay", 0) % REPLAYS.length;
        area = prefs.getInt("area", 0) % 3;
        Text.choose(prefs.getString("language", Text.AUTO));

        light = prefs.getBoolean("light", false);
        rawOnly = prefs.getBoolean("rawonly", false);
        if (shot && (silent || rawOnly)) {                     // the camera restarted during a shot: the plainest way of shooting next
            silent = rawOnly = false;
            prefs.edit().putBoolean("silent", false).putBoolean("rawonly", false).commit();
            Card.log("the camera restarted while shooting: silent shooting and RAW alone are off now");
        }

        engine = new Engine(this, light ? 8 : 4);
        engine.setOptions(fast, clip, align);
        engine.render(view);
        pictures = new Pictures(this);
        FrameLayout f = new FrameLayout(this);
        SurfaceView s = new SurfaceView(this);
        holder = s.getHolder();
        holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        f.addView(s);
        osd = new Osd(this, engine);
        f.addView(osd);
        setContentView(f);
        if (bad) message(shot ? Text.get("msg.restarted") : Text.get("msg.crashed"));
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Card.log("resume");
        Intent i = new Intent("com.android.server.DAConnectionManagerService.AppInfoReceive");
        i.putExtra("package_name", getComponentName().getPackageName());
        i.putExtra("class_name", getComponentName().getClassName());
        sendBroadcast(i);
        powerOff(false);
        cam = new Cam(this);
        if (cam.open()) { cam.configure(silent, rawOnly); if (area > 0) cam.setArea(area); slowLive(); } else { cam = null; message(Text.get("msg.nocamera")); }
        screen = new Screen();
        screen.open(this);
        onScreen();
        holder.addCallback(this);
        if (surface && cam != null) cam.startPreview(holder);
        if (view[Native.P_DEPTH4] == 0) highDepth(state != LIVE);
        h.post(tick);
        refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        stopShooting();
        if (state == BROWSE) closePictures();
        if (state == DARK) state = LIVE;
        engine.awaitLiveClosed();
        if (everStacked) { engine.save(true); everStacked = false; }
        holder.removeCallback(this);
        if (cam != null) { cam.close(); cam = null; }
        h.removeCallbacksAndMessages(null);
        if (screen != null) { screen.close(); screen = null; }
        if (high) highDepth(false);
        powerOff(true);
        SharedPreferences.Editor e = prefs.edit();
        String[] keys = { "stretch", "black", "sat", "red", "blue", "bg", "nr" };
        for (int i = 0; i < keys.length; i++) e.putInt(keys[i], view[i]);
        e.putInt("night", view[Native.P_NIGHT]).putBoolean("clip", clip).putBoolean("align", align).putBoolean("wide", wide).putBoolean("slow", slow).putInt("mode", mode).putBoolean("fast", fast).putBoolean("silent", silent)
                .putInt("interval", interval).putInt("replay", replay).putInt("area", area).putString("language", Text.chosen()).putBoolean("light", light).putBoolean("rawonly", rawOnly).commit();
        Card.logNow(Diag.CLOSED);
    }

    @Override protected void onDestroy() { engine.quit(); super.onDestroy(); }

    private void powerOff(boolean normal) {
        Intent i = new Intent("com.android.server.DAConnectionManagerService.apo");
        i.putExtra("apo_info", normal ? "APO/NORMAL" : "APO/NO");
        sendBroadcast(i);
    }

    /** RGBA8888 instead of RGBA4444 for the app's layer; Sony's own switch */
    private boolean high;
    private void highDepth(boolean on) {
        if (on == high) return;                                // not touched unless the user asks for it
        high = on;
        try {
            com.sony.scalar.sysutil.didep.Gpelibrary.changeFrameBufferPixel(on
                    ? com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE.ABGR8888
                    : com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE.RGBA4444);
        } catch (Throwable t) { Card.log("depth: " + t); }
    }

    /** Screen.Listener: another screen, or the television came or went; any thread */
    public void onScreen() { h.post(new Runnable() { public void run() {
        if (screen == null) return;
        osd.aspect = screen.aspect();
        screen.log(osd.getWidth(), osd.getHeight());
        refresh();
    } }); }

    private void slowLive() { if (cam != null) cam.setSlowLive(mode == VIEW && slow); }

    public void surfaceCreated(SurfaceHolder s) { surface = true; if (cam != null) cam.startPreview(s); }
    public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) {}
    public void surfaceDestroyed(SurfaceHolder s) { surface = false; }

    // ------------------------------------------------------------------ starting and stopping
    /** the shutter button and the menu's first command */
    private void startOrStop() {
        if (state == DARK || state == BROWSE) return;
        if (busy()) { stopShooting(); if (mode == STORAGE) engine.cancel(); }
        else if (mode == STORAGE) startReplay();
        else if (mode == VIEW) startView();
        else startStack();
        refresh();
    }

    private boolean busy() { return state == STACK && (shooting || (mode == STORAGE && engine.pending() > 0)); }

    private void startReplay() {
        if (everStacked) engine.save(true);
        newStack();
        engine.replay(REPLAYS[replay], 0, 0);
    }

    /** the live view, stacked as it comes; no shots are taken */
    private void startView() {
        if (cam == null) { message(Text.get("msg.camera")); return; }
        if (state != STACK) {
            if (!exposureOk()) return;
            cam.magnifierOff();
            newStack();
        }
        shooting = true;
        engine.startLive(cam, wide ? 1024 : 640, cam.exposureMs());
    }

    public void onNoLive() {
        shooting = false;
        message(Text.get("msg.nolive"));
        if (state == STACK && info[Native.I_FRAMES] == 0) { state = LIVE; highDepth(false); if (cam != null) cam.startPreview(null); }
        refresh();
    }

    // ------------------------------------------------------------------ shooting loop
    private void startStack() {
        if (cam == null) { message(Text.get("msg.camera")); return; }
        if (state == STACK) {                                  // carry on with the same stack
            if (!shooting) { shooting = true; failures = 0; engine.markNewest(next); }
            refresh();
            return;
        }
        if (!exposureOk()) return;
        cam.magnifierOff();
        newStack();
        shooting = true;
        failures = 0;
        engine.markNewest(next);
        refresh();
    }

    private void newStack() {
        engine.begin(cam == null ? 0 : cam.exposureMs(), cam == null ? 0 : cam.iso(), mode == VIEW);
        info = new int[Native.I_COUNT];
        lastResult = 0;
        stackedMs = 0;
        everStacked = false;
        setThrough(false);
        view[Native.P_ZOOM] = 0;
        view[Native.P_PANX] = view[Native.P_PANY] = 512;
        state = STACK;
        synchronized (engine.bitmap) { engine.bitmap.eraseColor(0xff000000); }
        engine.render(view);
        highDepth(view[Native.P_DEPTH4] == 0);
    }

    private void setThrough(boolean on) { through = on; engine.setHidden(on); }

    private boolean exposureOk() {
        if (cam.bulb()) { message(Text.get("msg.bulb")); return false; }
        if (cam.iso() == 0) { message(Text.get("msg.iso")); return false; }
        return true;
    }

    private void startDark() {
        if (cam == null || !exposureOk()) return;
        stopShooting();
        if (everStacked) { engine.save(true); everStacked = false; }
        engine.beginDark();
        state = DARK;
        osd.centre = "";
        darkShots = 0;
        shooting = true;
        failures = 0;
        engine.markNewest(next);
        refresh();
    }

    private void stopShooting() {
        shooting = false;
        engine.stopLive();
        h.removeCallbacks(next);
        h.removeCallbacks(watchdog);
        between = false;
        if (exposing) { exposing = false; if (cam != null) cam.endShot(); }
    }

    private final Runnable next = new Runnable() { public void run() { shootNow(); } };

    private void shootNow() {
        h.removeCallbacks(next);
        if (!shooting || exposing || !resumed || cam == null) return;
        between = false;
        if (engine.liveOpen()) { h.postDelayed(next, 200); return; }
        if (engine.pending() >= MAX_PENDING) { h.postDelayed(next, 300); return; }    // the card or the engine is behind
        long free = Card.freeMb();
        if (free >= 0 && free < MIN_FREE_MB) { stopShooting(); message(Text.get("msg.cardfull")); refresh(); return; }
        engine.shooting();
        Card.logNow("shoot: " + cam.shutterText() + " iso " + cam.iso() + (state == DARK ? " dark" : ""));
        if (!cam.shoot()) { failed(); return; }
        exposing = true;
        shotAt = SystemClock.uptimeMillis();
        h.postDelayed(watchdog, cam.exposureMs() + 12000);
        refresh();
    }

    private final Runnable watchdog = new Runnable() { public void run() {
        if (!exposing) return;
        Card.log("shoot: no shutter event");
        exposing = false;
        if (cam != null) cam.endShot();
        failed();
    } };

    private void failed() {
        if (++failures >= 4) {
            stopShooting();
            if (state == DARK) { engine.cancel(); state = LIVE; }
            message(Text.get("msg.noshot"));
            refresh();
            return;
        }
        if (cam != null && surface) cam.startPreview(null);
        h.postDelayed(next, 700);
    }

    /** Cam.Events: from the camera's thread */
    public void onShutter(final int status) { h.post(new Runnable() { public void run() { shutterDone(status); } }); }

    private void shutterDone(int status) {
        Card.log("shoot: shutter " + status + (exposing ? "" : " (not expected)"));
        if (!exposing) return;
        exposing = false;
        h.removeCallbacks(watchdog);
        if (status != 0) { Card.log("shoot: status " + status); if (shooting) failed(); return; }
        failures = 0;
        engine.expect(cam == null ? 0 : cam.exposureMs(), cam == null ? 0 : cam.iso(), state == DARK);
        if (state == DARK && ++darkShots >= Engine.DARK_SHOTS) shooting = false;
        long wait = 100;
        if (state == STACK && interval > 0) wait = Math.max(wait, INTERVALS[interval] * 1000L);
        // not before the camera has written this shot: taking the next one earlier made an α7S restart
        earliest = SystemClock.uptimeMillis() + wait;
        between = true;
        if (shooting) h.postDelayed(next, Math.max(wait, 6000));
        refresh();
    }

    public void onStored(int status, String folder, String file) {
        engine.stored(status, folder, file);
        h.post(new Runnable() { public void run() {
            if (!shooting || !between) return;
            h.removeCallbacks(next);                            // again for the second file of RAW+JPEG
            h.postDelayed(next, Math.max(100, earliest - SystemClock.uptimeMillis()));
        } });
    }

    public void onExposureChanged() { h.post(new Runnable() { public void run() { refresh(); } }); }

    // ------------------------------------------------------------------ engine results
    public void onFrame(int result, int[] in, int ms, int totalMs) {
        if (state != STACK && !(state == BROWSE && before == STACK)) return;
        stackedMs = totalMs;
        info = in;
        lastResult = result;
        lastMs = ms;
        if (in[Native.I_FRAMES] > 0) everStacked = true;
        if (result == Native.E_MEM || (result == Native.E_SIZE && mode == VIEW)) { stopShooting(); message(Text.get("msg.nomemory")); }
        refresh();
    }

    public void onPicture() { if (state == BROWSE) refresh(); }

    public void onImage() { osd.invalidate(); }

    public void onDark(int done, int total, boolean ok) {
        if (state != DARK) return;
        osd.centre = Text.get("dark.count", done, total);
        if (done >= total) { state = LIVE; message(ok ? Text.get("msg.darksaved") : Text.get("msg.darknotsaved")); }
        refresh();
    }

    public void onMessage(String s) { message(s); }

    private final Runnable clearMessage = new Runnable() { public void run() { osd.message = ""; osd.invalidate(); } };
    private void message(String s) { osd.message = s; osd.invalidate(); h.removeCallbacks(clearMessage); h.postDelayed(clearMessage, 5000); }

    // ------------------------------------------------------------------ screen
    private int level = -1;
    private long batteryAt;
    private final Runnable tick = new Runnable() { public void run() {
        if (SystemClock.uptimeMillis() - batteryAt > 20000 || batteryAt == 0) {
            batteryAt = SystemClock.uptimeMillis();
            Card.updateFree();
            Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        }
        refresh();
        h.postDelayed(this, 500);
    } };

    private void refresh() {
        String battery = level < 0 ? "" : Text.get("battery", level);
        osd.night = view[Native.P_NIGHT] != 0;
        String exp = cam == null ? "" : cam.shutterText() + "  ISO " + (cam.iso() == 0 ? "AUTO" : "" + cam.iso());
        osd.progress = exposing && cam != null && cam.exposureMs() >= 900 ? (SystemClock.uptimeMillis() - shotAt) / (float) cam.exposureMs() : -1;
        // until the first stack is there, and when it is asked for, the live view itself shows
        osd.showPicture = state == STACK && !(mode == VIEW && shooting && (through || info[Native.I_FRAMES] == 0));
        osd.browsing = state == BROWSE;
        osd.photo = state == BROWSE ? pictures.bitmap : null;
        if (state == STACK) osd.zoom = view[Native.P_ZOOM];
        osd.imageW = info[Native.I_W];
        osd.imageH = info[Native.I_H];
        osd.quality = 0;
        if (state == LIVE) {
            long mb = Card.freeMb();
            osd.top = Text.get("mode." + mode) + "   " + exp + (cam == null ? "" : "   " + cam.magnifierText());
            osd.bottom = battery + (mb < 0 || mode != SHOTS ? "" : "  " + Text.get("live.left", mb / (rawOnly ? 13 : 20)));
            osd.hint = Text.get("live.hint");
            osd.centre = "";
        } else if (state == DARK) {
            osd.top = Text.get("dark.title") + "   " + exp;
            if (osd.centre.length() == 0) osd.centre = Text.get("dark.count", 0, Engine.DARK_SHOTS);
            osd.bottom = battery;
            osd.hint = Text.get("dark.hint");
        } else if (state == BROWSE) {
            osd.top = pictures.name + (pictures.frames > 0 ? "   " + Text.get("stack.frames", pictures.frames) : "") + (pictures.ms > 0 ? "  " + Names.time(pictures.ms / 1000) : "") + (pictures.iso > 0 ? "  ISO " + pictures.iso : "");
            osd.bottom = pictures.count > 0 ? pictures.at + 1 + " / " + pictures.count : battery;
            osd.centre = pictures.count == 0 ? Text.get("browse.none") : "";
            osd.hint = Text.get("browse.hint");
        } else {
            int n = info[Native.I_FRAMES];
            osd.top = Text.get(shooting ? mode == VIEW ? "stack.stacking" : "stack.shooting" : engine.pending() > 0 ? "stack.processing" : "stack.stopped") + " " + Text.get("stack.frames", n) + "  " + (stackedMs > 0 ? Names.time(stackedMs / 1000) + "  " : "") + exp
                    + (info[Native.I_DARK] != 0 ? "  D" : "") + (info[Native.I_REJECTED] > 0 ? "  " + Text.get("stack.rejected", info[Native.I_REJECTED]) : "") + "  " + battery;
            osd.centre = n == 0 ? (lastResult > 0 ? "" : Text.get(mode == VIEW ? "stack.first" : "stack.waiting")) : "";
            if (lastResult == Native.R_STARS) { osd.bottom = Text.get("stack.fewstars", info[Native.I_STARS]); osd.quality = 2; }
            else if (lastResult == Native.R_MATCH) { osd.bottom = Text.get("stack.nomatch"); osd.quality = 2; }
            else if (lastResult == Native.R_CLOUD) { osd.bottom = Text.get("stack.cloud"); osd.quality = 2; }
            else if (lastResult < 0) { osd.bottom = Text.get("stack.readerror", lastResult); osd.quality = 2; }
            else if (n > 0) {
                osd.bottom = Text.get("stack.status", info[Native.I_STARS], info[Native.I_FWHM10] / 10f, info[Native.I_DX10] / 10, info[Native.I_DY10] / 10,
                        Math.round(info[Native.I_ROT] / 10f) / 100f, Math.round(lastMs / 100f) / 10f);
                osd.quality = 1;
            } else osd.bottom = "";
            osd.hint = (mode != VIEW && info[Native.I_RAWW] > 0 && info[Native.I_RAWW] < 3400 ? "APS-C  " : "") + (through ? Text.get("zoom.live") : view[Native.P_ZOOM] == 0 ? "" : Text.get("zoom." + view[Native.P_ZOOM]));
        }
        osd.menu = menuOpen ? menuRows() : null;
        if (osd.menu != null) osd.menuAt = Math.min(osd.menuAt, osd.menu.length - 1);
        osd.invalidate();
    }

    private static String onOff(boolean b) { return Text.get(b ? "on" : "off"); }

    /** only what matters to the mode is in the menu */
    private Osd.Row[] menuRows() {
        final List<Osd.Row> l = new ArrayList<Osd.Row>();
        class Add { void row(int id, String key, String value) { l.add(new Osd.Row(id, Text.get("menu." + key), value)); } }
        Add a = new Add();
        a.row(M_MODE, "mode", Text.get("mode." + mode));
        a.row(M_START, "stack", Text.get(busy() ? "menu.stop" : state == STACK && mode != STORAGE ? "menu.resume" : "menu.start"));
        a.row(M_STRETCH, "stretch", "" + view[Native.P_STRETCH]);
        a.row(M_BLACK, "black", "" + view[Native.P_BLACK]);
        a.row(M_SAT, "saturation", "" + view[Native.P_SAT]);
        a.row(M_RED, "red", view[Native.P_RGAIN] + "%");
        a.row(M_BLUE, "blue", view[Native.P_BGAIN] + "%");
        a.row(M_BG, "background", view[Native.P_BG] == 0 ? onOff(false) : Text.get("menu.background." + view[Native.P_BG]));
        a.row(M_NR, "noise", "" + view[Native.P_NR]);
        a.row(M_CLIP, "clip", onOff(clip));
        a.row(M_ALIGN, "align", Text.get(align ? "menu.align.stars" : "menu.align.none"));
        if (mode == STORAGE) a.row(M_REPLAY, "replay", Text.get("menu.replay.n", REPLAYS[replay]));
        if (mode == VIEW) {
            a.row(M_WIDTH, "width", wide ? Text.get("menu.width.1024") : "640");
            a.row(M_SLOW, "slow", cam != null && !cam.hasSlowLive() ? Text.get("menu.silent.none") : onOff(slow));
        } else {
            a.row(M_FAST, "read", Text.get(fast ? "menu.read.fast" : "menu.read.best"));
            a.row(M_LIGHT, "resolution", Text.get(light ? "menu.resolution.half" : "menu.resolution.full"));
        }
        if (mode == SHOTS) {
            a.row(M_AREA, "area", Text.get("menu.area." + (cam != null && !cam.hasAreas() ? "none" : "" + area)));
            a.row(M_FORMAT, "format", rawOnly ? Text.get("menu.format.raw") : "RAW+JPEG");
            a.row(M_SILENT, "silent", cam != null && !cam.canBeSilent() ? Text.get("menu.silent.none") : onOff(silent));
            a.row(M_INTERVAL, "interval", interval == 0 ? Text.get("menu.interval.0") : Text.get("menu.interval.s", INTERVALS[interval]));
            l.add(new Osd.Row(M_DARK, Text.get("menu.dark", Engine.DARK_SHOTS), Text.get("run")));
        }
        a.row(M_NIGHT, "night", onOff(view[Native.P_NIGHT] != 0));
        a.row(M_DEPTH, "depth", onOff(view[Native.P_DEPTH4] == 0));
        a.row(M_SCREEN, "screen", screen == null ? "" : screen.name());
        a.row(M_SAVE, "save", Text.get("run"));
        a.row(M_BROWSE, "browse", Text.get("run"));
        l.add(new Osd.Row(M_LANGUAGE, "言語 / Language", Text.chosenName()));
        a.row(M_EXIT, "exit", Text.get("run"));
        return l.toArray(new Osd.Row[l.size()]);
    }

    private int menuId() { Osd.Row[] m = menuRows(); return m[Math.min(osd.menuAt, m.length - 1)].id; }
    private void menuMove(int d) { int n = menuRows().length; osd.menuAt = (osd.menuAt + d + n) % n; refresh(); }

    private static int step(int v, int d, int lo, int hi) { return Math.max(lo, Math.min(hi, v + d)); }

    private void menuChange(int d) {
        int i = menuId();
        switch (i) {
            case M_MODE:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                mode = (mode + d + MODES) % MODES;
                slowLive();
                refresh();
                return;
            case M_STRETCH: case M_BLACK: case M_SAT: view[i - M_STRETCH] = step(view[i - M_STRETCH], d, 0, 10); break;
            case M_RED: view[Native.P_RGAIN] = step(view[Native.P_RGAIN], d * 5, 30, 250); break;
            case M_BLUE: view[Native.P_BGAIN] = step(view[Native.P_BGAIN], d * 5, 30, 250); break;
            case M_BG: view[Native.P_BG] = step(view[Native.P_BG], d, 0, 2); break;
            case M_NR: view[Native.P_NR] = step(view[Native.P_NR], d, 0, 3); break;
            case M_CLIP: clip = !clip; engine.setOptions(fast, clip, align); refresh(); return;
            case M_ALIGN: align = !align; engine.setOptions(fast, clip, align); refresh(); return;
            case M_WIDTH:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                wide = !wide;
                refresh();
                return;
            case M_SLOW: slow = !slow; slowLive(); refresh(); return;
            case M_SCREEN: if (screen != null) screen.next(d); refresh(); return;
            case M_FAST: fast = !fast; engine.setOptions(fast, clip, align); refresh(); return;
            case M_LIGHT:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                light = !light;
                engine.setBinning(light ? 8 : 4);
                refresh();
                return;
            case M_AREA:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                area = (area + (d > 0 ? 1 : 2)) % 3;
                if (cam != null) cam.setArea(area);
                refresh();
                return;
            case M_FORMAT:
                if (shooting || exposing) { message(Text.get("msg.stopshooting")); return; }
                rawOnly = !rawOnly;
                if (cam != null) cam.setRawOnly(rawOnly);
                refresh();
                return;
            case M_SILENT: silent = !silent; if (cam != null && !exposing) cam.setSilent(silent); else silent = !silent; refresh(); return;
            case M_INTERVAL: interval = step(interval, d, 0, INTERVALS.length - 1); refresh(); return;
            case M_NIGHT: view[Native.P_NIGHT] ^= 1; break;
            case M_DEPTH: view[Native.P_DEPTH4] ^= 1; highDepth(view[Native.P_DEPTH4] == 0 && state != LIVE); break;
            case M_LANGUAGE: Text.choose(Text.after(d)); osd.centre = ""; refresh(); return;
            case M_REPLAY: replay = step(replay, d, 0, REPLAYS.length - 1); refresh(); return;
            default: return;
        }
        display();
    }

    private void display() { engine.render(view); refresh(); }

    private void menuEnter() {
        switch (menuId()) {
            case M_START: menuOpen = false; startOrStop(); return;
            case M_DARK: menuOpen = false; startDark(); break;
            case M_SAVE: menuOpen = false; engine.save(false); break;
            case M_BROWSE: menuOpen = false; openPictures(); return;
            case M_REPLAY: if (state == LIVE) { menuOpen = false; startOrStop(); } return;
            case M_EXIT: finish(); return;
            default: menuChange(1); return;
        }
        refresh();
    }

    // ------------------------------------------------------------------ the saved pictures
    private void openPictures() {
        if (busy() || state == DARK) { message(Text.get("msg.stopshooting")); return; }
        before = state;
        state = BROWSE;
        if (cam != null) cam.magnifierOff();
        photoZoom(0);
        pictures.open();
        highDepth(view[Native.P_DEPTH4] == 0);
        refresh();
    }

    private void closePictures() {
        osd.photo = null;
        pictures.close();
        state = before;
        osd.panX = osd.panY = 512;
        highDepth(view[Native.P_DEPTH4] == 0 && state != LIVE);
    }

    private void photoZoom(int z) { osd.zoom = z; osd.panX = osd.panY = 512; }

    // ------------------------------------------------------------------ keys
    @Override public boolean onKeyDown(int code, KeyEvent e) { return key(e.getScanCode(), e.getRepeatCount()) || super.onKeyDown(code, e); }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        switch (e.getScanCode()) {
            case ScalarInput.ISV_KEY_S1_1: case ScalarInput.ISV_KEY_S1_2: case ScalarInput.ISV_KEY_S2: case ScalarInput.ISV_KEY_ENTER:
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1: case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2:
            case ScalarInput.ISV_KEY_FN: case ScalarInput.ISV_KEY_PLAY: case ScalarInput.ISV_KEY_CUSTOM1:
                return true;
        }
        return super.onKeyUp(code, e);
    }

    private boolean key(int scan, int repeat) {
        switch (scan) {
            case ScalarInput.ISV_KEY_UP: arrow(0, -1); return true;
            case ScalarInput.ISV_KEY_DOWN: arrow(0, 1); return true;
            case ScalarInput.ISV_KEY_LEFT: arrow(-1, 0); return true;
            case ScalarInput.ISV_KEY_RIGHT: arrow(1, 0); return true;
            case ScalarInput.ISV_DIAL_1_CLOCKWISE: dial(0, 1); return true;
            case ScalarInput.ISV_DIAL_1_COUNTERCW: dial(0, -1); return true;
            case ScalarInput.ISV_DIAL_2_CLOCKWISE: case ScalarInput.ISV_DIAL_3_CLOCKWISE: dial(1, 1); return true;
            case ScalarInput.ISV_DIAL_2_COUNTERCW: case ScalarInput.ISV_DIAL_3_COUNTERCW: dial(1, -1); return true;
            case ScalarInput.ISV_DIAL_KURU_CLOCKWISE: dial(2, 1); return true;
            case ScalarInput.ISV_DIAL_KURU_COUNTERCW: dial(2, -1); return true;
            case ScalarInput.ISV_KEY_S1_1: case ScalarInput.ISV_KEY_S1_2: return true;
        }
        if (repeat > 0) return true;
        switch (scan) {
            case ScalarInput.ISV_KEY_ENTER:
                if (menuOpen) menuEnter();
                else if (state == BROWSE) { photoZoom((osd.zoom + 1) % 3); refresh(); }
                else if (state == LIVE) { if (cam != null) cam.cycleMagnifier(); refresh(); }
                else if (state == STACK) {
                    int z = through ? 0 : view[Native.P_ZOOM] + 1;          // whole, 1:1, 2:1, and while the live view is stacked that itself
                    setThrough(z == 3 && mode == VIEW && shooting);
                    view[Native.P_ZOOM] = z % 3;
                    view[Native.P_PANX] = view[Native.P_PANY] = 512; display(); }
                return true;
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1:
                if (state == BROWSE) { closePictures(); refresh(); }
                else if (state != DARK) { menuOpen = !menuOpen; refresh(); }
                return true;
            case ScalarInput.ISV_KEY_S2:
                Card.log("key shutter");
                menuOpen = false;
                startOrStop();
                return true;
            case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2: Card.log("key trash"); back(); return true;
            case ScalarInput.ISV_KEY_FN: osd.showText = !osd.showText; osd.invalidate(); return true;
            case ScalarInput.ISV_KEY_CUSTOM1: if (state == STACK) engine.save(false); return true;
            case ScalarInput.ISV_KEY_PLAY:
                if (state == STACK) engine.save(false);
                else if (state == BROWSE) { closePictures(); refresh(); }
                else if (state == LIVE) { menuOpen = false; openPictures(); }
                return true;
            default: Card.log("key " + scan); return false;
        }
    }

    /** trash: one step back - menu, shooting, stack, app */
    private void back() {
        if (menuOpen) menuOpen = false;
        else if (state == BROWSE) closePictures();
        else if (state == DARK) { stopShooting(); engine.cancel(); state = LIVE; message(Text.get("msg.darkcancelled")); }
        else if (state == STACK && (shooting || engine.pending() > 0)) { stopShooting(); engine.cancel(); }
        else if (state == STACK) {
            if (everStacked) { engine.save(true); everStacked = false; }
            state = LIVE;
            setThrough(false);
            highDepth(false);
            if (cam != null) cam.startPreview(null);
        } else { finish(); return; }
        refresh();
    }

    private void arrow(int dx, int dy) {
        if (menuOpen) {
            if (dy != 0) menuMove(dy); else menuChange(dx);
        } else if (state == BROWSE) {
            if (osd.zoom == 0) { if (dx != 0) pictures.step(dx); return; }
            osd.panX = step(osd.panX, dx * 80 / osd.zoom, 0, 1024);
            osd.panY = step(osd.panY, dy * 80 / osd.zoom, 0, 1024);
            osd.invalidate();
        } else if (state == LIVE) { if (cam != null && cam.magnified()) cam.pan(dx, dy); }
        else if (state == STACK) {
            if (view[Native.P_ZOOM] > 0) {
                int s = view[Native.P_ZOOM] == 1 ? 80 : 40;
                view[Native.P_PANX] = step(view[Native.P_PANX], dx * s, 0, 1024);
                view[Native.P_PANY] = step(view[Native.P_PANY], dy * s, 0, 1024);
            } else if (dy != 0) view[Native.P_STRETCH] = step(view[Native.P_STRETCH], -dy, 0, 10);
            else view[Native.P_BLACK] = step(view[Native.P_BLACK], dx, 0, 10);
            display();
        }
    }

    private void dial(int which, int d) {
        if (menuOpen) { if (which == 2) menuMove(d); else menuChange(d); return; }
        if (state == BROWSE) { pictures.step(d); return; }
        if (state == LIVE) { if (cam != null) { if (which == 0) cam.stepShutter(d); else cam.stepIso(d); } }
        else if (state == STACK) {
            int k = which == 0 ? Native.P_STRETCH : which == 1 ? Native.P_BLACK : Native.P_SAT;
            view[k] = step(view[k], d, 0, 10);
            display();
        }
    }
}
