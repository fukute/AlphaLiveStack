package com.junkski.livestack;

import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The texts on the screen, from assets/lang/&lt;language code&gt;.txt. Every file there is a language of the app; what one
 * lacks comes from English.
 */
final class Text {
    private Text() {}

    /** the camera's own language, or English when the app does not have it */
    static final String AUTO = "auto";

    private static final Map<String, Map<String, String>> ALL = new HashMap<String, Map<String, String>>();
    private static final List<String> CODES = new ArrayList<String>();
    private static volatile Map<String, String> now = new HashMap<String, String>();
    private static String chosen = AUTO;

    static synchronized void load(AssetManager assets) {
        if (!CODES.isEmpty()) return;
        try {
            String[] files = assets.list("lang");
            Arrays.sort(files);
            for (String f : files) if (f.endsWith(".txt")) {
                Map<String, String> m = new HashMap<String, String>();
                BufferedReader r = new BufferedReader(new InputStreamReader(assets.open("lang/" + f), "UTF-8"), 8192);
                for (String l; (l = r.readLine()) != null; ) {
                    int eq = l.indexOf('=');
                    if (eq > 0 && l.charAt(0) != '#') m.put(l.substring(0, eq).trim(), l.substring(eq + 1).trim());
                }
                r.close();
                String code = f.substring(0, f.length() - 4);
                ALL.put(code, m);
                CODES.add(code);
            }
        } catch (Throwable t) { Card.log("text: " + t); }
    }

    /** a language code or AUTO */
    static synchronized void choose(String code) {
        chosen = ALL.containsKey(code) ? code : AUTO;
        String l = chosen.equals(AUTO) ? Locale.getDefault().getLanguage() : chosen;
        Map<String, String> m = ALL.get(l);
        if (m == null) m = ALL.get("en");
        if (m != null) now = m;
        Card.log("text: " + chosen + ", camera " + Locale.getDefault());
    }

    static String chosen() { return chosen; }
    /** the code of the language that is on the screen */
    static synchronized String language() { for (String c : CODES) if (ALL.get(c) == now) return c; return "en"; }

    /** the choice after this one in the menu: automatic, then every language */
    static synchronized String after(int d) {
        List<String> l = new ArrayList<String>(CODES);
        l.add(0, AUTO);
        return l.get((l.indexOf(chosen) + d + l.size()) % l.size());
    }

    /** the choice as the menu shows it: a language is called what its speakers call it */
    static String chosenName() { return chosen.equals(AUTO) ? get("auto") : get("name"); }

    static String get(String key) {
        String s = now.get(key);
        if (s == null && ALL.containsKey("en")) s = ALL.get("en").get(key);
        return s == null ? key : s;
    }

    static boolean has(String key) { return ALL.containsKey("en") && ALL.get("en").containsKey(key); }

    static String get(String key, Object... values) {
        return fill(get(key), values);
    }

    /** %s, %d, %02d and %%, which is all the texts have. String.format() of Android 2.3 takes a millisecond or more for each, and a screen has a dozen of them */
    static String fill(String s, Object... values) {
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0, k = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '%' || i + 1 == s.length()) { b.append(c); continue; }
            char d = s.charAt(++i);
            if (d == '%') { b.append('%'); continue; }
            boolean two = s.startsWith("02d", i);
            if (two) i += 2;
            else if (d != 's' && d != 'd') { b.append('%').append(d); continue; }      // a slip in a translation must not stop the app
            String v = k < values.length ? String.valueOf(values[k++]) : "";
            if (two && v.length() == 1) b.append('0');
            b.append(v);
        }
        return b.toString();
    }

    // for the tests
    static List<String> codes() { return Collections.unmodifiableList(CODES); }
    static Map<String, String> table(String code) { return ALL.get(code); }
}
