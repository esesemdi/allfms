package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.Fms.Leg;
import io.github.esesemdi.allfms.core.Lessons.Lesson;
import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything on screen: the unit drawn to look like the real one, the flight deck strip (map and
 * autopilot of the simulated aircraft) and the lesson panel. Draws through {@link Painter} so the same
 * code runs on Android and in the desktop renderer used for checking.
 */
public final class Ui {
    public static final int BOLD = 1, MONO = 2, CENTER = 4, RIGHT = 8;

    public interface Painter {
        void rect(float x, float y, float w, float h, int argb);

        void rrect(float x, float y, float w, float h, float r, int argb);

        void rrectGrad(float x, float y, float w, float h, float r, int top, int bottom);

        void rrectStroke(float x, float y, float w, float h, float r, float sw, int argb);

        void line(float x1, float y1, float x2, float y2, float sw, int argb);

        void circle(float cx, float cy, float r, int argb);

        void circleStroke(float cx, float cy, float r, float sw, int argb);

        void poly(float[] xy, int argb);

        /** y is the baseline */
        void text(String s, float x, float y, float size, int argb, int flags);

        float textWidth(String s, float size, int flags);

        void clip(float x, float y, float w, float h);

        void unclip();
    }

    public interface Host {
        void click();
    }

    private static final class Btn {
        float x, y, w, h;
        String code;
    }

    public final Fms f;
    public final Cdu cdu;
    public final Lessons ls;
    private final Host host;
    private float W = 1080, H = 2300, dp = 2.75f, insetTop, insetBottom;
    private final List<Btn> btns = new ArrayList<>();
    private String pressed;
    private boolean listOpen, articleOpen, showHint, dragging, longShown, swallow;
    private double holdT;
    private float downX, artScroll, artMax;
    private Help.Card card;
    private float listScroll, downY, downScroll, listMax;
    private String deckNote = "";
    private double deckNoteT;
    private final List<float[]> listRows = new ArrayList<>();

    private static final int[] PALETTE = {0xFFF4F4F4, 0xFF30E650, 0xFF38D8F4, 0xFFF458F0, 0xFFFFB428, 0xFFFF4040};

    public Ui(Fms f, Cdu cdu, Lessons ls, Host host) {
        this.f = f;
        this.cdu = cdu;
        this.ls = ls;
        this.host = host;
    }

    public void size(float w, float h, float density, float top, float bottom) {
        W = w;
        H = h;
        dp = density;
        insetTop = top;
        insetBottom = bottom;
    }

    public void tick(double dt) {
        f.tick(dt);
        cdu.tick(dt);
        ls.tick(dt);
        if (deckNoteT > 0) deckNoteT -= dt;
        if (pressed != null && !longShown) {
            holdT += dt;
            if (holdT >= 0.45) {
                Help.Card k = Help.lookup(cdu, pressed);
                longShown = true;
                if (k != null) {
                    card = k;
                    f.mark("HELP:" + pressed);
                    host.click();
                }
            }
        }
    }

    // ---- input -------------------------------------------------------------------------------------------

    public void down(float x, float y) {
        if (card != null) {
            card = null;
            swallow = true;
            return;
        }
        if (listOpen || articleOpen) {
            downY = y;
            downScroll = articleOpen ? artScroll : listScroll;
            dragging = false;
            return;
        }
        for (int i = btns.size() - 1; i >= 0; i--) {
            Btn b = btns.get(i);
            if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) {
                pressed = b.code;
                holdT = 0;
                longShown = false;
                downX = x;
                downY = y;
                host.click();
                return;
            }
        }
    }

    public void move(float x, float y) {
        if (articleOpen || listOpen) {
            if (Math.abs(y - downY) > 8 * dp) dragging = true;
            if (dragging && articleOpen) artScroll = Math.max(0, Math.min(artMax, downScroll - (y - downY)));
            else if (dragging) listScroll = Math.max(0, Math.min(listMax, downScroll - (y - downY)));
            return;
        }
        if (pressed != null && Math.hypot(x - downX, y - downY) > 28 * dp) pressed = null;
    }

    public void up(float x, float y) {
        if (swallow) {
            swallow = false;
            pressed = null;
            return;
        }
        if (pressed != null) {
            String code = pressed;
            pressed = null;
            if (!longShown) fire(code);
            return;
        }
        if (!(listOpen || articleOpen) || dragging) {
            dragging = false;
            return;
        }
        if (articleOpen) {
            if (y < insetTop + 52 * dp) {
                host.click();
                articleOpen = false;
                listOpen = true;
            }
            return;
        }
        for (float[] r : listRows) {
            if (y >= r[0] && y <= r[1]) {
                int idx = (int) r[2];
                host.click();
                listOpen = false;
                showHint = false;
                if (idx == -2) return;
                if (idx == -3) {
                    articleOpen = true;
                    artScroll = 0;
                    f.mark("OVERVIEW");
                    return;
                }
                if (idx == -1) {
                    ls.current = -1;
                    f.store.put("lesson_current_id", "");
                } else {
                    ls.start(idx);
                }
                return;
            }
        }
    }

    /** The Android back button: closes the lesson list. Returns false when there is nothing to close. */
    public boolean back() {
        if (card != null) {
            card = null;
            return true;
        }
        if (articleOpen) {
            articleOpen = false;
            listOpen = true;
            return true;
        }
        if (listOpen) {
            listOpen = false;
            return true;
        }
        return false;
    }

    /** A key from a hardware keyboard. */
    public void key(String code) {
        fire(code);
    }

    private void fire(String code) {
        switch (code) {
            case "U_LIST":
                listOpen = true;
                break;
            case "SCREEN":
            case "S_MAP":
                break;
            case "U_HINT":
                showHint = !showHint;
                break;
            case "U_RESTART":
                if (ls.current >= 0) ls.start(ls.current);
                showHint = false;
                break;
            case "U_NEXT":
                if (ls.current + 1 < ls.all.size()) ls.start(ls.current + 1);
                showHint = false;
                break;
            case "S_TO":
                if (f.power != 2 || !f.initialized) deckNote("FMS NOT READY");
                else if (f.fpl.size() < 2) deckNote("NO FLIGHT PLAN");
                else f.takeoff();
                break;
            case "S_AP":
                f.apNav = !f.apNav;
                if (!f.apNav) f.selHdg = Geo.norm(Math.round((f.hdg - f.var) / 5) * 5);
                break;
            case "S_HL":
                f.selHdg = Geo.norm(f.selHdg - 10);
                break;
            case "S_HR":
                f.selHdg = Geo.norm(f.selHdg + 10);
                break;
            case "S_AD":
                f.selAlt = Math.max(1000, Math.floor((f.selAlt - 1) / 500) * 500);
                break;
            case "S_AU":
                f.selAlt = Math.min(25000, Math.floor(f.selAlt / 500) * 500 + 500);
                break;
            case "S_SPD":
                f.warp = f.warp == 1 ? 4 : f.warp == 4 ? 16 : f.warp == 16 ? 60 : 1;
                break;
            case "S_PAUSE":
                f.paused = !f.paused;
                break;
            default:
                cdu.key(code);
                break;
        }
    }

    private void deckNote(String s) {
        deckNote = s;
        deckNoteT = 2.5;
    }

    private void btn(float x, float y, float w, float h, String code) {
        Btn b = new Btn();
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.code = code;
        btns.add(b);
    }

    // ---- drawing -----------------------------------------------------------------------------------------

    public void draw(Painter p) {
        btns.clear();
        cdu.render();
        p.rect(0, 0, W, H, 0xFF0B0D0F);
        float top = insetTop, bot = H - insetBottom, ah = bot - top;
        final float aspect = 1.24f;
        if (ah >= W * 1.15f) {
            float ch = Math.min(W * aspect, ah * 0.62f), cw = ch / aspect;
            float rest = ah - ch;
            float lh = rest * 0.52f;
            drawLesson(p, 0, top, W, lh);
            drawDeck(p, 0, top + lh, W, rest - lh);
            drawCdu(p, (W - cw) / 2, bot - ch, cw, ch);
        } else {
            float ch = ah, cw = Math.min(ch / aspect, W * 0.55f);
            ch = cw * aspect;
            drawCdu(p, 0, top + (ah - ch) / 2, cw, ch);
            float rw = W - cw;
            drawLesson(p, cw, top, rw, ah * 0.5f);
            drawDeck(p, cw, top + ah * 0.5f, rw, ah * 0.5f);
        }
        if (listOpen) drawList(p, top, bot);
        if (articleOpen) drawArticle(p, top, bot);
        if (card != null) drawCard(p, top, bot);
    }

    private static int dim(int argb, float k) {
        int r = (int) (((argb >> 16) & 255) * k), g = (int) (((argb >> 8) & 255) * k), b = (int) ((argb & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void screw(Painter p, float cx, float cy, float r) {
        p.circle(cx, cy + r * 0.15f, r * 1.15f, 0xFF2A2E34);
        p.circle(cx, cy, r, 0xFFB8BCC2);
        p.circle(cx, cy, r * 0.82f, 0xFF8E939A);
        p.line(cx - r * 0.6f, cy - r * 0.35f, cx + r * 0.6f, cy + r * 0.35f, r * 0.28f, 0xFF3A3E44);
    }

    private void key(Painter p, float x, float y, float w, float h, String code, String l1, String l2, float size) {
        boolean down = code.equals(pressed);
        float g = Math.min(w, h) * 0.07f;
        float kx = x + g, ky = y + g, kw = w - 2 * g, kh = h - 2 * g, r = Math.min(kw, kh) * 0.16f;
        p.rrect(kx - g * 0.5f, ky - g * 0.3f, kw + g, kh + g * 1.1f, r * 1.2f, 0xFF15171A);
        if (down) p.rrectGrad(kx, ky + g * 0.4f, kw, kh, r, 0xFF16181B, 0xFF24272B);
        else p.rrectGrad(kx, ky, kw, kh, r, 0xFF474C54, 0xFF1D2024);
        if (!down) p.line(kx + r, ky + g * 0.5f, kx + kw - r, ky + g * 0.5f, Math.max(1, g * 0.35f), 0xFF6A7079);
        while (size > 4 && p.textWidth(l1, size, BOLD) > kw * 0.84f) size *= 0.95f;
        int ink = down ? 0xFFAAAAAA : 0xFFF2F2F2;
        float off = down ? g * 0.4f : 0;
        if (l2 == null) {
            p.text(l1, kx + kw / 2, ky + kh / 2 + size * 0.36f + off, size, ink, BOLD | CENTER);
        } else {
            p.text(l1, kx + kw / 2, ky + kh / 2 - size * 0.10f + off, size, ink, BOLD | CENTER);
            p.text(l2, kx + kw / 2, ky + kh / 2 + size * 0.95f + off, size, ink, BOLD | CENTER);
        }
        btn(x, y, w, h, code);
    }

    private void drawCdu(Painter p, float x, float y, float w, float h) {
        // case
        p.rrect(x + w * 0.004f, y + h * 0.004f, w * 0.992f, h * 0.992f, w * 0.035f, 0xFF1A1C20);
        p.rrectGrad(x + w * 0.01f, y + h * 0.008f, w * 0.98f, h * 0.984f, w * 0.03f, 0xFF7C8591, 0xFF4B525C);
        p.rrectStroke(x + w * 0.01f, y + h * 0.008f, w * 0.98f, h * 0.984f, w * 0.03f, Math.max(1, w * 0.003f), 0xFF9AA3AE);
        p.rrectGrad(x + w * 0.022f, y + h * 0.018f, w * 0.956f, h * 0.964f, w * 0.024f, 0xFF6A727D, 0xFF545B65);
        float sr = w * 0.013f;
        screw(p, x + w * 0.05f, y + h * 0.035f, sr);
        screw(p, x + w * 0.95f, y + h * 0.035f, sr);
        screw(p, x + w * 0.05f, y + h * 0.965f, sr);

        // display
        float dh = h * 0.43f;
        float gx = x + w * 0.135f, gw = w * 0.73f, gy = y + h * 0.03f, gh = dh - h * 0.045f;
        p.rrect(gx - w * 0.012f, gy - w * 0.012f, gw + w * 0.024f, gh + w * 0.024f, w * 0.018f, 0xFF24272C);
        p.rrectStroke(gx - w * 0.012f, gy - w * 0.012f, gw + w * 0.024f, gh + w * 0.024f, w * 0.018f, Math.max(1, w * 0.002f), 0xFF3C4148);
        p.rrect(gx, gy, gw, gh, w * 0.01f, 0xFF020303);
        float tx = gx + gw * 0.03f, tw = gw * 0.94f, ty = gy + gh * 0.035f, th = gh * 0.93f;
        float cw = tw / Screen.COLS, chh = th / Screen.ROWS;
        btn(gx, gy, gw, gh, "SCREEN");
        // line select keys
        for (int n = 1; n <= 5; n++) {
            float cy = ty + (2 * n + 0.5f) * chh;
            float kw = w * 0.082f, kh = chh * 1.45f;
            for (int side = 0; side < 2; side++) {
                float kx = side == 0 ? x + w * 0.03f : x + w * 0.97f - kw;
                String code = (side == 0 ? "L" : "R") + n;
                boolean down = code.equals(pressed);
                float m = kw * 0.1f;
                p.rrect(kx + m * 0.5f, cy - kh / 2 + kh * 0.14f, kw - m, kh * 0.80f, kh * 0.14f, 0xFF1A1C20);
                if (down) p.rrectGrad(kx + m, cy - kh / 2 + kh * 0.20f, kw - 2 * m, kh * 0.64f, kh * 0.12f, 0xFF7B8087, 0xFF94999F);
                else p.rrectGrad(kx + m, cy - kh / 2 + kh * 0.17f, kw - 2 * m, kh * 0.64f, kh * 0.12f, 0xFFD3D6DA, 0xFF9197A0);
                p.line(kx + kw * 0.33f, cy, kx + kw * 0.67f, cy, Math.max(1.5f, kh * 0.06f), 0xFF23262A);
                // a generous touch area around the small key
                btn(side == 0 ? x : kx - w * 0.01f, cy - chh, kw + w * 0.04f, chh * 2, code);
            }
        }
        // characters
        if (f.power != 0) {
            float big = Math.min(chh * 0.84f, cw / 0.64f), small = big * 0.74f;
            float k = 0.40f + 0.12f * f.bright;
            boolean on = cdu.blinkOn();
            Screen s = cdu.s;
            for (int r = 0; r < Screen.ROWS; r++) {
                float base = ty + r * chh + chh * 0.80f;
                for (int c = 0; c < Screen.COLS; c++) {
                    char ch = s.ch[r][c];
                    boolean inv = s.inv[r][c];
                    if (ch == ' ' && !inv) continue;
                    if (s.flash[r][c] && !on) continue;
                    int col = dim(PALETTE[s.color[r][c]], Math.min(1f, k));
                    float cx = tx + c * cw;
                    if (inv) {
                        p.rect(cx, ty + r * chh + chh * 0.06f, cw + 0.5f, chh * 0.9f, col);
                        col = 0xFF000000;
                    }
                    float size = s.large[r][c] ? big : small;
                    glyph(p, ch, cx, base, cw, size, col);
                }
            }
            // faint glass reflection
            p.line(gx + gw * 0.02f, gy + gh * 0.012f, gx + gw * 0.98f, gy + gh * 0.012f, Math.max(1, h * 0.0015f), 0x22FFFFFF);
        }
        p.text("FMS 1", x + w * 0.5f, y + dh + h * 0.012f, h * 0.014f, 0xFF2B3037, BOLD | CENTER);

        // keyboard
        float ky = y + dh + h * 0.022f, kh = y + h * 0.972f - ky, rowH = kh / 6;
        float kx = x + w * 0.065f, kw = w * 0.87f;
        float lw = kw * 0.685f, rx = kx + kw * 0.715f, rw = kw * 0.285f, dw = rw / 3;
        String[][] fn = {{"DATA", "NAV", "VNAV", "DTO", "LIST", "PREV"}, {"FUEL", "FPL", "PERF", "TUNE", "MENU", "NEXT"}};
        float fw = lw / 6, letW = lw / 7;
        float fs = Math.min(rowH * 0.25f, fw * 0.27f), ls2 = rowH * 0.40f;
        for (int r = 0; r < 2; r++) {
            for (int i = 0; i < 6; i++) key(p, kx + i * fw, ky + r * rowH, fw, rowH, fn[r][i], fn[r][i], null, fs);
        }
        String[] rows = {"ABCDEFG", "HIJKLMN", "OPQRST", "UVWXYZ"};
        for (int r = 0; r < 4; r++) {
            float off = rows[r].length() == 6 ? letW * 0.5f : 0;
            for (int i = 0; i < rows[r].length(); i++) {
                String c = rows[r].substring(i, i + 1);
                key(p, kx + off + i * letW, ky + (r + 2) * rowH, letW, rowH, c, c, null, ls2);
            }
        }
        String[][] num = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}};
        for (int r = 0; r < 3; r++) for (int i = 0; i < 3; i++) key(p, rx + i * dw, ky + r * rowH, dw, rowH, num[r][i], num[r][i], null, ls2);
        key(p, rx, ky + 3 * rowH, dw, rowH, "BACK", "BACK", null, fs);
        key(p, rx + dw, ky + 3 * rowH, dw, rowH, "0", "0", null, ls2);
        key(p, rx + 2 * dw, ky + 3 * rowH, dw, rowH, "MSG", "MSG", null, fs);
        key(p, rx, ky + 4 * rowH, dw, rowH, "ONOFF", "ON/OFF", "DIM", fs * 0.86f);
        key(p, rx + dw, ky + 4 * rowH, dw, rowH, "PM", "±", null, ls2);
        key(p, rx, ky + 5 * rowH, dw * 2, rowH, "ENTER", "ENTER", null, fs * 1.15f);
        screw(p, rx + 2.5f * dw, ky + 5 * rowH, sr);
    }

    private void glyph(Painter p, char ch, float x, float base, float cw, float size, int col) {
        float mid = base - size * 0.36f, sw = Math.max(1.5f, size * 0.10f);
        float a = cw * 0.12f, b = cw * 0.88f;
        switch (ch) {
            case Screen.LA:
                p.line(x + a, mid, x + b, mid, sw, col);
                p.poly(new float[] {x + a - sw * 0.3f, mid, x + cw * 0.5f, mid - size * 0.24f, x + cw * 0.5f, mid + size * 0.24f}, col);
                break;
            case Screen.RA:
                p.line(x + a, mid, x + b, mid, sw, col);
                p.poly(new float[] {x + b + sw * 0.3f, mid, x + cw * 0.5f, mid - size * 0.24f, x + cw * 0.5f, mid + size * 0.24f}, col);
                break;
            case Screen.UP:
                p.line(x + cw / 2, base, x + cw / 2, base - size * 0.7f, sw, col);
                p.poly(new float[] {x + cw / 2, base - size * 0.78f, x + cw * 0.2f, base - size * 0.42f, x + cw * 0.8f, base - size * 0.42f}, col);
                break;
            case Screen.DEG:
                p.circleStroke(x + cw * 0.38f, base - size * 0.58f, size * 0.13f, sw * 0.8f, col);
                break;
            default:
                p.text(String.valueOf(ch), x + cw / 2, base, size, col, MONO | CENTER | BOLD);
                break;
        }
    }

    // ---- flight deck strip -------------------------------------------------------------------------------

    private void deckBtn(Painter p, float x, float y, float w, float h, String code, String label, boolean lit) {
        boolean down = code.equals(pressed);
        float g = h * 0.08f;
        p.rrectGrad(x + g, y + g, w - 2 * g, h - 2 * g, h * 0.16f, down ? 0xFF1B2026 : (lit ? 0xFF2E5B3A : 0xFF333A44), down ? 0xFF262C34 : (lit ? 0xFF1E3E27 : 0xFF20252C));
        p.rrectStroke(x + g, y + g, w - 2 * g, h - 2 * g, h * 0.16f, Math.max(1, dp * 0.7f), lit ? 0xFF58C070 : 0xFF4C5561);
        float size = Math.min(h * 0.34f, 15 * dp);
        while (size > 8 * dp && p.textWidth(label, size, BOLD) > w - 4 * g) size -= dp;
        p.text(label, x + w / 2, y + h / 2 + size * 0.36f, size, lit ? 0xFFDDFFE4 : 0xFFE6E9ED, BOLD | CENTER);
        btn(x, y, w, h, code);
    }

    private void drawDeck(Painter p, float x, float y, float w, float h) {
        p.rect(x, y, w, h, 0xFF14171B);
        p.line(x, y, x + w, y, Math.max(1, dp), 0xFF2A2F36);
        float pad = 6 * dp;
        float ms = Math.min(h - 2 * pad, w * 0.46f);
        drawMap(p, x + pad, y + pad, ms, h - 2 * pad);
        btn(x + pad, y + pad, ms, h - 2 * pad, "S_MAP");
        float cx = x + pad * 2 + ms, cw = x + w - pad - cx;
        float lh = Math.min(17 * dp, h * 0.105f);
        float ty = y + pad + lh * 0.9f;
        int lab = 0xFF8A93A0, val = 0xFFE8ECEF;
        float ts = lh * 0.78f;
        p.text("ALT", cx, ty, ts, lab, BOLD);
        p.text(String.format(java.util.Locale.US, "%.0f", f.alt), cx + cw * 0.20f, ty, ts, val, BOLD | MONO);
        p.text("SEL", cx + cw * 0.52f, ty, ts, lab, BOLD);
        p.text(String.format(java.util.Locale.US, "%.0f", f.selAlt), cx + cw * 0.72f, ty, ts, 0xFF38D8F4, BOLD | MONO);
        ty += lh;
        p.text("HDG", cx, ty, ts, lab, BOLD);
        p.text(Geo.deg3(f.hdg - f.var), cx + cw * 0.20f, ty, ts, val, BOLD | MONO);
        p.text("BUG", cx + cw * 0.52f, ty, ts, lab, BOLD);
        p.text(Geo.deg3(f.selHdg), cx + cw * 0.72f, ty, ts, f.apNav ? lab : 0xFF38D8F4, BOLD | MONO);
        ty += lh;
        p.text("GS", cx, ty, ts, lab, BOLD);
        p.text(String.format(java.util.Locale.US, "%.0f", f.gs), cx + cw * 0.20f, ty, ts, val, BOLD | MONO);
        String st = deckNoteT > 0 ? deckNote : f.onGround ? "ON GROUND" : f.paused ? "PAUSED" : "";
        p.text(st, cx + cw * 0.52f, ty, ts, 0xFFFFB428, BOLD);
        float by = ty + lh * 0.45f, bh = (y + h - pad - by) / 4, bw = cw / 2;
        deckBtn(p, cx, by, bw, bh, "S_TO", f.onGround ? "T/O" : "AIRBORNE", false);
        deckBtn(p, cx + bw, by, bw, bh, "S_AP", f.apNav ? "AP: FMS" : "AP: HDG", f.apNav);
        deckBtn(p, cx, by + bh, bw, bh, "S_HL", "HDG −", false);
        deckBtn(p, cx + bw, by + bh, bw, bh, "S_HR", "HDG +", false);
        deckBtn(p, cx, by + 2 * bh, bw, bh, "S_AD", "ALT −", false);
        deckBtn(p, cx + bw, by + 2 * bh, bw, bh, "S_AU", "ALT +", false);
        deckBtn(p, cx, by + 3 * bh, bw, bh, "S_SPD", "SPEED x" + f.warp, f.warp > 1);
        deckBtn(p, cx + bw, by + 3 * bh, bw, bh, "S_PAUSE", f.paused ? "RESUME" : "PAUSE", f.paused);
    }

    private void drawMap(Painter p, float x, float y, float w, float h) {
        p.rrect(x, y, w, h, 4 * dp, 0xFF000000);
        p.rrectStroke(x, y, w, h, 4 * dp, Math.max(1, dp), 0xFF3A4048);
        p.clip(x + 1, y + 1, w - 2, h - 2);
        float cx = x + w / 2, cy = y + h * 0.80f, rad = Math.min(h * 0.66f, w * 0.60f);
        double up = f.onGround ? f.hdg : f.trk;
        double range = 20;
        if (f.power == 2 && f.navValid && !f.hdgLeg) {
            double need = f.distTo * 1.12;
            if (f.hold != null && f.hold.state == 2) need = 9;
            double[] steps = {5, 10, 20, 40, 80, 160, 320};
            range = 320;
            for (double s : steps) if (s >= need) { range = s; break; }
        }
        float ppn = (float) (rad / range);
        int white = 0xFFD8D8D8, mg = 0xFFF458F0;
        float ts = Math.min(11 * dp, w * 0.062f);
        // compass arc
        for (int hd = 0; hd < 360; hd += 10) {
            double rel = Geo.diff(hd, up - f.var);
            if (Math.abs(rel) > 62) continue;
            double a = Math.toRadians(rel);
            float s = (float) Math.sin(a), c = (float) Math.cos(a);
            boolean major = hd % 30 == 0;
            float r2 = rad - (major ? 9 : 5) * dp;
            p.line(cx + s * rad, cy - c * rad, cx + s * r2, cy - c * r2, Math.max(1, dp * 0.9f), white);
            if (major) {
                String t = hd == 0 ? "N" : hd == 90 ? "E" : hd == 180 ? "S" : hd == 270 ? "W" : "" + hd / 10;
                float r3 = rad - 19 * dp;
                p.text(t, cx + s * r3, cy - c * r3 + ts * 0.36f, ts, white, BOLD | CENTER);
            }
        }
        for (int a = -62; a < 62; a += 4) {
            double a1 = Math.toRadians(a), a2 = Math.toRadians(a + 4);
            p.line(cx + (float) Math.sin(a1) * rad, cy - (float) Math.cos(a1) * rad, cx + (float) Math.sin(a2) * rad, cy - (float) Math.cos(a2) * rad, Math.max(1, dp * 0.9f), white);
        }
        // route
        if (f.power == 2 && f.initialized) {
            Wpt prev = null;
            for (int i = 0; i < f.fpl.size(); i++) {
                Leg l = f.fpl.get(i);
                if (l.type >= Leg.GAP) { prev = null; continue; }
                if (l.type != Leg.WPT) continue;
                float[] b = proj(l.wpt.lat, l.wpt.lon, cx, cy, ppn, up);
                if (prev != null && i != f.toIdx) {
                    float[] a = proj(prev.lat, prev.lon, cx, cy, ppn, up);
                    if (near(a, cx, cy, rad) || near(b, cx, cy, rad)) p.line(a[0], a[1], b[0], b[1], Math.max(1.2f, dp), i < f.toIdx ? 0xFF606468 : white);
                }
                prev = l.wpt;
            }
            Leg to = f.toLeg();
            if (to != null && to.type == Leg.WPT) {
                float[] a = proj(f.fromLat, f.fromLon, cx, cy, ppn, up), b = proj(to.wpt.lat, to.wpt.lon, cx, cy, ppn, up);
                p.line(a[0], a[1], b[0], b[1], Math.max(1.6f, dp * 1.4f), mg);
            }
            for (int i = 0; i < f.fpl.size(); i++) {
                Leg l = f.fpl.get(i);
                if (l.type != Leg.WPT) continue;
                float[] b = proj(l.wpt.lat, l.wpt.lon, cx, cy, ppn, up);
                if (b[0] < x - 20 || b[0] > x + w + 20 || b[1] < y - 20 || b[1] > y + h + 20) continue;
                int col = i == f.toIdx ? mg : white;
                float q = 4.5f * dp, t = 1.2f * dp;
                p.poly(new float[] {b[0], b[1] - q, b[0] + t, b[1] - t, b[0] + q, b[1], b[0] + t, b[1] + t, b[0], b[1] + q, b[0] - t, b[1] + t, b[0] - q, b[1], b[0] - t, b[1] - t}, col);
                p.text(l.wpt.id, b[0] + q + 2 * dp, b[1] - 2 * dp, ts * 0.9f, col, BOLD);
            }
        }
        // aircraft
        float q = 7 * dp;
        p.line(cx, cy - q, cx, cy + q, Math.max(2, dp * 1.6f), 0xFFFFFFFF);
        p.line(cx - q, cy - q * 0.1f, cx + q, cy - q * 0.1f, Math.max(2, dp * 1.6f), 0xFFFFFFFF);
        p.line(cx - q * 0.45f, cy + q * 0.85f, cx + q * 0.45f, cy + q * 0.85f, Math.max(2, dp * 1.4f), 0xFFFFFFFF);
        p.unclip();
        // heading box and range
        String hd = Geo.deg3(up - f.var);
        float bw = ts * 2.6f, bh = ts * 1.5f;
        p.rect(cx - bw / 2, y + 2 * dp, bw, bh, 0xFF000000);
        p.rrectStroke(cx - bw / 2, y + 2 * dp, bw, bh, 2, Math.max(1, dp * 0.9f), white);
        p.text(hd, cx, y + 2 * dp + bh * 0.76f, ts * 1.05f, white, BOLD | CENTER | MONO);
        p.text(String.format(java.util.Locale.US, "%.0f nm", range), x + 5 * dp, y + h - 5 * dp, ts * 0.9f, 0xFF38D8F4, BOLD);
        p.text(f.onGround ? "HDG" : "TRK", x + 5 * dp, y + ts * 1.3f, ts * 0.9f, 0xFF30E650, BOLD);
    }

    private static boolean near(float[] a, float cx, float cy, float rad) {
        return Math.hypot(a[0] - cx, a[1] - cy) < rad * 3;
    }

    private float[] proj(double lat, double lon, float cx, float cy, float ppn, double up) {
        double d = Geo.dist(f.lat, f.lon, lat, lon), b = Math.toRadians(Geo.brg(f.lat, f.lon, lat, lon) - up);
        return new float[] {cx + (float) (Math.sin(b) * d * ppn), cy - (float) (Math.cos(b) * d * ppn)};
    }

    // ---- lesson panel ------------------------------------------------------------------------------------

    static List<String> wrap(Painter p, String text, float size, float maxW, int flags) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String t = line.length() == 0 ? word : line + " " + word;
            if (p.textWidth(t, size, flags) > maxW && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(t);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void pill(Painter p, float x, float y, float w, float h, String code, String label, int fill, int ink) {
        boolean down = code.equals(pressed);
        p.rrect(x, y, w, h, h * 0.3f, down ? dim(fill, 0.6f) : fill);
        float size = Math.min(h * 0.44f, 14 * dp);
        p.text(label, x + w / 2, y + h / 2 + size * 0.36f, size, ink, BOLD | CENTER);
        btn(x - 2 * dp, y - 4 * dp, w + 4 * dp, h + 8 * dp, code);
    }

    private void drawLesson(Painter p, float x, float y, float w, float h) {
        p.rect(x, y, w, h, 0xFF0F1215);
        float pad = 10 * dp, hh = Math.min(34 * dp, h * 0.20f);
        Lesson l = ls.lesson();
        // header
        p.rect(x, y, w, hh, 0xFF1A1F25);
        float bw = 92 * dp;
        pill(p, x + w - bw - pad * 0.6f, y + hh * 0.14f, bw, hh * 0.72f, "U_LIST", "CONTENTS", 0xFF2D3640, 0xFFE8ECEF);
        float hs = Math.min(15 * dp, hh * 0.46f);
        String head = l == null ? "Free practice" : (ls.current + 1) + "/" + ls.all.size() + "  " + l.title;
        float maxHead = w - bw - pad * 2.2f;
        while (hs > 9 * dp && p.textWidth(head, hs, BOLD) > maxHead) hs -= dp * 0.5f;
        p.text(head, x + pad, y + hh / 2 + hs * 0.36f, hs, 0xFFFFFFFF, BOLD);
        float fy = y + h - 34 * dp, fh = 26 * dp;
        float by = y + hh + pad * 0.7f, bodyH = fy - by - pad * 0.3f, tw = w - 2 * pad;
        if (l == null) {
            body(p, "Nothing is being checked. The unit and the aircraft are yours. Press and hold any key for an explanation. Open CONTENTS to start or resume a lesson.", null, x + pad, by, tw, bodyH, 0xFFD5DADF);
            return;
        }
        if (ls.finished()) {
            p.text("LESSON COMPLETE", x + pad, by + 14 * dp, 13 * dp, 0xFF30E650, BOLD);
            body(p, ls.current + 1 < ls.all.size() ? "Next: " + ls.all.get(ls.current + 1).title + "." : "That was the last one. You have covered everything in this trainer.",
                    null, x + pad, by + 22 * dp, tw, bodyH - 22 * dp, 0xFFD5DADF);
            pill(p, x + pad, fy, 92 * dp, fh, "U_RESTART", "AGAIN", 0xFF2D3640, 0xFFE8ECEF);
            if (ls.current + 1 < ls.all.size()) pill(p, x + w - pad - 130 * dp, fy, 130 * dp, fh, "U_NEXT", "NEXT LESSON", 0xFF2E7D46, 0xFFFFFFFF);
            return;
        }
        Lessons.Step st = l.steps.get(ls.step);
        String tag = "STEP " + (ls.step + 1) + " OF " + l.steps.size();
        p.text(tag, x + pad, by + 11 * dp, 11 * dp, 0xFF38D8F4, BOLD);
        if (ls.flash > 0 && ls.step > 0) p.text("PREVIOUS STEP DONE", x + pad + p.textWidth(tag, 11 * dp, BOLD) + 12 * dp, by + 11 * dp, 11 * dp, 0xFF30E650, BOLD);
        String hint = showHint ? (st.hint != null ? "Keys: " + st.hint : "No extra hint for this step: the keys are named in the text.") : null;
        body(p, st.text, hint, x + pad, by + 17 * dp, tw, bodyH - 17 * dp, 0xFFE4E8EC);
        pill(p, x + pad, fy, 92 * dp, fh, "U_RESTART", "RESTART", 0xFF2D3640, 0xFFE8ECEF);
        pill(p, x + pad + 100 * dp, fy, 70 * dp, fh, "U_HINT", "HINT", showHint ? 0xFF6B5A1E : 0xFF2D3640, 0xFFE8ECEF);
        float hx = x + pad + 180 * dp, hw = w - pad - l.steps.size() * 9.6f * dp - hx - 6 * dp;
        if (hw > p.textWidth("Hold any key for help", 10.5f * dp, 0)) p.text("Hold any key for help", hx, fy + fh / 2 + 4 * dp, 10.5f * dp, 0xFF6F7985, 0);
        // progress dots
        float dx = x + w - pad, r = 3.2f * dp;
        for (int i = l.steps.size() - 1; i >= 0; i--) {
            p.circle(dx - r, fy + fh / 2, r, i < ls.step ? 0xFF30E650 : i == ls.step ? 0xFF38D8F4 : 0xFF3A424C);
            dx -= r * 3;
        }
    }

    private void body(Painter p, String text, String extra, float x, float y, float w, float h, int ink) {
        float size = 15.5f * dp;
        List<String> lines, ex;
        while (true) {
            lines = wrap(p, text, size, w, 0);
            ex = extra == null ? new ArrayList<String>() : wrap(p, extra, size * 0.92f, w, 0);
            if ((lines.size() + ex.size()) * size * 1.3f <= h || size <= 10 * dp) break;
            size -= dp * 0.5f;
        }
        float ly = y + size;
        for (String s : lines) {
            p.text(s, x, ly, size, ink, 0);
            ly += size * 1.3f;
        }
        for (String s : ex) {
            p.text(s, x, ly, size * 0.92f, 0xFFFFB428, 0);
            ly += size * 1.3f;
        }
    }

    private void drawList(Painter p, float top, float bot) {
        p.rect(0, 0, W, H, 0xFF0B0D0F);
        float pad = 14 * dp, rowH = 44 * dp, y0 = top + 52 * dp;
        p.text("CONTENTS", pad, top + 34 * dp, 20 * dp, 0xFFFFFFFF, BOLD);
        int doneN = 0;
        for (boolean d : ls.done) if (d) doneN++;
        p.text(doneN + " of " + ls.all.size() + " done", W - pad, top + 34 * dp, 13 * dp, 0xFF8A93A0, RIGHT);
        listRows.clear();
        p.clip(0, y0, W, bot - y0);
        float y = y0 - listScroll;
        y = row(p, y, rowH, -2, "Close this list", "", 0xFF8A93A0, y0, bot);
        y = row(p, y, rowH, -3, "About this FMS", "overview", 0xFFE4E8EC, y0, bot);
        y = row(p, y, rowH, -1, "Free practice", "no checking", 0xFFE4E8EC, y0, bot);
        String mod = "";
        for (int i = 0; i < ls.all.size(); i++) {
            Lesson l = ls.all.get(i);
            if (!l.module.equals(mod)) {
                mod = l.module;
                if (y + rowH > y0 && y < bot) p.text(mod, pad, y + rowH * 0.66f, 12 * dp, 0xFF38D8F4, BOLD);
                y += rowH * 0.8f;
            }
            y = row(p, y, rowH, i, (i + 1) + "  " + l.title, ls.done[i] ? "done" : (i == ls.current ? "current" : ""), ls.done[i] ? 0xFF9FD8AC : 0xFFE4E8EC, y0, bot);
        }
        listMax = Math.max(0, y + listScroll - bot + pad);
        p.unclip();
    }

    private float row(Painter p, float y, float rowH, int idx, String a, String b, int ink, float y0, float bot) {
        float pad = 14 * dp;
        if (y + rowH > y0 && y < bot) {
            p.rrect(pad * 0.5f, y + 2 * dp, W - pad, rowH - 4 * dp, 6 * dp, idx == ls.current ? 0xFF24303C : 0xFF171B20);
            float size = 15 * dp;
            while (size > 10 * dp && p.textWidth(a, size, 0) > W - pad * 3 - 60 * dp) size -= dp * 0.5f;
            p.text(a, pad * 1.3f, y + rowH / 2 + size * 0.36f, size, ink, 0);
            if (!b.isEmpty()) p.text(b, W - pad * 1.3f, y + rowH / 2 + 4 * dp, 11 * dp, b.equals("done") ? 0xFF30E650 : 0xFF8A93A0, RIGHT);
            listRows.add(new float[] {Math.max(y, y0), Math.min(y + rowH, bot), idx});
        }
        return y + rowH;
    }

    private void drawArticle(Painter p, float top, float bot) {
        p.rect(0, 0, W, H, 0xFF0B0D0F);
        float pad = 16 * dp, y0 = top + 52 * dp, tw = Math.min(W - 2 * pad, 620 * dp), x = (W - tw) / 2;
        p.text("ABOUT THIS FMS", x, top + 34 * dp, 18 * dp, 0xFFFFFFFF, BOLD);
        p.text("Close", x + tw, top + 34 * dp, 14 * dp, 0xFF38D8F4, BOLD | RIGHT);
        p.clip(0, y0, W, bot - y0);
        float y = y0 - artScroll + 6 * dp, size = 15 * dp;
        for (String[] sec : Help.OVERVIEW) {
            y += 10 * dp;
            if (y > y0 - 40 * dp && y < bot + 40 * dp) p.text(sec[0], x, y + 16 * dp, 17 * dp, 0xFF38D8F4, BOLD);
            y += 28 * dp;
            for (int i = 1; i < sec.length; i++) {
                for (String line : wrap(p, sec[i], size, tw, 0)) {
                    if (y > y0 - 40 * dp && y < bot + 40 * dp) p.text(line, x, y + size, size, 0xFFE0E4E8, 0);
                    y += size * 1.38f;
                }
                y += size * 0.6f;
            }
        }
        artMax = Math.max(0, y + artScroll - bot + pad * 2);
        p.unclip();
    }

    private void drawCard(Painter p, float top, float bot) {
        p.rect(0, 0, W, H, 0xB4000000);
        float cw = Math.min(W * 0.88f, 440 * dp), pad = 16 * dp, tw = cw - 2 * pad, size = 15 * dp;
        List<String> lines = wrap(p, card.body, size, tw, 0);
        List<String> full = wrap(p, card.full, 16 * dp, tw, BOLD);
        float ch = pad + 24 * dp + full.size() * 22 * dp + 8 * dp + lines.size() * size * 1.36f + 30 * dp;
        float x = (W - cw) / 2, y = Math.max(top + 8 * dp, top + (bot - top - ch) / 2);
        p.rrect(x, y, cw, ch, 12 * dp, 0xFF1B2128);
        p.rrectStroke(x, y, cw, ch, 12 * dp, Math.max(1, dp), 0xFF38D8F4);
        float ty = y + pad + 14 * dp;
        p.text(card.title, x + pad, ty, 14 * dp, 0xFF38D8F4, BOLD | MONO);
        ty += 10 * dp;
        for (String s : full) {
            ty += 22 * dp;
            p.text(s, x + pad, ty - 4 * dp, 16 * dp, 0xFFFFFFFF, BOLD);
        }
        ty += 8 * dp;
        for (String s : lines) {
            ty += size * 1.36f;
            p.text(s, x + pad, ty - size * 0.3f, size, 0xFFDCE1E6, 0);
        }
        p.text("Tap to close", x + cw - pad, y + ch - 10 * dp, 11 * dp, 0xFF6F7985, RIGHT);
    }
}
