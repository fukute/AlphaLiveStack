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

/** Screens, keys and the shooting loop. */
public class MainActivity extends Activity implements SurfaceHolder.Callback, Cam.Events, Engine.Listener {
    private static final int LIVE = 0, STACK = 1, DARK = 2;
    private static final int[] INTERVALS = { 0, 5, 10, 20, 30, 60 }, REPLAYS = { 10, 20, 50, 100, 200 };
    private static final int MAX_PENDING = 3, MIN_FREE_MB = 100;

    // menu rows
    private static final int M_START = 0, M_STRETCH = 1, M_BLACK = 2, M_SAT = 3, M_RED = 4, M_BLUE = 5, M_BG = 6, M_NR = 7, M_CLIP = 8,
            M_FAST = 9, M_LIGHT = 10, M_AREA = 11, M_FORMAT = 12, M_SILENT = 13, M_INTERVAL = 14, M_NIGHT = 15, M_DEPTH = 16, M_DARK = 17, M_SAVE = 18, M_REPLAY = 19, M_LANGUAGE = 20, M_EXIT = 21, M_COUNT = 22;

    private final Handler h = new Handler();
    private Engine engine;
    private Cam cam;
    private Osd osd;
    private SurfaceHolder holder;
    private SharedPreferences prefs;
    private int state = LIVE;
    private boolean surface, menuOpen, resumed;

    private final int[] view = { 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 1 };      // Native.P_*
    private boolean clip, fast, silent, light, rawOnly;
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
        Card.log("---- AlphaLiveStack 0.5, heap " + (Runtime.getRuntime().maxMemory() >> 10) + " KB, api " + android.os.Build.VERSION.SDK);
        Card.updateFree();
        Diag.report(bad);
        Text.load(getAssets());
        prefs = getPreferences(MODE_PRIVATE);
        String[] keys = { "stretch", "black", "sat", "red", "blue", "bg", "nr" };
        for (int i = 0; i < keys.length; i++) view[i] = prefs.getInt(keys[i], view[i]);
        view[Native.P_NIGHT] = prefs.getInt("night", 0);
        clip = prefs.getBoolean("clip", true);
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
        engine.setOptions(fast, clip);
        engine.render(view);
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
        if (cam.open()) { cam.configure(silent, rawOnly); if (area > 0) cam.setArea(area); } else { cam = null; message(Text.get("msg.nocamera")); }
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
        if (state == DARK) state = LIVE;
        if (everStacked) { engine.save(true); everStacked = false; }
        holder.removeCallback(this);
        if (cam != null) { cam.close(); cam = null; }
        h.removeCallbacksAndMessages(null);
        if (high) highDepth(false);
        powerOff(true);
        SharedPreferences.Editor e = prefs.edit();
        String[] keys = { "stretch", "black", "sat", "red", "blue", "bg", "nr" };
        for (int i = 0; i < keys.length; i++) e.putInt(keys[i], view[i]);
        e.putInt("night", view[Native.P_NIGHT]).putBoolean("clip", clip).putBoolean("fast", fast).putBoolean("silent", silent)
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

    public void surfaceCreated(SurfaceHolder s) { surface = true; if (cam != null) cam.startPreview(s); }
    public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) {}
    public void surfaceDestroyed(SurfaceHolder s) { surface = false; }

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
        engine.begin(cam == null ? 0 : cam.exposureMs(), cam == null ? 0 : cam.iso());
        info = new int[Native.I_COUNT];
        lastResult = 0;
        stackedMs = 0;
        everStacked = false;
        view[Native.P_ZOOM] = 0;
        view[Native.P_PANX] = view[Native.P_PANY] = 512;
        state = STACK;
        synchronized (engine.bitmap) { engine.bitmap.eraseColor(0xff000000); }
        engine.render(view);
        highDepth(view[Native.P_DEPTH4] == 0);
    }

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
    public void onFrame(int result, int[] in, int ms) {
        if (state != STACK) return;
        if (result == Native.OK && in[Native.I_FRAMES] > info[Native.I_FRAMES]) stackedMs += cam == null ? 0 : cam.exposureMs();
        info = in;
        lastResult = result;
        lastMs = ms;
        if (in[Native.I_FRAMES] > 0) everStacked = true;
        if (result == Native.E_MEM) { stopShooting(); message(Text.get("msg.nomemory")); }
        refresh();
    }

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
        osd.showPicture = state == STACK;
        osd.quality = 0;
        if (state == LIVE) {
            long mb = Card.freeMb();
            osd.top = Text.get("live.title") + "   " + exp + (cam == null ? "" : "   " + cam.magnifierText());
            osd.bottom = battery + (mb < 0 ? "" : "  " + Text.get("live.left", mb / (rawOnly ? 13 : 20)));
            osd.hint = Text.get("live.hint");
            osd.centre = "";
        } else if (state == DARK) {
            osd.top = Text.get("dark.title") + "   " + exp;
            if (osd.centre.length() == 0) osd.centre = Text.get("dark.count", 0, Engine.DARK_SHOTS);
            osd.bottom = battery;
            osd.hint = Text.get("dark.hint");
        } else {
            int n = info[Native.I_FRAMES];
            osd.top = Text.get(shooting ? "stack.shooting" : engine.pending() > 0 ? "stack.processing" : "stack.stopped") + " " + Text.get("stack.frames", n) + "  " + (stackedMs > 0 ? Names.time(stackedMs / 1000) + "  " : "") + exp
                    + (info[Native.I_DARK] != 0 ? "  D" : "") + (info[Native.I_REJECTED] > 0 ? "  " + Text.get("stack.rejected", info[Native.I_REJECTED]) : "") + "  " + battery;
            osd.centre = n == 0 ? (lastResult > 0 ? "" : Text.get("stack.waiting")) : "";
            if (lastResult == Native.R_STARS) { osd.bottom = Text.get("stack.fewstars", info[Native.I_STARS]); osd.quality = 2; }
            else if (lastResult == Native.R_MATCH) { osd.bottom = Text.get("stack.nomatch"); osd.quality = 2; }
            else if (lastResult == Native.R_CLOUD) { osd.bottom = Text.get("stack.cloud"); osd.quality = 2; }
            else if (lastResult < 0) { osd.bottom = Text.get("stack.readerror", lastResult); osd.quality = 2; }
            else if (n > 0) {
                osd.bottom = Text.get("stack.status", info[Native.I_STARS], info[Native.I_FWHM10] / 10f, info[Native.I_DX10] / 10, info[Native.I_DY10] / 10,
                        Math.round(info[Native.I_ROT] / 10f) / 100f, Math.round(lastMs / 100f) / 10f);
                osd.quality = 1;
            } else osd.bottom = "";
            osd.hint = (info[Native.I_RAWW] > 0 && info[Native.I_RAWW] < 3400 ? "APS-C  " : "") + (view[Native.P_ZOOM] == 0 ? "" : Text.get("zoom." + view[Native.P_ZOOM]));
        }
        osd.menu = menuOpen ? menuRows() : null;
        osd.invalidate();
    }

    private Osd.Row row(String n, String v) { return new Osd.Row(n, v); }
    private static String onOff(boolean b) { return Text.get(b ? "on" : "off"); }

    private Osd.Row[] menuRows() {
        Osd.Row[] r = new Osd.Row[M_COUNT];
        r[M_START] = row(Text.get("menu.stack"), Text.get(shooting ? "menu.stop" : state == STACK ? "menu.resume" : "menu.start"));
        r[M_STRETCH] = row(Text.get("menu.stretch"), "" + view[Native.P_STRETCH]);
        r[M_BLACK] = row(Text.get("menu.black"), "" + view[Native.P_BLACK]);
        r[M_SAT] = row(Text.get("menu.saturation"), "" + view[Native.P_SAT]);
        r[M_RED] = row(Text.get("menu.red"), view[Native.P_RGAIN] + "%");
        r[M_BLUE] = row(Text.get("menu.blue"), view[Native.P_BGAIN] + "%");
        r[M_BG] = row(Text.get("menu.background"), view[Native.P_BG] == 0 ? onOff(false) : Text.get("menu.background." + view[Native.P_BG]));
        r[M_NR] = row(Text.get("menu.noise"), "" + view[Native.P_NR]);
        r[M_CLIP] = row(Text.get("menu.clip"), onOff(clip));
        r[M_FAST] = row(Text.get("menu.read"), Text.get(fast ? "menu.read.fast" : "menu.read.best"));
        r[M_LIGHT] = row(Text.get("menu.resolution"), Text.get(light ? "menu.resolution.half" : "menu.resolution.full"));
        r[M_AREA] = row(Text.get("menu.area"), Text.get("menu.area." + (cam != null && !cam.hasAreas() ? "none" : "" + area)));
        r[M_FORMAT] = row(Text.get("menu.format"), rawOnly ? Text.get("menu.format.raw") : "RAW+JPEG");
        r[M_SILENT] = row(Text.get("menu.silent"), cam != null && !cam.canBeSilent() ? Text.get("menu.silent.none") : onOff(silent));
        r[M_INTERVAL] = row(Text.get("menu.interval"), interval == 0 ? Text.get("menu.interval.0") : Text.get("menu.interval.s", INTERVALS[interval]));
        r[M_NIGHT] = row(Text.get("menu.night"), onOff(view[Native.P_NIGHT] != 0));
        r[M_DEPTH] = row(Text.get("menu.depth"), onOff(view[Native.P_DEPTH4] == 0));
        r[M_DARK] = row(Text.get("menu.dark", Engine.DARK_SHOTS), Text.get("run"));
        r[M_SAVE] = row(Text.get("menu.save"), Text.get("run"));
        r[M_REPLAY] = row(Text.get("menu.replay"), Text.get("menu.replay.n", REPLAYS[replay]));
        r[M_LANGUAGE] = row("言語 / Language", Text.chosenName());
        r[M_EXIT] = row(Text.get("menu.exit"), Text.get("run"));
        return r;
    }

    private static int step(int v, int d, int lo, int hi) { return Math.max(lo, Math.min(hi, v + d)); }

    private void menuChange(int d) {
        int i = osd.menuAt;
        switch (i) {
            case M_STRETCH: case M_BLACK: case M_SAT: view[i - M_STRETCH] = step(view[i - M_STRETCH], d, 0, 10); break;
            case M_RED: view[Native.P_RGAIN] = step(view[Native.P_RGAIN], d * 5, 30, 250); break;
            case M_BLUE: view[Native.P_BGAIN] = step(view[Native.P_BGAIN], d * 5, 30, 250); break;
            case M_BG: view[Native.P_BG] = step(view[Native.P_BG], d, 0, 2); break;
            case M_NR: view[Native.P_NR] = step(view[Native.P_NR], d, 0, 3); break;
            case M_CLIP: clip = !clip; engine.setOptions(fast, clip); refresh(); return;
            case M_FAST: fast = !fast; engine.setOptions(fast, clip); refresh(); return;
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
        switch (osd.menuAt) {
            case M_START: menuOpen = false; if (shooting && state == STACK) stopShooting(); else if (state != DARK) startStack(); break;
            case M_DARK: menuOpen = false; startDark(); break;
            case M_SAVE: menuOpen = false; engine.save(false); break;
            case M_REPLAY:
                menuOpen = false;
                stopShooting();
                if (everStacked) engine.save(true);
                newStack();
                engine.replay(REPLAYS[replay], 0, 0);
                break;
            case M_EXIT: finish(); return;
            default: menuChange(1); return;
        }
        refresh();
    }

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
                else if (state == LIVE) { if (cam != null) cam.cycleMagnifier(); refresh(); }
                else if (state == STACK) { view[Native.P_ZOOM] = (view[Native.P_ZOOM] + 1) % 3; view[Native.P_PANX] = view[Native.P_PANY] = 512; display(); }
                return true;
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1:
                if (state != DARK) { menuOpen = !menuOpen; refresh(); }
                return true;
            case ScalarInput.ISV_KEY_S2:
                Card.log("key shutter");
                if (menuOpen) menuOpen = false;
                if (state == STACK && shooting) stopShooting(); else if (state != DARK) startStack();
                refresh();
                return true;
            case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2: Card.log("key trash"); back(); return true;
            case ScalarInput.ISV_KEY_FN: osd.showText = !osd.showText; osd.invalidate(); return true;
            case ScalarInput.ISV_KEY_PLAY: case ScalarInput.ISV_KEY_CUSTOM1: if (state == STACK) engine.save(false); return true;
            default: Card.log("key " + scan); return false;
        }
    }

    /** trash: one step back - menu, shooting, stack, app */
    private void back() {
        if (menuOpen) menuOpen = false;
        else if (state == DARK) { stopShooting(); engine.cancel(); state = LIVE; message(Text.get("msg.darkcancelled")); }
        else if (state == STACK && (shooting || engine.pending() > 0)) { stopShooting(); engine.cancel(); }
        else if (state == STACK) {
            if (everStacked) { engine.save(true); everStacked = false; }
            state = LIVE;
            highDepth(false);
            if (cam != null) cam.startPreview(null);
        } else { finish(); return; }
        refresh();
    }

    private void arrow(int dx, int dy) {
        if (menuOpen) {
            if (dy != 0) { osd.menuAt = (osd.menuAt + dy + M_COUNT) % M_COUNT; refresh(); } else menuChange(dx);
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
        if (menuOpen) { if (which == 2) { osd.menuAt = (osd.menuAt + d + M_COUNT) % M_COUNT; refresh(); } else menuChange(d); return; }
        if (state == LIVE) { if (cam != null) { if (which == 0) cam.stepShutter(d); else cam.stepIso(d); } }
        else if (state == STACK) {
            int k = which == 0 ? Native.P_STRETCH : which == 1 ? Native.P_BLACK : Native.P_SAT;
            view[k] = step(view[k], d, 0, 10);
            display();
        }
    }
}
