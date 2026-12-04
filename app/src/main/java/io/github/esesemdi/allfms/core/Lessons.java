package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.Fms.Leg;
import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.List;

/** The built-in course: tasks to do on the unit, each checked against what the FMS actually did. */
public final class Lessons {
    public interface Check {
        boolean ok(Fms f, Cdu c);
    }

    public interface Setup {
        void run(Fms f, Cdu c);
    }

    public static final class Step {
        public final String text, hint;
        final Check check;

        Step(String text, String hint, Check check) {
            this.text = text;
            this.hint = hint;
            this.check = check;
        }
    }

    public static final class Lesson {
        public final String module, title;
        public final List<Step> steps = new ArrayList<>();
        final Setup setup;
        /** added after the first release: not part of the old saved progress format */
        boolean fresh;

        Lesson(String module, String title, Setup setup) {
            this.module = module;
            this.title = title;
            this.setup = setup;
        }

        Lesson s(String text, Check check) {
            steps.add(new Step(text, null, check));
            return this;
        }

        Lesson s(String text, String hint, Check check) {
            steps.add(new Step(text, hint, check));
            return this;
        }
    }

    public final List<Lesson> all = new ArrayList<>();
    public final Fms f;
    public final Cdu c;
    /** index of the running lesson, -1 for free practice */
    public int current = -1;
    public int step;
    public boolean[] done;
    /** seconds left of the "step done" flash */
    public double flash;

    public Lessons(Fms f, Cdu c) {
        this.f = f;
        this.c = c;
        build();
        done = new boolean[all.size()];
        String ids = f.store.get("lessons_done_ids");
        if (ids != null) {
            for (String t : ids.split("\\|")) {
                int i = indexOf(t);
                if (i >= 0) done[i] = true;
            }
        } else {
            String d = f.store.get("lessons_done");
            List<Integer> old = firstRelease();
            if (d != null) for (int i = 0; i < d.length() && i < old.size(); i++) done[old.get(i)] = d.charAt(i) == '1';
        }
    }

    private List<Integer> firstRelease() {
        List<Integer> old = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) if (!all.get(i).fresh) old.add(i);
        return old;
    }

    public int indexOf(String title) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).title.equals(title)) return i;
        return -1;
    }

    /** The lesson to open at start-up: where the user left off, else the first one not done; -1 for free practice. */
    public int resume() {
        String id = f.store.get("lesson_current_id");
        if (id != null) return id.isEmpty() ? -1 : Math.max(0, indexOf(id));
        try {
            String n = f.store.get("lesson_current");
            List<Integer> old = firstRelease();
            if (n != null) {
                int i = Integer.parseInt(n);
                return i < 0 ? -1 : (i < old.size() ? old.get(i) : firstNotDone());
            }
        } catch (NumberFormatException e) {
            // fall through
        }
        return firstNotDone();
    }

    public Lesson lesson() {
        return current >= 0 && current < all.size() ? all.get(current) : null;
    }

    public boolean finished() {
        Lesson l = lesson();
        return l != null && step >= l.steps.size();
    }

    public void start(int i) {
        current = i;
        step = 0;
        flash = 0;
        Lesson l = lesson();
        if (l != null) {
            l.setup.run(f, c);
            c.render();
        }
        f.events.clear();
        if (l != null) f.store.put("lesson_current_id", l.title);
    }

    public int firstNotDone() {
        for (int i = 0; i < done.length; i++) if (!done[i]) return i;
        return 0;
    }

    public void tick(double dt) {
        if (flash > 0) flash -= dt;
        Lesson l = lesson();
        if (l == null || step >= l.steps.size()) return;
        boolean ok;
        try {
            ok = l.steps.get(step).check.ok(f, c);
        } catch (RuntimeException e) {
            ok = false;
        }
        if (ok) {
            step++;
            flash = 1.2;
            f.events.clear();
            if (step >= l.steps.size()) {
                done[current] = true;
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < done.length; i++) if (done[i]) b.append(all.get(i).title).append('|');
                f.store.put("lessons_done_ids", b.toString());
            }
        }
    }

    // ---- situations a lesson starts from ----------------------------------------------------------------

    static void cold(Fms f, Cdu c, String apt) {
        f.powerOff();
        f.reposition(f.db.airport(apt));
        f.fuel = 5200;
        f.fuelConfirmed = false;
        f.paused = false;
        f.apNav = true;
        f.selAlt = 5000;
        f.bright = 3;
        c.page = CduBase.P_OFF;
        c.clearStack();
        c.cur = null;
        c.buf = "";
    }

    /** Powered up at an airport with the position accepted and a flight plan of the given identifiers. */
    static void ready(Fms f, Cdu c, int page, String... ids) {
        cold(f, c, ids[0]);
        f.power = 2;
        f.initialized = true;
        Wpt prev = null;
        for (String id : ids) {
            Wpt w = prev == null ? f.db.airport(id) : f.db.first(id, prev.lat, prev.lon);
            if (id.equals("*GAP*")) {
                f.fpl.add(new Leg(Leg.GAP));
                continue;
            }
            f.fpl.add(new Leg(w));
            prev = w;
        }
        f.fplChanged(null);
        c.goTo(page);
    }

    /** In the air, a given distance short of flight plan waypoint toIdx, tracking toward it. */
    static void flying(Fms f, Cdu c, int toIdx, double shortNm, double alt, String... ids) {
        ready(f, c, CduBase.P_NAV, ids);
        Wpt to = f.fpl.get(toIdx).wpt, fr = f.fpl.get(toIdx - 1).wpt;
        double b = Geo.brg(to.lat, to.lon, fr.lat, fr.lon);
        double[] p = Geo.dest(to.lat, to.lon, b, shortNm);
        f.airborne(p[0], p[1], alt, Geo.norm(b + 180));
        f.toIdx = toIdx;
        f.fromLat = fr.lat;
        f.fromLon = fr.lon;
        f.fromName = fr.id;
        f.tick(0.1);
    }

    static void forget(Fms f, String id) {
        for (int i = f.db.pilot.size() - 1; i >= 0; i--) {
            if (f.db.pilot.get(i).id.equals(id)) f.db.removePilot(f.db.pilot.get(i));
        }
    }

    static String ids(Fms f) {
        StringBuilder b = new StringBuilder();
        for (Leg l : f.fpl) b.append(l.label()).append(' ');
        return b.toString().trim();
    }

    static boolean has(Fms f, String id) {
        return (" " + ids(f) + " ").contains(" " + id + " ");
    }

    static boolean ev(Fms f, String e) {
        return f.events.contains(e);
    }

    static void arrival(Fms f, String rwy, int trans) {
        f.arrRwy = rwy;
        f.apprName = "RNV " + rwy;
        NavDb.Proc p = f.approachProc();
        f.apprTrans = trans >= 0 ? p.trans.get(trans) : "";
        f.applyArrival();
    }

    private Lesson add(String module, String title, Setup setup) {
        Lesson l = new Lesson(module, title, setup);
        all.add(l);
        return l;
    }

    private Lesson addN(String module, String title, Setup setup) {
        Lesson l = add(module, title, setup);
        l.fresh = true;
        return l;
    }

    static void departure(Fms f, String rwy, String trans) {
        f.depRwy = rwy;
        f.sidName = f.db.sids(f.origin()).get(0).name;
        f.sidTrans = trans;
        f.applyDeparture();
    }

    static void star(Fms f) {
        NavDb.Proc st = f.db.stars(f.destination()).get(0);
        f.starName = st.name;
        f.starTrans = st.trans.get(0);
    }

    static String rteIds(Cdu c) {
        if (c.editRoute == null) return "";
        StringBuilder b = new StringBuilder();
        for (Leg l : c.editRoute.legs) b.append(l.label()).append(' ');
        return b.toString().trim();
    }

    static boolean toAppr(Fms f) {
        Leg t = f.toLeg();
        return t != null && t.tag.equals("APPR");
    }

    static boolean toIs(Fms f, String id) {
        Leg t = f.toLeg();
        return t != null && t.label().equals(id);
    }

    private void build() {
        final int P_DATA = CduBase.P_DATA, P_FPL = CduBase.P_FPL, P_NAV = CduBase.P_NAV;
        String m = "1  THE UNIT";

        add(m, "Power up", (f, c) -> cold(f, c, "CYWG"))
                .s("The screen is dark: the FMS is off. Press ON/OFF. It is on the right of the keyboard, under BACK.",
                        (f, c) -> f.power >= 1)
                .s("The unit runs a self test. Wait for it to finish; the INIT page comes up by itself.",
                        (f, c) -> f.power == 2 && c.page == CduBase.P_INIT)
                .s("INIT shows where the FMS believes it is (from GPS), the date, UTC and when the nav database expires. In the aircraft you check all four. "
                                + "Then press the key beside ←ACCEPT, bottom left of the screen. That key is called 5L.",
                        (f, c) -> f.initialized);

        addN(m, "Press and hold for help", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("Every key and every line on the screen can explain itself. Press and HOLD the DATA key for half a second, until a card opens. Tap anywhere to close the card.",
                        (f, c) -> ev(f, "HELP:DATA"))
                .s("Hold the top left line select key (1L). The card explains what that key does on THIS page, so the answer changes from page to page.",
                        (f, c) -> ev(f, "HELP:L1"))
                .s("Hold a finger on the screen itself for a description of the whole page.", (f, c) -> ev(f, "HELP:SCREEN"))
                .s("The flight deck strip above the unit works the same way. Hold the T/O button.", (f, c) -> ev(f, "HELP:S_TO"))
                .s("Last, the overview of the whole system: press CONTENTS (top right) and choose About this FMS. Read it now or come back to it.",
                        (f, c) -> ev(f, "OVERVIEW"));

        add(m, "Line select keys and pages", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("The five keys on each side of the screen are line select keys: 1L to 5L down the left, 1R to 5R down the right. "
                        + "The dark keys under the screen pick a function. Press DATA.", (f, c) -> c.page == P_DATA)
                .s("An arrow beside a line key means the key opens something. Press 1L, beside ←NAV DATA.",
                        (f, c) -> c.page == CduBase.P_DATANAV)
                .s("RETURN→ at 5R always goes back one page. Press 5R.", (f, c) -> c.page == P_DATA)
                .s("The title reads DATA 1/4: page 1 of 4. Press NEXT until it reads 4/4.", (f, c) -> c.page == P_DATA && c.sub == 3)
                .s("PREV pages the other way. Go back to DATA 1/4.", (f, c) -> c.page == P_DATA && c.sub == 0 && ev(f, "PAGED"));

        add(m, "Typing into a field", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("Open DATA, then NAV DATA (1L).", (f, c) -> c.page == CduBase.P_DATANAV)
                .s("Press 1R. The WPT IDENT field turns into a solid block: that is the cursor. Whatever you type goes into the field that holds the cursor.",
                        (f, c) -> "NAVID".equals(c.cur))
                .s("Type YWG and press ENTER.", (f, c) -> c.page == CduBase.P_WPT && ev(f, "NAVID:YWG"))
                .s("This is the waypoint page for the Winnipeg VORTAC: what it is, where it is, its frequency. Press RETURN (5R).",
                        (f, c) -> c.page == CduBase.P_DATANAV)
                .s("Press 1R again and type CYWX. That is a mistake: BACK rubs out one character at a time. Correct it to CYWG and press ENTER.",
                        "1R, C Y W X, BACK, G, ENTER", (f, c) -> ev(f, "NAVID:CYWG") && ev(f, "KEY:BACK"));

        add(m, "The function keys", (f, c) -> ready(f, c, P_DATA, "CYWG", "CYBR"))
                .s("Each dark key under the screen opens one function. Press NAV: where you are on the route (FR, TO, NX waypoints).", (f, c) -> c.page == P_NAV)
                .s("FPL: the flight plan, the list of waypoints the FMS will fly.", (f, c) -> c.page == P_FPL)
                .s("FUEL: weights, fuel on board, fuel needed to destination.", (f, c) -> c.page == CduBase.P_FUEL)
                .s("PERF: speeds, wind and temperature.", (f, c) -> c.page == CduBase.P_PERF)
                .s("TUNE: radio frequencies and the transponder code.", (f, c) -> c.page == CduBase.P_TUNE)
                .s("VNAV: descent planning to an altitude at a waypoint.", (f, c) -> c.page == CduBase.P_VNAV)
                .s("DTO: direct-to. Go straight to a waypoint from where you are.", (f, c) -> c.page == CduBase.P_DTO)
                .s("MSG (right side, beside 0): system messages. When MSG flashes at the top right of the screen, this is the key to press.",
                        (f, c) -> c.page == CduBase.P_MSG);

        add(m, "Brightness and shutting down", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("With the unit running, ON/OFF opens a small menu instead of switching off. Press ON/OFF.", (f, c) -> c.page == CduBase.P_PWR)
                .s("Press DIM (2L) until the level at the top right reads 1.", (f, c) -> f.bright == 1)
                .s("Press BRIGHT (1L) to bring it back to level 3 or more, then CANCEL (3L) to close the menu.",
                        (f, c) -> f.bright >= 3 && c.page != CduBase.P_PWR)
                .s("Now switch off: ON/OFF, then OFF (5L). It asks you to confirm: press 5L again.", (f, c) -> f.power == 0)
                .s("Switch it back on and accept the INIT page. Notice the flight plan is gone: flight plans are erased at shutdown. Stored routes and pilot waypoints are kept.",
                        (f, c) -> f.initialized);

        addN(m, "Starting from another airport", (f, c) -> cold(f, c, "CYWG"))
                .s("Power up and wait for the INIT page.", (f, c) -> f.power == 2 && c.page == CduBase.P_INIT)
                .s("The FMS proposes CYWG, the airport nearest its GPS position. To start somewhere else in this trainer, press 1L, type CYQT and ENTER. "
                        + "(In the aircraft the position comes from GPS; you would only enter one if GPS was not available.)", (f, c) -> ev(f, "INIT_POS:CYQT"))
                .s("The position now reads Thunder Bay. ACCEPT (5L). The flight plan starts with CYQT.",
                        (f, c) -> f.initialized && f.origin() != null && f.origin().id.equals("CYQT"));

        addN(m, "Sensors, position and system pages", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("Press DATA, then NEXT. DATA 2/4 lists the navigation sensors. (D) means deselected: on the ground the FMS uses GPS only and ignores DME, VOR and air data. They are selected at take-off.",
                        (f, c) -> c.page == P_DATA && c.sub == 1)
                .s("NEXT. DATA 3/4 compares the FMS position with GPS. ANP is the accuracy the FMS estimates it has; RNP is the accuracy required for this phase of flight. ANP must stay smaller.",
                        (f, c) -> c.page == P_DATA && c.sub == 2)
                .s("NEXT. DATA 4/4: date, time and the software version, SCN. Your reference guide is written for SCN 1000 and 1100.", (f, c) -> c.page == P_DATA && c.sub == 3);

        addN(m, "When the FMS refuses an entry", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("The FMS checks what you type. Press FUEL, press 1R and try to enter 99 passengers.", (f, c) -> ev(f, "INVALID"))
                .s("INVALID ENTRY: nothing was stored and the field kept its old value. A Dash 8-300 does not seat 99. Enter 50.", (f, c) -> f.pax == 50)
                .s("An identifier the database does not know is refused too. DATA, NAV DATA, 1R, type ZZZZZ, ENTER.", (f, c) -> ev(f, "NAVID:ZZZZZ"))
                .s("NOT IN DATABASE. On the flight plan page the same typing opens DEFINE WPT instead, because there you may be making a new waypoint. "
                        + "Try it: FPL, 2L, ZZZZZ, ENTER. Then RETURN (5R) to back out without creating anything.", (f, c) -> ev(f, "DEFINE_WPT") && c.page == P_FPL);

        m = "2  THE DATABASE";
        add(m, "Looking up waypoints", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("Go to DATA, NAV DATA, press 1R and look up BR.", "DATA, 1L, 1R, B R, ENTER", (f, c) -> ev(f, "NAVID:BR") && c.page == CduBase.P_WPT)
                .s("The title says BR 1/2: two navaids share this identifier. This one is the Brandon NDB. Press NEXT to see the other.",
                        (f, c) -> c.page == CduBase.P_WPT && c.sub == 1)
                .s("An NDB in Minnesota. The FMS shows the nearest one first, but it is YOUR job to confirm you have the right one, every time. Press RETURN.",
                        (f, c) -> c.page == CduBase.P_DATANAV)
                .s("Now look up the airport CYQT. Airports show elevation and magnetic variation.", (f, c) -> ev(f, "NAVID:CYQT") && c.page == CduBase.P_WPT);

        add(m, "Runways", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("DATA, NAV DATA, then RUNWAY (4L).", (f, c) -> c.page == CduBase.P_REVIEW && c.rvKind == 3)
                .s("Type the airport, CYQT, and press ENTER.", (f, c) -> c.rvApt != null && c.rvApt.id.equals("CYQT"))
                .s("The left side lists the runways, each with a reference number. All through this FMS you pick from lists by typing the reference number. "
                        + "Type the number beside 07 and press ENTER.", (f, c) -> c.rvRwy.equals("07") && c.rvStep >= 2)
                .s("Runway 07: true heading, threshold position, elevation and length in feet. Press RETURN.", (f, c) -> c.page == CduBase.P_DATANAV);

        add(m, "Approaches and their waypoints", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("DATA, NAV DATA, APPROACH (3L). Enter CYQT.", (f, c) -> c.page == CduBase.P_REVIEW && c.rvKind == 2 && c.rvApt != null)
                .s("Pick RNV 25 by its reference number, then pick either transition the same way.",
                        (f, c) -> c.rvProc.equals("RNV 25") && !c.rvTrans.isEmpty())
                .s("Press APPR LEGS (5L). Page 1 is a summary: inbound course, FAF and EOA (end of approach).", (f, c) -> c.page == CduBase.P_REVLEGS)
                .s("Press NEXT for the legs. Names follow a convention: CF25 is the final approach course fix, FF25 the final approach fix, RW25 the runway threshold. "
                                + "An arrow before an altitude means at or above. (This trainer's procedures are made up; the naming convention is real.)",
                        (f, c) -> c.page == CduBase.P_REVLEGS && c.sub >= 1);

        add(m, "Airways", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("DATA, NAV DATA, AIRWAY (5L).", (f, c) -> c.page == CduBase.P_AIRWAY)
                .s("An airway is looked up from a waypoint on it. Type YWG, ENTER, and accept the waypoint page with ACCEPT (5L) or ENTER.",
                        (f, c) -> c.awRef != null && c.awRef.id.equals("YWG") && c.page == CduBase.P_AIRWAY)
                .s("The right side lists the airways through YWG. Type the number beside V919 and press ENTER.",
                        (f, c) -> c.awSel != null && c.awSel.id.equals("V919"))
                .s("Every waypoint on the airway, in order. (The V9xx airways and their five-letter fixes are invented for this trainer.) Press RETURN twice to go back to NAV DATA.",
                        (f, c) -> c.page == CduBase.P_DATANAV);

        addN(m, "SIDs and STARs", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("DATA, NAV DATA, SID (1L). Enter the airport CYWG.", (f, c) -> c.page == CduBase.P_REVIEW && c.rvKind == 0 && c.rvApt != null)
                .s("Pick runway 36, then the SID, then the YPG transition, each by its reference number.",
                        (f, c) -> c.rvRwy.equals("36") && !c.rvProc.isEmpty() && c.rvTrans.equals("YPG"))
                .s("Press SID LEGS (5L). The first leg has no waypoint: HDG and an altitude in brackets mean fly that heading until that altitude. Then direct to YPG.",
                        (f, c) -> c.page == CduBase.P_REVLEGS)
                .s("RETURN twice, back to NAV DATA. Now STAR (2L), and enter CYWG.", (f, c) -> c.page == CduBase.P_REVIEW && c.rvKind == 1 && c.rvApt != null)
                .s("These STARs serve every runway, so skip the runway step: press ENTER with nothing typed. Then pick STAR 1 and one of its transitions.",
                        (f, c) -> c.rvKind == 1 && !c.rvProc.isEmpty() && !c.rvTrans.isEmpty())
                .s("Press STAR LEGS (5L): from the transition through the STAR's own fixes, each with an at-or-above altitude.", (f, c) -> c.page == CduBase.P_REVLEGS);

        addN(m, "What is behind the other prompts", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("Some functions need hardware or data this trainer does not have. Their prompts are still on the menus, and press-and-hold explains every one. Press DATA, then DISK (4L).",
                        (f, c) -> c.page == CduBase.P_DISK)
                .s("The disk menu belongs to the data transfer unit: the navigation database is reloaded from disk every 28 days, and pilot data can be saved. Hold any line to read about it. Then RETURN.",
                        (f, c) -> c.page == P_DATA)
                .s("Hold MSTR XFILL (4R) to read how two FMSs share data.", (f, c) -> ev(f, "HELP:R4"))
                .s("Press PILOT DATA (2L). WAYPOINT and ROUTE work in this trainer; the real unit also stores your own SIDs, STARs, approaches, runways and airports. Hold ALIGN PT (2R).",
                        (f, c) -> c.page == CduBase.P_PLT && ev(f, "HELP:R2"));

        m = "3  FLIGHT PLANNING";
        add(m, "Your first flight plan", (f, c) -> ready(f, c, P_DATA, "CYWG"))
                .s("Press FPL. Line 1 is already CYWG: the FMS took your initial position as the departure airport.", (f, c) -> c.page == P_FPL)
                .s("Press 2L to put the cursor on line 2.", (f, c) -> "W1".equals(c.cur))
                .s("Type CYBR and press ENTER.", (f, c) -> c.page == CduBase.P_WPT)
                .s("The FMS always shows you the waypoint before using it. Brandon, right place? Press ACCEPT (5L) or ENTER.",
                        (f, c) -> f.destination() != null && f.destination().id.equals("CYBR") && c.page == P_FPL)
                .s("The small line above CYBR is the course and distance of that leg. The cursor has moved to line 3, ready for more. Press BACK (with nothing typed) to let go of the cursor.",
                        (f, c) -> c.cur == null && c.page == P_FPL);

        add(m, "Inserting and deleting", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("A new waypoint goes in ABOVE the cursor. To put YPG before CYBR: press 2L (cursor on CYBR), type YPG, ENTER, ACCEPT.",
                        (f, c) -> ids(f).equals("CYWG YPG CYBR") && c.page == P_FPL)
                .s("To delete YPG: press 2L to put the cursor on it. DEL→ appears at 1R. Press it; it asks CNFM DEL; press it again.",
                        (f, c) -> ids(f).equals("CYWG CYBR") && ev(f, "FPL_DEL"))
                .s("Put YPG and then YBR in before CYBR, so the plan reads CYWG YPG YBR CYBR.", "Cursor on CYBR each time: type the waypoint, ENTER, ACCEPT.",
                        (f, c) -> ids(f).equals("CYWG YPG YBR CYBR") && c.page == P_FPL)
                .s("Delete several at once: with the cursor on line 2 (YPG), type 4 and ENTER. That means \"line 4 comes next\": everything from the cursor up to line 4 is removed.",
                        (f, c) -> ids(f).equals("CYWG CYBR") && ev(f, "FPL_DEL_RANGE"));

        add(m, "The LIST key", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("You do not have to know an identifier. Put the cursor on CYBR (2L) and press LIST.", (f, c) -> c.page == CduBase.P_LIST)
                .s("LIST offers the nearest airports (APT), NDBs, intersections (INT) and VORs, nearest first. Press VOR (1R).", (f, c) -> c.page == CduBase.P_LIST && c.listKind == 3)
                .s("Type the number beside YPG and press ENTER.", (f, c) -> c.page == CduBase.P_WPT)
                .s("Same check as always. ACCEPT.", (f, c) -> ids(f).equals("CYWG YPG CYBR"));

        addN(m, "Everything on the LIST page", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("Cursor on CYBR (2L), LIST. Press NDB (2L): the nearest beacons, closest first.", (f, c) -> c.page == CduBase.P_LIST && c.listKind == 1)
                .s("INT (3L): the nearest enroute intersections.", (f, c) -> c.page == CduBase.P_LIST && c.listKind == 2)
                .s("VOR (1R) once for VORs, and again for your own pilot waypoints.", (f, c) -> c.page == CduBase.P_LIST && c.listKind == 4)
                .s("APT (1L): airports. NEXT shows more of any list. Find CYPG (Portage la Prairie / Southport), type its number, ENTER, and accept it.",
                        (f, c) -> ids(f).equals("CYWG CYPG CYBR"))
                .s("The cursor is back on CYBR. Press LIST again, then RTE (5L): your stored routes, any of which would REPLACE the whole plan. Just look, then RETURN twice.",
                        (f, c) -> ev(f, "PAGE:COPYRTE") && c.page == P_FPL);

        addN(m, "Two waypoints, one name", (f, c) -> ready(f, c, P_FPL, "CYWG", "CYBR"))
                .s("Cursor on CYBR (2L), type BR, ENTER. The title says 1/2: two NDBs are called BR.", (f, c) -> c.page == CduBase.P_WPT && c.wc.size() == 2)
                .s("NEXT shows the other one, in Minnesota. Accept that by mistake and the aircraft would turn for it. PREV back to Brandon, 1/2.",
                        (f, c) -> c.page == CduBase.P_WPT && c.sub == 0 && ev(f, "PAGED"))
                .s("ACCEPT. Then read the small line above BR on the FPL page: about 105 nm from Winnipeg. Checking the leg distance is how you catch a wrong duplicate.",
                        (f, c) -> ids(f).equals("CYWG BR CYBR") && c.page == P_FPL);

        add(m, "Airways in the flight plan", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("Enter YWG on line 2 and accept it.", (f, c) -> ids(f).equals("CYWG YWG") && c.page == P_FPL)
                .s("The cursor is on line 3, right after YWG. Airways are picked from the waypoint ABOVE the cursor. Press LIST.", (f, c) -> c.page == CduBase.P_LIST)
                .s("Press AIRWAYS (2R).", (f, c) -> c.listKind == 5 && c.page == CduBase.P_LIST)
                .s("Airways through YWG. Type the number beside V919, ENTER.", (f, c) -> c.page == CduBase.P_AWYTERM)
                .s("Now say where you leave the airway: type the number beside YBR (or type YBR itself) and press ENTER.", (f, c) -> ev(f, "AIRWAY_ADDED:V919"))
                .s("YPG, TERUZ and YBR came in with one entry. Finish the plan with CYBR.", (f, c) -> ids(f).equals("CYWG YWG YPG TERUZ YBR CYBR") && c.page == P_FPL);

        add(m, "Pilot waypoints", (f, c) -> {
            forget(f, "WG30");
            forget(f, "PRAC1");
            ready(f, c, P_FPL, "CYWG", "CYBR");
        })
                .s("You can make your own waypoint. Put the cursor on CYBR (2L), type WG30 and press ENTER. It is not in the database, so DEFINE WPT opens.",
                        (f, c) -> c.page == CduBase.P_DEFWPT)
                .s("Method 1, radial and distance from a known point. Press 1L, type YWG, ENTER, and accept it.", (f, c) -> c.defRef != null && c.defRef.id.equals("YWG") && c.page == CduBase.P_DEFWPT)
                .s("The cursor is on the radial. Type 270, ENTER. It moves to the distance: type 30, ENTER.", (f, c) -> c.defDist == 30 && c.defRad == 270)
                .s("The FMS worked out the coordinates (right side). Press ACCEPT (5L).", (f, c) -> has(f, "WG30") && c.page == P_FPL)
                .s("WG30 shows in a different colour: pilot defined. Method 2, coordinates: cursor on CYBR again (3L), type PRAC1, ENTER. Press 2R, type N4950, ENTER, then W09830, ENTER. ACCEPT.",
                        "3L, P R A C 1, ENTER, 2R, N 4 9 5 0, ENTER, W 0 9 8 3 0, ENTER, 5L", (f, c) -> has(f, "PRAC1") && c.page == P_FPL)
                .s("Pilot waypoints are kept after shutdown. See them at DATA, PILOT DATA (2L), WAYPOINT (3R).", (f, c) -> c.page == CduBase.P_PLTWPT);

        addN(m, "More ways to define a waypoint", (f, c) -> {
            forget(f, "CROSS");
            forget(f, "HERE1");
            forget(f, "50N098W");
            ready(f, c, P_FPL, "CYWG", "CYBR");
        })
                .s("Where two radials cross. Cursor on CYBR (2L), type CROSS, ENTER. On DEFINE WPT press 1L, enter YWG and accept it, then enter the radial 290.",
                        (f, c) -> c.page == CduBase.P_DEFWPT && c.defRef != null && c.defRef.id.equals("YWG") && c.defRad == 290)
                .s("The cursor is on the distance, but you have none: press ENTER with nothing typed and it drops to the second waypoint. Enter YBR, accept it, then its radial 040.",
                        (f, c) -> c.defRef2 != null && c.defRef2.id.equals("YBR") && c.defRad2 == 40 && c.page == CduBase.P_DEFWPT)
                .s("The FMS worked out where the radials cross. ACCEPT (5L).", (f, c) -> has(f, "CROSS") && c.page == P_FPL)
                .s("Present position. Go to DATA, PILOT DATA, WAYPOINT, type HERE1 and ENTER.", (f, c) -> c.page == CduBase.P_DEFWPT && c.defId.equals("HERE1"))
                .s("Press GPS POS (3R) to take the aircraft's position as the waypoint, then ACCEPT. In flight this marks the spot you are over.", (f, c) -> ev(f, "PLT_WPT:HERE1"))
                .s("A shortcut for whole degrees: go to FPL, put the cursor on CYBR and type 50N098W, ENTER. The coordinates are already filled in. ACCEPT.",
                        (f, c) -> has(f, "50N098W") && c.page == P_FPL);

        addN(m, "Changing and deleting pilot waypoints", (f, c) -> {
            forget(f, "TEMP1");
            Wpt t = new Wpt("TEMP1", NavDb.PLT, 50.0, -97.5);
            t.defn = "LAT/LONG";
            f.db.addPilot(t);
            ready(f, c, P_FPL, "CYWG");
        })
                .s("A pilot waypoint called TEMP1 is stored. Go to DATA, PILOT DATA, WAYPOINT, type the number beside TEMP1 and ENTER.",
                        (f, c) -> c.page == CduBase.P_PLTWPTID && c.pltShown != null && c.pltShown.id.equals("TEMP1"))
                .s("MODIFY (4R) reopens its definition. Give it a new position: 2R, type N5010, ENTER, then W09800, ENTER. ACCEPT.",
                        (f, c) -> ev(f, "PLT_WPT:TEMP1") && Math.abs(c.pltShown.lat - (50 + 10 / 60.0)) < 0.001)
                .s("Now DELETE (5L), and 5L again to confirm. A waypoint that is in the flight plan or in a stored route cannot be changed or deleted: its page says IN USE.",
                        (f, c) -> ev(f, "PLT_WPT_DELETED"));

        add(m, "Checking the plan", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("With the FPL page showing, press MENU.", (f, c) -> c.page == CduBase.P_FPLMENU)
                .s("COMPRESSED (2L) shows many waypoints per page, to check a long plan against your clearance.", (f, c) -> c.page == CduBase.P_COMPR)
                .s("RETURN, then CLEARANCE (3L): the plan written the way ATC would read it.", (f, c) -> c.page == CduBase.P_CLEAR)
                .s("RETURN, then WPT TO DEST (1R): distance and time from each waypoint to the destination.", (f, c) -> c.page == CduBase.P_W2D);

        addN(m, "Altitudes on the flight plan", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("The keys on the RIGHT of the flight plan enter an altitude for that line. Press 2R (beside YPG), type 8000, ENTER.", (f, c) -> f.fpl.get(1).alt == 8000)
                .s("Three digits mean a flight level. Press 3R (YBR), type 120, ENTER. It is stored as 12000.", (f, c) -> f.fpl.get(2).alt == 12000)
                .s("To remove one: 2R, type 0, ENTER. These altitudes are reminders and VNAV targets; procedures fill in their own.", (f, c) -> f.fpl.get(1).alt == 0);

        add(m, "Departure: runway and SID", (f, c) -> ready(f, c, P_FPL, "CYWG", "YBR", "CYBR"))
                .s("FPL, MENU, DEPART (4L).", (f, c) -> c.page == CduBase.P_DEPART)
                .s("Choose runway 18 by its reference number.", (f, c) -> f.depRwy.equals("18"))
                .s("Choose the SID, then the YPG transition.", (f, c) -> !f.sidName.isEmpty() && f.sidTrans.equals("YPG"))
                .s("Press FPL (5R). Line 2 reads (1300FT) with HDG 185 above it: fly heading 185 until 1300 ft. Then DIRECT to YPG. The SID is now part of the plan.",
                        (f, c) -> c.page == P_FPL && has(f, "(1300FT)"));

        add(m, "Arrival: STAR and approach", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "CYBR"))
                .s("The last waypoint must be the destination airport. FPL, MENU, ARRIVE (4R).", (f, c) -> c.page == CduBase.P_ARRIVE)
                .s("Choose runway 26.", (f, c) -> f.arrRwy.equals("26"))
                .s("Choose STAR number 1 and then one of its transitions.", (f, c) -> !f.starName.isEmpty() && !f.starTrans.isEmpty())
                .s("Choose the approach RNV 26 and one of its transitions.", (f, c) -> f.apprName.equals("RNV 26") && !f.apprTrans.isEmpty())
                .s("Press FPL (5R) and page through with NEXT until you find *NO LINK*. The FMS does not know how you get from the end of the STAR to the approach, "
                        + "so it will not fly past that line by itself.", (f, c) -> c.page == P_FPL && c.s.contains("*NO LINK*"))
                .s("If you are cleared straight from the STAR to the approach, delete the *NO LINK* like any waypoint: cursor on it, DEL twice.",
                        (f, c) -> !has(f, "*NO LINK*") && f.apprName.equals("RNV 26") && ev(f, "FPL_DEL"));

        addN(m, "Changing runway, SID and approach", (f, c) -> {
            ready(f, c, P_FPL, "CYWG", "YPG", "CYBR");
            departure(f, "18", "YPG");
            arrival(f, "26", 0);
            c.goTo(P_FPL);
        })
                .s("A SID from runway 18 and the RNV 26 approach are loaded. The ATIS now gives runway 36 for departure. FPL, MENU, DEPART, press 2R to reselect the runway, and pick 36.",
                        (f, c) -> f.depRwy.equals("36") && !f.sidName.isEmpty())
                .s("Press FPL (5R). The first SID leg changed to runway 36's heading; the rest of the SID stayed.", (f, c) -> c.page == P_FPL)
                .s("Brandon is now landing runway 08. MENU, ARRIVE, 2R, pick 08. The RNV 26 approach is taken out because it no longer matches the runway.",
                        (f, c) -> f.arrRwy.equals("08") && f.apprName.isEmpty())
                .s("Press 4R to go to the approach list. Pick RNV 08 and a transition, then return to FPL and check the new approach is there.",
                        (f, c) -> f.apprName.equals("RNV 08") && !f.apprTrans.isEmpty() && c.page == P_FPL);

        add(m, "Storing and copying routes", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("A route you fly often can be stored. FPL, MENU, STORE FPL (3R).", (f, c) -> ev(f, "FPL_STORED"))
                .s("Now delete the flight plan: DELETE FPL (5L), and 5L again to confirm.", (f, c) -> f.fpl.isEmpty())
                .s("An empty FPL page offers COPY ←PLT RTE at 4L. Press it.", (f, c) -> c.page == CduBase.P_COPYRTE)
                .s("Type the number of the CYWG CYBR route and press ENTER.", (f, c) -> ev(f, "COPY_RTE") && ids(f).equals("CYWG YPG YBR CYBR"))
                .s("Stored routes live under DATA, PILOT DATA (2L), ROUTE (4R). Go and look.", (f, c) -> c.page == CduBase.P_PLTRTES);

        addN(m, "Building a route for later", (f, c) -> ready(f, c, P_FPL, "CYWG"))
                .s("A route can be built without touching the flight plan. DATA, PILOT DATA, ROUTE (4R), then CREATE ROUTE (3R).", (f, c) -> c.page == CduBase.P_ROUTE)
                .s("The ROUTE page works exactly like FPL. Enter CYWG, YDN and CYDN, accepting each.", (f, c) -> rteIds(c).equals("CYWG YDN CYDN") && c.page == CduBase.P_ROUTE)
                .s("It is saved as you type. Press MENU, then PLT ROUTES (3R). The new route is listed by its first and last waypoints.", (f, c) -> c.page == CduBase.P_PLTRTES)
                .s("Open it again: type its number and ENTER.", (f, c) -> c.page == CduBase.P_ROUTE && ev(f, "ROUTE_OPEN"))
                .s("To get rid of a route: MENU, DELETE RTE (5L), and 5L again.", (f, c) -> ev(f, "ROUTE_DELETED"));

        add(m, "Gaps and fly-over waypoints", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("A *GAP* is a deliberate break: the FMS will not go on to the next leg by itself. Cursor on YBR (3L), LIST, then GAP (3R).", (f, c) -> ev(f, "GAP_INSERTED"))
                .s("The gap went in above YBR. Delete it: cursor on *GAP*, DEL twice.", (f, c) -> !has(f, "*GAP*") && ev(f, "FPL_DEL"))
                .s("Normally the FMS cuts the corner at a waypoint (fly-by). To make it cross YPG first: cursor on YPG (2L), then OVFLY (4R). An asterisk marks it.",
                        (f, c) -> ev(f, "OVFLY_SET") && f.fpl.get(1).flyover)
                .s("Cancel it the same way: CNCL OVFLY (4R).", (f, c) -> !f.fpl.get(1).flyover);

        addN(m, "Starting over and changing the destination", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("To wipe the plan from the FPL page itself: put the cursor on any line, type 99 and ENTER.", (f, c) -> f.fpl.isEmpty())
                .s("Build a new one: CYWG direct CYDN (Dauphin).", (f, c) -> ids(f).equals("CYWG CYDN") && c.page == P_FPL)
                .s("Change of destination to Brandon. Cursor on CYDN (2L), DEL twice, then enter CYBR on line 2.", (f, c) -> ids(f).equals("CYWG CYBR") && c.page == P_FPL);

        add(m, "Fuel and weights", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press FUEL.", (f, c) -> c.page == CduBase.P_FUEL)
                .s("Press 1R and enter 30 passengers.", (f, c) -> f.pax == 30)
                .s("Press 2L and enter 800 lb of cargo.", (f, c) -> f.cargo == 800)
                .s("The FMS counts fuel down from the figure YOU give it. Press 2R and enter 4500 lb, as if read from the gauges.", (f, c) -> f.fuelConfirmed && Math.abs(f.fuel - 4500) < 30)
                .s("Gross weight is worked out for you. Press NEXT: fuel needed to destination, what is left on arrival, endurance and range.", (f, c) -> c.page == CduBase.P_FUEL && c.sub == 1);

        m = "4  IN FLIGHT";
        add(m, "Take-off and the NAV page", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press NAV. FR is the waypoint behind, TO the one you are flying to (with course and distance), NX the one after.", (f, c) -> c.page == P_NAV)
                .s("Above the unit is the flight deck strip: a map and the autopilot. Press T/O to take off. The autopilot is set to FMS, so it follows the flight plan.",
                        (f, c) -> ev(f, "TAKEOFF") || !f.onGround)
                .s("XTK is how far left or right of track you are. Press NEXT for NAV 2/3: bearing, time to go, ground speed, wind.", (f, c) -> c.page == P_NAV && c.sub == 1)
                .s("NEXT again for NAV 3/3: the FMS position and which sensors feed it.", (f, c) -> c.page == P_NAV && c.sub == 2)
                .s("Go back to NAV 1/3. Use SPEED on the flight deck strip to make time pass faster, and watch the FMS turn early over YPG and make YBR the TO waypoint.",
                        (f, c) -> ev(f, "SEQ:YPG"));

        add(m, "Direct-to", (f, c) -> flying(f, c, 1, 25, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("You are in the air, 25 nm from YPG. ATC: \"proceed direct Brandon VOR\". Press DTO.", (f, c) -> c.page == CduBase.P_DTO)
                .s("The flight plan waypoints are listed with their numbers. Type the number beside YBR and press ENTER.", (f, c) -> ev(f, "DTO:YBR"))
                .s("NAV shows FR (PPOS): a new leg from your present position. YPG was skipped. Now a waypoint that is NOT in the plan: press DTO, type YDN, ENTER, and ACCEPT.",
                        (f, c) -> ev(f, "DTO:YDN"))
                .s("YDN was put into the flight plan ahead of YBR and you are flying to it. ATC changes their mind: go direct YBR again.", (f, c) -> ev(f, "DTO:YBR"));

        addN(m, "Direct-to with a turn direction", (f, c) -> flying(f, c, 1, 25, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"turn LEFT, direct Winnipeg VOR\". The VOR is behind you on the right, so the short way round is a right turn. Press DTO, then LEFT (3L) so it lights up.",
                        (f, c) -> c.page == CduBase.P_DTO && c.dtoTurn == -1)
                .s("Type YWG, ENTER, ACCEPT. Watch the map: the aircraft turns left, the long way round, because you told it to.", (f, c) -> ev(f, "DTO:YWG"))
                .s("Wait until it is pointing at YWG.", (f, c) -> toIs(f, "YWG") && Math.abs(Geo.diff(f.trk, f.brgTo)) < 8);

        add(m, "Heading mode and intercepting", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC gives you a heading. On NAV 1/3 press HDG (5L).", (f, c) -> f.hdgMode)
                .s("CMD HDG has the cursor. Type 300 and press ENTER. The aircraft turns to 300 and leaves the track.", (f, c) -> f.hdgMode && Math.abs(f.cmdHdgMag - 300) < 1)
                .s("Watch XTK grow. Use SPEED and wait until you are more than 2 nm off track.", (f, c) -> Math.abs(f.xtk) > 2)
                .s("ATC: \"turn left heading 230, intercept the track\". Press 4L, type 230, ENTER. Then press INTERCEPT (3R) to arm the capture.",
                        (f, c) -> f.hdgMode && f.intercept && Math.abs(f.cmdHdgMag - 230) < 1)
                .s("Wait. When the aircraft reaches the leg, the FMS captures it and cancels heading mode by itself.", (f, c) -> ev(f, "INTERCEPTED") || (!f.hdgMode && Math.abs(f.xtk) < 1));

        addN(m, "Leaving heading mode, and the autopilot's own heading", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("On NAV press HDG (5L) and set CMD HDG 290.", (f, c) -> f.hdgMode && Math.abs(f.cmdHdgMag - 290) < 1)
                .s("Without INTERCEPT the FMS holds that heading until told otherwise. Let XTK grow a little, then press CNCL HDG (5L): the FMS turns back and rejoins the leg by itself.",
                        (f, c) -> ev(f, "FHDG_OFF"))
                .s("A different thing: the AUTOPILOT can stop following the FMS. On the flight deck strip press AP: FMS so it reads AP: HDG, then press HDG + three times.",
                        (f, c) -> !f.apNav && Math.abs(Geo.diff(f.selHdg, f.hdg - f.var)) > 15)
                .s("The FMS is still navigating; it is just not being followed. NAV still shows the leg, and XTK grows. Wait until it passes 2 nm.", (f, c) -> !f.apNav && Math.abs(f.xtk) > 2)
                .s("Recover with a fresh direct-to: DTO, YBR's number, ENTER. Then press AP: HDG so it reads AP: FMS again.", (f, c) -> f.apNav && ev(f, "DTO:YBR"));

        add(m, "Flying an offset", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("To fly parallel to track (around weather, say) use a selected crosstrack, SXTK. From NAV press MNVR (5R) or MENU.", (f, c) -> c.page == CduBase.P_MNVR)
                .s("Press 3L, type R5 (5 nm right of track) and press ENTER.", (f, c) -> Math.abs(f.sxtk - 5) < 0.01)
                .s("Go back to NAV and watch XTK settle at R5.00. Use SPEED.", (f, c) -> c.page == P_NAV && f.xtk > 4.7)
                .s("Cancel the offset: MNVR, CNCL SXTK (4L). The aircraft returns to track.", (f, c) -> f.sxtk == 0);

        addN(m, "PVOR: a chosen course to a waypoint", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"intercept the 240 course inbound to Brandon VOR\". Direct-to cannot do that; PVOR can. From NAV press MNVR (5R), then PVOR (2L).", (f, c) -> c.page == CduBase.P_PVOR)
                .s("The waypoint is already YBR, your TO waypoint. Press 1R and enter the desired track, 240.", (f, c) -> Math.abs(c.pvCrs - 240) < 0.5)
                .s("ACCEPT (5L). On NAV, FR now reads (PVOR): the active leg is the 240 course line into YBR, and XTK shows how far you are from it.", (f, c) -> ev(f, "PVOR"))
                .s("The aircraft turns to cut the course at 45 degrees. Use SPEED and watch XTK run down to zero.", (f, c) -> toIs(f, "YBR") && Math.abs(f.xtk) < 0.3);

        add(m, "Holding", (f, c) -> flying(f, c, 1, 22, 9000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"hold at Portage, inbound course 270, left turns\". From NAV: MNVR (5R), HOLDING DEFN (1L).", (f, c) -> c.page == CduBase.P_HOLD)
                .s("The fix is already YPG, your TO waypoint. Press 1R and enter the inbound course 270.", (f, c) -> f.hold != null && Math.abs(f.hold.inbMag - 270) < 1)
                .s("Press 2L to change the turn direction to LEFT.", (f, c) -> f.hold != null && !f.hold.right)
                .s("Press ARM HOLD (5L). Nothing changes yet: the hold begins when you reach YPG.", (f, c) -> f.hold != null && f.hold.state >= 1)
                .s("Use SPEED (not too fast) and watch the map. The status line shows when the aircraft enters the hold.", (f, c) -> ev(f, "HOLD_ENTERED") || (f.hold != null && f.hold.state == 2))
                .s("Outbound, turn, inbound, over the fix, again. ATC: \"cleared on course\". Press PROCEED (5L here, or 4L on NAV).", (f, c) -> ev(f, "HOLD_PROCEED"))
                .s("The aircraft finishes this circuit and leaves the hold the next time it crosses YPG, carrying on to YBR.", (f, c) -> ev(f, "HOLD_EXITED"));

        addN(m, "Holding somewhere else, and changing your mind", (f, c) -> flying(f, c, 1, 6, 9000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"expect to hold at Brandon VOR, inbound course 090, one and a half minute legs\". Brandon is not your TO waypoint. NAV, MNVR, HOLDING DEFN, press 1L, enter YBR and accept it.",
                        (f, c) -> c.page == CduBase.P_HOLD && f.hold != null && f.hold.fix != null && f.hold.fix.id.equals("YBR"))
                .s("The cursor is on the inbound course: enter 090. Then press 2R for the leg time and type 15, which means 1.5 minutes.",
                        (f, c) -> f.hold != null && Math.abs(f.hold.inbMag - 90) < 1 && Math.abs(f.hold.legMin - 1.5) < 0.01)
                .s("ARM HOLD (5L). Then ATC cancels the hold: press DISARM HOLD (5L).", (f, c) -> ev(f, "HOLD_DISARMED"))
                .s("ATC: \"hold as previously cleared\". ARM HOLD again and fly to YBR; use SPEED x60 on the way and slow down near it.", (f, c) -> f.hold != null && f.hold.state == 2)
                .s("In the hold. Press PROCEED, then change your mind: the same key now reads CONTINUE HOLD. Press it and the exit is cancelled.", (f, c) -> ev(f, "HOLD_CONTINUE"))
                .s("Now leave for real: PROCEED, and wait for the aircraft to cross the fix.", (f, c) -> ev(f, "HOLD_EXITED"));

        add(m, "Descent planning with VNAV", (f, c) -> flying(f, c, 1, 20, 16000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"cross 10 miles before Brandon VOR at 6000\". Press VNAV.", (f, c) -> c.page == CduBase.P_VNAV)
                .s("Press 1L and enter YBR (its name or its flight plan number).", (f, c) -> f.vnavLeg != null && f.vnavLeg.wpt.id.equals("YBR"))
                .s("The cursor is on the target altitude. Enter 6000.", (f, c) -> f.vnavAlt == 6000)
                .s("Press 2L and enter an offset of 10: be level 10 nm BEFORE YBR.", (f, c) -> f.vnavOffset == 10)
                .s("TOP OF DESCENT counts down to where a 3 degree descent starts; VS REQUIRED is the rate needed if you started now. "
                        + "On the flight deck strip bring ALT down to 6000 near the top of descent and fly it.", (f, c) -> f.alt < 6100);

        addN(m, "VNAV by number, and cancelling", (f, c) -> flying(f, c, 1, 20, 16000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press VNAV, press 1L and type YBR's flight plan NUMBER instead of its name. Then the target: type 100 for flight level 100.",
                        (f, c) -> f.vnavLeg != null && f.vnavLeg.wpt.id.equals("YBR") && f.vnavAlt == 10000)
                .s("ATC cancels the restriction. Press CNCL VNAV (5L).", (f, c) -> ev(f, "VNAV_CNCL") && f.vnavLeg == null);

        add(m, "Tuning radios", (f, c) -> flying(f, c, 1, 30, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press TUNE.", (f, c) -> c.page == CduBase.P_TUNE)
                .s("Frequencies go into the preselect first. There is no decimal point key: the point is implied. Press 1R, type 1215 for 121.5, ENTER.", (f, c) -> f.com1Pre.equals("121.500"))
                .s("Press 1L to swap preselect and active.", (f, c) -> f.com1.equals("121.500"))
                .s("The NAV preselect also takes an identifier. Press 2R, type YBR, ENTER: the FMS looks the frequency up.", (f, c) -> f.nav1Pre.equals("113.80"))
                .s("Transponder: press 4L and enter the code 4521.", (f, c) -> f.atc.equals("4521"));

        addN(m, "NAV radio, ADF, PERF and fuel in flight", (f, c) -> flying(f, c, 1, 30, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press TUNE. NAV preselect by frequency: 2R, type 1146 for 114.6, ENTER. Then 2L to make it the active frequency.", (f, c) -> f.nav1.equals("114.60"))
                .s("ADF: press 3L, type 365, ENTER.", (f, c) -> f.adf.equals("0365.0"))
                .s("Press PERF: true airspeed, ground speed, the wind the FMS has worked out from them, and the head or tail wind on this track.", (f, c) -> c.page == CduBase.P_PERF)
                .s("Press FUEL, then NEXT: fuel flow, fuel required to destination and what will be left. NEXT again: flow per engine and nautical miles per pound.",
                        (f, c) -> c.page == CduBase.P_FUEL && c.sub == 2);

        add(m, "Flying an approach", (f, c) -> {
            ready(f, c, P_NAV, "CYWG", "YPG", "CYBR");
            arrival(f, "26", 0);
            flying2(f, 1, 10, 7000);
        })
                .s("An RNAV approach to runway 26 at Brandon is loaded. Look at it: press FPL and page through. Note the altitude at FF26, the final approach fix.",
                        (f, c) -> c.page == P_FPL && c.sub >= 1)
                .s("Back to NAV. Within 50 nm of the destination, ARM APPR→ appears at 4R. Use SPEED to get there, then press it.", (f, c) -> f.appr >= 1)
                .s("Armed: the FMS tightens its accuracy for the approach. Descend: on the flight deck strip set ALT to 3000, the FAF altitude.", (f, c) -> f.selAlt <= 3000)
                .s("Keep going. The approach goes ACTIVE by itself when FF26 becomes the TO waypoint.", (f, c) -> f.appr == 2)
                .s("Past the FAF the aircraft follows the path down to the runway. Stay on NAV until it lands.", (f, c) -> ev(f, "LANDED"));

        add(m, "Vectors to final and going around", (f, c) -> {
            ready(f, c, P_NAV, "CYWG", "YPG", "CYBR");
            arrival(f, "26", 0);
            Wpt cf = f.fpl.get(f.indexOfRole("FACF")).wpt;
            double[] p = Geo.dest(cf.lat, cf.lon, 75, 14);
            f.airborne(p[0], p[1], 3000, 240 + f.var);
            f.toIdx = 2;
            f.fromLat = p[0];
            f.fromLon = p[1];
            f.fromName = "(PPOS)";
            f.setHdgMode(true);
            f.tick(0.1);
        })
                .s("You are north-east of Brandon at 3000 ft on an ATC heading of 240. Press ARM APPR (4R) on NAV.", (f, c) -> f.appr >= 1)
                .s("ATC: \"vectors for the RNAV 26\". Press ACT APPR (4R). The FMS jumps to the final leg, TO FF26, stays in heading mode and arms the intercept.",
                        (f, c) -> f.appr == 2 && f.toLeg() != null && "FAF".equals(f.toLeg().role))
                .s("Stay on heading 240 and wait for the FMS to capture the final approach course.", (f, c) -> ev(f, "INTERCEPTED") || !f.hdgMode)
                .s("Wait until FF26 is behind you and the TO waypoint is RW26. Then go around: press MISSD APPR (4R).", (f, c) -> ev(f, "MISSED"))
                .s("The FMS switches to the missed approach: a climb on runway heading, then direct to the missed approach fix. The trainer set ALT for you. Watch it fly the first leg.",
                        (f, c) -> ev(f, "SEQ"));

        addN(m, "After the missed approach: try again", (f, c) -> {
            ready(f, c, P_NAV, "CYWG", "YPG", "CYBR");
            arrival(f, "26", 0);
            Wpt rw = f.fpl.get(f.indexOfRole("EOA")).wpt;
            f.airborne(rw.lat, rw.lon, 2500, 269);
            f.toIdx = f.indexOfRole("EOA");
            f.missedApproach();
            f.tick(0.1);
        })
                .s("You have just gone around at Brandon and are climbing out on the missed approach. ATC: \"direct CF26 for another approach\". CF26 is behind you in the plan, so it is not in the DTO list. Press DTO and type CF26, ENTER.",
                        (f, c) -> ev(f, "DTO:CF26"))
                .s("The FMS went back up the flight plan to CF26; the approach is ahead of you again. ARM APPR is offered at 4R: press it.", (f, c) -> f.appr >= 1)
                .s("Set ALT to 3000 on the flight deck strip and let it fly the approach to a landing.", (f, c) -> ev(f, "LANDED"));

        addN(m, "Changing the approach on the way in", (f, c) -> {
            ready(f, c, P_NAV, "CYWG", "YPG", "CYBR");
            arrival(f, "26", 0);
            flying2(f, 1, 5, 7000);
        })
                .s("You are planned for the RNV 26. Brandon changes to runway 08. FPL, MENU, ARRIVE, 2R, pick 08; then 4R, pick RNV 08 and a transition; then FPL.",
                        (f, c) -> f.apprName.equals("RNV 08") && !f.apprTrans.isEmpty() && c.page == P_FPL)
                .s("The new approach replaced the old one. Go direct to its first fix: press DTO and pick the waypoint that follows YPG.", (f, c) -> ev(f, "DTO") && toAppr(f))
                .s("Arm the approach when it is offered, bring ALT down to the FF08 altitude shown on FPL, and land.", (f, c) -> ev(f, "LANDED"));

        add(m, "Messages", (f, c) -> flying(f, c, 1, 12, 9000, "CYWG", "YPG", "*GAP*", "YBR", "CYBR"))
                .s("There is a *GAP* in this plan after YPG. Keep flying (use SPEED). When MSG flashes at the top right of the screen, press the MSG key.",
                        (f, c) -> c.page == CduBase.P_MSG && f.msgs.contains("NEXT LEG UNDEFINED"))
                .s("NEXT LEG UNDEFINED: the FMS is warning you it has nowhere to go after YPG. Press RETURN and keep flying past YPG.", (f, c) -> ev(f, "LEG_EXTENDED") || f.legExtended)
                .s("CURRENT LEG EXTENDED: you are past YPG, still on the old track, going nowhere. Fix it the usual way: DTO to YBR.", (f, c) -> ev(f, "DTO:YBR"));

        addN(m, "*NO LINK* in flight", (f, c) -> {
            ready(f, c, P_NAV, "CYWG", "YPG", "CYBR");
            star(f);
            arrival(f, "26", 0);
            int nl = 0;
            for (int i = 0; i < f.fpl.size(); i++) if (f.fpl.get(i).type == Leg.NOLINK) nl = i;
            flying2(f, nl - 1, 6, 6000);
        })
                .s("You are on the STAR into Brandon with the RNV 26 loaded after it. Press FPL and find the *NO LINK* between them (the TO waypoint is in magenta).",
                        (f, c) -> c.page == P_FPL && c.s.contains("*NO LINK*"))
                .s("Nobody has cleared you beyond the STAR. Press NAV and keep flying with SPEED. At the last STAR fix the FMS has nowhere to go.", (f, c) -> f.legExtended)
                .s("MSG is flashing. Press MSG and read it, then CLEAR (5L) and RETURN.", (f, c) -> f.msgs.isEmpty() && c.page != CduBase.P_MSG && ev(f, "KEY:MSG"))
                .s("ATC: \"cleared direct to the initial approach fix, cleared approach\". Press DTO: the approach waypoints are in the list. Pick the first one after the STAR.",
                        (f, c) -> ev(f, "DTO") && toAppr(f));

        addN(m, "Diverting", (f, c) -> flying(f, c, 2, 40, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Brandon has closed. You are diverting to Dauphin, CYDN. On FPL put the cursor on CYBR, press DEL twice, and enter CYDN in its place.",
                        (f, c) -> f.destination() != null && f.destination().id.equals("CYDN") && !has(f, "CYBR"))
                .s("Go there: DTO, CYDN's number, ENTER.", (f, c) -> ev(f, "DTO:CYDN"))
                .s("Do you have the fuel? FUEL, NEXT: distance, fuel required and fuel at destination are already recalculated for Dauphin.", (f, c) -> c.page == CduBase.P_FUEL && c.sub == 1)
                .s("Load an approach for the new destination: FPL, MENU, ARRIVE, 4R, pick one and a transition.", (f, c) -> !f.apprName.isEmpty() && !f.apprTrans.isEmpty())
                .s("DTO to the approach's first fix. The diversion is set up; fly it to a landing if you like.", (f, c) -> ev(f, "DTO") && toAppr(f));

        addN(m, "Returning to the departure airport", (f, c) -> flying(f, c, 1, 30, 6000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("A problem after take-off: you are going back to Winnipeg. Press DTO, type CYWG, ENTER.", (f, c) -> ev(f, "DTO:CYWG"))
                .s("The FMS went back to line 1 of the plan, CYWG, and is turning for it. But the plan still runs on to Brandon afterwards. On FPL delete YPG, YBR and CYBR so that CYWG is the only line.",
                        (f, c) -> f.fpl.size() == 1 && f.destination() != null && f.destination().id.equals("CYWG"))
                .s("CYWG is now the destination, so ARRIVE works for it: MENU, ARRIVE, 4R, pick an approach and a transition.", (f, c) -> !f.apprName.isEmpty() && !f.apprTrans.isEmpty())
                .s("DTO to the approach's first fix, arm the approach when it is offered, set ALT to the FAF altitude from the FPL page, and land.", (f, c) -> ev(f, "LANDED"));

        addN(m, "Power interruption in flight", (f, c) -> {
            flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR");
            f.selHdg = Geo.norm(Math.round(f.hdg - f.var));
            f.powerOff();
            c.page = CduBase.P_OFF;
            c.clearStack();
        })
                .s("The screen is dark: the FMS lost power in flight. The autopilot has dropped back to its heading bug and is holding your last heading. Press ON/OFF.", (f, c) -> f.power >= 1)
                .s("After the self test, INIT shows your present position from GPS instead of an airport. ACCEPT.", (f, c) -> f.initialized)
                .s("The flight plan is gone and FPL is empty. The quickest way to be navigating again: press DTO, type YBR, ENTER, ACCEPT.", (f, c) -> ev(f, "DTO:YBR"))
                .s("You are going direct to YBR. Now rebuild the rest: on FPL add CYBR after YBR.", (f, c) -> ids(f).equals("YBR CYBR"))
                .s("The fuel figure went with the power too. FUEL, 2R, and confirm 4000 lb from the gauges.", (f, c) -> f.fuelConfirmed);

        add("5  CHECKRIDE", "A complete flight, no hints", (f, c) -> cold(f, c, "CYWG"))
                .s("Cold aircraft at Winnipeg. Power up and accept the position.", (f, c) -> f.initialized)
                .s("Clearance: CYWG, YWG, airway V931 to YDN, then CYDN. Build it.", (f, c) -> ids(f).startsWith("CYWG YWG DEZOD VLR GIBUL YDN") && f.destination() != null && f.destination().id.equals("CYDN"))
                .s("Load an RNAV approach at Dauphin, any runway, with a transition.", (f, c) -> !f.apprName.isEmpty() && !f.apprTrans.isEmpty())
                .s("20 passengers, and confirm 5000 lb of fuel.", (f, c) -> f.pax == 20 && f.fuelConfirmed && Math.abs(f.fuel - 5000) < 40)
                .s("Take off.", (f, c) -> !f.onGround)
                .s("ATC: \"proceed direct VLR\".", (f, c) -> ev(f, "DTO:VLR"))
                .s("ATC: \"hold at GIBUL, inbound course 310, right turns\". Set it up and arm it, then fly to GIBUL and enter the hold.",
                        (f, c) -> f.hold != null && f.hold.state == 2 && f.hold.fix.id.equals("GIBUL") && Math.abs(f.hold.inbMag - 310) < 1 && f.hold.right)
                .s("ATC: \"cleared for the approach\". Leave the hold.", (f, c) -> ev(f, "HOLD_EXITED"))
                .s("Sort out any *NO LINK*, arm the approach when you can, descend to the FAF altitude and land at Dauphin.", (f, c) -> ev(f, "LANDED"));

        addN("5  CHECKRIDE", "A second flight, where nothing goes to plan", (f, c) -> cold(f, c, "CYWG"))
                .s("Cold aircraft at Winnipeg. Power up, accept, and build CYWG, YPG, YBR, CYBR.", (f, c) -> f.initialized && ids(f).equals("CYWG YPG YBR CYBR"))
                .s("Departure runway 36 with the SID and its YPG transition. Arrival: RNV 26 at Brandon with a transition.",
                        (f, c) -> f.depRwy.equals("36") && f.sidTrans.equals("YPG") && f.apprName.equals("RNV 26") && !f.apprTrans.isEmpty())
                .s("Confirm 4800 lb of fuel and take off.", (f, c) -> f.fuelConfirmed && !f.onGround)
                .s("ATC: \"fly heading 300\".", (f, c) -> f.hdgMode && Math.abs(f.cmdHdgMag - 300) < 1)
                .s("ATC: \"resume own navigation, direct Portage\" (YPG).", (f, c) -> ev(f, "DTO:YPG") && !f.hdgMode)
                .s("Weather ahead: offset 3 miles right of track.", (f, c) -> Math.abs(f.sxtk - 3) < 0.01)
                .s("Clear of it. Cancel the offset.", (f, c) -> f.sxtk == 0)
                .s("ATC: \"cross Brandon VOR at 6000\". Set it up in VNAV.", (f, c) -> f.vnavLeg != null && f.vnavLeg.wpt.id.equals("YBR") && f.vnavAlt == 6000)
                .s("Brandon changes to runway 08: load the RNV 08 with a transition.", (f, c) -> f.apprName.equals("RNV 08") && !f.apprTrans.isEmpty())
                .s("After YBR you are cleared direct to the approach's first fix, cleared approach. Fly it and land.", (f, c) -> ev(f, "LANDED"));
    }

    /** Moves an already prepared flight into the air short of a waypoint (used when procedures were added after ready()). */
    static void flying2(Fms f, int toIdx, double shortNm, double alt) {
        Wpt to = f.fpl.get(toIdx).wpt, fr = f.fpl.get(toIdx - 1).wpt;
        double b = Geo.brg(to.lat, to.lon, fr.lat, fr.lon);
        double[] p = Geo.dest(to.lat, to.lon, b, shortNm);
        f.airborne(p[0], p[1], alt, Geo.norm(b + 180));
        f.toIdx = toIdx;
        f.fromLat = fr.lat;
        f.fromLon = fr.lon;
        f.fromName = fr.id;
        f.tick(0.1);
    }
}
