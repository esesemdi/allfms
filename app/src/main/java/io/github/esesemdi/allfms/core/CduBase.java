package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Shared machinery of the control display unit pages: cursor, entry buffer, line-select bindings. */
abstract class CduBase {
    public static final int P_OFF = 0, P_TEST = 1, P_INIT = 2, P_DATA = 3, P_DATANAV = 4, P_WPT = 5, P_REVIEW = 6,
            P_REVLEGS = 7, P_RNWY = 8, P_AIRWAY = 9, P_PLT = 10, P_PLTWPT = 11, P_PLTRTES = 12, P_DISK = 13,
            P_FPL = 14, P_FPLMENU = 15, P_DEPART = 16, P_ARRIVE = 17, P_LIST = 18, P_AWYTERM = 19, P_DEFWPT = 20,
            P_NAV = 21, P_MNVR = 22, P_HOLD = 23, P_DTO = 24, P_VNAV = 25, P_FUEL = 26, P_PERF = 27, P_TUNE = 28,
            P_MSG = 29, P_PWR = 30, P_COMPR = 31, P_CLEAR = 32, P_W2D = 33, P_WDEFN = 34, P_COPYRTE = 35,
            P_ROUTE = 36, P_RTEMENU = 37, P_PLTWPTID = 38, P_PVOR = 39;
    static final String[] PAGE_NAME = {"OFF", "TEST", "INIT", "DATA", "DATANAV", "WPT", "REVIEW", "REVLEGS", "RNWY",
            "AIRWAY", "PLT", "PLTWPT", "PLTRTES", "DISK", "FPL", "FPLMENU", "DEPART", "ARRIVE", "LIST", "AWYTERM",
            "DEFWPT", "NAV", "MNVR", "HOLD", "DTO", "VNAV", "FUEL", "PERF", "TUNE", "MSG", "PWR", "COMPR", "CLEAR",
            "W2D", "WDEFN", "COPYRTE", "ROUTE", "RTEMENU", "PLTWPTID", "PVOR"};

    static final int W = Screen.WHITE, G = Screen.GREEN, C = Screen.CYAN, M = Screen.MAGENTA, A = Screen.AMBER;
    static final char LA = Screen.LA, RA = Screen.RA, DEG = Screen.DEG;

    interface WptSink {
        void got(Wpt w);
    }

    public final Fms f;
    public final Screen s = new Screen();
    public int page = P_OFF, sub, subMax = 1;
    /** id of the field holding the cursor, or null */
    public String cur;
    public String buf = "";
    public String confirm = "";
    String note = "";
    double noteT, blink;
    private final List<Object[]> stack = new ArrayList<>();
    final Map<String, Runnable> act = new HashMap<>();
    final Map<String, String> sel = new HashMap<>();
    /** what each line key shows on this page, for the press-and-hold help */
    final Map<String, String> tip = new HashMap<>();
    /** page-level field that takes typed characters when no cursor is set */
    String implicit;

    CduBase(Fms f) {
        this.f = f;
    }

    // ---- page stack ---------------------------------------------------------------------------------

    public void goTo(int p) {
        stack.clear();
        open(p);
    }

    void push(int p) {
        stack.add(new Object[] {page, sub, cur});
        open(p);
    }

    private void open(int p) {
        page = p;
        sub = 0;
        cur = null;
        buf = "";
        confirm = "";
        f.mark("PAGE:" + PAGE_NAME[p]);
        opened(p);
    }

    /** Back to the page that opened this one. */
    void pop() {
        if (stack.isEmpty()) {
            open(f.initialized ? P_FPL : P_INIT);
            return;
        }
        Object[] o = stack.remove(stack.size() - 1);
        page = (Integer) o[0];
        sub = (Integer) o[1];
        cur = (String) o[2];
        buf = "";
        confirm = "";
        f.mark("PAGE:" + PAGE_NAME[page]);
    }

    abstract void opened(int p);

    /** The cursor of the page underneath the current one. */
    String peekCur() {
        return stack.isEmpty() ? null : (String) stack.get(stack.size() - 1)[2];
    }

    void clearStack() {
        stack.clear();
    }

    void note(String n) {
        note = n;
        noteT = 2.5;
    }

    public void tick(double dt) {
        blink += dt;
        if (noteT > 0) noteT -= dt;
    }

    public boolean blinkOn() {
        return (blink % 1.0) < 0.6;
    }

    // ---- drawing helpers ------------------------------------------------------------------------------

    static String fmt(String p, Object... a) {
        return String.format(Locale.US, p, a);
    }

    static int lab(int n) {
        return 2 * n - 1;
    }

    static int dat(int n) {
        return 2 * n;
    }

    void title(String name, int pages) {
        subMax = Math.max(1, pages);
        if (sub >= subMax) sub = subMax - 1;
        if (sub < 0) sub = 0;
        String t = pages > 0 ? name + "  " + (sub + 1) + "/" + subMax : name;
        s.center(0, t, true, W);
        if (f.msgNew) {
            s.putR(0, "MSG", true, A);
            s.flash(0, Screen.COLS - 3, 3);
        }
    }

    void L(int n, String label, String text, int color) {
        if (label != null) s.put(lab(n), 0, label, false, W);
        if (text != null) s.put(dat(n), 0, text, true, color);
    }

    void R(int n, String label, String text, int color) {
        if (label != null) s.putR(lab(n), label, false, W);
        if (text != null) s.putR(dat(n), text, true, color);
    }

    /** A prompt with an arrow that runs an action. */
    void LA(int n, String text, Runnable r) {
        s.put(dat(n), 0, LA + text, true, W);
        act.put("L" + n, r);
        tip.put("L" + n, text);
    }

    void RA(int n, String text, Runnable r) {
        s.putR(dat(n), text + RA, true, W);
        act.put("R" + n, r);
        tip.put("R" + n, text);
    }

    /** An entry field on the left: label above, value below, selectable with the line key. */
    void LF(int n, String id, String label, String value, int width) {
        if (label != null) s.put(lab(n), 0, label, false, W);
        field(dat(n), 1, id, value, width, false);
        sel.put("L" + n, id);
        tip.put("L" + n, "F:" + id);
    }

    void RF(int n, String id, String label, String value, int width) {
        if (label != null) s.putR(lab(n), label, false, W);
        field(dat(n), Screen.COLS - width, id, value, width, true);
        sel.put("R" + n, id);
        tip.put("R" + n, "F:" + id);
    }

    void field(int row, int col, String id, String value, int width, boolean right) {
        boolean on = id.equals(cur) || (cur == null && id.equals(implicit) && !buf.isEmpty());
        String t = on && !buf.isEmpty() ? buf : value;
        if (t.length() > width) t = t.substring(0, width);
        StringBuilder b = new StringBuilder();
        if (right) for (int i = t.length(); i < width; i++) b.append(' ');
        b.append(t);
        while (b.length() < width) b.append(' ');
        s.put(row, col, b.toString(), true, G);
        if (on) s.invert(row, col, width);
    }

    void drawNote() {
        if (noteT > 0 && !note.isEmpty()) {
            s.put(9, 0, "                        ", true, A);
            s.center(9, note, true, A);
            s.invert(9, (Screen.COLS - note.length()) / 2, note.length());
        }
    }

    // ---- formatting -----------------------------------------------------------------------------------------

    static String hhmm(double sec) {
        long t = ((long) sec % 86400 + 86400) % 86400;
        return fmt("%02d:%02d", t / 3600, (t / 60) % 60);
    }

    static String hhmmss(double sec) {
        long t = ((long) sec % 86400 + 86400) % 86400;
        return fmt("%02d:%02d:%02d", t / 3600, (t / 60) % 60, t % 60);
    }

    static String dur(double sec) {
        if (sec < 0 || Double.isNaN(sec) || Double.isInfinite(sec)) return "--:--";
        long m = Math.round(sec / 60);
        return fmt("%02d:%02d", m / 60, m % 60);
    }

    String date() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        c.setTimeInMillis((long) (f.clock * 1000));
        String[] mo = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        return fmt("%02d-%s-%02d", c.get(Calendar.DAY_OF_MONTH), mo[c.get(Calendar.MONTH)], c.get(Calendar.YEAR) % 100);
    }

    static String nm(double d) {
        return d >= 99.95 ? fmt("%.0f", d) : fmt("%.1f", d);
    }

    String mag(double trueDeg) {
        return Geo.deg3(trueDeg - f.var) + DEG;
    }

    static boolean digits(String v) {
        if (v.isEmpty()) return false;
        for (int i = 0; i < v.length(); i++) if (v.charAt(i) < '0' || v.charAt(i) > '9') return false;
        return true;
    }

    /** A number typed without a decimal point: the point is implied after intDigits digits. */
    static double dec(String v, int intDigits) {
        if (v.indexOf('.') < 0 && digits(v) && v.length() > intDigits) v = v.substring(0, intDigits) + "." + v.substring(intDigits);
        return num(v);
    }

    static double num(String v) {
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
