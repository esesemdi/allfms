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
        String d = f.store.get("lessons_done");
        if (d != null) for (int i = 0; i < d.length() && i < done.length; i++) done[i] = d.charAt(i) == '1';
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
        f.store.put("lesson_current", "" + i);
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
                for (boolean x : done) b.append(x ? '1' : '0');
                f.store.put("lessons_done", b.toString());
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

        add(m, "Checking the plan", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("With the FPL page showing, press MENU.", (f, c) -> c.page == CduBase.P_FPLMENU)
                .s("COMPRESSED (2L) shows many waypoints per page, to check a long plan against your clearance.", (f, c) -> c.page == CduBase.P_COMPR)
                .s("RETURN, then CLEARANCE (3L): the plan written the way ATC would read it.", (f, c) -> c.page == CduBase.P_CLEAR)
                .s("RETURN, then WPT TO DEST (1R): distance and time from each waypoint to the destination.", (f, c) -> c.page == CduBase.P_W2D);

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

        add(m, "Storing and copying routes", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("A route you fly often can be stored. FPL, MENU, STORE FPL (3R).", (f, c) -> ev(f, "FPL_STORED"))
                .s("Now delete the flight plan: DELETE FPL (5L), and 5L again to confirm.", (f, c) -> f.fpl.isEmpty())
                .s("An empty FPL page offers COPY ←PLT RTE at 4L. Press it.", (f, c) -> c.page == CduBase.P_COPYRTE)
                .s("Type the number of the CYWG CYBR route and press ENTER.", (f, c) -> ev(f, "COPY_RTE") && ids(f).equals("CYWG YPG YBR CYBR"))
                .s("Stored routes live under DATA, PILOT DATA (2L), ROUTE (4R). Go and look.", (f, c) -> c.page == CduBase.P_PLTRTES);

        add(m, "Gaps and fly-over waypoints", (f, c) -> ready(f, c, P_FPL, "CYWG", "YPG", "YBR", "CYBR"))
                .s("A *GAP* is a deliberate break: the FMS will not go on to the next leg by itself. Cursor on YBR (3L), LIST, then GAP (3R).", (f, c) -> ev(f, "GAP_INSERTED"))
                .s("The gap went in above YBR. Delete it: cursor on *GAP*, DEL twice.", (f, c) -> !has(f, "*GAP*") && ev(f, "FPL_DEL"))
                .s("Normally the FMS cuts the corner at a waypoint (fly-by). To make it cross YPG first: cursor on YPG (2L), then OVFLY (4R). An asterisk marks it.",
                        (f, c) -> ev(f, "OVFLY_SET") && f.fpl.get(1).flyover)
                .s("Cancel it the same way: CNCL OVFLY (4R).", (f, c) -> !f.fpl.get(1).flyover);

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

        add(m, "Heading mode and intercepting", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC gives you a heading. On NAV 1/3 press HDG (5L).", (f, c) -> f.hdgMode)
                .s("CMD HDG has the cursor. Type 300 and press ENTER. The aircraft turns to 300 and leaves the track.", (f, c) -> f.hdgMode && Math.abs(f.cmdHdgMag - 300) < 1)
                .s("Watch XTK grow. Use SPEED and wait until you are more than 2 nm off track.", (f, c) -> Math.abs(f.xtk) > 2)
                .s("ATC: \"turn left heading 230, intercept the track\". Press 4L, type 230, ENTER. Then press INTERCEPT (3R) to arm the capture.",
                        (f, c) -> f.hdgMode && f.intercept && Math.abs(f.cmdHdgMag - 230) < 1)
                .s("Wait. When the aircraft reaches the leg, the FMS captures it and cancels heading mode by itself.", (f, c) -> ev(f, "INTERCEPTED") || (!f.hdgMode && Math.abs(f.xtk) < 1));

        add(m, "Flying an offset", (f, c) -> flying(f, c, 2, 50, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("To fly parallel to track (around weather, say) use a selected crosstrack, SXTK. From NAV press MNVR (5R) or MENU.", (f, c) -> c.page == CduBase.P_MNVR)
                .s("Press 3L, type R5 (5 nm right of track) and press ENTER.", (f, c) -> Math.abs(f.sxtk - 5) < 0.01)
                .s("Go back to NAV and watch XTK settle at R5.00. Use SPEED.", (f, c) -> c.page == P_NAV && f.xtk > 4.7)
                .s("Cancel the offset: MNVR, CNCL SXTK (4L). The aircraft returns to track.", (f, c) -> f.sxtk == 0);

        add(m, "Holding", (f, c) -> flying(f, c, 1, 22, 9000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"hold at Portage, inbound course 270, left turns\". From NAV: MNVR (5R), HOLDING DEFN (1L).", (f, c) -> c.page == CduBase.P_HOLD)
                .s("The fix is already YPG, your TO waypoint. Press 1R and enter the inbound course 270.", (f, c) -> f.hold != null && Math.abs(f.hold.inbMag - 270) < 1)
                .s("Press 2L to change the turn direction to LEFT.", (f, c) -> f.hold != null && !f.hold.right)
                .s("Press ARM HOLD (5L). Nothing changes yet: the hold begins when you reach YPG.", (f, c) -> f.hold != null && f.hold.state >= 1)
                .s("Use SPEED (not too fast) and watch the map. The status line shows when the aircraft enters the hold.", (f, c) -> ev(f, "HOLD_ENTERED") || (f.hold != null && f.hold.state == 2))
                .s("Outbound, turn, inbound, over the fix, again. ATC: \"cleared on course\". Press PROCEED (5L here, or 4L on NAV).", (f, c) -> ev(f, "HOLD_PROCEED"))
                .s("The aircraft finishes this circuit and leaves the hold the next time it crosses YPG, carrying on to YBR.", (f, c) -> ev(f, "HOLD_EXITED"));

        add(m, "Descent planning with VNAV", (f, c) -> flying(f, c, 1, 20, 16000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("ATC: \"cross 10 miles before Brandon VOR at 6000\". Press VNAV.", (f, c) -> c.page == CduBase.P_VNAV)
                .s("Press 1L and enter YBR (its name or its flight plan number).", (f, c) -> f.vnavLeg != null && f.vnavLeg.wpt.id.equals("YBR"))
                .s("The cursor is on the target altitude. Enter 6000.", (f, c) -> f.vnavAlt == 6000)
                .s("Press 2L and enter an offset of 10: be level 10 nm BEFORE YBR.", (f, c) -> f.vnavOffset == 10)
                .s("TOP OF DESCENT counts down to where a 3 degree descent starts; VS REQUIRED is the rate needed if you started now. "
                        + "On the flight deck strip bring ALT down to 6000 near the top of descent and fly it.", (f, c) -> f.alt < 6100);

        add(m, "Tuning radios", (f, c) -> flying(f, c, 1, 30, 12000, "CYWG", "YPG", "YBR", "CYBR"))
                .s("Press TUNE.", (f, c) -> c.page == CduBase.P_TUNE)
                .s("Frequencies go into the preselect first. There is no decimal point key: the point is implied. Press 1R, type 1215 for 121.5, ENTER.", (f, c) -> f.com1Pre.equals("121.500"))
                .s("Press 1L to swap preselect and active.", (f, c) -> f.com1.equals("121.500"))
                .s("The NAV preselect also takes an identifier. Press 2R, type YBR, ENTER: the FMS looks the frequency up.", (f, c) -> f.nav1Pre.equals("113.80"))
                .s("Transponder: press 4L and enter the code 4521.", (f, c) -> f.atc.equals("4521"));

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

        add(m, "Messages", (f, c) -> flying(f, c, 1, 12, 9000, "CYWG", "YPG", "*GAP*", "YBR", "CYBR"))
                .s("There is a *GAP* in this plan after YPG. Keep flying (use SPEED). When MSG flashes at the top right of the screen, press the MSG key.",
                        (f, c) -> c.page == CduBase.P_MSG && f.msgs.contains("NEXT LEG UNDEFINED"))
                .s("NEXT LEG UNDEFINED: the FMS is warning you it has nowhere to go after YPG. Press RETURN and keep flying past YPG.", (f, c) -> ev(f, "LEG_EXTENDED") || f.legExtended)
                .s("CURRENT LEG EXTENDED: you are past YPG, still on the old track, going nowhere. Fix it the usual way: DTO to YBR.", (f, c) -> ev(f, "DTO:YBR"));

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
