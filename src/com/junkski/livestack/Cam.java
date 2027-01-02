package com.junkski.livestack;

import android.hardware.Camera;
import android.os.SystemClock;
import android.util.Pair;
import android.view.SurfaceHolder;

import com.sony.scalar.hardware.CameraEx;

import java.util.ArrayList;
import java.util.List;

/**
 * The camera's settings and shots (its live-view pictures are in Live, its screens in Screen). What a body lacks is logged and skipped, one setting at a
 * time, so that a single unsupported parameter does not take the others down with it.
 */
final class Cam {
    interface Events {
        /** status 0 = exposed, 1 = cancelled, 2 = error; any thread */
        void onShutter(int status);
        void onExposureChanged();
        /** a shot has been written to the card; any thread */
        void onStored(int status, String folder, String file);
    }

    private interface Change { void apply(Camera.Parameters p, CameraEx.ParametersModifier m) throws Throwable; }

    /** Some bodies restart when an app takes a shot with RAW alone (seen on the α6000 and α5000), so that is not the default */
    private static final String RAW = "raw", RAW_JPEG = "rawjpeg";

    private CameraEx ex;
    private Camera camera;
    private final Events events;
    private String oldFormat, oldFocus, oldScene, oldDrive, oldArea, oldSlow;
    private boolean oldSilent, oldLenr, haveSilent, haveLenr, haveRawJpeg = true, rawOnly;
    private int refusals;
    private int oldReview = -1;
    private CameraEx.AutoPictureReviewControl review;
    private volatile int n = 1, d = 1, aperture;             // aperture: hundredths, 0 when the camera cannot set it
    private List<Integer> isos = new ArrayList<Integer>();
    private int iso;
    // white balance: as the camera had it, until the user chooses another one here
    static final String KELVIN = "color-temp";
    private final List<String> wbs = new ArrayList<String>();
    private String oldWb, wb;                                // wb: null for the camera's own
    private int oldKelvin, kelvin = 5500, kelvinLow = 2500, kelvinHigh = 9900;
    private int mag, magIndex = -1, panX, panY;
    private List<Integer> mags = new ArrayList<Integer>();

    Cam(Events e) { events = e; }

    boolean open() {
        try {
            ex = CameraEx.open(0, null);
            camera = ex.getNormalCamera();
        } catch (Throwable t) {
            Card.log("camera: open failed: " + t);
            ex = null;
            return false;
        }
        readOld();
        listen();
        return true;
    }

    private Camera.Parameters now() { return camera.getParameters(); }

    private void readOld() {
        try {
            Camera.Parameters p = now();
            CameraEx.ParametersModifier m = ex.createParametersModifier(p);
            oldFocus = p.getFocusMode();
            oldScene = p.getSceneMode();
            try { oldFormat = m.getPictureStorageFormat(); } catch (Throwable t) { Card.log("camera: format? " + t); }
            try { oldDrive = m.getDriveMode(); } catch (Throwable t) { Card.log("camera: drive? " + t); }
            try { haveLenr = m.isSupportedLongExposureNR(); oldLenr = haveLenr && m.getLongExposureNR(); } catch (Throwable t) { haveLenr = false; }
            try { haveSilent = m.isSupportedSilentShutterMode(); oldSilent = haveSilent && m.isSilentShutterMode(); } catch (Throwable t) { haveSilent = false; }
            try { if (m.isApscModeSupported()) oldArea = m.getApscMode(); } catch (Throwable t) { Card.log("camera: aps-c? " + t); }
            try { if (m.isSupportedSlowShutterLiveviewMode()) oldSlow = m.getSlowShutterLiveviewMode(); } catch (Throwable t) { Card.log("camera: slow live view? " + t); }
            try { for (Object o : m.getSupportedISOSensitivities()) if ((Integer) o > 0) isos.add((Integer) o); } catch (Throwable t) { Card.log("camera: isos? " + t); }
            try { for (Object o : m.getSupportedPreviewMagnification()) if ((Integer) o > 0) mags.add((Integer) o); } catch (Throwable t) { Card.log("camera: mags? " + t); }
            try {
                oldWb = p.getWhiteBalance();
                if (p.getSupportedWhiteBalance() != null) for (String s : p.getSupportedWhiteBalance()) if (Text.has("wb." + s)) wbs.add(s);
                oldKelvin = m.getColorTemperatureForWhiteBalance();
                int a = m.getMinColorTemperatureForWhiteBalance(), b = m.getMaxColorTemperatureForWhiteBalance();
                if (a > 0 && b > a) { kelvinLow = a; kelvinHigh = b; }
                if (oldKelvin >= kelvinLow && oldKelvin <= kelvinHigh) kelvin = oldKelvin;
                Card.log("camera: white balance " + oldWb + " " + oldKelvin + "K of " + p.getSupportedWhiteBalance() + " " + kelvinLow + "-" + kelvinHigh + "K");
            } catch (Throwable t) { Card.log("camera: white balance? " + t); }
            Card.log("camera: focus " + oldFocus + " scene " + oldScene + " aps-c " + oldArea + " slow live view " + oldSlow + " format " + oldFormat + " drive " + oldDrive
                    + " lenr " + haveLenr + "/" + oldLenr + " silent " + haveSilent + "/" + oldSilent + " isos " + isos + " mags " + mags);
            try { Card.log("camera: formats " + m.getSupportedPictureStorageFormats()); haveRawJpeg = m.getSupportedPictureStorageFormats().contains(RAW_JPEG); } catch (Throwable t) { /* log only */ }
        } catch (Throwable t) { Card.log("camera: read settings: " + t); }
    }

    private void set(String what, Change c) {
        if (ex == null) return;
        try {
            Camera.Parameters p = ex.createEmptyParameters();
            c.apply(p, ex.createParametersModifier(p));
            camera.setParameters(p);
        } catch (Throwable t) { Card.log("camera: set " + what + ": " + t); }
    }

    /** manual exposure, manual focus, single frames with RAW, no long-exposure NR */
    void configure(final boolean silent, boolean onlyRaw) {
        set("scene", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { p.setSceneMode(CameraEx.ParametersModifier.SCENE_MODE_MANUAL_EXPOSURE); } });
        set("focus", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { p.setFocusMode(CameraEx.ParametersModifier.FOCUS_MODE_MANUAL); } });
        set("drive", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setDriveMode(CameraEx.ParametersModifier.DRIVE_MODE_SINGLE); } });
        set("selftimer", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setSelfTimer(0); } });
        setRawOnly(onlyRaw);
        if (haveLenr) set("lenr", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setLongExposureNR(false); } });
        setSilent(silent);
        try {
            review = new CameraEx.AutoPictureReviewControl();
            ex.setAutoPictureReviewControl(review);
            oldReview = review.getPictureReviewTime();
            review.setPictureReviewTime(0);
        } catch (Throwable t) { Card.log("camera: review: " + t); }
        try {
            CameraEx.ParametersModifier m = ex.createParametersModifier(now());
            iso = m.getISOSensitivity();
            Pair s = m.getShutterSpeed();
            n = (Integer) s.first;
            d = (Integer) s.second;
            try { aperture = Math.max(0, m.getAperture()); } catch (Throwable t) { Card.log("camera: aperture? " + t); }
            Card.log("camera: ready, format " + m.getPictureStorageFormat() + " iso " + iso + " shutter " + n + "/" + d + " aperture " + aperture);
        } catch (Throwable t) { Card.log("camera: exposure? " + t); }
        if (iso == 0 && isos.contains(6400)) setIso(6400);
    }

    void setSilent(final boolean on) {
        if (haveSilent) set("silent", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setSilentShutterMode(on); } });
    }

    void setRawOnly(boolean on) {
        rawOnly = on || !haveRawJpeg;
        set("format", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setPictureStorageFormat(rawOnly ? RAW : RAW_JPEG); } });
    }

    /** the part of the sensor: 0 as set in the camera, 1 all of it, 2 APS-C */
    void setArea(int which) {
        if (oldArea == null) return;
        final String v = which == 1 ? CameraEx.ParametersModifier.APSC_MODE_OFF : which == 2 ? CameraEx.ParametersModifier.APSC_MODE_ON : oldArea;
        set("aps-c", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setApscMode(v); } });
    }

    /** live view exposed as long as the shutter speed says, instead of brightened short exposures */
    void setSlowLive(final boolean on) {
        if (oldSlow != null) set("slow live view", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) {
            m.setSlowShutterLiveviewMode(on ? CameraEx.ParametersModifier.SLOW_SHUTTER_LIVEVIEW_MODE_ON : CameraEx.ParametersModifier.SLOW_SHUTTER_LIVEVIEW_MODE_OFF); } });
    }

    boolean hasSlowLive() { return oldSlow != null; }

    /** for Live */
    CameraEx ex() { return ex; }

    private volatile boolean early;              // the word of the shutter that came too early, and no other yet

    private void shut(int status) {
        early = false;
        endShot();                               // at once and in the callback itself, as the apps known to work do
        exposedAt = SystemClock.uptimeMillis();
        busyUntil = exposedAt + (status == 0 ? WRITES : 800);
        events.onShutter(status);
    }

    boolean hasAreas() { return oldArea != null; }

    boolean canBeSilent() { return haveSilent; }

    private void listen() {
        try {
            ex.setShutterListener(new CameraEx.ShutterListener() {
                public void onShutter(int status, CameraEx c) {
                    long since = SystemClock.uptimeMillis() - startedAt;
                    if (status == 0 && exposureMs() >= 1000 && since < exposureMs() * 3L / 4) {      // the first of a row tells so 0.2 s after the order, and again when it is exposed
                        Card.log("camera: shutter after " + since + " ms, still exposing");
                        early = true;
                        return;
                    }
                    shut(status);
                }
            });
        } catch (Throwable t) { Card.log("camera: shutter listener: " + t); }
        try {
            ex.setShutterSpeedChangeListener(new CameraEx.ShutterSpeedChangeListener() {
                public void onShutterSpeedChange(CameraEx.ShutterSpeedInfo i, CameraEx c) {
                    int longer = i.currentShutterSpeed_d > 0 && d > 0 ? Float.compare((float) i.currentShutterSpeed_n / i.currentShutterSpeed_d, (float) n / d) : 0;
                    n = i.currentShutterSpeed_n;
                    d = i.currentShutterSpeed_d;
                    speed.told(Integer.signum(longer));
                    events.onExposureChanged();
                }
            });
        } catch (Throwable t) { Card.log("camera: speed listener: " + t); }
        try {
            ex.setApertureChangeListener(new CameraEx.ApertureChangeListener() {
                public void onApertureChange(CameraEx.ApertureInfo i, CameraEx c) {
                    int was = aperture;
                    aperture = Math.max(0, i.currentAperture);
                    iris.told(was > 0 && aperture > 0 ? Integer.signum(aperture - was) : 0);
                    events.onExposureChanged();
                }
            });
        } catch (Throwable t) { Card.log("camera: aperture listener: " + t); }
        try {
            ex.setStoreImageCompleteListener(new CameraEx.StoreImageCompleteListener() {
                public void onDone(int status, CameraEx.StoreImageInfo i, CameraEx c) { 
                    if (early && SystemClock.uptimeMillis() >= startedAt + exposureMs()) { Card.log("camera: stored without a word from the shutter"); shut(0); }
                    if (exposedAt >= startedAt) busyUntil = SystemClock.uptimeMillis() + 50;
                    events.onStored(status, i == null ? null : i.DirectoryName, i == null ? null : i.FileName);
                }
            });
        } catch (Throwable t) { Card.log("camera: store listener: " + t); }
    }

    void startPreview(SurfaceHolder h) {
        if (ex == null) return;
        try { if (h != null) camera.setPreviewDisplay(h); } catch (Throwable t) { Card.log("camera: preview display: " + t); }
        try { camera.startPreview(); } catch (Throwable t) { Card.log("camera: start preview: " + t); }
    }

    /** how long a shot may take to get onto the card when the camera does not say that it is there */
    private static final int WRITES = 6000;
    private volatile long busyUntil, startedAt, exposedAt;

    /** it exposes or writes a shot: no other orders now. Settings and previews at that time can make the whole camera restart */
    boolean busy() { return SystemClock.uptimeMillis() < busyUntil; }

    /** ends an exposure before its time; the camera says when it has, or is given a while */
    void cancel() { endShot(); busyUntil = Math.min(busyUntil, SystemClock.uptimeMillis() + WRITES); }

    /** before closing. The camera's word comes through the thread that waits here, so this goes by the time writing takes (1.3 to 1.6 s) */
    private void letItWrite() {
        if (!busy()) return;
        long t = SystemClock.uptimeMillis();
        if (startedAt > exposedAt) { endShot(); exposedAt = t; }
        SystemClock.sleep(Math.max(0, exposedAt + 2200 - t));
        Card.logNow("camera: waited " + (SystemClock.uptimeMillis() - t) + " ms for the last shot");
    }

    /** false when the camera would not take the order */
    boolean shoot() {
        if (ex == null) return false;
        long before = busyUntil;
        early = false;
        startedAt = SystemClock.uptimeMillis();
        busyUntil = startedAt + exposureMs() + 12000;
        // CameraEx's own call is the one other camera apps use. It refuses without a running preview; the plain
        // Android call does not, but must never be used with RAW alone.
        try {
            if (refusals >= 2 && !rawOnly) camera.takePicture(null, null, null); else ex.burstableTakePicture();
            refusals = 0;
            return true;
        } catch (Throwable t) { busyUntil = before; refusals++; Card.log("camera: shot refused: " + t); return false; }
    }

    /** the release of the shutter button; the camera keeps shooting-state until it hears it */
    void endShot() { if (ex != null) try { ex.cancelTakePicture(); } catch (Throwable t) { Card.log("camera: cancelTakePicture: " + t); } }

    /** The camera takes orders for one step this way or that, and tells its new value a little later. Which way makes it larger is seen from the
     * first step there is */
    private static final class Ladder {
        private volatile int owed, ordered, up, guess = 1;      // steps the camera has not told of; the last one asked for; which way makes it larger, 0 until one has been seen
        private volatile long at;

        void told(int larger) {
            if (ordered != 0 && larger != 0) up = larger * ordered;
            owed--;
            at = SystemClock.uptimeMillis();
        }

        /** the steps to ask for to get so many up or down; only a try of one while it is not known which way is which */
        int towards(int steps) {
            int k = up == 0 ? 1 : Math.abs(steps), way = Integer.signum(steps) * (up == 0 ? guess : up);
            if (up == 0) guess = -guess;                       // at the end of its range one way does nothing
            owed = k;
            at = SystemClock.uptimeMillis();
            return k * way;
        }

        /** the value it told is the one it will shoot with: all steps are made, or it has said nothing for a while */
        boolean settled() { return SystemClock.uptimeMillis() - at > (owed <= 0 ? 100 : 1000); }
    }
    private final Ladder speed = new Ladder(), iris = new Ladder();

    /** so many thirds of a stop from the speed there is to this one; positive: longer */
    int thirdsTo(float seconds) { return n <= 0 || d <= 0 ? 0 : (int) Math.round(3 * Math.log(seconds * d / n) / Math.log(2)); }

    /** towards a longer exposure or a shorter one */
    void lengthen(int thirds) { int k = speed.towards(thirds); for (int i = 0; i < Math.abs(k); i++) stepShutter(Integer.signum(k)); }
    boolean speedSettled() { return speed.settled(); }

    /** the same for the aperture, in hundredths of the f-number */
    int stopsTo(int f) { return f <= 0 || aperture <= 0 ? 0 : (int) Math.round(6 * Math.log((double) f / aperture) / Math.log(2)); }
    void stopDown(int thirds) { int k = iris.towards(thirds); for (int i = 0; i < Math.abs(k); i++) stepAperture(Integer.signum(k)); }
    boolean irisSettled() { return iris.settled(); }

    void stepShutter(int dir) {
        speed.ordered = dir;
        if (ex != null) try { if (dir > 0) ex.incrementShutterSpeed(); else ex.decrementShutterSpeed(); } catch (Throwable t) { Card.log("camera: shutter step: " + t); }
    }

    void stepAperture(int dir) {
        iris.ordered = dir;
        if (ex != null) try { if (dir > 0) ex.incrementAperture(); else ex.decrementAperture(); } catch (Throwable t) { Card.log("camera: aperture step: " + t); }
    }

    void stepIso(int dir) {
        if (isos.isEmpty()) return;
        int at = isos.indexOf(iso);
        if (at < 0) at = Math.max(0, isos.indexOf(6400)); else at = Math.max(0, Math.min(isos.size() - 1, at + dir));
        setIso(isos.get(at));
    }

    List<Integer> isos() { return isos; }

    void setIso(final int v) {
        set("iso", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setISOSensitivity(v); } });
        iso = v;
        events.onExposureChanged();
    }

    // ---- white balance: what the live view shows, and what the camera notes in a RAW for the colours of its picture
    boolean hasWb() { return !wbs.isEmpty(); }
    boolean hasKelvin() { return KELVIN.equals(wb); }
    /** the choice, to keep it for the next time: null for the camera's own */
    String wb() { return wb; }
    int kelvin() { return kelvin; }

    void setWb(String v, int k) {
        if (v != null && !wbs.contains(v)) return;
        wb = v;
        kelvin = Math.max(kelvinLow, Math.min(kelvinHigh, k));
        writeWb(v == null ? oldWb : v, v == null ? oldKelvin : kelvin);
    }

    private void writeWb(final String v, final int k) {
        if (v == null) return;
        set("white balance", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { p.setWhiteBalance(v); } });
        if (v.equals(KELVIN) && k > 0) set("colour temperature", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setColorTemperatureForWhiteBalance(k); } });
    }

    void stepWb(int d) {
        int n = wbs.size() + 1, at = (wb == null ? 0 : wbs.indexOf(wb) + 1) + d;      // the first is the camera's own
        at = (at % n + n) % n;
        setWb(at == 0 ? null : wbs.get(at - 1), kelvin);
    }

    void stepKelvin(int d) { if (hasKelvin()) setWb(wb, (kelvin + 50) / 100 * 100 + d * 100); }

    String wbText() { return wb == null ? Text.get("menu.area.0") : hasKelvin() ? kelvin + "K" : Text.get("wb." + wb); }

    int iso() { return iso; }
    int exposureMs() { return Names.exposureMs(n, d); }
    boolean bulb() { return n == 65535; }
    boolean hasAperture() { return aperture > 0; }
    int aperture() { return aperture; }
    String speed() { return n + "/" + d; }
    float seconds() { return d <= 0 ? 0 : (float) n / d; }
    String apertureText() { return Names.aperture(aperture); }
    /** to tell whether a stack would go on with the settings it began with */
    String settings() { return n + "/" + d + " " + iso + " " + aperture; }
    /** the same for the live view, whose colours are mixed by the camera */
    String liveSettings() { return settings() + " " + wb + " " + (hasKelvin() ? kelvin : 0); }
    String shutterText() { return Names.shutter(n, d); }

    // ---- focusing magnifier
    void cycleMagnifier() {
        if (ex == null || mags.isEmpty()) return;
        magIndex = magIndex + 1 >= mags.size() ? -1 : magIndex + 1;
        applyMagnifier();
    }

    void magnifierOff() { if (magIndex >= 0) { magIndex = -1; applyMagnifier(); } }
    boolean magnified() { return magIndex >= 0; }
    String magnifierText() { return magIndex < 0 ? "" : Text.get("magnified", magIndex + 1, mags.size()); }

    void pan(int dx, int dy) {
        panX = Math.max(-1000, Math.min(1000, panX + dx * 80));
        panY = Math.max(-1000, Math.min(1000, panY + dy * 80));
        applyMagnifier();
    }

    private void applyMagnifier() {
        try {
            if (magIndex < 0) ex.stopPreviewMagnification();
            else ex.setPreviewMagnification(mags.get(magIndex), new Pair<Integer, Integer>(panX, panY));
        } catch (Throwable t) { Card.log("camera: magnifier: " + t); }
    }

    void close() {
        if (ex == null) return;
        letItWrite();
        magnifierOff();
        set("scene back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { if (oldScene != null) p.setSceneMode(oldScene); } });
        set("focus back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { if (oldFocus != null) p.setFocusMode(oldFocus); } });
        set("drive back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { if (oldDrive != null) m.setDriveMode(oldDrive); } });
        set("format back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { if (oldFormat != null) m.setPictureStorageFormat(oldFormat); } });
        if (haveLenr) set("lenr back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setLongExposureNR(oldLenr); } });
        setSilent(oldSilent);
        if (wb != null) writeWb(oldWb, oldKelvin);
        setArea(0);
        if (oldSlow != null) set("slow live view back", new Change() { public void apply(Camera.Parameters p, CameraEx.ParametersModifier m) { m.setSlowShutterLiveviewMode(oldSlow); } });
        try { if (review != null && oldReview >= 0) review.setPictureReviewTime(oldReview); ex.setAutoPictureReviewControl(null); } catch (Throwable t) { Card.log("camera: review back: " + t); }
        try { camera.stopPreview(); } catch (Throwable t) { /* already stopped */ }
        try { ex.release(); } catch (Throwable t) { Card.log("camera: release: " + t); }
        ex = null;
        camera = null;
    }
}
