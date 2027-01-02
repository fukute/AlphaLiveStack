package com.junkski.livestack;

import android.content.res.AssetManager;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The stack for a browser on the same Wi-Fi: a page (assets/web), the picture of now, and the files the app saved.
 * It only gives; nothing on the camera can be changed or reached through it beyond those files.
 */
final class Web {
    static final int PORT = 8080;

    interface Source {
        /** number of the picture there is, 0 for none; being asked means that somebody is looking */
        int picture();
        /** in that picture, and how many seconds ago it was made */
        int frames();
        int age();
        byte[] jpeg();
        String title();
        String status();
    }

    private final AssetManager assets;
    private final Source source;
    private ServerSocket server;
    private ExecutorService pool;
    private int seen;                      // for the log
    volatile boolean visited;

    Web(AssetManager a, Source s) { assets = a; source = s; }

    boolean start() {
        try {
            final ServerSocket s = new ServerSocket(PORT, 8);
            server = s;
            pool = Executors.newFixedThreadPool(4);
            final ExecutorService p = pool;
            new Thread("web") { public void run() {
                while (!s.isClosed()) try {
                    final Socket c = s.accept();
                    p.execute(new Runnable() { public void run() { serve(c); } });
                } catch (Throwable t) { if (!s.isClosed()) Card.log("web: " + t); }
            } }.start();
            return true;
        } catch (Throwable t) { Card.log("web: " + t); return false; }
    }

    void stop() {
        if (server != null) try { server.close(); } catch (Exception e) { Card.log("web: " + e); }
        if (pool != null) pool.shutdownNow();
        server = null;
        pool = null;
    }

    private void serve(Socket c) {
        try {
            c.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(c.getInputStream(), 2048);
            OutputStream out = c.getOutputStream();
            String line = line(in);
            for (int i = 0; i < 60; i++) if (line(in).length() == 0) break;        // the headers say nothing that matters here
            String[] w = line.split(" ");
            if (w.length < 2 || !w[0].equals("GET") && !w[0].equals("HEAD")) { text(out, "405 Method Not Allowed", "text/plain", "", false); return; }
            boolean body = w[0].equals("GET");
            String path = w[1].indexOf('?') < 0 ? w[1] : w[1].substring(0, w[1].indexOf('?'));
            if (seen++ < 20) Card.log("web: " + path + " for " + c.getInetAddress().getHostAddress());
            if (path.equals("/")) { text(out, "200 OK", "text/html", page(), body); return; }
            if (path.equals("/state")) {
                visited = true;
                text(out, "200 OK", "application/json", "{\"picture\":" + source.picture() + ",\"frames\":" + source.frames() + ",\"age\":" + source.age() + ",\"title\":" + quote(source.title()) + ",\"status\":" + quote(source.status()) + "}", body);
                return;
            }
            if (path.equals("/now.jpg")) {
                byte[] j = source.jpeg();
                if (j == null) { text(out, "404 Not Found", "text/plain", "no picture yet", body); return; }
                head(out, "200 OK", "image/jpeg", j.length, null);
                if (body) out.write(j);
                out.flush();
                return;
            }
            if (path.equals("/list")) { text(out, "200 OK", "application/json", list(), body); return; }
            // nothing but the app's own files: no other name gets to the card
            if (path.matches("/ST[0-9]{4}\\.(JPG|FIT)|/TL[0-9]{4}\\.MOV") || path.equals("/LOG.TXT")) {
                File f = new File(Card.dir(), path.substring(1));
                if (f.isFile()) { file(out, f, path, body); return; }
            }
            text(out, "404 Not Found", "text/plain", "not here", body);
        } catch (Throwable t) { /* whoever asked has gone */ }
        finally { try { c.close(); } catch (Exception e) { /* gone as well */ } }
    }

    private static String line(InputStream in) throws java.io.IOException {
        StringBuilder b = new StringBuilder();
        for (int ch; (ch = in.read()) >= 0 && ch != '\n'; ) {
            if (b.length() > 2000) throw new java.io.IOException("too long");
            if (ch != '\r') b.append((char) ch);
        }
        return b.toString();
    }

    private static void head(OutputStream out, String code, String type, long length, String file) throws java.io.IOException {
        out.write(("HTTP/1.1 " + code + "\r\nContent-Type: " + type + (type.startsWith("image") || file != null ? "" : "; charset=utf-8") + "\r\nContent-Length: " + length
                + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n"
                + (file == null ? "" : "Content-Disposition: attachment; filename=\"" + file + "\"\r\n") + "\r\n").getBytes("US-ASCII"));
    }

    private static void text(OutputStream out, String code, String type, String s, boolean body) throws java.io.IOException {
        byte[] b = s.getBytes("UTF-8");
        head(out, code, type, b.length, null);
        if (body) out.write(b);
        out.flush();
    }

    private static void file(OutputStream out, File f, String path, boolean body) throws java.io.IOException {
        long n = f.length();
        head(out, "200 OK", path.endsWith("JPG") ? "image/jpeg" : path.endsWith("TXT") ? "text/plain" : path.endsWith("MOV") ? "video/quicktime" : "application/octet-stream", n, path.endsWith("FIT") || path.endsWith("MOV") ? f.getName() : null);
        if (!body) return;
        InputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[16384];
            for (int r; n > 0 && (r = in.read(b, 0, (int) Math.min(n, b.length))) > 0; n -= r) out.write(b, 0, r);
            out.flush();
        } finally { in.close(); }
    }

    /** the saved stacks, newest first: [name, bytes of the JPEG, bytes of the FITS file], then the films */
    private static String list() {
        List<File> l = Card.results();
        StringBuilder b = new StringBuilder("[");
        for (int i = l.size() - 1; i >= 0; i--) {
            String n = l.get(i).getName().substring(0, 6);
            if (b.length() > 1) b.append(',');
            b.append("[\"").append(n).append("\",").append(l.get(i).length()).append(',').append(new File(Card.dir(), n + ".FIT").length()).append(']');
        }
        l = Card.movies();                                     // and the films: [name, 0, bytes]
        for (int i = l.size() - 1; i >= 0; i--) {
            if (b.length() > 1) b.append(',');
            b.append("[\"").append(l.get(i).getName().substring(0, 6)).append("\",0,").append(l.get(i).length()).append(']');
        }
        return b.append(']').toString();
    }

    private String page() throws java.io.IOException {
        InputStream in = assets.open("web/index.html");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { byte[] b = new byte[4096]; for (int r; (r = in.read(b)) > 0; ) o.write(b, 0, r); } finally { in.close(); }
        String s = o.toString("UTF-8");
        StringBuilder b = new StringBuilder();
        for (int i = 0; ; ) {
            int a = s.indexOf("{{", i), e = a < 0 ? -1 : s.indexOf("}}", a);
            if (e < 0) return b.append(s.substring(i)).toString();
            String k = s.substring(a + 2, e), t = k.equals("lang") ? Text.language() : Text.get(k);
            b.append(s.substring(i, a)).append(t.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;"));
            i = e + 2;
        }
    }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < ' ') b.append(String.format(Locale.US, "\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
