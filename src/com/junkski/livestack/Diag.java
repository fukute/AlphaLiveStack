package com.junkski.livestack;

import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;

/**
 * Finding out on the next start why the app went away: Java exceptions go to LOG.TXT, native crashes to CRASH.TXT
 * (jni/crash.c), and what Android itself said about it is copied from its log buffer to LOGCAT.TXT.
 * When the camera closes the app in the middle of a shot, the same goes to CLOSED1.TXT and CLOSED2.TXT there and then.
 */
final class Diag {
    private Diag() {}

    static final String CLOSED = "---- closed";

    private static String tail(int max) {
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(new File(Card.dir(), "LOG.TXT"), "r");
            byte[] b = new byte[(int) Math.min(max, r.length())];
            r.seek(r.length() - b.length);
            r.readFully(b);
            return new String(b, "UTF-8");
        } catch (Throwable t) { return ""; }
        finally { if (r != null) try { r.close(); } catch (Exception e) { /* read only */ } }
    }

    /** true when the run before this one did not end through onPause. A save may still log a line after that. */
    static boolean endedBadly() {
        String s = tail(4000);
        return s.length() > 0 && s.lastIndexOf(CLOSED) < Math.max(0, Math.max(s.lastIndexOf(" resume\r"), s.lastIndexOf("---- Alpha")));
    }

    /** true when the last thing the run before this one did was to take a shot: the camera itself restarted */
    static boolean diedShooting() {
        String s = tail(700);
        return s.lastIndexOf(" shoot: ") > Math.max(s.lastIndexOf(" frame "), s.lastIndexOf(" key trash"));
    }

    /** the battery was all but empty at the last shot, which is reason enough to go off */
    static boolean flatBattery() {
        String s = tail(4000), key = "battery ";
        int at = s.lastIndexOf(key), v = 0, i = at + key.length();
        while (at >= 0 && i < s.length() && Character.isDigit(s.charAt(i))) v = v * 10 + s.charAt(i++) - '0';
        return at >= 0 && v <= 10;
    }

    /** the settings of Live with which the run before this one died, before the first picture; -1 when it was something else */
    static int diedLive() {
        String s = tail(700), key = " live: open, way ";
        int at = s.lastIndexOf(key);
        return at < 0 || s.indexOf(" live: ", at + key.length()) > 0 || s.length() <= at + key.length() ? -1 : s.charAt(at + key.length()) - '0';
    }

    static void catchExceptions() {
        final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                StringWriter s = new StringWriter();
                e.printStackTrace(new PrintWriter(s, true));
                Wifi.crashed();
                Card.logNow("CRASH in " + t.getName() + ": " + s);
                if (system != null) system.uncaughtException(t, e);
            }
        });
    }

    /** the app is being closed in the middle of a shot, and not by its user: what does the camera say about it? */
    static void interrupted(final String when) {
        new Thread("report") { public void run() {
            Card.logNow("closed while shooting, " + when + ": see CLOSED1.TXT");
            closing("CLOSED1.TXT");                            // at once, as the camera may be about to restart
            try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
            closing("CLOSED2.TXT");                            // and what came after
            Card.logNow("closed while shooting: CLOSED2.TXT written");
        } }.start();
    }

    /** in files of their own, which the next start does not write over */
    private static void closing(String name) {
        File f = new File(Card.dir(), name);
        save(f, false, "logcat", "-d", "-v", "threadtime");
        save(f, true, "logcat", "-d", "-b", "events", "-v", "threadtime");
        save(f, true, "dmesg");
    }

    /** off the UI thread: some of these take a while */
    static void report(final boolean endedBadly) {
        new Thread("report") { public void run() {
            if (endedBadly) {
                save(new File(Card.dir(), "LOGCAT.TXT"), "logcat", "-d", "-v", "threadtime");
                save(new File(Card.dir(), "DMESG.TXT"), "dmesg");
                Card.logNow("the run before this one ended without closing: see LOGCAT.TXT, DMESG.TXT, CRASH.TXT");
            }
            StringBuilder b = new StringBuilder("device " + Build.MANUFACTURER + " " + Build.MODEL + " android " + Build.VERSION.RELEASE);
            lines(b, "/proc/version", 1);
            lines(b, "/proc/meminfo", 40);
            lines(b, "/proc/cpuinfo", 40);
            lines(b, "/sys/module/lowmemorykiller/parameters/minfree", 1);
            lines(b, "/sys/module/lowmemorykiller/parameters/adj", 1);
            lines(b, "/proc/self/oom_adj", 1);
            Card.logNow(b.toString());
        } }.start();
    }

    static String meminfo = "/proc/meminfo";                  // the tests have one of their own

    /** what Linux could still give out, in KB: free memory and the file cache. -1 when unknown */
    static int availableKb() {
        int free = -1, files = 0, cached = 0;
        for (String l : text(meminfo, 40).split("\n")) {
            String[] f = l.trim().split("\\s+");
            if (f.length < 2) continue;
            try {
                if (f[0].equals("MemFree:")) free = Integer.parseInt(f[1]);
                else if (f[0].equals("Active(file):") || f[0].equals("Inactive(file):")) files += Integer.parseInt(f[1]);
                else if (f[0].equals("Cached:")) cached = Integer.parseInt(f[1]);
            } catch (NumberFormatException e) { /* not a number we need */ }
        }
        return free < 0 ? -1 : free + (files > 0 ? files : cached / 2);
    }

    static String memory() { return " available " + availableKb() + " KB, own " + text("/proc/self/statm", 1).trim() + faults(); }

    /** how often anything had to wait for a page of memory from the disk since the camera was turned on: a jump says that memory is short */
    private static String faults() { String v = text("/proc/vmstat", 120); int i = v.indexOf("pgmajfault "), j = v.indexOf("\r", i); return i < 0 ? "" : ", waits " + v.substring(i + 11, j < 0 ? v.length() : j).trim(); }

    private static String text(String file, int max) { StringBuilder b = new StringBuilder(); lines(b, file, max); return b.toString(); }

    private static void lines(StringBuilder b, String file, int max) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(file), 1024);
            String l;
            for (int i = 0; i < max && (l = r.readLine()) != null; i++) b.append("\r\n  ").append(l);
        } catch (Throwable t) { b.append("\r\n  ").append(file).append(": ").append(t.getMessage()); }
        finally { if (r != null) try { r.close(); } catch (Exception e) { /* read only */ } }
    }

    private static void save(File to, String... command) { save(to, false, command); }

    private static void save(File to, boolean append, String... command) {
        FileOutputStream o = null;
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            InputStream in = p.getInputStream();
            o = new FileOutputStream(to, append);
            if (append) o.write("\r\n======== ".concat(command[0]).concat("\r\n").getBytes());
            byte[] b = new byte[16384];
            int n, total = 0;
            while ((n = in.read(b)) > 0 && total < 2 << 20) { o.write(b, 0, n); total += n; }
            p.destroy();
        } catch (Throwable t) { Card.logNow("report: " + command[0] + ": " + t); }
        finally { if (o != null) try { o.close(); } catch (Exception e) { Card.logNow("report: " + e); } }
    }
}
