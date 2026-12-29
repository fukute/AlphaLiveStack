package com.junkski.livestack;

import android.os.Environment;
import android.os.StatFs;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The memory card: the camera's DCIM folders, this app's folder (8.3 names only), and the log. */
final class Card {
    private Card() {}

    static File root() { return Environment.getExternalStorageDirectory(); }
    static File dir() { File d = new File(root(), "LIVESTK"); d.mkdirs(); return d; }

    static synchronized void log(String s) {
        try {
            File f = new File(dir(), "LOG.TXT");
            FileWriter w = new FileWriter(f, f.length() < 512 * 1024);
            w.write(android.os.SystemClock.uptimeMillis() + " " + s + "\r\n");
            w.close();
        } catch (Throwable t) { /* no card: nothing to do about it */ }
    }

    static long freeMb() {
        try { StatFs s = new StatFs(root().getPath()); return (long) s.getAvailableBlocks() * s.getBlockSize() >> 20; }
        catch (Throwable t) { return -1; }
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

    static File newest() { List<File> l = newestRaws(1); return l.isEmpty() ? null : l.get(0); }

    /** next free ST0001-style name, without extension */
    static File nextResult() {
        File d = dir();
        int top = 0;
        String[] names = d.list();
        if (names != null) for (String n : names)
            if (n.length() == 10 && n.toUpperCase(Locale.US).startsWith("ST"))
                try { top = Math.max(top, Integer.parseInt(n.substring(2, 6))); } catch (NumberFormatException e) { /* not ours */ }
        return new File(d, String.format(Locale.US, "ST%04d", top % 9999 + 1));
    }

    static File dark(int tag) { return new File(dir(), String.format(Locale.US, "DK%06X.DAT", tag & 0xffffff)); }
}
