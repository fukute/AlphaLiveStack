package com.junkski.livestack;

import com.sony.scalar.hardware.avio.DisplayManager;

import java.util.ArrayList;
import java.util.List;

/** Where the picture goes: the camera's screen, the finder or a television on HDMI. */
final class Screen {
    interface Listener { void onScreen(); }

    private DisplayManager m;
    private String before;                 // the one in use when the user chose another

    void open(final Listener l) {
        try {
            m = new DisplayManager();
            m.setDisplayStatusListener(new DisplayManager.DisplayEventListener() {
                public void onDeviceStatusChanged(int event) { Card.log("screen: event " + event); l.onScreen(); }
            });
        } catch (Throwable t) { Card.log("screen: " + t); }
    }

    private String active() { try { return m == null ? null : m.getActiveDevice(); } catch (Throwable t) { return null; } }

    /** what the camera says about its screens, for the log */
    void log(int width, int height) {
        if (m == null) return;
        StringBuilder b = new StringBuilder("screen: " + active() + ", app " + width + "x" + height);
        try {
            for (DisplayManager.DeviceStatus s : m.getAllDevicesStatus()) {
                b.append("; ").append(s.id).append(s.active ? " on" : " off").append(" format ").append(s.format).append(" 4k ").append(s.qfhdFormatSupported);
                DisplayManager.DeviceInfo i = m.getDeviceInfo(s.id);
                if (i != null) b.append(' ').append(i.res_w).append('x').append(i.res_h).append(" aspect ").append(i.aspect);
            }
            DisplayManager.VideoRect r = m.getDisplayedVideoRect();
            if (r != null) b.append("; live view at ").append(r.pxLeft).append(',').append(r.pxTop).append("..").append(r.pxRight).append(',').append(r.pxBottom);
        } catch (Throwable t) { b.append(' ').append(t); }
        Card.log(b.toString());
    }

    /** width to height of what the app's 4:3 drawing is stretched over */
    float aspect() {
        try {
            DisplayManager.DeviceInfo i = m.getDeviceInfo(m.getActiveDevice());
            if (i.aspect == DisplayManager.ASPECT_RATIO_16_9) return 16 / 9f;
            if (i.aspect == DisplayManager.ASPECT_RATIO_3_2) return 3 / 2f;
            if (i.aspect == DisplayManager.ASPECT_RATIO_5_3) return 5 / 3f;
            if (i.aspect == DisplayManager.ASPECT_RATIO_11_9) return 11 / 9f;
        } catch (Throwable t) { /* as on the camera's own screen */ }
        return 4 / 3f;
    }

    private static String key(String id) {
        return DisplayManager.DEVICE_ID_PANEL.equals(id) ? "screen.panel" : DisplayManager.DEVICE_ID_FINDER.equals(id) ? "screen.finder"
                : DisplayManager.DEVICE_ID_HDMI.equals(id) ? "screen.hdmi" : "screen.none";
    }

    String name() { return Text.get(key(active())); }

    /** the screens that are there: HDMI only with a television on it */
    private List<String> present() {
        List<String> l = new ArrayList<String>();
        l.add(DisplayManager.DEVICE_ID_PANEL);
        l.add(DisplayManager.DEVICE_ID_FINDER);
        for (DisplayManager.DeviceStatus s : m.getAllDevicesStatus())
            if (DisplayManager.DEVICE_ID_HDMI.equals(s.id) && (s.active || s.format != DisplayManager.HDMI_FMT_INVALID)) l.add(s.id);
        return l;
    }

    private int lights;

    /** Tries to keep the screen on while the camera exposes, when it turns it off by itself. Whether any of this does it is not known */
    void light() {
        if (m == null) return;
        String id = active(), what = "";
        try { m.setOSDOutput(id == null ? DisplayManager.DEVICE_ID_PANEL : id, DisplayManager.OSD_OUTPUT_ON); what = "osd "; } catch (Throwable t) { what = "osd: " + t + " "; }
        try { m.controlGraphicsOutputAll(true); what += "graphics"; } catch (Throwable t) { what += "graphics: " + t; }
        if (lights++ < 4) Card.logNow("screen: light " + id + ", " + what);
    }

    void next(int d) {
        if (m == null) return;
        try {
            List<String> l = present();
            String now = active(), to = l.get((Math.max(0, l.indexOf(now)) + d + l.size()) % l.size());
            if (before == null) before = now;
            Card.logNow("screen: " + now + " -> " + to);
            m.switchDisplayOutputTo(to);
        } catch (Throwable t) { Card.log("screen: switch: " + t); }
    }

    void close() {
        if (m == null) return;
        try { if (before != null && !before.equals(active()) && present().contains(before)) m.switchDisplayOutputTo(before); } catch (Throwable t) { Card.log("screen: back: " + t); }
        try { m.releaseDisplayStatusListener(); } catch (Throwable t) { Card.log("screen: " + t); }
        try { m.finish(); } catch (Throwable t) { Card.log("screen: " + t); }
        m = null;
        before = null;
    }
}
