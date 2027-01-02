package com.junkski.livestack;

/**
 * A setting that is being changed, after the centre key has been pressed on it: a number digit by digit, or one of several choices. The
 * centre key again is the end of it.
 */
final class Edit {
    /** the row of the menu, or the slider */
    final int id;
    final boolean digits;
    final int was, lo, hi, normal;
    private final int least;
    int value;
    /** what the digit in hand is worth: 1, 10, 100 ... */
    int place;
    /** the setting follows at once, and goes back when this is called off */
    final boolean follows;

    /** one of several choices, which the menu itself knows how to change */
    Edit(int id) { this(id, 0, 0, 0, 1, 0, false, false); }

    /** least: the smallest digit there is to change. normal: what trash makes of it. lo may be -1: automatic */
    Edit(int id, int value, int lo, int hi, int least, int normal, boolean follows) { this(id, value, lo, hi, least, normal, follows, true); }

    private Edit(int id, int value, int lo, int hi, int least, int normal, boolean follows, boolean digits) {
        this.id = id;
        this.digits = digits;
        this.lo = lo;
        this.hi = hi;
        this.least = least;
        this.normal = normal;
        this.follows = follows;
        was = this.value = Math.max(lo, Math.min(hi, value));
        place = least;
        while (place * 10 <= Math.max(was, least)) place *= 10;      // begin where the number does
    }

    /** -1 for the digit to the left */
    void move(int d) {
        if (d < 0 && place * 10 <= hi) place *= 10;
        if (d > 0 && place > least) place /= 10;
    }

    void change(int d) { value = value < 0 && d > 0 ? Math.max(0, lo) : Math.max(lo, Math.min(hi, value + d * place)); }

    boolean automatic() { return digits && value < 0; }

    /** as many digits as the largest number has */
    String text() {
        StringBuilder b = new StringBuilder(String.valueOf(Math.max(0, value)));
        for (int n = String.valueOf(hi).length(); b.length() < n; ) b.insert(0, '0');
        return b.toString();
    }

    /** the digit in hand, in text() */
    int at() { int i = String.valueOf(hi).length() - 1; for (int p = place; p >= 10; p /= 10) i--; return i; }
}
