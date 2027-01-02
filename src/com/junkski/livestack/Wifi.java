package com.junkski.livestack;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;

import com.sony.wifi.direct.DirectConfiguration;
import com.sony.wifi.direct.DirectManager;

import java.util.List;

/**
 * The camera on a network: as an access point of its own (Sony's "Direct" mode, which needs nothing else in the field)
 * or on one that is registered in the camera's menu. Everything on the UI thread.
 */
final class Wifi {
    static final int OFF = 0, STARTING = 1, READY = 2, FAILED = 3;
    private static final String OWN_ADDRESS = "192.168.122.1";
    private static final int PATIENCE = 45000;

    interface Listener { void onWifi(); }

    private final Context context;
    private final Listener listener;
    private final Handler h = new Handler();
    private WifiManager wifi;
    private DirectManager direct;
    private DirectConfiguration asked;
    private boolean wasOn, grouped, registered;
    private int tries;

    /** When the radio was last told to go off, and whether it was to stay on. It takes its time, and a network begun meanwhile fails */
    private static long offAt = -60000;
    private static boolean leftOn;

    int state = OFF;
    boolean own;
    /** name and password of the camera's own network, or the name of the one it is on */
    String name = "", password = "", address = "";
    /** why it failed: a key of Text */
    String problem = "";

    /** so that a crash does not leave the radio on */
    private static WifiManager toTurnOff;

    Wifi(Context c, Listener l) { context = c; listener = l; }

    void start(boolean ownNetwork) {
        stop();
        own = ownNetwork;
        name = password = address = problem = "";
        grouped = false;
        asked = null;
        tries = 0;
        state = STARTING;
        try {
            if (Settings.System.getInt(context.getContentResolver(), Settings.System.AIRPLANE_MODE_ON, 0) != 0) { fail("wifi.airplane"); return; }
        } catch (Throwable t) { Card.log("wifi: airplane? " + t); }
        begin.run();
        if (state == STARTING) h.postDelayed(late, PATIENCE);
    }

    private final Runnable begin = new Runnable() { public void run() {
        if (state != STARTING) return;
        try {
            WifiManager w = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            DirectManager d = (DirectManager) context.getSystemService(DirectManager.WIFI_DIRECT_SERVICE);
            if (SystemClock.uptimeMillis() - offAt < 8000 && !down(w, d)) { h.postDelayed(this, 250); return; }
            wifi = w;
            wasOn = wifi.isWifiEnabled();
            IntentFilter f = new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
            if (own) {
                direct = d;
                f.addAction(DirectManager.DIRECT_STATE_CHANGED_ACTION);
                f.addAction(DirectManager.GROUP_CREATE_SUCCESS_ACTION);
                f.addAction(DirectManager.GROUP_CREATE_FAILURE_ACTION);
                f.addAction(DirectManager.STA_CONNECTED_ACTION);
                f.addAction(DirectManager.STA_DISCONNECTED_ACTION);
                if (direct == null) { fail("wifi.nodirect"); return; }
            } else f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            context.registerReceiver(receiver, f);
            registered = true;
            toTurnOff = wasOn ? null : wifi;
            Card.log("wifi: " + (own ? "own network" : "registered network") + ", was " + (wasOn ? "on" : "off") + ", on " + wifi.setWifiEnabled(true));
            if (own) {
                Card.log("wifi: direct " + direct.setDirectEnabled(true) + " state " + direct.getDirectState());
                if (direct.getDirectState() == DirectManager.DIRECT_STATE_ENABLED) group();
            } else connected();
        } catch (Throwable t) { Card.log("wifi: " + t); fail("wifi.failed"); }
    } };

    /** what was turned off is off by now */
    private static boolean down(WifiManager w, DirectManager d) {
        int s = w.getWifiState();
        if (!leftOn && s != WifiManager.WIFI_STATE_DISABLED && s != WifiManager.WIFI_STATE_UNKNOWN) return false;
        if (d == null) return true;
        int k = d.getDirectState();
        return k == DirectManager.DIRECT_STATE_DISABLED || k == DirectManager.DIRECT_STATE_UNKNOWN;
    }

    private final Runnable late = new Runnable() { public void run() {
        if (state != STARTING) return;
        int known = 0;
        try { List<?> l = wifi.getConfiguredNetworks(); known = l == null ? 0 : l.size(); } catch (Throwable t) { Card.log("wifi: " + t); }
        fail(own ? "wifi.failed" : known == 0 ? "wifi.unregistered" : "wifi.noconnection");
    } };

    private void fail(String why) {
        Card.log("wifi: " + why);
        off();
        problem = why;
        state = FAILED;
        listener.onWifi();
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            try {
                String a = i.getAction();
                if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(a)) {
                    int s = i.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1);
                    Card.log("wifi: state " + s);
                    // turned on before the radio was up, Direct may have been refused
                    if (own && s == WifiManager.WIFI_STATE_ENABLED && state == STARTING && !direct.isDirectEnabled()) Card.log("wifi: direct again " + direct.setDirectEnabled(true));
                } else if (WifiManager.NETWORK_STATE_CHANGED_ACTION.equals(a)) connected();
                else if (DirectManager.DIRECT_STATE_CHANGED_ACTION.equals(a)) {
                    int s = i.getIntExtra(DirectManager.EXTRA_DIRECT_STATE, -1);
                    Card.log("wifi: direct state " + s);
                    if (s == DirectManager.DIRECT_STATE_ENABLED) group();
                } else if (DirectManager.GROUP_CREATE_SUCCESS_ACTION.equals(a)) {
                    DirectConfiguration d = null;
                    try { d = (DirectConfiguration) i.getParcelableExtra(DirectManager.EXTRA_DIRECT_CONFIG); } catch (Throwable t) { Card.log("wifi: " + t); }
                    if (d == null) d = asked;
                    if (d == null) { fail("wifi.failed"); return; }
                    ready(plain(d.getSsid()), plain(d.getPreSharedKey()), OWN_ADDRESS);
                } else if (DirectManager.GROUP_CREATE_FAILURE_ACTION.equals(a)) { Card.log("wifi: group failed " + i.getIntExtra(DirectManager.EXTRA_ERROR_CODE, -1)); again(); }
                else Card.log("wifi: " + a.substring(a.lastIndexOf('.') + 1));
            } catch (Throwable t) { Card.log("wifi: " + t); }
        }
    };

    /** the camera becomes the access point, with the name and password it uses with Sony's own apps */
    private void group() {
        if (grouped || state != STARTING) return;
        grouped = true;
        List<DirectConfiguration> l = direct.getConfigurations();
        boolean any = l != null && !l.isEmpty();
        asked = any ? l.get(l.size() - 1) : null;
        boolean ok = direct.startGo(any ? asked.getNetworkId() : DirectManager.PERSISTENT_GO);
        Card.log("wifi: group of " + (any ? l.size() : 0) + " known, " + ok);
        if (!ok) again();
    }

    /** the camera did not want to: twice more, after a while */
    private void again() {
        if (state != STARTING) return;
        if (++tries > 2) { fail("wifi.failed"); return; }
        h.postDelayed(groupAgain, 1500);
    }

    private final Runnable groupAgain = new Runnable() { public void run() {
        if (state != STARTING || direct == null) return;
        grouped = false;
        try {
            if (direct.getDirectState() == DirectManager.DIRECT_STATE_ENABLED) group();
            else Card.log("wifi: direct again " + direct.setDirectEnabled(true));
        } catch (Throwable t) { Card.log("wifi: " + t); fail("wifi.failed"); }
    } };

    private void connected() {
        WifiInfo i = wifi.getConnectionInfo();
        int ip = i == null ? 0 : i.getIpAddress();
        NetworkInfo.DetailedState s = i == null || i.getSupplicantState() == null ? null : WifiInfo.getDetailedStateOf(i.getSupplicantState());
        Card.log("wifi: " + s + (ip == 0 ? "" : " with an address"));
        if (ip != 0) ready(plain(i.getSSID()), "", (ip & 255) + "." + (ip >> 8 & 255) + "." + (ip >> 16 & 255) + "." + (ip >>> 24));
    }

    private void ready(String n, String p, String a) {
        if (state == READY && a.equals(address)) return;
        if (state != STARTING && state != READY) return;
        name = n;
        password = p;
        address = a;
        state = READY;
        h.removeCallbacks(late);
        Card.log("wifi: ready at " + a);                                   // neither name nor password goes into the log
        listener.onWifi();
    }

    private static String plain(String s) { return s == null ? "" : s.length() > 1 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s; }

    String url() { return "http://" + address + ":" + Web.PORT; }

    /** what a phone's camera understands as "join this network" */
    String join() { return "WIFI:T:WPA;S:" + escape(name) + ";P:" + escape(password) + ";;"; }
    private static String escape(String s) { return s.replaceAll("([\\\\;,:\"])", "\\\\$1"); }

    void stop() {
        if (state == OFF) return;
        off();
        state = OFF;
    }

    private void off() {
        h.removeCallbacks(late);
        h.removeCallbacks(begin);
        h.removeCallbacks(groupAgain);
        if (wifi != null) { offAt = SystemClock.uptimeMillis(); leftOn = wasOn; }
        if (registered) try { context.unregisterReceiver(receiver); } catch (Throwable t) { Card.log("wifi: " + t); }
        registered = false;
        if (direct != null) {
            try { if (grouped) direct.removeGroup(); } catch (Throwable t) { Card.log("wifi: " + t); }
            try { direct.setDirectEnabled(false); } catch (Throwable t) { Card.log("wifi: " + t); }
        }
        direct = null;
        if (wifi != null && !wasOn) try { wifi.setWifiEnabled(false); } catch (Throwable t) { Card.log("wifi: " + t); }
        wifi = null;
        toTurnOff = null;
        Card.log("wifi: off");
    }

    static void crashed() { if (toTurnOff != null) try { toTurnOff.setWifiEnabled(false); } catch (Throwable t) { /* nothing more to do */ } }
}
