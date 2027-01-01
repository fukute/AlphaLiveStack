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
 */
final class Diag {
    private Diag() {}

    static final String CLOSED = "---- closed";

    /** true when the run before this one did not end through onPause */
    static boolean endedBadly() {
        File f = new File(Card.dir(), "LOG.TXT");
        if (f.length() == 0) return false;
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(f, "r");
            byte[] b = new byte[(int) Math.min(200, r.length())];
            r.seek(r.length() - b.length);
            r.readFully(b);
            return !new String(b, "UTF-8").trim().endsWith(CLOSED);
        } catch (Throwable t) { return false; }
        finally { if (r != null) try { r.close(); } catch (Exception e) { /* read only */ } }
    }

    /** true when the last thing the run before this one did was to take a shot: the camera itself restarted */
    static boolean diedShooting() {
        try {
            File f = new File(Card.dir(), "LOG.TXT");
            RandomAccessFile r = new RandomAccessFile(f, "r");
            byte[] b = new byte[(int) Math.min(700, r.length())];
            r.seek(r.length() - b.length);
            r.readFully(b);
            r.close();
            String s = new String(b, "UTF-8");
            return s.lastIndexOf(" shoot: ") > Math.max(s.lastIndexOf(" frame "), s.lastIndexOf(" key trash"));
        } catch (Throwable t) { return false; }
    }

    static void catchExceptions() {
        final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                StringWriter s = new StringWriter();
                e.printStackTrace(new PrintWriter(s, true));
                Card.logNow("CRASH in " + t.getName() + ": " + s);
                if (system != null) system.uncaughtException(t, e);
            }
        });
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
            lines(b, "/proc/meminfo", 5);
            lines(b, "/proc/cpuinfo", 8);
            lines(b, "/sys/module/lowmemorykiller/parameters/minfree", 1);
            lines(b, "/sys/module/lowmemorykiller/parameters/adj", 1);
            lines(b, "/proc/self/oom_adj", 1);
            Card.logNow(b.toString());
        } }.start();
    }

    /** free memory of the camera in MB, as Linux sees it: free + buffers + cached */
    static String memory() {
        StringBuilder b = new StringBuilder();
        lines(b, "/proc/meminfo", 4);
        lines(b, "/proc/self/statm", 1);
        return b.toString().replaceAll("\\s+", " ");
    }

    private static void lines(StringBuilder b, String file, int max) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(file), 1024);
            String l;
            for (int i = 0; i < max && (l = r.readLine()) != null; i++) b.append("\r\n  ").append(l);
        } catch (Throwable t) { b.append("\r\n  ").append(file).append(": ").append(t.getMessage()); }
        finally { if (r != null) try { r.close(); } catch (Exception e) { /* read only */ } }
    }

    private static void save(File to, String... command) {
        FileOutputStream o = null;
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            InputStream in = p.getInputStream();
            o = new FileOutputStream(to);
            byte[] b = new byte[16384];
            int n, total = 0;
            while ((n = in.read(b)) > 0 && total < 2 << 20) { o.write(b, 0, n); total += n; }
            p.destroy();
        } catch (Throwable t) { Card.logNow("report: " + command[0] + ": " + t); }
        finally { if (o != null) try { o.close(); } catch (Exception e) { Card.logNow("report: " + e); } }
    }
}
