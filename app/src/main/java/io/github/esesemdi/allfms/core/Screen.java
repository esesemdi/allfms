package io.github.esesemdi.allfms.core;

/** The character display of the control display unit: 11 lines of 24 characters. */
public final class Screen {
    public static final int ROWS = 11, COLS = 24;
    public static final int WHITE = 0, GREEN = 1, CYAN = 2, MAGENTA = 3, AMBER = 4, RED = 5;
    public static final char LA = '←', RA = '→', DEG = '°', UP = '↑', BOX = '□';

    public final char[][] ch = new char[ROWS][COLS];
    public final boolean[][] large = new boolean[ROWS][COLS];
    public final byte[][] color = new byte[ROWS][COLS];
    public final boolean[][] inv = new boolean[ROWS][COLS];
    public final boolean[][] flash = new boolean[ROWS][COLS];

    public void clear() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                ch[r][c] = ' ';
                large[r][c] = false;
                color[r][c] = 0;
                inv[r][c] = false;
                flash[r][c] = false;
            }
        }
    }

    public void put(int row, int col, String s, boolean big, int clr) {
        if (row < 0 || row >= ROWS || s == null) return;
        for (int i = 0; i < s.length(); i++) {
            int c = col + i;
            if (c < 0 || c >= COLS) continue;
            ch[row][c] = s.charAt(i);
            large[row][c] = big;
            color[row][c] = (byte) clr;
            inv[row][c] = false;
            flash[row][c] = false;
        }
    }

    /** Right-aligned so the text ends at the right edge of the screen. */
    public void putR(int row, String s, boolean big, int clr) {
        put(row, COLS - s.length(), s, big, clr);
    }

    public void center(int row, String s, boolean big, int clr) {
        put(row, (COLS - s.length()) / 2, s, big, clr);
    }

    public void invert(int row, int col, int len) {
        for (int c = Math.max(0, col); c < col + len && c < COLS; c++) inv[row][c] = true;
    }

    public void flash(int row, int col, int len) {
        for (int c = Math.max(0, col); c < col + len && c < COLS; c++) flash[row][c] = true;
    }

    public String row(int r) {
        return new String(ch[r]);
    }

    /** The whole screen as text, small characters in lower case, for tests and debugging. */
    public String dump() {
        StringBuilder b = new StringBuilder();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                char x = ch[r][c];
                b.append(large[r][c] ? x : Character.toLowerCase(x));
            }
            b.append('\n');
        }
        return b.toString();
    }

    public boolean contains(String s) {
        for (int r = 0; r < ROWS; r++) if (row(r).contains(s)) return true;
        return false;
    }
}
