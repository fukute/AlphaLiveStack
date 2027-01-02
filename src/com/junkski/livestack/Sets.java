package com.junkski.livestack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Settings kept under a name, one set for each thing to shoot. As text, a line for each: M42|mode=0,shutter=10/1,iso=3200 */
final class Sets {
    static final int MOST = 50;

    static final class One {
        String name;
        private final Map<String, String> values = new LinkedHashMap<String, String>();

        One(String n) { name = n; }

        One put(String key, Object v) { values.put(key, "" + v); return this; }
        boolean has(String key) { return values.containsKey(key); }
        String of(String key) { return values.get(key); }
        int number(String key, int otherwise) { try { return Integer.parseInt(values.get(key)); } catch (NumberFormatException e) { return otherwise; } }
        int number(String key, int otherwise, int lo, int hi) { return Math.max(lo, Math.min(hi, number(key, otherwise))); }

        /** without the name: to tell whether something is different now */
        String text() {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<String, String> e : values.entrySet()) b.append(b.length() > 0 ? "," : "").append(e.getKey()).append('=').append(e.getValue());
            return b.toString();
        }
    }

    final List<One> all = new ArrayList<One>();

    void read(String s) {
        all.clear();
        for (String l : s.split("\n")) {
            int bar = l.indexOf('|');
            if (bar < 1) continue;
            One o = new One(l.substring(0, bar));
            for (String v : l.substring(bar + 1).split(",")) {
                int eq = v.indexOf('=');
                if (eq > 0) o.put(v.substring(0, eq), v.substring(eq + 1));
            }
            all.add(o);
        }
    }

    String write() {
        StringBuilder b = new StringBuilder();
        for (One o : all) b.append(o.name).append('|').append(o.text()).append('\n');
        return b.toString();
    }

    int find(String name) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).name.equalsIgnoreCase(name)) return i;
        return -1;
    }
}
