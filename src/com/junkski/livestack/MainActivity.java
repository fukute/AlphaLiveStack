package com.junkski.livestack;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;

import com.sony.scalar.sysutil.ScalarInput;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Screens, keys and the shooting loop. */
public class MainActivity extends Activity implements SurfaceHolder.Callback, Cam.Events, Engine.Listener, Screen.Listener, Pictures.Listener, Raws.Listener, Wifi.Listener, Web.Source, Indi.Body {
    /** what is on the screen: the live view to aim and focus, a stack, darks being taken, saved pictures */
    private static final int LIVE = 0, STACK = 1, DARK = 2, BROWSE = 3, PICK = 4;
    /** what the shutter button starts: a stack of shots, of RAWs already on the card, of the live view itself; a film of shots or RAWs; the camera for a computer */
    private static final int SHOTS = 0, STORAGE = 1, VIEW = 2, LAPSE = 3, REMOTE = 4, MODES = 5;
    /** for a film: seconds from one shot to the next, how many (0: until stopped), pictures a second */
    private static final int[] EVERY = { 0, 2, 3, 5, 10, 15, 20, 30, 60, 120, 300, 600 }, SHOTS_OF = { 0, 10, 30, 60, 100, 150, 200, 300, 500, 1000 }, FPS = { 5, 10, 15, 24, 30 }, BINS = { 8, 4, 2 };
    private static final int[] PAUSES = { -1, 0, 5, 10, 20, 30, 60 }, REPLAYS = { 10, 20, 50, 100, 200 };
    /** the numbers of these lists are what left and right go through; any other can be entered digit by digit */
    private static int along(int[] list, int v, int d) {
        if (d > 0) { for (int n : list) if (n > v) return n; return v; }
        for (int i = list.length - 1; i >= 0; i--) if (list[i] < v) return list[i];
        return v;
    }
    /** up to 0.15 places in the lists were kept, not the numbers */
    private static int listed(int[] list, int i) { return list[Math.max(0, Math.min(list.length - 1, i))]; }
    private static final int MAX_PENDING = 3, MIN_FREE_MB = 100;

    // menu rows; the first line is the main page
    static final int M_MODE = 0, M_START = 1, M_END = 2, M_SHOOT = 3, M_REPLAY = 4, M_PICTURE = 5, M_LEVELS = 6, M_SAVE = 7, M_BROWSE = 8, M_SETUP = 9, M_EXIT = 10, M_WIFI = 11, M_ANEW = 12, M_FOCUS = 13, M_FIRST = 14, M_SOURCE = 15, M_EVERY = 16, M_SHOTS = 17, M_KIND = 18, M_FPS = 19,
            M_SHUTTER = 20, M_ISO = 21, M_APERTURE = 22, M_INTERVAL = 23, M_AREA = 24, M_FORMAT = 25, M_SILENT = 26, M_WIDTH = 27, M_SLOW = 28, M_DARK = 29, M_KEEP = 30, M_WB = 31, M_KELVIN = 32, M_FLAT = 33,
            M_STRETCH = 40, M_BLACK = 41, M_SAT = 42, M_RED = 43, M_BLUE = 44, M_BG = 45, M_NR = 46, M_CLIP = 47, M_ALIGN = 48, M_FAST = 49, M_EVEN = 50, M_HOLD = 51, M_DEFAULTS = 53, M_COLOUR = 52,
            M_NIGHT = 60, M_SCREEN = 62, M_LANGUAGE = 63, M_KEY = 64, M_LIT = 65, M_CORES = 66,
            M_WEB = 80, M_NET = 81, M_GUIDE = 82, M_SIZE = 90, M_VERSION = 69,
            M_SETS = 91, M_SETNEW = 100, M_SET = 101, M_LOAD = 200, M_RENEW = 201, M_RENAME = 202, M_REMOVE = 203, M_TELL = 204,
            SLIDER = 300;      // the kept settings: M_SET and up, one each, and the page of one
    /** a row whose value is not changed by going left and right */
    static boolean onlyTells(int id) { return id >= M_SET || id == M_VERSION; }
    /** the page that is open: the row that leads to it, or -1 for the main one */
    private int page = -1;

    private final Handler h = new Handler();
    private Engine engine;
    private Cam cam;
    private Osd osd;
    private SurfaceHolder holder;
    private SharedPreferences prefs;
    private Screen screen;
    private Pictures pictures;
    private Wifi wifi;
    private Web web;
    private boolean ownNetwork = true, guide;                // guide: how to connect is on the screen
    private volatile String webTitle = "", webStatus = "";
    private int state = LIVE, before, mode = SHOTS;      // before: the state to go back to from the saved pictures
    private boolean surface, menuOpen, resumed;

    private static final int[] DEFAULTS = { 6, 5, 4, 100, 100, 2, 0, 0, 512, 512, 0, 1, 0, 0, 50, 100, 0, 1, 2 };
    private final int[] view = DEFAULTS.clone();      // Native.P_*
    private static final String[] VIEW_KEYS = { "stretch", "black", "sat", "red", "blue", "bg", "nr", null, null, null, "night", null, "gain", "low", "mid", "high", null, "hold", "colour" };
    private int align;                                       // Engine.ALIGN_*
    private boolean clip, fast, silent, rawOnly, wide, slow;
    private int bin = 4, liveBin = 1;                        // pixels both ways that become one: of the sensor, of the live view
    private boolean fromCard;                                // a film of pictures that are there already
    private int every = 10, shotsOf, kind = Engine.FILM_CAMERA, fps = 24, taken;      // seconds, shots (0: until stopped), pictures a second; taken: shots for this film
    private boolean through;                                 // the live view itself, while it is being stacked
    private boolean keep = true;                             // a stack goes on after a look at the live view or a stop; otherwise a new one begins
    private Focus focus;                                     // the focus meter, while it is open
    private int replay = 50, area;                           // replay: how many of the newest
    private int even;                                        // Engine.EVEN_*
    private boolean cores = true;                            // work with all the processor has
    private Edit edit;                                       // the setting in hand, or null

    // shooting loop
    private boolean shooting, exposing, everStacked, between;      // between: a shot is over, the next has not begun
    private long earliest;
    private int failures, darkShots, stackedMs;
    private long shotAt;
    private int[] info = new int[Native.I_COUNT];
    private int lastResult, lastMs, rejects;                 // rejects: in a row, because the stars did not match
    private boolean levels;                                  // the histogram and its sliders are on the screen

    // ------------------------------------------------------------------ life cycle
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Card.uiThread();
        Diag.catchExceptions();
        boolean bad = Diag.endedBadly(), shot = bad && Diag.diedShooting(), blame = shot && !Diag.flatBattery();      // blame: what was tried for shooting
        Card.log("---- AlphaLiveStack " + version() + ", heap " + (Runtime.getRuntime().maxMemory() >> 10) + " KB, api " + android.os.Build.VERSION.SDK);
        Card.updateFree();
        int way = bad ? Diag.diedLive() : -1;
        Diag.report(bad);
        Text.load(getAssets());
        prefs = getPreferences(MODE_PRIVATE);
        Live.avoid = version().equals(prefs.getString("measured", "")) ? prefs.getInt("liveavoid", 0) : 0;      // a new version may try again
        if (way >= 0 && way < 4) {
            Live.avoid |= 1 << way;
            prefs.edit().putInt("liveavoid", Live.avoid).commit();
            Card.log("the camera restarted on opening the live view: way " + way + " is not used any more");
        }
        for (int i = 0; i < VIEW_KEYS.length; i++) if (VIEW_KEYS[i] != null) view[i] = prefs.getInt(VIEW_KEYS[i], view[i]);
        clip = prefs.getBoolean("clip", true);
        align = prefs.getInt("alignment", Engine.ALIGN_AUTO) % 3;
        wide = prefs.getBoolean("wide", false);
        slow = prefs.getBoolean("slow", true);
        keep = prefs.getBoolean("keep", true);
        levelsKey = prefs.getInt("levelskey", ScalarInput.ISV_KEY_CUSTOM1);
        mode = prefs.getInt("mode", SHOTS) % MODES;
        fast = prefs.getBoolean("fast", false);
        silent = prefs.getBoolean("silent", true);
        pause = prefs.getInt("wait", listed(PAUSES, prefs.getInt("pause", 0)));
        even = prefs.getInt("even", Engine.EVEN_OFF) % 3;
        cores = prefs.getBoolean("cores", true);
        sets.read(prefs.getString("sets", ""));
        lit = prefs.getBoolean("lit", false);
        if (prefs.getInt("tone", 1) < 2) {                     // the sliders were set for another way to stretch the picture
            view[Native.P_GAIN] = view[Native.P_LOW] = 0;
            view[Native.P_MID] = 50;
            view[Native.P_HIGH] = 100;
        }
        replay = prefs.getInt("newest", listed(REPLAYS, prefs.getInt("replay", 2)));
        area = prefs.getInt("area", 0) % 3;
        Text.choose(prefs.getString("language", Text.AUTO));

        bin = prefs.getInt("bin", prefs.getBoolean("light", false) ? 8 : 4);
        liveBin = prefs.getInt("livebin", 1);
        rawW = prefs.getInt("raww", rawW);
        rawH = prefs.getInt("rawh", rawH);
        for (int i = 0; i < cost.length; i++) cost[i] = prefs.getInt("cost" + i, 0);
        fromCard = prefs.getBoolean("filmfromcard", false);
        every = prefs.getInt("gap", listed(EVERY, prefs.getInt("filmevery", 4)));
        shotsOf = prefs.getInt("many", listed(SHOTS_OF, prefs.getInt("filmshots", 0)));
        kind = prefs.getInt("filmkind", Engine.FILM_CAMERA);
        fps = prefs.getInt("rate", listed(FPS, prefs.getInt("filmfps", 3)));
        rawOnly = prefs.getBoolean("rawonly", false);
        if (blame && lit) {
            lit = false;
            prefs.edit().putBoolean("lit", false).commit();
            Card.log("the camera restarted while shooting: its screen is left alone now");
        }
        if (blame && cores) {                                   // the other processors are there for the camera: it may want them for itself
            cores = false;
            prefs.edit().putBoolean("cores", false).commit();
            Card.log("the camera restarted while shooting: one core from now on");
        } else if (blame && (silent || rawOnly)) {                     // the camera restarted during a shot: the plainest way of shooting next
            silent = rawOnly = false;
            prefs.edit().putBoolean("silent", false).putBoolean("rawonly", false).commit();
            Card.log("the camera restarted while shooting: silent shooting and RAW alone are off now");
        }

        engine = new Engine(this, bin, cores);
        engine.setEven(even);
        engine.setLiveBinning(liveBin);
        engine.setOptions(fast, clip, align);
        engine.render(view);
        if (!version().equals(prefs.getString("measured", ""))) { engine.measure(); prefs.edit().putString("measured", version()).commit(); }
        pictures = new Pictures(this);
        raws = new Raws(this);
        wifi = new Wifi(this, this);
        ownNetwork = prefs.getBoolean("ownnetwork", true);
        FrameLayout f = new FrameLayout(this);
        SurfaceView s = new SurfaceView(this);
        holder = s.getHolder();
        holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        f.addView(s);
        osd = new Osd(this, engine);
        osd.channel = prefs.getInt("histogram", 0) % CHANNELS;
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
        if (cam.open()) { cam.configure(silent, rawOnly); if (area > 0) cam.setArea(area); slowLive(); if (prefs.getString("wb", "").length() > 0) cam.setWb(prefs.getString("wb", ""), prefs.getInt("kelvin", 5500)); } else { cam = null; message(Text.get("msg.nocamera")); }
        screen = new Screen();
        screen.open(this);
        onScreen();
        holder.addCallback(this);
        if (surface && cam != null) cam.startPreview(holder);
        h.post(tick);
        refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        boolean cut = shooting && !isFinishing();
        String when = (exposing ? "exposing for " : between ? "not stored yet, after " : "between shots, after ") + (SystemClock.uptimeMillis() - shotAt) + " ms, battery " + level + "%";
        stopShooting();
        engine.endFilm();
        setThrough(false);
        endFocus();
        wifiOff();
        if (state == BROWSE) closePictures();
        if (state == PICK) closeRaws();
        typing = null;
        edit = null;
        goal = null;
        if (flat && cam != null && free()) cam.setIso(flatBack.number("iso", 200));
        flat = false;
        keyLog();
        if (state == DARK) state = LIVE;
        engine.awaitLiveClosed();
        if (everStacked) { engine.save(true); everStacked = false; }
        holder.removeCallback(this);
        SharedPreferences.Editor e = prefs.edit();
        if (cam != null) { e.putString("wb", cam.wb() == null ? "" : cam.wb()).putInt("kelvin", cam.kelvin()); cam.close(); cam = null; }
        h.removeCallbacksAndMessages(null);
        if (screen != null) { screen.close(); screen = null; }
        powerOff(true);
        for (int i = 0; i < VIEW_KEYS.length; i++) if (VIEW_KEYS[i] != null) e.putInt(VIEW_KEYS[i], view[i]);
        for (int i = 0; i < cost.length; i++) e.putInt("cost" + i, cost[i]);
        e.putInt("raww", rawW).putInt("rawh", rawH).putBoolean("clip", clip).putBoolean("ownnetwork", ownNetwork).putInt("alignment", align).putBoolean("wide", wide).putBoolean("slow", slow).putBoolean("keep", keep).putInt("levelskey", levelsKey).putInt("histogram", osd.channel).putInt("mode", mode).putBoolean("fast", fast).putBoolean("silent", silent)
                .putInt("wait", pause).putInt("even", even).putBoolean("cores", cores).putInt("liveavoid", Live.avoid).putBoolean("lit", lit).putInt("tone", 2).putInt("newest", replay).putInt("area", area).putString("language", Text.chosen()).putInt("bin", bin).putInt("livebin", liveBin).putBoolean("filmfromcard", fromCard).putInt("gap", every).putInt("many", shotsOf).putInt("filmkind", kind).putInt("rate", fps).putBoolean("rawonly", rawOnly).commit();
        if (cut) Diag.interrupted(when);
        Card.logNow(Diag.CLOSED);
    }

    @Override protected void onDestroy() { engine.quit(); super.onDestroy(); }

    private void powerOff(boolean normal) {
        Intent i = new Intent("com.android.server.DAConnectionManagerService.apo");
        i.putExtra("apo_info", normal ? "APO/NORMAL" : "APO/NO");
        sendBroadcast(i);
    }

    /** Screen.Listener: another screen, or the television came or went; any thread */
    public void onScreen() { h.post(new Runnable() { public void run() {
        if (screen == null) return;
        osd.aspect = screen.aspect();
        screen.log(osd.getWidth(), osd.getHeight());
        refresh();
    } }); }

    private boolean files() { return mode == STORAGE || mode == LAPSE && fromCard; }

    /** the live view is exposed long only for its own mode */
    private void slowLive() { if (cam != null) cam.setSlowLive(mode == VIEW && slow); }

    // ---- orders to the camera wait until it has exposed and written its last shot
    private boolean preview, tune;
    private boolean free() { return cam == null || !exposing && !between && !cam.busy(); }
    private void showLive() { preview = true; settle.run(); }
    private void tune() { tune = true; settle.run(); }

    private final Runnable settle = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (cam == null || !resumed) { preview = tune = false; return; }
        if (engine.liveOn()) preview = false;
        if (!preview && !tune && !stepsLeft()) return;
        if (!free() || engine.liveOpen() && !engine.liveOn()) { h.postDelayed(this, 100); return; }
        settleNow();
        refresh();
    } };

    private void settleNow() {
        if (preview) { preview = false; if (surface) cam.startPreview(null); }
        if (tune) { tune = false; cam.setSilent(silent); cam.setRawOnly(rawOnly); cam.setArea(area); slowLive(); }
        applySteps();
    }

    /** opens the live view for the stack or the focus meter as soon as the camera is free for it */
    private final Runnable liveSoon = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (cam == null || !resumed || !(focus != null && state == LIVE || state == STACK && mode == VIEW && shooting)) return;
        if (!free()) { h.postDelayed(this, 100); return; }
        if (engine.liveOpen()) preview = false;
        settleNow();
        if (focus == null) cam.magnifierOff();
        if (focus != null) engine.startFocus(cam, wide ? 1024 : 640, cam.exposureMs());
        else engine.startLive(cam, wide ? 1024 : 640, cam.exposureMs());
    } };

    public void surfaceCreated(SurfaceHolder s) { surface = true; if (cam != null) cam.startPreview(s); }
    public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) {}
    public void surfaceDestroyed(SurfaceHolder s) { surface = false; }

    // ------------------------------------------------------------------ starting and stopping
    /** the shutter button and the menu's first command */
    private void startOrStop() {
        if (state == DARK || state == BROWSE || state == PICK) return;
        if (goal != null) { startThen = !startThen; return; }      // as soon as the camera has the settings
        endFocus();
        setThrough(false);
        if (mode == REMOTE) { if (state == STACK) endStack(); else startRemote(); }
        else if (busy()) { stopShooting(); if (files()) engine.cancel(); engine.endFilm(); }
        else if (files()) startReplay();
        else if (mode == VIEW) startView();
        else startStack();
        refresh();
    }

    /** saves the stack and goes back to the standby screen */
    private void endStack() {
        stopShooting();
        engine.cancel();
        engine.endFilm();
        endRemote();
        if (everStacked) { engine.save(true); everStacked = false; }
        state = LIVE;
        levels = false;
        setThrough(false);
        showLive();
    }

    // ---- shutter speed, ISO and aperture, also while a stack is growing: that begins anew with the new setting
    static final int SHUTTER = 0, ISO = 1, APERTURE = 2, WB = 3, KELVIN = 4, STEPS = 5;
    private final int[] steps = new int[STEPS];
    private boolean adjusting;
    private String begun = "";                               // the settings this stack began with

    private void changeExposure(int which, int d) {
        if (cam == null || goal != null) return;
        steps[which] += d;
        if (focus != null) focus.forget();                     // another brightness, another measure
        if (free()) applySteps(); else { h.removeCallbacks(settle); h.postDelayed(settle, 100); }
        boolean colour = which == WB || which == KELVIN;       // the stack of a RAW is before the white balance, that of the live view after it
        if (state == STACK && shooting && (mode == VIEW || mode == SHOTS && !colour)) {
            adjusting = true;
            h.removeCallbacks(adjusted);
            h.postDelayed(adjusted, 1500);
        }
        refresh();
    }

    private void applySteps() {
        if (steps[KELVIN] != 0) { cam.stepKelvin(steps[KELVIN]); steps[KELVIN] = 0; }      // as many at once as there are
        for (int k = 0; k < STEPS; k++) for (; steps[k] != 0; steps[k] -= Integer.signum(steps[k])) {
            int d = Integer.signum(steps[k]);
            if (k == SHUTTER) cam.stepShutter(d); else if (k == ISO) cam.stepIso(d); else if (k == APERTURE) cam.stepAperture(d); else cam.stepWb(d);
        }
    }
    private boolean stepsLeft() { for (int s : steps) if (s != 0) return true; return false; }
    /** what a stack must have in common */
    private String settings() { return cam == null ? "" : mode == VIEW ? cam.liveSettings() : cam.settings(); }

    private final Runnable adjusted = new Runnable() { public void run() {
        if (!adjusting) return;
        if (cam == null || state != STACK || !shooting) { adjusting = false; return; }
        if (!free()) { h.postDelayed(this, 100); return; }
        if (stepsLeft()) { applySteps(); h.postDelayed(this, 300); return; }      // the camera tells its new shutter speed a little later
        adjusting = false;
        if (settings().equals(begun)) { if (mode == SHOTS) h.post(next); } else anew();
        refresh();
    } };

    /** the same again with an empty stack, because the camera's settings are others now */
    private void anew() {
        if (!exposureOk()) { stopShooting(); return; }
        if (everStacked && stackedMs >= 60000) engine.save(true);
        int zoom = view[Native.P_ZOOM], x = view[Native.P_PANX], y = view[Native.P_PANY];
        boolean t = through;
        newStack();
        view[Native.P_ZOOM] = zoom;
        view[Native.P_PANX] = x;
        view[Native.P_PANY] = y;
        setThrough(t);
        engine.render(view);
        if (mode != LAPSE) message(Text.get("msg.anew"));
        if (mode == VIEW) liveSoon.run(); else shootSoon.run();
    }

    /** the user wants to begin again */
    private void startAnew() {
        if (state != STACK || mode != SHOTS && mode != VIEW || cam == null) return;
        begun = "";
        if (!shooting) { startOrStop(); return; }
        adjusting = true;
        h.removeCallbacks(adjusted);
        h.post(adjusted);
    }

    private boolean busy() { return state == STACK && (shooting || mode == REMOTE || files() && engine.pending() > 0); }

    private void startReplay() {
        if (everStacked) engine.save(true);
        newStack();
        engine.replay(firstRaw, firstRaw == null ? replay : rawCount);
    }

    /** the live view, stacked as it comes; no shots are taken */
    private void startView() {
        if (cam == null) { message(Text.get("msg.camera")); return; }
        if (state != STACK) {
            if (!exposureOk()) return;
            newStack();
        } else if (!keep || !settings().equals(begun)) { shooting = true; anew(); return; }
        shooting = true;
        liveSoon.run();
    }

    public void onNoLive() {
        shooting = false;
        setThrough(false);
        endFocus();
        message(Text.get("msg.nolive"));
        if (state == STACK && info[Native.I_FRAMES] == 0) { state = LIVE; levels = false; showLive(); }
        refresh();
    }

    // ------------------------------------------------------------------ shooting loop
    private void startStack() {
        if (cam == null) { message(Text.get("msg.camera")); return; }
        if (state == STACK) {                                  // carry on with the same stack
            if (!shooting) { shooting = true; failures = 0; if (mode == SHOTS && keep && settings().equals(begun)) shootSoon.run(); else anew(); }
            refresh();
            return;
        }
        if (!exposureOk()) return;
        newStack();
        shooting = true;
        failures = 0;
        shootSoon.run();
        refresh();
    }

    private void newStack() {
        boolean shots = cam != null && !files();               // files tell their exposure themselves
        engine.setFilm(fps);
        engine.begin(shots ? cam.exposureMs() : 0, shots ? cam.iso() : 0, mode == VIEW, mode == LAPSE ? kind : mode == REMOTE ? Engine.SENDING : Engine.STACKING);
        taken = 0;
        earliest = 0;
        unseen = true;
        begun = settings();
        info = new int[Native.I_COUNT];
        lastResult = rejects = 0;
        stackedMs = 0;
        everStacked = false;
        setThrough(false);
        view[Native.P_ZOOM] = 0;
        view[Native.P_PANX] = view[Native.P_PANY] = 512;
        state = STACK;
        synchronized (engine.bitmap) { engine.bitmap.eraseColor(0xff000000); }
        engine.render(view);
    }

    private void setThrough(boolean on) { through = on; engine.setHidden(on); }

    /** between the stack and the live view it is made of */
    private void lookThrough(boolean on) {
        if (on && !keep) { stopShooting(); showLive(); }          // the stack is over; nothing of where the camera points now gets into it
        setThrough(on);
        if (!on && !shooting) { shooting = true; anew(); }
    }

    // ------------------------------------------------------------------ the focus meter
    private void startFocus() {
        if (state != LIVE || cam == null) return;
        closeMenu();
        if (focus == null) { focus = new Focus(); liveSoon.run(); }
        refresh();
    }

    private void endFocus() {
        if (focus == null) return;
        focus = null;
        if (osd.spot != null) { osd.spot.recycle(); osd.spot = null; }
        engine.stopLive();
        showLive();
    }

    public void onFocus(int[] found, Bitmap spot) {
        if (focus == null) { spot.recycle(); return; }
        focus.add(found);
        if (osd.spot != null) osd.spot.recycle();
        osd.spot = spot;
        refresh();
    }

    private boolean exposureOk() {
        if (cam.bulb()) { message(Text.get("msg.bulb")); return false; }
        if (cam.iso() == 0) { message(Text.get("msg.iso")); return false; }
        return true;
    }

    private void startDark() {
        if (cam == null || !exposureOk()) return;
        endFocus();
        stopShooting();
        if (everStacked) { engine.save(true); everStacked = false; }
        engine.beginDark();
        state = DARK;
        osd.centre = "";
        darkShots = 0;
        shooting = true;
        failures = 0;
        shootSoon.run();
        refresh();
    }

    // ---- a flat: the same with something evenly bright before the lens, at an exposure the app looks for
    private boolean flat;
    private int flatTries;
    private static final int FLAT_MOST = 4000;               // ms: what needs longer is too dark
    private static int thirds(double times) { return (int) Math.round(3 * Math.log(times) / Math.log(2)); }
    private Sets.One flatBack;                               // the exposure there was before

    private void startFlat() {
        if (cam == null || !exposureOk()) return;
        endFocus();
        stopShooting();
        if (everStacked) { engine.save(true); everStacked = false; }
        flatBack = new Sets.One(null).put("shutter", cam.speed()).put("iso", cam.iso());
        engine.beginFlat();
        state = DARK;
        flat = shooting = true;
        flatTries = failures = 0;
        osd.centre = Text.get("flat.count", 0, Engine.FLAT_SHOTS);
        flatBegin.run();
        refresh();
    }

    private final Runnable flatBegin = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (!flat || cam == null) return;
        if (!free()) { h.postDelayed(this, 100); return; }
        int least = 0;
        for (int v : cam.isos()) if (v >= 200 && (least == 0 || v < least)) least = v;      // little noise; a flat is good for every ISO
        if (least > 0) cam.setIso(least);
        if (cam.exposureMs() > 40) cam.lengthen(thirds(33.0 / cam.exposureMs()));      // from there the brightness tells in one step where to go
        flatAim.run();
    } }, flatAim = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (!flat || cam == null) return;
        if (!free() || !cam.speedSettled()) { h.postDelayed(this, 50); return; }
        if (flatTries == 0) shootSoon.run(); else h.post(next);
    } };

    public void onFlat(int level, boolean good, int done, int result) {
        if (state != DARK || !flat) return;
        h.removeCallbacks(next);
        if (done >= Engine.FLAT_SHOTS) {
            if (result == Native.OK) { even = Engine.EVEN_FLAT; engine.setEven(even); }
            message(Text.get(result == Native.OK ? "msg.flat.saved" : "msg.flat.bad"));
            darkOver();
        } else if (good) {
            osd.centre = Text.get("flat.count", done, Engine.FLAT_SHOTS);
            h.postDelayed(next, 50);
        } else if (++flatTries > 7 || cam == null || level < Engine.FLAT_LOW && cam.exposureMs() >= FLAT_MOST) {
            engine.cancel();
            message(Text.get(level < Engine.FLAT_LOW ? "msg.flat.dim" : "msg.flat.bright"));
            darkOver();
        } else {
            osd.centre = Text.get("flat.aim", level / 10);
            cam.lengthen(level >= 990 ? -7 : Math.min(level < 5 ? 9 : thirds((double) Engine.FLAT_AIM / level), Math.max(1, thirds((double) FLAT_MOST / cam.exposureMs()))));
            flatAim.run();
        }
        refresh();
    }

    /** darks or a flat: done, called off or failed */
    private void darkOver() {
        shooting = false;
        state = LIVE;
        if (!flat) return;
        flat = false;
        aimAt(flatBack);                                       // the exposure there was before
    }

    private void stopShooting() {
        shooting = adjusting = false;
        engine.stopLive();
        h.removeCallbacks(next);
        h.removeCallbacks(watchdog);
        between = false;
        if (exposing) { exposing = false; if (cam != null && cam.exposureMs() >= 2500) cam.cancel(); }      // a short one ends by itself
        h.postDelayed(settle, 100);
    }

    /** The first shot, once the one before a stop is on the card: otherwise that would be taken for the first of these. */
    private final Runnable shootSoon = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (!shooting || cam == null) return;
        if (free()) engine.markNewest(next); else h.postDelayed(this, 100);
    } };

    private final Runnable next = new Runnable() { public void run() { shootNow(); } };

    private void shootNow() {
        h.removeCallbacks(next);
        if (!shooting || exposing || !resumed || cam == null) return;
        between = false;
        if (adjusting) return;                                 // adjusted goes on
        if (cam.busy()) { h.postDelayed(next, 50); return; }   // with the last shot before a stop
        if (tune || preview || stepsLeft()) { settleNow(); h.postDelayed(next, 300); return; }      // the white balance, for one, needs no new stack
        if (resting()) { h.postDelayed(next, 200); return; }
        if (looking()) { h.postDelayed(next, 100); return; }
        if (engine.liveOpen()) { h.postDelayed(next, 200); return; }
        if (engine.pending() >= MAX_PENDING) { h.postDelayed(next, 300); return; }    // the card or the engine is behind
        long free = Card.freeMb();
        if (free >= 0 && free < MIN_FREE_MB) { stopShooting(); message(Text.get("msg.cardfull")); refresh(); return; }
        engine.shooting();
        if (cam.magnified()) { cam.magnifierOff(); h.postDelayed(next, 300); return; }
        Card.logNow("shoot: " + cam.shutterText() + " iso " + cam.iso() + (state == DARK ? flat ? " flat" : " dark" : "") + ", battery " + level + "%");
        if (!cam.shoot()) { failed(); return; }
        exposing = true;
        shotAt = SystemClock.uptimeMillis();
        if (lit && cam.exposureMs() >= 1000) { h.postDelayed(light, 400); h.postDelayed(light, 1500); }
        h.postDelayed(watchdog, cam.exposureMs() + 12000);
        refresh();
    }

    private final Runnable light = new Runnable() { public void run() { if (exposing && screen != null) screen.light(); } };

    /** The camera turns its screen off for each exposure. So no shots while there is something open to work with */
    private boolean resting() { return state == STACK && mode == SHOTS && shooting && !exposing && (levels || menuOpen || typing != null || edit != null); }

    /** and between long exposures there is time to look at the stack: 4 s, and as long again after each key */
    private static final int LOOK_MS = 4000;
    private int pause;                                         // seconds, -1 for this
    private boolean lit, unseen, told;                         // unseen: the first picture of this stack is still to come onto the screen
    private boolean looks() { return mode == SHOTS && pause < 0 && cam != null && cam.exposureMs() >= 1000; }
    private long pauseMs() { return pause >= 0 ? pause * 1000L : looks() ? LOOK_MS : 0; }
    private boolean looking() {
        if (state != STACK || mode != SHOTS || taken == 0) return false;
        long t = SystemClock.uptimeMillis();
        return t < earliest || looks() && unseen && engine.pending() > 0 && t < shotAt + cam.exposureMs() + 20000;
    }

    /** a key was pressed, or the first picture is there */
    private void lookOn() { if (state == STACK && shooting && !exposing && looks() && taken > 0) earliest = Math.max(earliest, SystemClock.uptimeMillis() + LOOK_MS); }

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
            if (state == DARK) { engine.cancel(); darkOver(); }
            if (indi != null) indi.failed("the camera does not shoot");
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
        if (state == DARK && flat) { h.postDelayed(next, 30000); refresh(); return; }      // what comes next, onFlat says
        if (state == DARK && ++darkShots >= Engine.DARK_SHOTS) shooting = false;
        long wait = 100;
        if (state == STACK && mode == SHOTS) { wait = Math.max(wait, pauseMs()); taken++; }
        if (state == STACK && mode == LAPSE) {
            wait = Math.max(wait, shotAt + every * 1000L - SystemClock.uptimeMillis());      // from shot to shot, whatever the exposure
            if (++taken == shotsOf) { shooting = false; engine.endFilm(); }
        }
        if (state == STACK && mode == REMOTE) { shooting = false; if (indi != null) indi.exposing(0); }      // one at a time
        // not before the camera has written this shot: taking the next one earlier made an α7S restart
        earliest = SystemClock.uptimeMillis() + wait;
        between = shooting;                                    // not after the last dark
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

    public void onExposureChanged() { h.post(new Runnable() { public void run() { if (indi != null && cam != null) indi.isoChanged(cam.iso()); refresh(); } }); }

    // ------------------------------------------------------------------ the camera for a computer: INDI
    private Indi indi;
    private int clients;
    private volatile int[] isoList = new int[0];
    private volatile int isoNow;

    private void startRemote() {
        if (cam == null) { message(Text.get("msg.camera")); return; }
        if (cam.iso() == 0) { message(Text.get("msg.iso")); return; }
        List<Integer> l = cam.isos();
        int[] v = new int[l.size()];
        for (int i = 0; i < v.length; i++) v[i] = l.get(i);
        isoList = v;
        isoNow = cam.iso();
        newStack();
        indi = new Indi(this, engine);
        if (!indi.start()) { indi = null; state = LIVE; message(Text.get("wifi.failed")); return; }
        engine.setTaker(indi);
        clients = 0;
        wifiOn();
        if (web == null) { endStack(); message(Text.get("wifi.failed")); }
    }

    private void endRemote() {
        if (indi == null) return;
        h.removeCallbacks(aim);
        engine.setTaker(null);
        indi.stop();
        indi = null;
        wifiOff();
    }

    private float wanted;                                    // the exposure a computer asks for, in seconds
    private int tries, towards;

    /** first the shutter speed, step by step until it is the nearest there is, then the shot */
    private final Runnable aim = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (!shooting || indi == null || cam == null) return;
        if (!free() || !cam.speedSettled()) { h.postDelayed(this, 50); return; }
        int off = cam.thirdsTo(wanted);
        if (off != 0 && tries++ < 8 && !(Math.abs(off) == 1 && towards == -off)) {
            towards = Math.abs(off) == 1 ? off : 0;
            cam.lengthen(off);
            h.postDelayed(this, 50);
            return;
        }
        if (off != 0) Card.log("indi: " + wanted + " s, the camera has " + cam.shutterText());
        shootSoon.run();
        refresh();
    } };

    // Indi.Body, from its threads
    public int[] isos() { return isoList; }
    public int iso() { return isoNow; }
    public void expose(final int ms) { h.post(new Runnable() { public void run() {
        if (indi == null) return;
        if (cam == null || state != STACK || mode != REMOTE || shooting || !resumed) { indi.failed("the camera is busy"); return; }
        long mb = Card.freeMb();
        if (mb >= 0 && mb < MIN_FREE_MB) { indi.failed("the card is full"); message(Text.get("msg.cardfull")); return; }
        wanted = Math.max(ms / 1000f, 1 / 8000f);
        tries = towards = failures = 0;
        shooting = true;
        aim.run();
        refresh();
    } }); }
    public void abort() { h.post(new Runnable() { public void run() { if (indi == null || mode != REMOTE || !shooting && !exposing) return; h.removeCallbacks(aim); stopShooting(); engine.cancel(); refresh(); } }); }
    public void setIso(final int v) { isoNow = v; h.post(new Runnable() { public void run() {
        if (indi == null || cam == null) return;
        if (!free()) { h.postDelayed(this, 100); return; }
        cam.setIso(v);
        refresh();
    } }); }
    public void onClients(final int n, final String from) { h.post(new Runnable() { public void run() {
        if (indi == null) return;
        if (n > clients) { guide = false; message(Text.get("indi.client", from)); }
        clients = n;
        refresh();
    } }); }
    private String version;
    public String version() {
        if (version == null) try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable t) { version = ""; }
        return version;
    }
    public String model() {
        try { return (String) Class.forName("com.sony.scalar.sysutil.ScalarProperties").getMethod("getString", String.class).invoke(null, "model.name"); }
        catch (Throwable t) { return "Sony camera"; }
    }

    // ------------------------------------------------------------------ engine results
    public void onFrame(int result, int[] in, int ms, int totalMs) {
        if (state != STACK && !(state == BROWSE && before == STACK)) return;
        stackedMs = totalMs;
        info = in;
        lastResult = result;
        lastMs = ms;
        rejects = result == Native.R_STARS || result == Native.R_MATCH ? rejects + 1 : 0;
        if (rejects == 5) message(Text.get("msg.nomatch"));
        if (in[Native.I_FRAMES] > 0) everStacked = true;
        if (result == Native.OK && drawn() && mode != VIEW && in[Native.I_W] > 0) {
            rawW = in[Native.I_RAWW];
            rawH = in[Native.I_RAWH];
            int k = place(Math.round(rawW / (float) in[Native.I_W]));
            cost[k] = cost[k] == 0 ? ms : (3 * cost[k] + ms) / 4;
        }
        if (result == Native.E_MEM || (result == Native.E_SIZE && mode == VIEW)) { stopShooting(); message(Text.get("msg.nomemory")); }
        refresh();
    }

    public void onPicture() { if (state == BROWSE) refresh(); }

    public void onImage() {
        if (unseen && info[Native.I_FRAMES] > 0) {
            unseen = false;
            lookOn();
            if (looks() && shooting && !told) { told = true; message(Text.get("msg.dark")); }
        }
        osd.invalidate();
    }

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
            int before = level;
            if (i != null) level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            if (level >= 0 && (before < 0 || level / 5 != before / 5)) Card.log("battery " + level + "%");
            if (level >= 0 && level <= 10 && (before < 0 || before > 10)) message(Text.get("msg.battery"));
            if (level >= 0 && level <= 5 && before > 5 && state == STACK && everStacked) engine.save(true);      // in case this was all
        }
        if (indi != null && exposing && cam != null) indi.exposing((int) Math.max(1, cam.exposureMs() - (SystemClock.uptimeMillis() - shotAt)));
        refresh();
        h.postDelayed(this, 500);
    } };

    private void refresh() {
        String battery = level < 0 ? "" : Text.get("battery", level);
        osd.night = view[Native.P_NIGHT] != 0;
        String exp = cam == null ? "" : cam.shutterText() + "  ISO " + (cam.iso() == 0 ? "AUTO" : "" + cam.iso()) + (cam.hasAperture() ? "  " + cam.apertureText() : "");
        osd.progress = exposing && cam != null && cam.exposureMs() >= 900 ? (SystemClock.uptimeMillis() - shotAt) / (float) cam.exposureMs() : -1;
        // until the first stack is there, and when it is asked for, the live view itself shows
        osd.showPicture = state == STACK && !(mode == VIEW && (through || shooting && info[Native.I_FRAMES] == 0)) && !(mode == REMOTE && (through || info[Native.I_FRAMES] == 0));
        osd.focus = state == LIVE ? focus : null;
        osd.browsing = state == BROWSE || state == PICK;
        osd.photo = state == BROWSE ? pictures.bitmap : state == PICK ? raws.bitmap : null;
        if (state == STACK) osd.zoom = view[Native.P_ZOOM];
        osd.imageW = info[Native.I_W];
        osd.imageH = info[Native.I_H];
        osd.quality = 0;
        if (state == LIVE) {
            long mb = Card.freeMb();
            osd.top = Text.get("mode." + mode) + "   " + (files() ? picked() : setName() + exp + (cam == null ? "" : "   " + cam.magnifierText()));
            osd.bottom = battery + (mb < 0 || mode != SHOTS && (mode != LAPSE || fromCard) ? "" : "  " + Text.get("live.left", mb / (rawOnly ? 13 : 20))) + (mode == LAPSE ? "  " + filmText() : "");
            osd.hint = Text.get(files() ? "live.hint.storage" : "live.hint");
            osd.centre = "";
            if (cam != null && cam.wb() != null && !files()) osd.top += (cam.magnified() ? "  " : "") + "WB " + cam.wbText();
            if (focus != null) {
                osd.top = Text.get("menu.focus") + "   " + exp + "   " + cam.magnifierText();
                osd.bottom = Text.get(focus.stars ? "focus.star" : "focus.scene") + " " + focus.text(focus.now()) + (focus.quality(0) < 0 ? "" : "  " + Math.round(focus.quality(0) * 100) + "%");
                osd.hint = Text.get("focus.hint");
            }
        } else if (state == DARK) {
            osd.top = Text.get(flat ? "flat.title" : "dark.title") + "   " + exp;
            if (osd.centre.length() == 0) osd.centre = Text.get("dark.count", 0, Engine.DARK_SHOTS);
            osd.bottom = battery;
            osd.hint = Text.get("dark.hint");
        } else if (state == PICK) {
            boolean first = raws.from < 0;
            osd.top = raws.name(raws.at) + (raws.shot == null ? "" : "   " + raws.shot.text());
            osd.bottom = raws.count < 1 ? battery : first ? raws.at + 1 + " / " + raws.count : raws.name(raws.from) + " - " + raws.name(raws.at) + "  " + Text.get("stack.frames", raws.at - raws.from + 1);
            osd.centre = raws.count == 0 ? Text.get("msg.noraw") : raws.searching ? Text.get("pick.searching") : "";
            osd.hint = Text.get(first ? "pick.hint.first" : "pick.hint.last", keyName(levelsKey));
        } else if (state == BROWSE) {
            osd.top = pictures.name + (pictures.frames > 0 ? "   " + Text.get("stack.frames", pictures.frames) : "") + (pictures.ms > 0 ? "  " + Names.time(pictures.ms / 1000) : "") + (pictures.iso > 0 ? "  ISO " + pictures.iso : "");
            osd.bottom = pictures.count > 0 ? pictures.at + 1 + " / " + pictures.count : battery;
            osd.centre = pictures.count == 0 ? Text.get("browse.none") : "";
            osd.hint = Text.get("browse.hint");
        } else if (mode == REMOTE) {
            int n = info[Native.I_FRAMES];
            osd.top = "INDI  " + (clients > 0 ? Text.get("indi.clients", clients) : Text.get("indi.waiting")) + "   " + exp + (n > 0 ? "  " + Text.get("stack.frames", n) : "") + "  " + battery;
            osd.centre = "";
            osd.bottom = (wifi.state == Wifi.READY ? wifi.address + "  " + Text.get("indi.port", Indi.PORT) : Text.get("wifi.starting")) + (exposing ? "  " + Text.get("stack.shooting") : engine.pending() > 0 ? "  " + Text.get("indi.sending") : "");
            osd.hint = (n == 0 ? "" : Text.get(through ? "zoom.live.back" : "indi.live") + "  ") + Text.get("stack.hint.busy");
        } else if (mode == LAPSE) {
            int n = info[Native.I_FRAMES];
            osd.top = Text.get(shooting ? "stack.shooting" : engine.pending() > 0 ? "stack.processing" : "stack.stopped") + " " + Text.get("stack.frames", n) + (files() ? " / " + Text.get("stack.frames", n + engine.pending()) : shotsOf > 0 ? " / " + Text.get("stack.frames", shotsOf) : "")
                    + (files() ? "" : "  " + exp) + "  " + battery;
            osd.centre = n == 0 ? Text.get("stack.waiting") : "";
            osd.bottom = Text.get("lapse.length", Math.round(10f * n / fps) / 10f) + "  " + Text.get("menu.kind." + kind);
            if (shooting && !exposing && every > 2) { long left = (earliest - SystemClock.uptimeMillis() + 999) / 1000; if (left > 1) osd.bottom += "  " + Text.get("lapse.next", left); }
            if (lastResult < 0) { osd.bottom = Text.get("stack.readerror", lastResult); osd.quality = 2; }
            osd.hint = Text.get(busy() ? "stack.hint.busy" : "stack.hint.done");
        } else {
            int n = info[Native.I_FRAMES];
            osd.top = Text.get(through && !shooting ? "zoom.live" : shooting ? mode == VIEW ? "stack.stacking" : resting() ? "stack.resting" : "stack.shooting" : engine.pending() > 0 ? "stack.processing" : "stack.stopped") + " " + Text.get("stack.frames", n) + "  " + ahead() + (stackedMs > 0 ? Names.time(stackedMs / 1000) + "  " : "") + (mode == STORAGE ? "" : exp)
                    + (info[Native.I_DARK] != 0 ? "  D" : "") + (info[Native.I_FLAT] == 1 ? "  F" : info[Native.I_FLAT] == 2 ? "  V" : "") + (info[Native.I_REJECTED] > 0 ? "  " + Text.get("stack.rejected", info[Native.I_REJECTED]) : "") + "  " + battery;
            osd.centre = n == 0 ? (lastResult > 0 ? "" : Text.get(mode == VIEW ? "stack.first" : "stack.waiting")) : "";
            if (lastResult == Native.R_STARS) { osd.bottom = Text.get("stack.fewstars", info[Native.I_STARS]); osd.quality = 2; }
            else if (lastResult == Native.R_MATCH) { osd.bottom = Text.get("stack.nomatch"); osd.quality = 2; }
            else if (lastResult == Native.R_CLOUD) { osd.bottom = Text.get("stack.cloud"); osd.quality = 2; }
            else if (lastResult < 0) { osd.bottom = Text.get("stack.readerror", lastResult); osd.quality = 2; }
            else if (n > 0) {
                osd.bottom = Text.get("stack.status", info[Native.I_STARS], info[Native.I_FWHM10] / 10f, info[Native.I_DX10] / 10, info[Native.I_DY10] / 10, Math.round(info[Native.I_ROT] / 10f) / 100f);
                if (info[Native.I_LOOSE] != 0 || align == Engine.ALIGN_NONE) osd.bottom = Text.get("stack.loose");
                if (through) osd.bottom = "";                  // the live view: the stack is not what is looked at
                if (info[Native.I_QUIET10] > 10) osd.bottom += "  " + Text.get("stack.noise", info[Native.I_QUIET10] / 10f);
                osd.quality = 1;
            } else osd.bottom = "";
            // what the keys do now, unless there is a zoom to tell about
            osd.hint = !through && view[Native.P_ZOOM] == 0 ? Text.get(busy() ? "stack.hint.busy" : mode == STORAGE ? "stack.hint.done" : "stack.hint.idle") + "  " + Text.get("stack.hint.levels", keyName(levelsKey)) : (mode != VIEW && info[Native.I_RAWW] > 0 && info[Native.I_RAWW] < 3400 ? "APS-C  " : "") + (through ? Text.get("zoom.live") + "  " + Text.get(shooting ? "zoom.live.back" : "zoom.live.anew") : view[Native.P_ZOOM] == 0 ? "" : Text.get("zoom." + view[Native.P_ZOOM]));
        }
        webTitle = osd.top;
        webStatus = osd.bottom.equals(battery) ? osd.centre : osd.bottom;
        if (osd.focus != null) osd.bottom = battery;           // the numbers are in the panel above already
        if (web != null) osd.top += "  Wi-Fi";
        drawGuide();
        osd.menu = menuOpen ? menuRows() : null;
        osd.entry = state == PICK && edit != null ? "DSC0" + edit.text() : null;
        osd.typing = typing;
        if (edit != null && menuOpen) osd.hint = "";
        if (typing != null) { osd.bottom = ""; osd.hint = Text.get("keys.hint", keyName(levelsKey)); }
        osd.menuTitle = page == M_SETS ? Text.get("menu.sets") : page == M_LOAD ? sets.all.get(setAt).name : page == M_SHOOT ? Text.get("menu.shoot") : page == M_PICTURE ? Text.get("menu.picture") : page == M_SETUP ? Text.get("menu.setup") : page == M_WIFI ? Text.get("menu.wifi") : "";
        osd.sliders = levels && state == STACK ? sliders() : null;
        if (osd.sliders != null && !menuOpen) { osd.bottom = ""; osd.hint = Text.get(edit == null ? "levels.hint" : edit.digits ? "edit.digits" : "edit.choice"); }
        else if (osd.entry != null) osd.hint = Text.get("edit.digits");
        osd.editAt = edit == null ? Osd.NONE : !edit.digits || edit.automatic() ? Osd.ALL : marked();
        if (osd.menu != null) osd.menuAt = Math.min(osd.menuAt, osd.menu.length - 1);
        osd.invalidate();
    }

    /** how long the screen will still be on */
    private String ahead() {
        if (mode != SHOTS || !shooting || exposing || resting() || taken == 0) return "";
        long s = (earliest - SystemClock.uptimeMillis() + 999) / 1000;
        return s < 1 ? "" : Text.get("lapse.next", s) + "  ";
    }

    private static String onOff(boolean b) { return Text.get(b ? "on" : "off"); }

    /** only what matters to the mode is in the menu */
    private Osd.Row[] menuRows() {
        final List<Osd.Row> l = new ArrayList<Osd.Row>();
        class Add { void row(int id, String key, String value) { l.add(new Osd.Row(id, Text.get("menu." + key), value)); } }
        Add a = new Add();
        String open = "[...]", run = Text.get("run");
        if (page == M_SHOOT) {
            a.row(M_SHUTTER, "shutter", cam == null ? "--" : cam.shutterText());
            a.row(M_ISO, "iso", cam == null ? "--" : cam.iso() == 0 ? "AUTO" : "" + cam.iso());
            a.row(M_APERTURE, "aperture", cam != null && cam.hasAperture() ? cam.apertureText() : Text.get("menu.aperture.none"));
            if (cam != null && cam.hasWb()) a.row(M_WB, "wb", cam.hasKelvin() ? Text.get("wb." + Cam.KELVIN) : cam.wbText());
            if (cam != null && cam.hasKelvin()) a.row(M_KELVIN, "kelvin", number(M_KELVIN, cam.kelvin()) + "K");
            if (mode == SHOTS || mode == VIEW) a.row(M_KEEP, "keep", Text.get(keep ? "menu.keep.on" : "menu.keep.off"));
            if (mode == VIEW) {
                a.row(M_WIDTH, "width", wide ? Text.get("menu.width.1024") : "640");
                if (cam != null && cam.hasSlowLive()) a.row(M_SLOW, "slow", onOff(slow));
            } else {
                if (mode == SHOTS) a.row(M_INTERVAL, "interval", (editing(M_INTERVAL) ? edit.automatic() : pause < 0) ? Text.get("menu.interval.auto") : pause == 0 && !editing(M_INTERVAL) ? Text.get("menu.interval.0") : Text.get("menu.interval.s", number(M_INTERVAL, pause)));
                a.row(M_AREA, "area", Text.get("menu.area." + (cam != null && !cam.hasAreas() ? "none" : "" + area)));
                a.row(M_FORMAT, "format", rawOnly ? Text.get("menu.format.raw") : "RAW+JPEG");
                a.row(M_SILENT, "silent", cam != null && !cam.canBeSilent() ? Text.get("menu.silent.none") : onOff(silent));
                if (mode != REMOTE && (mode != LAPSE || kind != Engine.FILM_CAMERA)) {
                    l.add(new Osd.Row(M_DARK, Text.get("menu.dark", Engine.DARK_SHOTS), run));
                    l.add(new Osd.Row(M_FLAT, Text.get("menu.flat", Engine.FLAT_SHOTS), run));
                }
            }
        } else if (page == M_SETS) {
            a.row(M_SETNEW, "setnew", run);
            for (int i = 0; i < sets.all.size(); i++) l.add(new Osd.Row(M_SET + i, sets.all.get(i).name, light(sets.all.get(i))));
        } else if (page == M_LOAD) {
            Sets.One s = sets.all.get(setAt);
            a.row(M_LOAD, "set.load", run);
            a.row(M_RENEW, "set.renew", run);
            a.row(M_RENAME, "set.rename", run);
            a.row(M_REMOVE, "set.remove", run);
            int m = s.number("mode", -1, -1, MODES - 1), b = BINS[place(s.number("bin", bin))];
            String wb = s.of("wb");
            if (m >= 0) a.row(M_TELL, "mode", Text.get("mode." + m));
            if (s.has("shutter")) a.row(M_TELL, "shutter", speedText(s));
            if (s.has("iso")) a.row(M_TELL, "iso", s.of("iso"));
            if (s.has("aperture")) a.row(M_TELL, "aperture", Names.aperture(s.number("aperture", 0)));
            if (wb != null) a.row(M_TELL, "wb", wb.length() == 0 ? Text.get("menu.area.0") : Cam.KELVIN.equals(wb) ? s.of("kelvin") + "K" : Text.get("wb." + wb));
            a.row(M_TELL, "size", Text.get("menu.size." + b, size(b)));
            a.row(M_TELL, "stretch", s.of("stretch"));
            a.row(M_TELL, "levels", s.of("low") + "  " + s.of("mid") + "  " + s.of("high"));
        } else if (page == M_PICTURE) {
            a.row(M_STRETCH, "stretch", number(M_STRETCH, view[Native.P_STRETCH]));
            a.row(M_HOLD, "hold", Text.get("menu.hold." + view[Native.P_HOLD]));
            a.row(M_BLACK, "black", number(M_BLACK, view[Native.P_BLACK]));
            a.row(M_SAT, "saturation", number(M_SAT, view[Native.P_SAT]));
            a.row(M_RED, "red", number(M_RED, view[Native.P_RGAIN]) + "%");
            a.row(M_BLUE, "blue", number(M_BLUE, view[Native.P_BGAIN]) + "%");
            a.row(M_BG, "background", view[Native.P_BG] == 0 ? onOff(false) : Text.get("menu.background." + view[Native.P_BG]));
            a.row(M_EVEN, "even", even == Engine.EVEN_OFF ? onOff(false) : Text.get("menu.even." + even));
            a.row(M_NR, "noise", "" + view[Native.P_NR]);
            a.row(M_COLOUR, "colour", view[Native.P_COLOUR] == 0 ? onOff(false) : Text.get("menu.colour." + view[Native.P_COLOUR]));
            a.row(M_CLIP, "clip", onOff(clip));
            a.row(M_ALIGN, "align", Text.get(align == Engine.ALIGN_AUTO ? "auto" : align == Engine.ALIGN_STARS ? "menu.align.stars" : "menu.align.none"));
            a.row(M_DEFAULTS, "defaults", run);
            if (mode != VIEW && bin > 2) a.row(M_FAST, "read", Text.get(fast ? "menu.read.fast" : "menu.read.best"));
        } else if (page == M_WIFI) {
            a.row(M_WEB, "web", Text.get(web != null ? "menu.stop" : "menu.start"));
            a.row(M_NET, "net", Text.get(ownNetwork ? "menu.net.own" : "menu.net.home"));
            if (web != null) a.row(M_GUIDE, "guide", open);
        } else if (page == M_SETUP) {
            a.row(M_NIGHT, "night", onOff(view[Native.P_NIGHT] != 0));
            a.row(M_SCREEN, "screen", screen == null ? "" : screen.name());
            a.row(M_KEY, "levelskey", learning ? "?" : keyName(levelsKey));
            a.row(M_CORES, "cores", Text.get(cores ? "menu.cores.all" : "menu.cores.one"));
            a.row(M_LIT, "lit", Text.get(lit ? "menu.lit.on" : "menu.lit.off"));
            l.add(new Osd.Row(M_LANGUAGE, "言語 / Language", Text.chosenName()));
            l.add(new Osd.Row(M_VERSION, "AlphaLiveStack", version()));
        } else {
            a.row(M_MODE, "mode", Text.get("mode." + mode));
            a.row(M_START, mode == LAPSE ? "film" : mode == REMOTE ? "indi" : "stack", Text.get(busy() ? "menu.stop" : state == STACK && (mode == SHOTS || mode == VIEW) ? "menu.resume" : "menu.start"));
            if (state == STACK && (mode == SHOTS || mode == VIEW)) a.row(M_ANEW, "anew", run);
            if (state == STACK && mode != REMOTE) a.row(M_END, mode == LAPSE ? "endfilm" : "end", run);
            if (state == LIVE && !files()) a.row(M_FOCUS, "focus", run);
            if (mode == LAPSE) a.row(M_SOURCE, "source", Text.get(fromCard ? "menu.source.card" : "menu.source.shoot"));
            if (files()) {
                String n = firstRaw == null ? "" : firstRaw.getName();
                a.row(M_FIRST, "first", firstRaw == null ? Text.get("menu.first.newest") : n.substring(0, n.length() - 4));
                a.row(M_REPLAY, "replay", Text.get("menu.replay.n", number(M_REPLAY, firstRaw == null ? replay : rawCount)));
            } else if (mode == LAPSE) {
                a.row(M_EVERY, "every", editing(M_EVERY) ? Text.get("time.s", number(M_EVERY, 0)) : every == 0 ? Text.get("menu.interval.0") : every < 60 || every % 60 != 0 ? Text.get("time.s", every) : Text.get("menu.every.m", every / 60));
                a.row(M_SHOTS, "shots", shotsOf == 0 && !editing(M_SHOTS) ? Text.get("menu.shots.0") : Text.get("menu.replay.n", number(M_SHOTS, shotsOf)));
            }
            if (mode == LAPSE) {
                a.row(M_KIND, "kind", Text.get("menu.kind." + kind));
                a.row(M_FPS, "fps", Text.get("menu.fps.n", number(M_FPS, fps)));
            }
            a.row(M_SIZE, "size", mode == REMOTE ? Text.get("menu.size.indi") : !drawn() ? Text.get("menu.size.film") : mode == VIEW ? Text.get("menu.size.live." + liveBin) : Text.get("menu.size." + bin, size(bin)));
            if (!files()) a.row(M_SHOOT, "shoot", open);
            if (mode != REMOTE) a.row(M_SETS, "sets", open);
            if (mode != REMOTE && (mode != LAPSE || kind != Engine.FILM_CAMERA)) {
                a.row(M_PICTURE, "picture", open);
                a.row(M_LEVELS, "levels", "[" + keyName(levelsKey) + "]");
            }
            if (mode != LAPSE && mode != REMOTE) a.row(M_SAVE, "save", run);
            a.row(M_BROWSE, "browse", run);
            if (mode != REMOTE) a.row(M_WIFI, "wifi", web != null ? onOff(true) : open); else a.row(M_NET, "net", Text.get(ownNetwork ? "menu.net.own" : "menu.net.home"));
            a.row(M_SETUP, "setup", open);
            a.row(M_EXIT, "exit", run);
        }
        return l.toArray(new Osd.Row[l.size()]);
    }

    private void openPage(int p) { page = p; osd.menuAt = 0; sure = 0; refresh(); }

    /** one level up; false when that was the main page */
    private boolean closePage() {
        if (page < 0) return false;
        int from = page == M_LOAD ? M_SET + setAt : page;
        page = page == M_LOAD ? M_SETS : -1;
        Osd.Row[] m = menuRows();
        for (int i = 0; i < m.length; i++) if (m[i].id == from) osd.menuAt = i;
        return true;
    }

    private void closeMenu() { menuOpen = false; edit = null; while (closePage()) { /* up to the main one */ } }

    // ------------------------------------------------------------------ the histogram and its sliders
    static final int CHANNELS = 5;                           // what the histogram can show, as Osd.channel

    private Osd.Slider[] sliders() {
        int g = view[Native.P_GAIN], lo = view[Native.P_LOW], mid = view[Native.P_MID], hi = view[Native.P_HIGH];
        double times = Math.round(Math.pow(2, g / 3.0) * 100) / 100.0;
        return new Osd.Slider[] {
            new Osd.Slider(Text.get("levels.gain"), "x" + times, (g + 9) / 24f, -1),
            new Osd.Slider(Text.get("levels.low"), number(SLIDER + 1, lo), lo / 100f, lo / 100f),
            new Osd.Slider(Text.get("levels.mid"), number(SLIDER + 2, mid), mid / 100f, (lo + (hi - lo) * mid / 100f) / 100f),
            new Osd.Slider(Text.get("levels.high"), number(SLIDER + 3, hi), hi / 100f, hi / 100f),
            new Osd.Slider(Text.get("levels.channel"), Text.get("levels.channel." + osd.channel), -1, -1),
        };
    }

    /** what is on the screen is drawn here, and not as the camera made it */
    private boolean drawn() { return mode != REMOTE && (mode != LAPSE || kind != Engine.FILM_CAMERA); }

    private void openLevels() {
        if (state != STACK || !drawn()) { message(Text.get("msg.needstack")); return; }
        menuOpen = false;
        levels = true;
        Card.log("levels open");
        if (mode == SHOTS && shooting) message(Text.get("msg.resting"));
        if (through) lookThrough(false);
        refresh();
    }

    private void slide(int d) {
        switch (osd.sliderAt) {
            case 0: view[Native.P_GAIN] = step(view[Native.P_GAIN], d, -9, 15); break;
            case 1: view[Native.P_LOW] = step(view[Native.P_LOW], d, 0, view[Native.P_HIGH] - 2); break;
            case 2: view[Native.P_MID] = step(view[Native.P_MID], d, 1, 99); break;
            case 4: osd.channel = (osd.channel + d + CHANNELS) % CHANNELS; refresh(); return;
            default: view[Native.P_HIGH] = step(view[Native.P_HIGH], d, view[Native.P_LOW] + 2, 100);
        }
        display();
    }

    // ------------------------------------------------------------------ changing one setting, after the centre key has been pressed on it
    private boolean editing(int id) { return edit != null && edit.id == id; }

    /** the number as it is, or what has been made of it so far */
    private String number(int id, int v) { return editing(id) && edit.digits ? edit.text() : "" + v; }

    /** the setting of this row or slider digit by digit, when it is a number; null when it is not, or cannot be changed now */
    private Edit digits(int id) {
        switch (id) {
            case M_REPLAY: return firstRaw != null ? new Edit(id, rawCount, 1, Math.max(1, rawMost), 1, rawMost, false) : new Edit(id, replay, 1, 9999, 1, 50, false);
            case M_EVERY: return new Edit(id, every, 0, 3600, 1, 10, false);
            case M_SHOTS: return new Edit(id, shotsOf, 0, 9999, 1, 0, false);
            case M_FPS: return new Edit(id, fps, 1, 60, 1, 24, false);
            case M_INTERVAL: return new Edit(id, pause, -1, 3600, 1, -1, false);
            case M_KELVIN: return cam == null ? null : new Edit(id, cam.kelvin(), 2500, 9900, 100, 5500, false);
            case M_STRETCH: case M_BLACK: case M_SAT: return new Edit(id, view[id - M_STRETCH], 0, 10, 1, DEFAULTS[id - M_STRETCH], true);
            case M_RED: return new Edit(id, view[Native.P_RGAIN], 30, 250, 1, 100, true);
            case M_BLUE: return new Edit(id, view[Native.P_BGAIN], 30, 250, 1, 100, true);
            case SLIDER + 1: return new Edit(id, view[Native.P_LOW], 0, view[Native.P_HIGH] - 2, 1, 0, true);
            case SLIDER + 2: return new Edit(id, view[Native.P_MID], 1, 99, 1, 50, true);
            case SLIDER + 3: return new Edit(id, view[Native.P_HIGH], view[Native.P_LOW] + 2, 100, 1, 100, true);
            case M_FIRST: { int n = Names.number(raws.name(raws.at) + ".ARW"); return state != PICK || n < 0 ? null : new Edit(id, n, 1, 9999, 1, n, false); }
            default: return null;
        }
    }

    private void set(int id, int v) {
        switch (id) {
            case M_REPLAY: if (firstRaw != null) rawCount = Math.min(v, rawMost); else replay = v; return;
            case M_EVERY: every = v; return;
            case M_SHOTS: shotsOf = v; return;
            case M_FPS: fps = v; return;
            case M_INTERVAL: pause = v; return;
            case M_KELVIN: if (cam != null) changeExposure(KELVIN, (v - cam.kelvin()) / 100); return;
            case M_STRETCH: case M_BLACK: case M_SAT: view[id - M_STRETCH] = v; break;
            case M_RED: view[Native.P_RGAIN] = v; break;
            case M_BLUE: view[Native.P_BGAIN] = v; break;
            case SLIDER: view[Native.P_GAIN] = v; break;
            case SLIDER + 1: view[Native.P_LOW] = v; break;
            case SLIDER + 2: view[Native.P_MID] = v; break;
            case SLIDER + 3: view[Native.P_HIGH] = v; break;
            case M_FIRST: raws.find(v); return;
            default: return;
        }
        engine.render(view);
    }

    /** the centre key on a row: true when that is the beginning of a change */
    private boolean beginEdit(int id) {
        if ((id == M_EVERY || id == M_SHOTS || id == M_FPS || id == M_KIND) && state != LIVE) { message(Text.get("msg.finishfilm")); return true; }
        if (id == M_SIZE && (!drawn() || state != LIVE) || id == M_AREA && state != LIVE) return false;      // what is not to be changed now, menuChange says why
        edit = digits(id);
        if (edit == null) switch (id) {
            case M_MODE: case M_SHUTTER: case M_ISO: case M_APERTURE: case M_WB: case M_AREA: case M_HOLD: case M_BG: case M_EVEN: case M_NR: case M_COLOUR: case M_ALIGN:
            case M_SIZE: case M_KIND: case M_SCREEN: case M_LANGUAGE: case SLIDER: case SLIDER + 4: edit = new Edit(id); break;
            default: return false;
        }
        if (id == M_FIRST) { osd.entryTitle = Text.get("pick.number"); message(""); }
        refresh();
        return true;
    }

    private void editKey(int scan, int repeat) {
        int d = 0, side = 0;
        switch (scan) {
            case ScalarInput.ISV_KEY_UP: d = 1; break;
            case ScalarInput.ISV_KEY_DOWN: d = -1; break;
            case ScalarInput.ISV_KEY_LEFT: side = -1; break;
            case ScalarInput.ISV_KEY_RIGHT: side = 1; break;
            case ScalarInput.ISV_DIAL_1_CLOCKWISE: case ScalarInput.ISV_DIAL_2_CLOCKWISE: case ScalarInput.ISV_DIAL_3_CLOCKWISE: case ScalarInput.ISV_DIAL_KURU_CLOCKWISE: d = 1; break;
            case ScalarInput.ISV_DIAL_1_COUNTERCW: case ScalarInput.ISV_DIAL_2_COUNTERCW: case ScalarInput.ISV_DIAL_3_COUNTERCW: case ScalarInput.ISV_DIAL_KURU_COUNTERCW: d = -1; break;
            case ScalarInput.ISV_KEY_ENTER: if (repeat == 0) endEdit(true); return;
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1: if (repeat == 0) endEdit(false); return;
            case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2:
                if (repeat > 0) return;
                if (edit.id == SLIDER) { set(SLIDER, 0); endEdit(true); return; }
                if (edit.id == SLIDER + 4) { osd.channel = 0; endEdit(true); return; }
                if (!edit.digits) { endEdit(true); return; }
                edit.value = edit.normal;
                endEdit(true);
                return;
            default: return;
        }
        if (!edit.digits) { if (edit.id >= SLIDER) slide(d + side); else menuChange(d + side); return; }
        if (side != 0) edit.move(side); else edit.change(d);
        if (edit.follows && d != 0) set(edit.id, edit.value);
        refresh();
    }

    private void endEdit(boolean keep) {
        Edit e = edit;
        edit = null;
        if (e != null && e.digits) { if (keep) set(e.id, e.value); else if (e.follows && e.value != e.was) set(e.id, e.was); }
        refresh();
    }

    /** where in the value on the screen the digit in hand is */
    private int marked() {
        String v = osd.entry != null ? osd.entry : osd.sliders != null && osd.menu == null ? osd.sliders[osd.sliderAt].value : osd.menu != null ? osd.menu[Math.min(osd.menuAt, osd.menu.length - 1)].value : "";
        int i = v.indexOf(edit.text());
        return i < 0 ? Osd.ALL : i + edit.at();
    }

    /** the row in hand; what is on the screen is always as new as the last key */
    private int menuId() { Osd.Row[] m = osd.menu != null && menuOpen ? osd.menu : menuRows(); return m[Math.min(osd.menuAt, m.length - 1)].id; }
    private void menuMove(int d) { sure = 0; int n = osd.menu != null ? osd.menu.length : menuRows().length; osd.menuAt = (osd.menuAt + d + n) % n; refresh(); }

    /** what becomes of the RAW files there were last, and how many milliseconds one of them took at each size */
    private int rawW = 4288, rawH = 2848;
    private final int[] cost = new int[BINS.length];
    private String size(int b) { return rawW / (2 * b) * 2 + "x" + rawH / b; }
    private static int place(int b) { return b == 8 ? 0 : b == 4 ? 1 : 2; }

    private static int step(int v, int d, int lo, int hi) { return Math.max(lo, Math.min(hi, v + d)); }

    private void menuChange(int d) {
        int i = menuId();
        if (i >= M_SET && i < M_LOAD) { if (d > 0) openSet(i - M_SET); return; }
        switch (i) {
            case M_MODE:
                if (state == DARK) return;
                endFocus();
                if (state == STACK) { endStack(); message(Text.get("msg.ended")); }
                mode = (mode + d + MODES) % MODES;
                Card.log("mode " + mode + (free() ? "" : ", the camera is busy"));
                tune();
                refresh();
                return;
            case M_SHUTTER: changeExposure(SHUTTER, d); return;
            case M_ISO: changeExposure(ISO, d); return;
            case M_APERTURE: changeExposure(APERTURE, d); return;
            case M_WB: changeExposure(WB, d); return;
            case M_KELVIN: changeExposure(KELVIN, d); return;
            case M_KEEP: keep = !keep; refresh(); return;
            case M_HOLD: view[Native.P_HOLD] = (view[Native.P_HOLD] + d + 3) % 3; break;
            case M_SHOOT: case M_PICTURE: case M_SETUP: case M_WIFI: case M_SETS: if (d > 0) openPage(i); return;
            case M_GUIDE: case M_WEB: return;
            case M_NET:
                ownNetwork = !ownNetwork;
                if (indi != null) { endStack(); message(Text.get("wifi.again")); }
                else if (web != null) { wifiOff(); message(Text.get("wifi.again")); }
                refresh();
                return;
            case M_SOURCE: case M_EVERY: case M_SHOTS: case M_KIND: case M_FPS:
                if (state != LIVE) { message(Text.get("msg.finishfilm")); return; }
                if (i == M_SOURCE) fromCard = !fromCard;
                else if (i == M_EVERY) every = along(EVERY, every, d);
                else if (i == M_SHOTS) shotsOf = along(SHOTS_OF, shotsOf, d);
                else if (i == M_KIND) kind = (kind - 1 + d + 3) % 3 + 1;
                else fps = along(FPS, fps, d);
                refresh();
                return;
            case M_LEVELS: if (d > 0) openLevels(); return;
            case M_STRETCH: case M_BLACK: case M_SAT: view[i - M_STRETCH] = step(view[i - M_STRETCH], d, 0, 10); break;
            case M_RED: view[Native.P_RGAIN] = step(view[Native.P_RGAIN], d * 5, 30, 250); break;
            case M_BLUE: view[Native.P_BGAIN] = step(view[Native.P_BGAIN], d * 5, 30, 250); break;
            case M_BG: view[Native.P_BG] = step(view[Native.P_BG], d, 0, 2); break;
            case M_NR: view[Native.P_NR] = step(view[Native.P_NR], d, 0, 3); break;
            case M_COLOUR: view[Native.P_COLOUR] = step(view[Native.P_COLOUR], d, 0, 3); break;
            case M_CLIP: clip = !clip; engine.setOptions(fast, clip, align); refresh(); return;
            case M_ALIGN: align = (align + d + 3) % 3; engine.setOptions(fast, clip, align); refresh(); return;
            case M_WIDTH:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                wide = !wide;
                refresh();
                return;
            case M_SLOW: slow = !slow; tune(); refresh(); return;
            case M_SCREEN: if (screen != null) screen.next(d); refresh(); return;
            case M_FAST: fast = !fast; engine.setOptions(fast, clip, align); refresh(); return;
            case M_VERSION: return;
            case M_SIZE:
                if (!drawn()) { message(Text.get(mode == REMOTE ? "msg.size.indi" : "msg.size.film")); return; }      // where there is nothing to choose, say who does
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                if (mode == VIEW) { liveBin = 3 - liveBin; engine.setLiveBinning(liveBin); }
                else {
                    int k = place(bin), now = step(k, d, 0, 2);
                    if (now != k) { bin = BINS[now]; engine.setBinning(bin); }
                    message(Text.get("msg.size." + bin) + (cost[now] > 0 ? "  " + Text.get("msg.size.time", Math.max(1, Math.round(cost[now] / 100f)) / 10f) : ""));
                }
                refresh();
                return;
            case M_AREA:
                if (state != LIVE) { message(Text.get("msg.finishstack")); return; }
                area = (area + (d > 0 ? 1 : 2)) % 3;
                tune();
                refresh();
                return;
            case M_FORMAT:
                if (shooting || exposing) { message(Text.get("msg.stopshooting")); return; }
                rawOnly = !rawOnly;
                tune();
                refresh();
                return;
            case M_SILENT: silent = !silent; tune(); refresh(); return;
            case M_KEY: learning = true; message(Text.get("key.press")); refresh(); return;
            case M_INTERVAL: pause = along(PAUSES, pause, d); refresh(); return;
            case M_EVEN:
                even = (even + d + 3) % 3;
                engine.setEven(even);
                if (state == STACK) message(Text.get("msg.even.next"));
                refresh();
                return;
            case M_CORES: cores = !cores; message(Text.get("msg.cores")); refresh(); return;
            case M_LIT: lit = !lit; refresh(); return;
            case M_DEFAULTS: return;
            case M_NIGHT: view[Native.P_NIGHT] ^= 1; break;
            case M_LANGUAGE: Text.choose(Text.after(d)); osd.centre = ""; refresh(); return;
            case M_REPLAY: if (firstRaw != null) rawCount = step(rawCount, d, 1, rawMost); else replay = along(REPLAYS, replay, d); refresh(); return;
            case M_FIRST: if (d > 0) openRaws(); else { firstRaw = null; refresh(); } return;
            default: return;
        }
        display();
    }

    private void display() { engine.render(view); refresh(); }

    private void menuEnter() {
        int id = menuId();
        if (id >= M_SET && id < M_LOAD) { openSet(id - M_SET); return; }
        switch (id) {
            case M_SETNEW: if (sets.all.size() >= Sets.MOST) message(Text.get("msg.set.full", Sets.MOST)); else type(-1, ""); return;
            case M_LOAD: load(sets.all.get(setAt)); return;
            case M_RENAME: type(setAt, sets.all.get(setAt).name); return;
            case M_RENEW: case M_REMOVE: renewOrRemove(id); return;
            case M_START: closeMenu(); startOrStop(); return;
            case M_END: closeMenu(); endStack(); break;
            case M_ANEW: closeMenu(); startAnew(); break;
            case M_FOCUS: startFocus(); return;
            case M_SHOOT: case M_PICTURE: case M_SETUP: case M_WIFI: case M_SETS: openPage(menuId()); return;
            case M_WEB: if (web != null) { wifiOff(); refresh(); } else { closeMenu(); wifiOn(); } return;
            case M_GUIDE: closeMenu(); guide = true; refresh(); return;
            case M_LEVELS: openLevels(); return;
            case M_DARK: closeMenu(); startDark(); break;
            case M_FLAT: closeMenu(); startFlat(); break;
            case M_FIRST: openRaws(); return;
            case M_DEFAULTS:
                for (int k : new int[] { Native.P_STRETCH, Native.P_BLACK, Native.P_SAT, Native.P_RGAIN, Native.P_BGAIN, Native.P_BG, Native.P_NR, Native.P_GAIN, Native.P_LOW, Native.P_MID, Native.P_HIGH, Native.P_HOLD, Native.P_COLOUR }) view[k] = DEFAULTS[k];
                message(Text.get("msg.defaults"));
                display();
                return;
            case M_SAVE: closeMenu(); engine.save(false); break;
            case M_BROWSE: closeMenu(); openPictures(); return;
            case M_EXIT: finish(); return;
            default: if (!beginEdit(id)) menuChange(1); return;
        }
        refresh();
    }

    // ------------------------------------------------------------------ settings kept under a name
    private final Sets sets = new Sets();
    private int setAt, sure;                                 // the set whose page is open; the row that was pressed once and wants a second press
    private Typing typing;                                   // the name for one, while the keyboard is on the screen
    private String setName, asSet = "";                      // the one in use, and how things were with it

    /** All that belongs to what is being shot. Not what belongs to the camera: silent shooting and RAW alone made some restart, and no set may bring that back */
    private Sets.One present(String name) {
        Sets.One s = new Sets.One(name);
        if (!files() && mode != REMOTE) s.put("mode", mode);
        if (cam != null) {
            if (!cam.bulb()) s.put("shutter", cam.speed());
            if (cam.iso() > 0) s.put("iso", cam.iso());
            if (cam.hasAperture()) s.put("aperture", cam.aperture());
            if (cam.hasWb()) s.put("wb", cam.wb() == null ? "" : cam.wb()).put("kelvin", cam.kelvin());
        }
        s.put("wait", pause).put("area", area).put("keep", keep ? 1 : 0).put("bin", bin).put("livebin", liveBin).put("wide", wide ? 1 : 0).put("slow", slow ? 1 : 0)
                .put("gap", every).put("many", shotsOf).put("kind", kind).put("rate", fps).put("even", even).put("fast", fast ? 1 : 0).put("clip", clip ? 1 : 0).put("align", align);
        for (int i = 0; i < VIEW_KEYS.length; i++) if (VIEW_KEYS[i] != null && i != Native.P_NIGHT) s.put(VIEW_KEYS[i], view[i]);
        return s;
    }

    private static int[] speedOf(Sets.One s) {
        String[] p = s.of("shutter").split("/");
        try { return new int[] { Integer.parseInt(p[0]), Integer.parseInt(p[1]) }; } catch (RuntimeException e) { return new int[] { 0, 1 }; }
    }
    private static String speedText(Sets.One s) { int[] p = speedOf(s); return Names.shutter(p[0], p[1]); }
    private static String light(Sets.One s) { return (s.has("shutter") ? speedText(s) : "") + (s.has("iso") ? "  ISO " + s.of("iso") : ""); }

    /** for the standby screen, with a star when something has been changed since */
    private String setName() { return setName == null ? "" : setName + (goal != null || present("").text().equals(asSet) ? "" : " *") + "   "; }

    private void inUse(String name) { setName = name; asSet = present("").text(); }

    private void keepSets() { prefs.edit().putString("sets", sets.write()).commit(); }      // at once: the next thing may be a flat battery

    private void openSet(int i) { setAt = i; openPage(M_LOAD); }

    private void renewOrRemove(int id) {
        Sets.One s = sets.all.get(setAt);
        if (sure != id) { sure = id; message(Text.get(id == M_RENEW ? "msg.set.over" : "msg.set.sure", s.name)); return; }
        sure = 0;
        if (id == M_RENEW) { sets.all.set(setAt, present(s.name)); inUse(s.name); message(Text.get("msg.set.saved", s.name)); }
        else {
            sets.all.remove(setAt);
            if (s.name.equals(setName)) setName = null;
            message(Text.get("msg.set.gone", s.name));
            page = M_SETS;
            osd.menuAt = Math.min(setAt + 1, sets.all.size());
        }
        keepSets();
        refresh();
    }

    private void type(int of, String was) { typing = new Typing(of, was); message(""); refresh(); }

    private void typeKey(int scan, int repeat) {
        int done = Typing.OK;
        switch (scan) {
            case ScalarInput.ISV_KEY_UP: typing.move(0, -1); break;
            case ScalarInput.ISV_KEY_DOWN: typing.move(0, 1); break;
            case ScalarInput.ISV_KEY_LEFT: case ScalarInput.ISV_DIAL_2_COUNTERCW: case ScalarInput.ISV_DIAL_3_COUNTERCW: case ScalarInput.ISV_DIAL_KURU_COUNTERCW: typing.move(-1, 0); break;
            case ScalarInput.ISV_KEY_RIGHT: case ScalarInput.ISV_DIAL_2_CLOCKWISE: case ScalarInput.ISV_DIAL_3_CLOCKWISE: case ScalarInput.ISV_DIAL_KURU_CLOCKWISE: typing.move(1, 0); break;
            case ScalarInput.ISV_DIAL_1_CLOCKWISE: typing.turn(1); break;
            case ScalarInput.ISV_DIAL_1_COUNTERCW: typing.turn(-1); break;
            case ScalarInput.ISV_KEY_ENTER: if (repeat == 0) done = typing.press(); break;
            case ScalarInput.ISV_KEY_CUSTOM1: if (repeat == 0) typing.turn(1); break;
            case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2: if (!typing.erase() && repeat == 0) typing = null; break;
            case ScalarInput.ISV_KEY_S2: if (repeat == 0) done = Typing.ENTERED; break;
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1: if (repeat == 0) typing = null; break;
            default: return;
        }
        if (done == Typing.FULL) message(Text.get("msg.set.long"));
        if (done == Typing.ENTERED) named();
        refresh();
    }

    private void named() {
        String n = typing.name();
        int other = sets.find(n);
        if (n.length() == 0) { message(Text.get("msg.set.noname")); return; }
        if (other >= 0 && other != typing.of) { message(Text.get("msg.set.same")); return; }
        if (typing.of < 0) {
            sets.all.add(present(n));
            inUse(n);
            osd.menuAt = sets.all.size();                      // on the new one
        } else {
            Sets.One s = sets.all.get(typing.of);
            if (s.name.equals(setName)) setName = n;
            s.name = n;
        }
        typing = null;
        keepSets();
        message(Text.get("msg.set.saved", n));
    }

    private Sets.One goal;                                   // the settings the camera is being brought to
    private boolean goalBegun, startThen;                    // startThen: the shutter was pressed meanwhile
    private final int[] goalTries = new int[2], goalWay = new int[2], goalSame = new int[2];
    private final float[] goalWas = new float[2];

    /** the stack of before is over, and saved; what is only the app's is there at once, the camera's settings as soon as it is free */
    private void load(Sets.One s) {
        closeMenu();
        endFocus();
        if (state == STACK) endStack();
        Card.log("set: " + s.text());
        if (!files() && s.has("mode")) { mode = s.number("mode", SHOTS, 0, LAPSE); if (mode == STORAGE) mode = SHOTS; if (mode == LAPSE) fromCard = false; }
        pause = s.number("wait", s.has("pause") ? listed(PAUSES, s.number("pause", 0)) : pause, -1, 3600);
        even = s.number("even", even, 0, 2);
        engine.setEven(even);
        area = s.number("area", area, 0, 2);
        keep = s.number("keep", keep ? 1 : 0) != 0;
        wide = s.number("wide", wide ? 1 : 0) != 0;
        slow = s.number("slow", slow ? 1 : 0) != 0;
        every = s.number("gap", s.has("every") ? listed(EVERY, s.number("every", 0)) : every, 0, 3600);
        shotsOf = s.number("many", s.has("shots") ? listed(SHOTS_OF, s.number("shots", 0)) : shotsOf, 0, 9999);
        kind = s.number("kind", kind, 1, 3);
        fps = s.number("rate", s.has("fps") ? listed(FPS, s.number("fps", 3)) : fps, 1, 60);
        fast = s.number("fast", fast ? 1 : 0) != 0;
        clip = s.number("clip", clip ? 1 : 0) != 0;
        align = s.number("align", align, 0, 2);
        engine.setOptions(fast, clip, align);
        int b = BINS[place(s.number("bin", bin))], lb = s.number("livebin", liveBin, 1, 2);
        if (b != bin) engine.setBinning(bin = b);
        if (lb != liveBin) engine.setLiveBinning(liveBin = lb);
        for (int i = 0; i < VIEW_KEYS.length; i++) if (VIEW_KEYS[i] != null && i != Native.P_NIGHT) view[i] = s.number(VIEW_KEYS[i], view[i]);
        setName = s.name;
        tune = true;
        message(Text.get("msg.set.loading", s.name));
        aimAt(s);
        display();
    }

    private void aimAt(Sets.One s) {
        goal = s;
        goalBegun = startThen = false;
        for (int k = 0; k < 2; k++) { goalTries[k] = goalWay[k] = goalSame[k] = 0; goalWas[k] = -1; }
        reach.run();
    }

    /** whether to go on towards a value: not when it is reached, nor to and fro between the two nearest, nor when the camera does not move */
    private boolean further(int k, int off, float now) {
        goalSame[k] = now == goalWas[k] ? goalSame[k] + 1 : 0;
        goalWas[k] = now;
        if (off == 0 || goalSame[k] >= 2 || goalTries[k]++ >= 10 || Math.abs(off) == 1 && goalWay[k] == -off) return false;
        goalWay[k] = Math.abs(off) == 1 ? off : 0;
        return true;
    }

    private final Runnable reach = new Runnable() { public void run() {
        h.removeCallbacks(this);
        if (goal == null) return;
        if (cam == null) { reached(); return; }
        if (!free() || engine.liveOpen() && !engine.liveOn() || !cam.speedSettled() || !cam.irisSettled()) { h.postDelayed(this, 50); return; }
        if (!goalBegun) {
            goalBegun = true;
            settleNow();
            int iso = goal.number("iso", 0);
            if (iso != cam.iso() && cam.isos().contains(iso)) cam.setIso(iso);
            if (goal.has("wb") && cam.hasWb()) cam.setWb(goal.of("wb").length() == 0 ? null : goal.of("wb"), goal.number("kelvin", cam.kelvin()));
            h.postDelayed(this, 50);
            return;
        }
        int off = speedOff();
        if (further(0, off, cam.seconds())) { cam.lengthen(off); h.postDelayed(this, 50); return; }
        off = irisOff();
        if (further(1, off, cam.aperture())) { cam.stopDown(off); h.postDelayed(this, 50); return; }
        reached();
    } };
    private int speedOff() { if (!goal.has("shutter")) return 0; int[] p = speedOf(goal); return p[0] <= 0 || p[1] <= 0 ? 0 : cam.thirdsTo((float) p[0] / p[1]); }
    private int irisOff() { return cam.stopsTo(goal.number("aperture", 0)); }

    private void reached() {
        Sets.One s = goal;
        if (s.name == null) { goal = null; if (startThen) { startThen = false; startOrStop(); } refresh(); return; }      // not one of the kept ones
        String not = "";
        if (cam != null) {
            if (speedOff() != 0) not += "  " + Text.get("menu.shutter");
            if (s.has("iso") && cam.iso() != s.number("iso", 0)) not += "  ISO";
            if (s.has("aperture") && (!cam.hasAperture() || irisOff() != 0)) not += "  " + Text.get("menu.aperture");
        }
        goal = null;
        inUse(s.name);
        Card.log("set: " + (cam == null ? "no camera" : cam.settings()) + (not.length() > 0 ? ", not" + not : ""));
        message(not.length() > 0 ? Text.get("msg.set.partly", not.trim()) : Text.get("msg.set.loaded", s.name));
        if (startThen) { startThen = false; startOrStop(); }
        refresh();
    }

    // ------------------------------------------------------------------ the stack in a browser, over Wi-Fi
    private void wifiOn() {
        if (web == null) {
            web = new Web(getAssets(), this);
            if (!web.start()) { web.stop(); web = null; message(Text.get("wifi.failed")); return; }
        }
        engine.setWeb(true);
        guide = true;
        if (wifi.state != Wifi.READY && wifi.state != Wifi.STARTING || wifi.own != ownNetwork) wifi.start(ownNetwork);      // a browser may have it already
        refresh();
    }

    private void wifiOff() {
        if (web == null) return;
        if (indi != null) { endStack(); return; }              // which comes back here
        guide = false;
        web.stop();
        web = null;
        engine.setWeb(false);
        wifi.stop();
    }

    public void onWifi() {
        if (wifi.state == Wifi.FAILED) { String why = wifi.problem; wifiOff(); message(Text.get(why)); }
        refresh();
    }

    public int picture() {
        if (guide) h.postDelayed(seenOnce, 1000);                // somebody is there: the guide has done its work
        return engine.webPicture();
    }
    private final Runnable seenOnce = new Runnable() { public void run() { if (guide && web != null && web.visited) { guide = false; message(Text.get("wifi.seen")); refresh(); } } };
    public byte[] jpeg() { return engine.webJpeg(); }
    public int frames() { return engine.webFrames(); }
    public int age() { return engine.webAge(); }
    public String title() { return webTitle; }
    public String status() { return webStatus; }

    private String filmText() {
        int n = fromCard ? firstRaw == null ? replay : rawCount : shotsOf;
        return n == 0 ? "" : Text.get("lapse.length", Math.round(10f * n / fps) / 10f);
    }

    private void drawGuide() {
        if (!guide || web == null) { osd.cardTitle = null; return; }
        String[] join = null, open = null;
        boolean[][] a = null, b = null;
        if (wifi.state == Wifi.READY) {
            join = wifi.own ? new String[] { Text.get("wifi.step1"), wifi.name, Text.get("wifi.password", wifi.password) } : new String[] { Text.get("wifi.same"), wifi.name };
            if (!wifi.url().equals(codedUrl) || !wifi.name.equals(codedName)) {
                codedUrl = wifi.url();
                codedName = wifi.name;
                code1 = wifi.own ? Qr.encode(wifi.join()) : null;
                code2 = Qr.encode(codedUrl);
            }
            a = code1;
            if (indi == null) {
                open = new String[] { Text.get("wifi.step2"), wifi.url() };
                b = code2;
            } else open = new String[] { Text.get("indi.step2"), wifi.address, Text.get("indi.port", Indi.PORT) };      // typed into a program, not read by a phone
        }
        osd.codes[0] = a;
        osd.codes[1] = b;
        osd.cardLines[0] = join;
        osd.cardLines[1] = open;
        osd.cardTitle = Text.get(wifi.state != Wifi.READY ? "wifi.starting" : indi != null ? "mode." + REMOTE : "menu.wifi");
        osd.hint = Text.get("wifi.hint");
    }
    private String codedUrl, codedName;
    private boolean[][] code1, code2;

    // ------------------------------------------------------------------ the saved pictures
    private void openPictures() {
        if (busy() || state == DARK) { message(Text.get("msg.stopshooting")); return; }
        endFocus();
        before = state;
        state = BROWSE;
        if (cam != null) cam.magnifierOff();
        photoZoom(0);
        pictures.open();
        refresh();
    }

    private void closePictures() {
        osd.photo = null;
        pictures.close();
        state = before;
        osd.panX = osd.panY = 512;
    }

    // ------------------------------------------------------------------ the RAW files for a stack from the card
    private Raws raws;
    private File firstRaw;                                   // null: the newest
    private int rawCount, rawMost;                           // from that one on: how many, and how many there are

    private void openRaws() {
        if (busy() || state == DARK || state == PICK) { message(Text.get("msg.stopshooting")); return; }
        closeMenu();
        before = state;
        state = PICK;
        levels = false;
        photoZoom(0);
        message("");
        raws.open(firstRaw);
        refresh();
    }

    private void closeRaws() {
        osd.photo = null;
        raws.close();
        state = before;
    }

    /** the first press takes the first file, the second the last; true when both are there */
    private boolean pick() {
        if (raws.count < 1) { closeRaws(); return false; }
        if (raws.searching) return false;
        if (raws.from < 0) { raws.begin(); return false; }
        firstRaw = raws.file(raws.from);
        rawCount = raws.at - raws.from + 1;
        rawMost = raws.count - raws.from;
        message(Text.get("pick.from", raws.name(raws.from), rawCount));
        closeRaws();
        return true;
    }

    public void onRaw() { if (state == PICK) refresh(); }

    private String picked() {
        if (firstRaw == null) return Text.get("pick.newest", replay);
        String n = firstRaw.getName();
        return Text.get("pick.from", n.substring(0, n.length() - 4), rawCount);
    }

    private void photoZoom(int z) { osd.zoom = z; osd.panX = osd.panY = 512; }

    // ------------------------------------------------------------------ keys
    /** the key for the histogram (and the focus meter), by the camera's own number, so that it can be any that reaches an app */
    private int levelsKey = ScalarInput.ISV_KEY_CUSTOM1;
    private boolean learning;                                // the next key becomes that one

    private static String keyName(int scan) {
        switch (scan) {
            case ScalarInput.ISV_KEY_CUSTOM1: return "C1";
            case ScalarInput.ISV_KEY_CUSTOM2: return "C2";
            case ScalarInput.ISV_KEY_CUSTOM3: return "C3";
            case ScalarInput.ISV_KEY_FN: return "Fn";
            case ScalarInput.ISV_KEY_PLAY: return Text.get("key.play");
            case ScalarInput.ISV_KEY_STASTOP: case ScalarInput.ISV_KEY_2ND_STASTOP: return Text.get("key.movie");
            case ScalarInput.ISV_KEY_AEL: return "AEL";
            case ScalarInput.ISV_KEY_AFMF: case ScalarInput.ISV_KEY_BODY_AFMF: return "AF/MF";
            case ScalarInput.ISV_KEY_AEL_AFMF: return "AF/MF/AEL";
            default: return Text.get("key.other", scan);
        }
    }

    /** What moves about, chooses, shoots or leaves stays what it is, and a switch or dial that only tells its position is no key. */
    private static boolean canBeLevelsKey(int scan) {
        switch (scan) {
            case ScalarInput.ISV_KEY_UP: case ScalarInput.ISV_KEY_DOWN: case ScalarInput.ISV_KEY_LEFT: case ScalarInput.ISV_KEY_RIGHT:
            case ScalarInput.ISV_DIAL_1_CLOCKWISE: case ScalarInput.ISV_DIAL_1_COUNTERCW: case ScalarInput.ISV_DIAL_2_CLOCKWISE: case ScalarInput.ISV_DIAL_2_COUNTERCW:
            case ScalarInput.ISV_DIAL_3_CLOCKWISE: case ScalarInput.ISV_DIAL_3_COUNTERCW: case ScalarInput.ISV_DIAL_KURU_CLOCKWISE: case ScalarInput.ISV_DIAL_KURU_COUNTERCW:
            case ScalarInput.ISV_KEY_S1_1: case ScalarInput.ISV_KEY_S1_2: case ScalarInput.ISV_KEY_S2: case ScalarInput.ISV_KEY_ENTER:
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1: case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2:
            case ScalarInput.ISV_KEY_LENS_ATTACH: case ScalarInput.ISV_KEY_MODE_DIAL: case ScalarInput.ISV_KEY_IRIS_DIAL:
                return false;
        }
        return scan > 0 && !(scan >= ScalarInput.ISV_KEY_MODE_INVALID && scan <= ScalarInput.ISV_KEY_MODE_CUSTOM3);
    }

    /** the new key and C1 change places when it had something to do before */
    private int mapped(int scan) {
        if (scan == levelsKey) return ScalarInput.ISV_KEY_CUSTOM1;
        return scan == ScalarInput.ISV_KEY_CUSTOM1 && (levelsKey == ScalarInput.ISV_KEY_FN || levelsKey == ScalarInput.ISV_KEY_PLAY) ? levelsKey : scan;
    }

    /** how long keys had to wait for this thread, and how long what they do takes, for the log */
    private int keys, keyWait, keyMost, keyWork;
    private void keyLog() {
        if (keys > 0) Card.log("keys: " + keys + ", waited " + keyWait / keys + " ms, at most " + keyMost + ", took " + keyWork / keys + "; screen drawn " + osd.draws + " times in " + osd.drawMs / Math.max(1, osd.draws) + " ms, at most " + osd.drawMost);
        keys = keyWait = keyMost = keyWork = osd.draws = osd.drawMs = osd.drawMost = 0;
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        long t = SystemClock.uptimeMillis();
        int waited = (int) Math.max(0, Math.min(60000, t - e.getEventTime()));
        keys++;
        keyWait += waited;
        keyMost = Math.max(keyMost, waited);
        boolean b = keyDown(code, e);
        keyWork += (int) (SystemClock.uptimeMillis() - t);
        if (keys >= 50) keyLog();
        return b;
    }

    private boolean keyDown(int code, KeyEvent e) {
        int scan = e.getScanCode();
        if (e.getRepeatCount() == 0 && canBeLevelsKey(scan)) Card.log("key " + scan);
        if (learning) {
            if (e.getRepeatCount() > 0 || scan == ScalarInput.ISV_KEY_S1_1 || scan == ScalarInput.ISV_KEY_S1_2) return true;
            learning = false;
            message("");
            if (canBeLevelsKey(scan)) { levelsKey = scan; message(Text.get("key.set", keyName(scan))); }
            else if (scan != ScalarInput.ISV_KEY_MENU && scan != ScalarInput.ISV_KEY_SK1 && scan != ScalarInput.ISV_KEY_DELETE && scan != ScalarInput.ISV_KEY_SK2) message(Text.get("key.no"));
            refresh();
            return true;
        }
        return key(mapped(scan), e.getRepeatCount()) || super.onKeyDown(code, e);
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        switch (mapped(e.getScanCode())) {
            case ScalarInput.ISV_KEY_S1_1: case ScalarInput.ISV_KEY_S1_2: case ScalarInput.ISV_KEY_S2: case ScalarInput.ISV_KEY_ENTER:
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1: case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2:
            case ScalarInput.ISV_KEY_FN: case ScalarInput.ISV_KEY_PLAY: case ScalarInput.ISV_KEY_CUSTOM1:
                return true;
        }
        return super.onKeyUp(code, e);
    }

    private boolean key(int scan, int repeat) {
        lookOn();
        if (typing != null) { typeKey(scan, repeat); return true; }
        if (edit != null) {
            if (scan != ScalarInput.ISV_KEY_S2 && scan != ScalarInput.ISV_KEY_CUSTOM1) { editKey(scan, repeat); return true; }
            endEdit(true);                                     // and on with what these do
            if (state == PICK) return true;
        }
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
                else if (guide) { guide = false; refresh(); }
                else if (levels && state == STACK) beginEdit(SLIDER + osd.sliderAt);
                else if (state == BROWSE) { photoZoom((osd.zoom + 1) % 3); refresh(); }
                else if (state == PICK) { pick(); refresh(); }
                else if (state == LIVE && files()) openRaws();
                else if (state == LIVE) { if (cam != null && free()) cam.cycleMagnifier(); if (focus != null) focus.forget(); refresh(); }
                else if (state == STACK && mode == REMOTE) { setThrough(!through); refresh(); }
                else if (state == STACK && !drawn()) { /* there is nothing to enlarge */ }
                else if (state == STACK) {
                    int z = through ? 0 : view[Native.P_ZOOM] + 1;          // whole, 1:1, 2:1, and while the live view is stacked that itself
                    boolean t = z == 3 && mode == VIEW && shooting;
                    if (t != through) lookThrough(t);
                    view[Native.P_ZOOM] = z % 3;
                    view[Native.P_PANX] = view[Native.P_PANY] = 512; display(); }
                return true;
            case ScalarInput.ISV_KEY_MENU: case ScalarInput.ISV_KEY_SK1:
                if (state == BROWSE) { closePictures(); refresh(); }
                else if (state == PICK) { closeRaws(); refresh(); }
                else if (guide && !menuOpen) { guide = false; refresh(); }
                else if (levels && !menuOpen) { levels = false; refresh(); }
                else if (menuOpen && closePage()) refresh();
                else if (state != DARK) { menuOpen = !menuOpen; refresh(); }
                return true;
            case ScalarInput.ISV_KEY_S2:
                Card.log("key shutter");
                closeMenu();
                guide = false;
                if (state == PICK && !pick()) { refresh(); return true; }
                startOrStop();
                return true;
            case ScalarInput.ISV_KEY_DELETE: case ScalarInput.ISV_KEY_SK2: Card.log("key trash"); back(); return true;
            case ScalarInput.ISV_KEY_FN: osd.showText = !osd.showText; osd.invalidate(); return true;
            case ScalarInput.ISV_KEY_CUSTOM1:
                if (state == PICK) { if (raws.count > 0 && !raws.searching) beginEdit(M_FIRST); return true; }
                closeMenu();
                if (levels) { levels = false; refresh(); } else if (state == STACK) openLevels();
                else if (focus != null) { endFocus(); refresh(); } else if (!files()) startFocus();
                return true;
            case ScalarInput.ISV_KEY_PLAY:
                if (state == STACK) engine.save(false);
                else if (state == BROWSE) { closePictures(); refresh(); }
                else if (focus != null) { focus.forget(); refresh(); }
                else if (state == LIVE) { closeMenu(); openPictures(); }
                return true;
            default: return false;
        }
    }

    /** trash: one step back - menu, shooting, stack, app */
    private void back() {
        if (menuOpen) { if (!closePage()) menuOpen = false; }
        else if (guide) guide = false;
        else if (levels) levels = false;
        else if (focus != null) endFocus();
        else if (state == BROWSE) closePictures();
        else if (state == PICK) { if (raws.from >= 0) raws.unbegin(); else closeRaws(); }
        else if (state == DARK) { stopShooting(); engine.cancel(); message(Text.get(flat ? "msg.flat.cancelled" : "msg.darkcancelled")); darkOver(); }
        else if (state == STACK && mode != REMOTE && (shooting || engine.pending() > 0)) { setThrough(false); stopShooting(); engine.cancel(); engine.endFilm(); }
        else if (state == STACK) endStack();
        else { finish(); return; }
        refresh();
    }

    private void arrow(int dx, int dy) {
        if (menuOpen) {
            if (dy != 0) menuMove(dy); else menuChange(dx);
        } else if (levels && state == STACK) {
            if (dy != 0) { osd.sliderAt = (osd.sliderAt + dy + 5) % 5; refresh(); } else slide(dx);
        } else if (state == PICK) raws.step(dx + dy * 10);
        else if (state == BROWSE) {
            if (osd.zoom == 0) { if (dx != 0) pictures.step(dx); return; }
            osd.panX = step(osd.panX, dx * 80 / osd.zoom, 0, 1024);
            osd.panY = step(osd.panY, dy * 80 / osd.zoom, 0, 1024);
            osd.invalidate();
        } else if (state == LIVE) { if (cam != null && cam.magnified()) { if (free()) cam.pan(dx, dy); } else if (focus != null && dx != 0) { focus.other(); refresh(); } }
        else if (state == STACK && drawn()) {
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
        if (state == PICK) { raws.step(which == 0 ? d * 10 : d); return; }
        if (levels && state == STACK) { slide(d); return; }
        if (state == LIVE) { if (cam != null) { changeExposure(which == 0 ? SHUTTER : ISO, d); } }
        else if (state == STACK && !drawn()) { if (cam != null && !files() && !shooting) changeExposure(which == 0 ? SHUTTER : ISO, d); }
        else if (state == STACK) {
            int k = which == 0 ? Native.P_STRETCH : which == 1 ? Native.P_BLACK : Native.P_SAT;
            view[k] = step(view[k], d, 0, 10);
            display();
        }
    }
}
