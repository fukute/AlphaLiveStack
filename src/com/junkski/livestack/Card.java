package com.junkski.livestack;

import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The memory card: the camera's DCIM folders, this app's folder (8.3 names only), and the log. */
final class Card {
    private Card() {}

    static File root() { return Environment.getExternalStorageDirectory(); }
    static File dir() { File d = new File(root(), "LIVESTK"); d.mkdirs(); return d; }

    /** The card can be busy for seconds while the camera saves a shot, so the UI thread never touches it: this one does */
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile Thread ui;
    private static volatile long free = -1;

    static void uiThread() { ui = Thread.currentThread(); }

    static void log(String s) {
        final String l = SystemClock.uptimeMillis() + " " + s;
        if (Thread.currentThread() != ui) write(l);
        else IO.execute(new Runnable() { public void run() { write(l); } });
    }

    /** on the card when this returns, whatever the thread: for the last words of a run */
    static void logNow(String s) { write(SystemClock.uptimeMillis() + " " + s); }

    private static synchronized void write(String l) {
        Log.i("LiveStack", l);                                  // for adb logcat
        try {
            File f = new File(dir(), "LOG.TXT");
            FileWriter w = new FileWriter(f, f.length() < 512 * 1024);
            w.write(l + "\r\n");
            w.close();
        } catch (Throwable t) { /* no card: nothing to do about it */ }
    }

    /** as of the last updateFree(); -1 when unknown */
    static long freeMb() { return free; }

    static void updateFree() {
        IO.execute(new Runnable() { public void run() {
            try { StatFs s = new StatFs(root().getPath()); free = (long) s.getAvailableBlocks() * s.getBlockSize() >> 20; }
            catch (Throwable t) { free = -1; }
        } });
    }

    static boolean isRaw(String n) {
        return n.length() == 12 && n.toUpperCase(Locale.US).endsWith(".ARW") && Names.number(n) >= 0;
    }

    /** DCF folders, oldest first */
    private static List<File> folders() {
        List<File> out = new ArrayList<File>();
        File[] all = new File(root(), "DCIM").listFiles();
        if (all != null) for (File f : all) if (Names.folder(f.getName()) > 0 && f.isDirectory()) out.add(f);
        Collections.sort(out);
        return out;
    }

    /** the newest {@code max} RAW files, oldest first */
    static List<File> newestRaws(int max) {
        List<File> out = new ArrayList<File>(), dirs = folders();
        for (int d = dirs.size() - 1; d >= 0 && out.size() < max; d--) {
            String[] names = dirs.get(d).list();
            if (names == null) continue;
            List<String> raws = new ArrayList<String>();
            for (String n : names) if (isRaw(n)) raws.add(n);
            Collections.sort(raws, Names.BY_NUMBER);
            for (int i = raws.size() - 1; i >= 0 && out.size() < max; i--) out.add(new File(dirs.get(d), raws.get(i)));
        }
        Collections.reverse(out);
        return out;
    }

    /** all of them, oldest first */
    static List<File> raws() { return newestRaws(Integer.MAX_VALUE); }

    static File newest() { List<File> l = newestRaws(1); return l.isEmpty() ? null : l.get(0); }

    /** next free name like ST0001, without extension */
    static File nextResult() { return next("ST"); }
    static File nextMovie() { return new File(next("TL").getPath() + ".MOV"); }

    private static File next(String kind) {
        File d = dir();
        int top = 0;
        String[] names = d.list();
        if (names != null) for (String n : names)
            if (n.length() == 10 && n.toUpperCase(Locale.US).startsWith(kind))
                try { top = Math.max(top, Integer.parseInt(n.substring(2, 6))); } catch (NumberFormatException e) { /* not ours */ }
        return new File(d, String.format(Locale.US, "%s%04d", kind, top % 9999 + 1));
    }

    /** the JPEGs of the saved stacks, oldest first */
    static List<File> results() { return ours("ST[0-9]{4}\\.JPG"); }
    /** the films */
    static List<File> movies() { return ours("TL[0-9]{4}\\.MOV"); }

    private static List<File> ours(String pattern) {
        List<File> out = new ArrayList<File>();
        String[] names = dir().list();
        if (names != null) for (String n : names) if (n.length() == 10 && n.toUpperCase(Locale.US).matches(pattern)) out.add(new File(dir(), n));
        Collections.sort(out);
        return out;
    }

    static File flat(int tag) { return new File(dir(), String.format(Locale.US, "FL%06X.DAT", tag & 0xffffff)); }
    static File dark(int tag) { return new File(dir(), String.format(Locale.US, "DK%06X.DAT", tag & 0xffffff)); }
}
