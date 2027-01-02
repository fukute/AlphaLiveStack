package com.junkski.livestack;

import java.util.Arrays;

/**
 * A keyboard on the screen, for a name. The language's texts say what is on it: keys.0 has whole words, things to shoot, keys.1 to keys.3
 * have characters, rows of them with a space between; U+3000 leaves a place empty.
 */
final class Typing {
    static final int PAGES = 4, MOST = 24;
    /** the row under the keys */
    static final int SPACE = 0, ERASE = 1, TURN = 2, DONE = 3, BUTTONS = 4;
    /** what a press did */
    static final int OK = 0, FULL = 1, ENTERED = 2;

    final StringBuilder text;
    /** the set that gets the name, or -1 for a new one */
    final int of;
    int page, row, col;
    String[][] keys;

    Typing(int of, String was) { this.of = of; text = new StringBuilder(was); page = was.length() > 0 ? 1 : 0; lay(); }

    private void lay() {
        String s = Text.get("keys." + page);
        if (page == 0) {
            String[] w = s.split("\\|");
            keys = new String[(w.length + 2) / 3][3];
            for (String[] r : keys) Arrays.fill(r, "");
            for (int i = 0; i < w.length; i++) keys[i / 3][i % 3] = w[i];
        } else {
            String[] r = s.split(" ");
            int most = 0;
            for (String l : r) most = Math.max(most, l.length());
            keys = new String[r.length][most];
            for (int j = 0; j < r.length; j++) for (int i = 0; i < most; i++) keys[j][i] = i < r[j].length() && r[j].charAt(i) != '\u3000' ? r[j].substring(i, i + 1) : "";
        }
        row = col = 0;
    }

    void turn(int d) { page = (page + d + PAGES) % PAGES; lay(); }

    /** to the next key that way, round the edges and over empty places */
    void move(int dx, int dy) {
        int rows = keys.length, cols = keys[0].length;
        if (dy != 0) {
            int c = row == rows ? (2 * col + 1) * cols / (2 * BUTTONS) : col;
            do row = (row + dy + rows + 1) % (rows + 1); while (row < rows && keys[row][c].length() == 0);
            col = row == rows ? c * BUTTONS / cols : c;
        } else {
            int n = row == rows ? BUTTONS : cols;
            do col = (col + dx + n) % n; while (row < rows && keys[row][col].length() == 0);
        }
    }

    int press() {
        if (row < keys.length) {
            String s = keys[row][col];
            if (page == 0 && text.length() > 0 && text.charAt(text.length() - 1) != ' ') s = " " + s;
            return add(s);
        }
        if (col == SPACE) return add(" ");
        if (col == ERASE) { erase(); return OK; }
        if (col == TURN) { turn(1); row = keys.length; col = TURN; return OK; }
        return ENTERED;
    }

    private int add(String s) {
        if (text.length() + s.length() > MOST) return FULL;
        text.append(s);
        return OK;
    }

    /** false when there is nothing left to take away */
    boolean erase() {
        if (text.length() == 0) return false;
        text.setLength(text.length() - 1);
        return true;
    }

    String name() { return text.toString().trim(); }
}
