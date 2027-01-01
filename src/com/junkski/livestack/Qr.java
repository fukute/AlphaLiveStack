package com.junkski.livestack;

/** A QR code for a short text: versions 1 to 5 with the lowest error correction, which is one block of up to 106 bytes. */
final class Qr {
    private Qr() {}

    private static final int[] DATA = { 19, 34, 55, 80, 108 }, CHECK = { 7, 10, 15, 20, 26 };

    /** [row][column], true is dark, without the quiet zone; null when the text is too long */
    static boolean[][] encode(String text) {
        byte[] t;
        try { t = text.getBytes("UTF-8"); } catch (java.io.UnsupportedEncodingException e) { return null; }
        int v = 0;
        while (v < 5 && DATA[v] - 2 < t.length) v++;
        if (v == 5) return null;
        int[] code = codewords(t, DATA[v], CHECK[v]);
        int size = 21 + 4 * v;
        boolean[][] fixed = new boolean[size][size], m = new boolean[size][size];
        patterns(m, fixed, v);
        place(m, fixed, code);
        boolean[][] best = null;
        int least = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] c = new boolean[size][];
            for (int y = 0; y < size; y++) {
                c[y] = m[y].clone();
                for (int x = 0; x < size; x++) if (!fixed[y][x] && flips(mask, y, x)) c[y][x] = !c[y][x];
            }
            format(c, mask);
            int p = penalty(c);
            if (p < least) { least = p; best = c; }
        }
        return best;
    }

    private static int[] codewords(byte[] t, int data, int check) {
        int[] out = new int[data + check];
        // four bits that say "bytes", eight of length, the bytes, four zero bits: everything sits half a byte off
        out[0] = 0x40 | t.length >> 4;
        out[1] = (t.length & 15) << 4;
        for (int i = 0; i < t.length; i++) { out[i + 1] |= (t[i] & 255) >> 4; out[i + 2] = (t[i] & 15) << 4; }
        for (int i = t.length + 2, k = 0; i < data; i++, k++) out[i] = (k & 1) == 0 ? 0xec : 0x11;
        // Reed-Solomon over GF(256) with x^8 + x^4 + x^3 + x^2 + 1
        int[] gen = new int[check];
        gen[check - 1] = 1;
        for (int i = 0, root = 1; i < check; i++, root = times(root, 2))
            for (int j = 0; j < check; j++) gen[j] = times(gen[j], root) ^ (j + 1 < check ? gen[j + 1] : 0);
        int[] rest = new int[check];
        for (int i = 0; i < data; i++) {
            int f = out[i] ^ rest[0];
            System.arraycopy(rest, 1, rest, 0, check - 1);
            rest[check - 1] = 0;
            for (int j = 0; j < check; j++) rest[j] ^= times(gen[j], f);
        }
        System.arraycopy(rest, 0, out, data, check);
        return out;
    }

    private static int times(int a, int b) {
        int r = 0;
        for (; b != 0; b >>= 1) { if ((b & 1) != 0) r ^= a; a <<= 1; if (a > 255) a ^= 0x11d; }
        return r;
    }

    private static void patterns(boolean[][] m, boolean[][] fixed, int v) {
        int n = m.length;
        for (int i = 0; i < n; i++) { m[6][i] = m[i][6] = (i & 1) == 0; fixed[6][i] = fixed[i][6] = true; }
        int[][] at = { { 3, 3 }, { 3, n - 4 }, { n - 4, 3 } };
        for (int[] a : at) for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int y = a[0] + dy, x = a[1] + dx, r = Math.max(Math.abs(dy), Math.abs(dx));
            if (y < 0 || x < 0 || y >= n || x >= n) continue;
            m[y][x] = r != 2 && r != 4;
            fixed[y][x] = true;
        }
        if (v > 0) for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            m[n - 7 + dy][n - 7 + dx] = Math.max(Math.abs(dy), Math.abs(dx)) != 1;
            fixed[n - 7 + dy][n - 7 + dx] = true;
        }
        for (int i = 0; i < 9; i++) fixed[8][i] = fixed[i][8] = true;                       // room for the format
        for (int i = 0; i < 8; i++) fixed[8][n - 1 - i] = fixed[n - 1 - i][8] = true;
    }

    private static void place(boolean[][] m, boolean[][] fixed, int[] code) {
        int n = m.length, bit = 0;
        boolean up = true;
        for (int right = n - 1; right > 0; right -= 2, up = !up) {
            if (right == 6) right = 5;
            for (int i = 0; i < n; i++) for (int x = right; x > right - 2; x--) {
                int y = up ? n - 1 - i : i;
                if (fixed[y][x]) continue;
                if (bit < code.length * 8) m[y][x] = (code[bit >> 3] >> 7 - (bit & 7) & 1) != 0;
                bit++;
            }
        }
    }

    private static boolean flips(int mask, int y, int x) {
        switch (mask) {
            case 0: return (y + x) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (y + x) % 3 == 0;
            case 4: return (y / 2 + x / 3) % 2 == 0;
            case 5: return y * x % 2 + y * x % 3 == 0;
            case 6: return (y * x % 2 + y * x % 3) % 2 == 0;
            default: return ((y + x) % 2 + y * x % 3) % 2 == 0;
        }
    }

    private static void format(boolean[][] m, int mask) {
        int n = m.length, d = 1 << 3 | mask, r = d;                                         // 01: the lowest error correction
        for (int i = 0; i < 10; i++) r = r << 1 ^ (r >> 9) * 0x537;
        int bits = (d << 10 | r) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean b = (bits >> i & 1) != 0;
            if (i < 6) m[i][8] = b; else if (i < 8) m[i + 1][8] = b; else if (i == 8) m[8][7] = b; else m[8][14 - i] = b;
            if (i < 8) m[8][n - 1 - i] = b; else m[n - 15 + i][8] = b;
        }
        m[n - 8][8] = true;
    }

    /** long runs and blocks of one colour make it hard to read */
    private static int penalty(boolean[][] m) {
        int n = m.length, p = 0;
        for (int a = 0; a < n; a++) for (int way = 0; way < 2; way++) {
            int run = 1;
            for (int b = 1; b <= n; b++) {
                boolean same = b < n && (way == 0 ? m[a][b] == m[a][b - 1] : m[b][a] == m[b - 1][a]);
                if (same) run++; else { if (run >= 5) p += run - 2; run = 1; }
            }
        }
        for (int y = 1; y < n; y++) for (int x = 1; x < n; x++)
            if (m[y][x] == m[y - 1][x] && m[y][x] == m[y][x - 1] && m[y][x] == m[y - 1][x - 1]) p += 3;
        return p;
    }
}
