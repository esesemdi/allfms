package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.NavDb.PLeg;
import io.github.esesemdi.allfms.core.NavDb.Proc;
import io.github.esesemdi.allfms.core.NavDb.Runway;
import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The navigation computer and the simulated aircraft it is installed in. No user interface. */
public final class Fms {

    /** One line of a flight plan or a stored route. */
    public static final class Leg {
        public static final int WPT = 0, HDG_ALT = 1, GAP = 2, NOLINK = 3;
        public int type;
        public Wpt wpt;
        public double hdgMag;
        public int alt, altType;
        public boolean flyover;
        /** "", SID, STAR, APPR or MISSED */
        public String tag = "";
        public String role = "";

        public Leg(Wpt w) {
            wpt = w;
        }

        public Leg(int type) {
            this.type = type;
        }

        public String label() {
            switch (type) {
                case HDG_ALT: return "(" + alt + "FT)";
                case GAP: return "*GAP*";
                case NOLINK: return "*NO LINK*";
                default: return wpt.id;
            }
        }

        Leg copy() {
            Leg l = new Leg(type);
            l.wpt = wpt;
            l.hdgMag = hdgMag;
            l.alt = alt;
            l.altType = altType;
            l.flyover = flyover;
            l.tag = tag;
            l.role = role;
            return l;
        }
    }

    public static final class Route {
        public String name = "";
        public List<Leg> legs = new ArrayList<>();

        public String title() {
            String a = legs.isEmpty() ? "-----" : legs.get(0).label();
            String b = !name.isEmpty() ? name : (legs.size() > 1 ? legs.get(legs.size() - 1).label() : "");
            return a + " " + b;
        }
    }

    public static final class Hold {
        public Wpt fix;
        public double inbMag;
        public boolean right = true;
        public double legMin = 1.0;
        /** 0 defined, 1 armed, 2 holding */
        public int state;
        /** 0 turning outbound, 1 outbound, 2 turning inbound, 3 inbound */
        public int phase;
        public double timer;
        public boolean exit;
    }

    public interface Store {
        String get(String key);

        void put(String key, String value);
    }

    public final NavDb db;
    public final Store store;

    // ---- unit ------------------------------------------------------------------------------
    /** 0 off, 1 self test, 2 running */
    public int power;
    public double selfTest;
    public boolean initialized;
    public int bright = 3;
    /** seconds since 1970, UTC */
    public double clock;

    // ---- aircraft (the simulator) ----------------------------------------------------------------
    public double lat = 49.9100, lon = -97.2399, alt = 783, hdg = 189, tas, gs, trk = 189, vs;
    public boolean onGround = true;
    public double selAlt = 5000, selHdg = 190;
    /** true: autopilot follows the FMS; false: autopilot follows the heading bug */
    public boolean apNav = true;
    public double windDir = 280, windSpd = 18;
    public double fuel = 5200;
    public int warp = 1;
    public boolean paused;
    public double var = 4.2;
    private double varAge = 1e9;

    // ---- navigation --------------------------------------------------------------------------------
    public final List<Leg> fpl = new ArrayList<>();
    public int toIdx = -1;
    public double fromLat, fromLon;
    public String fromName = "";
    public boolean hdgMode, intercept;
    public double cmdHdgMag;
    public double sxtk;
    public Hold hold;
    /** 0 none, 1 armed, 2 active */
    public int appr;
    public boolean legExtended;
    public boolean navValid, hdgLeg;
    public double xtk, dtk, brgTo, distTo, legLen, cmdTrk;
    private int forcedTurn;
    private boolean warnedGap;

    public String depRwy = "", sidName = "", sidTrans = "", arrRwy = "", starName = "", starTrans = "", apprName = "", apprTrans = "";
    private String arrApt = "";

    // ---- pilot data, fuel, vnav, radios, messages -------------------------------------
    public final List<Route> routes = new ArrayList<>();
    public final List<String> msgs = new ArrayList<>();
    public boolean msgNew;
    public int bow = 26000, pax = 0, cargo = 0;
    public boolean fuelConfirmed;
    public Leg vnavLeg;
    public int vnavAlt;
    public double vnavOffset;
    public String com1 = "118.300", com1Pre = "119.500", nav1 = "115.50", nav1Pre = "110.00", adf = "0248.0", atc = "1200";
    public int crossAlt = 0;

    /** Things that happened, for the lessons to check. */
    public final Set<String> events = new HashSet<>();

    public Fms(NavDb db, Store store) {
        this.db = db;
        this.store = store;
        loadPilotData();
    }

    public void mark(String e) {
        events.add(e);
    }

    public void msg(String m) {
        if (!msgs.contains(m)) {
            msgs.add(0, m);
            msgNew = true;
        }
    }

    // ---- power -----------------------------------------------------------------------------------

    public void powerOn() {
        if (power != 0) return;
        power = 1;
        selfTest = 4.0;
        initialized = false;
        mark("POWER_ON");
    }

    public void powerOff() {
        power = 0;
        initialized = false;
        fpl.clear();
        toIdx = -1;
        hold = null;
        appr = 0;
        hdgMode = false;
        sxtk = 0;
        msgs.clear();
        msgNew = false;
        clearProcedures();
        vnavLeg = null;
        fuelConfirmed = false;
        mark("POWER_OFF");
    }

    private void clearProcedures() {
        depRwy = sidName = sidTrans = arrRwy = starName = starTrans = apprName = apprTrans = arrApt = "";
    }

    /** Accepting the initialization page: the nearest airport becomes the start of the flight plan. */
    public void acceptInit() {
        initialized = true;
        mark("INIT_ACCEPT");
    }

    public Wpt nearestAirport() {
        List<Wpt> l = db.near(NavDb.APT, lat, lon, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    // ---- flight plan editing -----------------------------------------------------------------------------

    public Wpt origin() {
        return !fpl.isEmpty() && fpl.get(0).type == Leg.WPT && fpl.get(0).wpt.kind == NavDb.APT ? fpl.get(0).wpt : null;
    }

    public Wpt destination() {
        if (fpl.isEmpty() || (fpl.size() < 2 && onGround)) return null;
        Leg l = fpl.get(fpl.size() - 1);
        return l.type == Leg.WPT && l.wpt.kind == NavDb.APT ? l.wpt : null;
    }

    /** Call after any change to the flight plan list. */
    public void fplChanged(Leg previousTo) {
        Wpt dst = destination();
        if (!arrApt.isEmpty() && (dst == null || !dst.id.equals(arrApt))) {
            // the destination changed: its STAR and approach go with it
            for (int i = fpl.size() - 1; i >= 0; i--) {
                String t = fpl.get(i).tag;
                if (t.equals("STAR") || t.equals("APPR") || t.equals("MISSED") || fpl.get(i).type == Leg.NOLINK) fpl.remove(i);
            }
            arrRwy = starName = starTrans = apprName = apprTrans = arrApt = "";
            appr = 0;
        }
        if (fpl.isEmpty() || (fpl.size() < 2 && onGround)) {
            toIdx = -1;
            navValid = false;
        } else if (onGround) {
            toIdx = 1;
            setFrom(fpl.get(0));
        } else {
            int i = previousTo == null ? -1 : fpl.indexOf(previousTo);
            if (i >= 0) {
                toIdx = i;
            } else {
                toIdx = Math.max(Math.min(1, fpl.size() - 1), Math.min(toIdx, fpl.size() - 1));
                while (toIdx < fpl.size() - 1 && fpl.get(toIdx).type >= Leg.GAP) toIdx++;
                fromLat = lat;
                fromLon = lon;
                fromName = "(PPOS)";
            }
        }
        legExtended = false;
        warnedGap = false;
        if (vnavLeg != null && !fpl.contains(vnavLeg)) vnavLeg = null;
        if (hold != null && hold.state < 2 && !containsWpt(hold.fix)) hold = null;
        mark("FPL_EDIT");
    }

    public Leg toLeg() {
        return toIdx >= 0 && toIdx < fpl.size() ? fpl.get(toIdx) : null;
    }

    private boolean containsWpt(Wpt w) {
        for (Leg l : fpl) if (l.wpt == w) return true;
        return false;
    }

    public int indexOfWpt(String id) {
        for (int i = 0; i < fpl.size(); i++) if (fpl.get(i).type == Leg.WPT && fpl.get(i).wpt.id.equals(id)) return i;
        return -1;
    }

    private void setFrom(Leg l) {
        if (l.type == Leg.WPT) {
            fromLat = l.wpt.lat;
            fromLon = l.wpt.lon;
            fromName = l.wpt.id;
        } else {
            fromLat = lat;
            fromLon = lon;
            fromName = l.label();
        }
    }

    public void deleteFpl() {
        fpl.clear();
        clearProcedures();
        hold = null;
        appr = 0;
        fplChanged(null);
        mark("FPL_DELETE");
    }

    private void removeTagged(String tag) {
        for (int i = fpl.size() - 1; i >= 0; i--) if (fpl.get(i).tag.equals(tag)) fpl.remove(i);
    }

    private static Leg fromP(PLeg p, String tag) {
        Leg l = new Leg(p.type == PLeg.HDG_ALT ? Leg.HDG_ALT : Leg.WPT);
        l.wpt = p.wpt;
        l.hdgMag = p.hdgMag;
        l.alt = p.alt;
        l.altType = p.altType;
        l.flyover = p.flyover;
        l.role = p.role;
        l.tag = tag;
        return l;
    }

    public Proc findProc(List<Proc> l, String name) {
        for (Proc p : l) if (p.name.equals(name)) return p;
        return null;
    }

    /** Rebuilds the SID part of the flight plan from the departure selections. */
    public void applyDeparture() {
        Wpt o = origin();
        if (o == null) return;
        Leg to = toLeg();
        removeTagged("SID");
        Proc sid = findProc(db.sids(o), sidName);
        if (sid != null) {
            List<Leg> ins = new ArrayList<>();
            List<PLeg> rl = sid.rwyLegs.get(depRwy);
            if (rl != null) for (PLeg p : rl) ins.add(fromP(p, "SID"));
            List<PLeg> tl = sid.transLegs.get(sidTrans);
            if (tl != null) for (PLeg p : tl) ins.add(fromP(p, "SID"));
            // a transition fix that is already the next waypoint is not repeated
            if (!ins.isEmpty() && fpl.size() > 1) {
                Leg lastIns = ins.get(ins.size() - 1), nxt = fpl.get(1);
                if (lastIns.type == Leg.WPT && nxt.type == Leg.WPT && nxt.wpt == lastIns.wpt) fpl.remove(1);
            }
            fpl.addAll(1, ins);
        }
        fplChanged(to);
        mark("DEPART_SET");
    }

    /** Rebuilds the STAR, approach and missed approach from the arrival selections. */
    public void applyArrival() {
        Wpt d = destination();
        if (d == null) return;
        Leg to = toLeg();
        removeTagged("STAR");
        removeTagged("APPR");
        removeTagged("MISSED");
        for (int i = fpl.size() - 1; i >= 0; i--) if (fpl.get(i).type == Leg.NOLINK) fpl.remove(i);
        List<Leg> ins = new ArrayList<>();
        Proc st = findProc(db.stars(d), starName);
        if (st != null) {
            List<PLeg> tl = st.transLegs.get(starTrans);
            if (tl != null) for (PLeg p : tl) ins.add(fromP(p, "STAR"));
            for (PLeg p : st.common) ins.add(fromP(p, "STAR"));
        }
        Proc ap = findProc(db.approaches(d), apprName);
        if (ap != null) {
            if (st != null) {
                Leg nl = new Leg(Leg.NOLINK);
                nl.tag = "APPR";
                ins.add(nl);
            }
            List<PLeg> tl = ap.transLegs.get(apprTrans);
            if (tl != null) for (PLeg p : tl) ins.add(fromP(p, "APPR"));
            for (PLeg p : ap.common) {
                Leg l = fromP(p, "APPR");
                if ("EOA".equals(p.role)) l.flyover = true;
                ins.add(l);
            }
            for (PLeg p : ap.missed) ins.add(fromP(p, "MISSED"));
        }
        int at = fpl.size() - 1;
        if (!ins.isEmpty() && at >= 1) {
            Leg first = ins.get(0), prev = fpl.get(at - 1);
            if (first.type == Leg.WPT && prev.type == Leg.WPT && prev.wpt == first.wpt && prev.tag.isEmpty()) {
                fpl.remove(at - 1);
                at--;
            }
        }
        fpl.addAll(at, ins);
        if (appr != 0 && ap == null) appr = 0;
        arrApt = d.id;
        fplChanged(to);
        mark("ARRIVE_SET");
    }

    public Proc approachProc() {
        Wpt d = destination();
        return d == null ? null : findProc(db.approaches(d), apprName);
    }

    public int indexOfRole(String role) {
        for (int i = 0; i < fpl.size(); i++) if (role.equals(fpl.get(i).role) && fpl.get(i).tag.equals("APPR")) return i;
        return -1;
    }

    // ---- lateral functions ----------------------------------------------------------------------------------

    /** Direct-to a waypoint. Uses the one in the flight plan when it is there, otherwise inserts it. */
    public void directTo(Wpt w, int turn) {
        int i = -1;
        for (int k = Math.max(0, toIdx); k < fpl.size(); k++) if (fpl.get(k).wpt == w) { i = k; break; }
        if (i < 0) {
            for (int k = 0; k < fpl.size(); k++) if (fpl.get(k).wpt == w) { i = k; break; }
        }
        if (i < 0) {
            Leg l = new Leg(w);
            int at = toIdx < 0 ? fpl.size() : toIdx;
            if (fpl.isEmpty()) at = 0;
            fpl.add(at, l);
            i = at;
        }
        toIdx = i;
        fromLat = lat;
        fromLon = lon;
        fromName = "(PPOS)";
        legExtended = false;
        warnedGap = false;
        hdgMode = false;
        intercept = false;
        forcedTurn = turn;
        if (hold != null && hold.state == 2) hold = null;
        mark("DTO");
        mark("DTO:" + w.id);
    }

    /** Pseudo-VOR: fly a chosen inbound course to a waypoint, as if it were a VOR radial. */
    public void pvor(Wpt w, double inboundMag) {
        directTo(w, 0);
        double[] p = Geo.dest(w.lat, w.lon, Geo.norm(inboundMag + w.var + 180), 250);
        fromLat = p[0];
        fromLon = p[1];
        fromName = "(PVOR)";
        mark("PVOR");
    }

    public void setHdgMode(boolean on) {
        hdgMode = on;
        intercept = false;
        if (on) cmdHdgMag = Geo.norm(Math.round(hdg - var));
        mark(on ? "FHDG_ON" : "FHDG_OFF");
    }

    public void armHold() {
        if (hold == null) return;
        hold.state = 1;
        hold.exit = false;
        mark("HOLD_ARMED");
    }

    public void proceedHold() {
        if (hold != null && hold.state == 2) {
            hold.exit = true;
            mark("HOLD_PROCEED");
        }
    }

    public boolean canArmApproach() {
        Wpt d = destination();
        return appr == 0 && approachProc() != null && indexOfRole("FAF") >= 0 && !onGround
                && Geo.dist(lat, lon, d.lat, d.lon) <= 50;
    }

    public void armApproach() {
        if (!canArmApproach()) return;
        appr = 1;
        mark("APPR_ARMED");
    }

    /** ACT APPR: vectors to final. The inbound leg becomes active and the FMS goes to heading mode. */
    public void activateApproach() {
        if (appr == 0) return;
        int faf = indexOfRole("FAF"), facf = indexOfRole("FACF");
        if (faf < 0) return;
        appr = 2;
        if (toIdx < faf) {
            toIdx = faf;
            if (facf >= 0) setFrom(fpl.get(facf));
            else { fromLat = lat; fromLon = lon; fromName = "(PPOS)"; }
            legExtended = false;
            hdgMode = true;
            intercept = true;
            cmdHdgMag = Geo.norm(Math.round(hdg - var));
        }
        mark("APPR_ACTIVE");
    }

    public void missedApproach() {
        int i = -1;
        for (int k = Math.max(0, toIdx); k < fpl.size(); k++) if (fpl.get(k).tag.equals("MISSED")) { i = k; break; }
        appr = 0;
        if (i < 0) return;
        toIdx = i;
        fromLat = lat;
        fromLon = lon;
        fromName = "(PPOS)";
        legExtended = false;
        hdgMode = false;
        int top = 0;
        for (Leg l : fpl) if (l.tag.equals("MISSED")) top = Math.max(top, l.alt);
        selAlt = Math.max(selAlt, top);
        mark("MISSED");
    }

    // ---- the simulator ------------------------------------------------------------------------------------------

    /** Start the take-off roll: the aircraft is put in the air on the runway heading. */
    public void takeoff() {
        if (!onGround) return;
        Wpt o = origin();
        double h = hdg;
        Leg first = fpl.size() > 1 ? fpl.get(1) : null;
        Runway r = o != null ? o.rwy(depRwy) : null;
        if (first != null && first.type == Leg.HDG_ALT) h = first.hdgMag + var;
        else if (r != null) h = r.hdg;
        else if (first != null && first.type == Leg.WPT) h = Geo.brg(lat, lon, first.wpt.lat, first.wpt.lon);
        if (r != null) { lat = r.lat; lon = r.lon; }
        hdg = trk = Geo.norm(h);
        selHdg = Geo.norm(Math.round(hdg - var));
        onGround = false;
        tas = 120;
        alt += 35;
        if (selAlt < alt + 1000) selAlt = 5000;
        if (fpl.size() > 1) {
            toIdx = 1;
            setFrom(fpl.get(0));
            fromLat = lat;
            fromLon = lon;
        }
        mark("TAKEOFF");
    }

    /** Puts the aircraft back on the ground at an airport, engines running. */
    public void reposition(Wpt apt) {
        lat = apt.lat;
        lon = apt.lon;
        alt = apt.elev;
        onGround = true;
        tas = gs = vs = 0;
        Runway r = apt.rwys != null && !apt.rwys.isEmpty() ? apt.rwys.get(0) : null;
        hdg = trk = r != null ? r.hdg : 0;
        varAge = 1e9;
        var = db.magvar(lat, lon);
        selHdg = Geo.norm(Math.round(hdg - var));
        appr = 0;
        hold = null;
        hdgMode = false;
        sxtk = 0;
        warp = 1;
    }

    /** Puts the aircraft in the air, for lessons that start in flight. */
    public void airborne(double la, double lo, double altitude, double hdgTrue) {
        lat = la;
        lon = lo;
        alt = selAlt = altitude;
        hdg = trk = hdgTrue;
        onGround = false;
        tas = 230;
        varAge = 1e9;
        var = db.magvar(lat, lon);
        selHdg = Geo.norm(Math.round(hdg - var));
    }

    public void tick(double dtReal) {
        if (power == 1) {
            selfTest -= dtReal;
            if (selfTest <= 0) {
                power = 2;
                mark("SELFTEST_DONE");
            }
        }
        if (paused) return;
        double total = dtReal * warp;
        clock += total;
        while (total > 1e-6) {
            double dt = Math.min(1.0, total);
            total -= dt;
            step(dt);
        }
    }

    private void step(double dt) {
        varAge += dt;
        if (varAge > 20) {
            var = db.magvar(lat, lon);
            varAge = 0;
        }
        fuel = Math.max(0, fuel - fuelFlow() * dt / 3600.0);
        if (onGround) {
            gs = tas = vs = 0;
            trk = hdg;
            if (power == 2) guide(0);
            return;
        }
        if (power == 2) guide(dt);
        else navValid = false;

        // heading
        double target;
        int force = 0;
        if (apNav && power == 2 && navValid) {
            if (hdgMode) target = cmdHdgMag + var;
            else if (hdgLeg) target = cmdTrk;
            else {
                double s = tas < 60 ? 0 : Geo.clamp(windSpd / tas * Math.sin(Math.toRadians(windDir - cmdTrk)), -0.5, 0.5);
                target = cmdTrk + Math.toDegrees(Math.asin(s));
                force = forcedTurn;
            }
        } else {
            target = selHdg + var;
        }
        double d = Geo.diff(target, hdg);
        if (force != 0 && Math.abs(d) > 12) d = force > 0 ? Geo.norm(target - hdg) : -Geo.norm(hdg - target);
        else if (force != 0) forcedTurn = 0;
        double step = Geo.clamp(d, -3 * dt, 3 * dt);
        hdg = Geo.norm(hdg + step);

        // speed
        double tgtTas = alt > 12000 ? 250 : 230;
        Leg to = toLeg();
        Wpt dst = destination();
        if (alt < 3000 + (dst != null ? dst.elev : 0) && vs > 200) tgtTas = 160;
        if (appr == 2 && to != null && ("EOA".equals(to.role) || "FAF".equals(to.role))) tgtTas = "EOA".equals(to.role) ? 125 : 160;
        if (hold != null && hold.state == 2) tgtTas = Math.min(tgtTas, 190);
        tas += Geo.clamp(tgtTas - tas, -1.5 * dt, 2.5 * dt);

        // altitude
        double tgtAlt = selAlt;
        if (appr == 2 && to != null && "EOA".equals(to.role) && !legExtended && apNav) {
            double path = to.wpt.elev + 50 + distTo * 318.0;
            tgtAlt = alt > path ? path : alt;
        }
        double da = tgtAlt - alt;
        double rate = Geo.clamp(da * 6, -1800, 1500);
        vs = Math.abs(da) < 1 ? 0 : rate;
        alt += Geo.clamp(da, -1800 * dt / 60, 1500 * dt / 60);

        // wind triangle and position
        double hx = tas * Math.sin(Math.toRadians(hdg)) - windSpd * Math.sin(Math.toRadians(windDir));
        double hy = tas * Math.cos(Math.toRadians(hdg)) - windSpd * Math.cos(Math.toRadians(windDir));
        gs = Math.hypot(hx, hy);
        trk = Geo.norm(Math.toDegrees(Math.atan2(hx, hy)));
        double[] p = Geo.dest(lat, lon, trk, gs * dt / 3600.0);
        lat = p[0];
        lon = p[1];
    }

    public double fuelFlow() {
        if (onGround) return power == 0 ? 0 : 420;
        return vs > 300 ? 1500 : (alt > 12000 ? 1050 : 1180);
    }

    private void guide(double dt) {
        navValid = false;
        hdgLeg = false;
        Leg to = toLeg();
        if (to == null) return;
        if (to.type >= Leg.GAP) {
            legExtended = true;
            navValid = true;
            return;
        }
        if (to.type == Leg.HDG_ALT) {
            hdgLeg = true;
            navValid = true;
            cmdTrk = dtk = Geo.norm(to.hdgMag + var);
            xtk = 0;
            distTo = Math.max(0, (to.alt - alt) / 1500.0 / 60.0 * Math.max(gs, 120));
            brgTo = dtk;
            if (!onGround && alt >= to.alt - 20) sequence(true);
            return;
        }
        if (hold != null && hold.state == 2) {
            holdGuide(dt);
            return;
        }
        Wpt w = to.wpt;
        distTo = Geo.dist(lat, lon, w.lat, w.lon);
        brgTo = Geo.brg(lat, lon, w.lat, w.lon);
        legLen = Geo.dist(fromLat, fromLon, w.lat, w.lon);
        double along;
        if (legLen < 0.05) {
            xtk = 0;
            along = 0;
            dtk = brgTo;
        } else {
            xtk = Geo.xtk(fromLat, fromLon, w.lat, w.lon, lat, lon);
            along = Geo.along(fromLat, fromLon, w.lat, w.lon, lat, lon);
            double legBrg = Geo.brg(fromLat, fromLon, w.lat, w.lon);
            if (legLen - along > 0.5 && along > 0) {
                double[] ab = Geo.dest(fromLat, fromLon, legBrg, along);
                dtk = Geo.brg(ab[0], ab[1], w.lat, w.lon);
            } else if (along <= 0) {
                dtk = legBrg;
            } else {
                dtk = Geo.norm(Geo.brg(w.lat, w.lon, fromLat, fromLon) + 180);
            }
        }
        navValid = true;
        double xe = xtk - sxtk;
        cmdTrk = Geo.norm(dtk - Geo.clamp(xe * 25, -45, 45));
        if (onGround) return;

        if (hdgMode && intercept && Math.abs(xe) < 1.0 && Math.abs(Geo.diff(trk, dtk)) < 100) {
            hdgMode = false;
            intercept = false;
            mark("INTERCEPTED");
        }
        if (appr == 1 && ("FAF".equals(to.role) || "EOA".equals(to.role))) {
            appr = 2;
            mark("APPR_ACTIVE");
        }

        boolean last = toIdx == fpl.size() - 1;
        Leg next = last ? null : fpl.get(toIdx + 1);
        boolean eoa = "EOA".equals(to.role) && to.tag.equals("APPR");
        boolean stop = last || next.type >= Leg.GAP || eoa;
        boolean holdHere = hold != null && hold.state == 1 && hold.fix == w;
        double lead = 0;
        if (!stop && !holdHere && !to.flyover && next.type == Leg.WPT && !hdgMode) {
            double turn = Math.abs(Geo.diff(Geo.brg(w.lat, w.lon, next.wpt.lat, next.wpt.lon), dtk));
            double r = gs * gs / (11.26 * Math.tan(Math.toRadians(25))) / 6076.12;
            lead = Math.min(r * Math.tan(Math.toRadians(Math.min(turn, 150)) / 2), Math.min(legLen * 0.5 + 0.1, 8));
        }
        if (!warnedGap && next != null && next.type >= Leg.GAP && gs > 50 && distTo / gs * 60 < 2) {
            warnedGap = true;
            msg("NEXT LEG UNDEFINED");
        }
        if (legExtended) return;
        boolean passed = legLen < 0.05 ? distTo < 0.2 : (along >= legLen - Math.max(lead, 0.05) || distTo < 0.1);
        if (hdgMode && !passed) return;
        if (!passed) return;
        if (holdHere) {
            hold.state = 2;
            hold.phase = 0;
            mark("HOLD_ENTERED");
        } else if (eoa && alt < w.elev + 400) {
            land(w);
        } else if (stop) {
            legExtended = true;
            msg("CURRENT LEG EXTENDED");
            mark("LEG_EXTENDED");
        } else {
            sequence(false);
        }
    }

    private void sequence(boolean fromPresent) {
        Leg old = fpl.get(toIdx);
        if (toIdx >= fpl.size() - 1) {
            legExtended = true;
            return;
        }
        toIdx++;
        if (fromPresent || old.type != Leg.WPT) {
            fromLat = lat;
            fromLon = lon;
            fromName = old.label();
        } else {
            setFrom(old);
        }
        legExtended = false;
        warnedGap = false;
        forcedTurn = 0;
        mark("SEQ");
        mark("SEQ:" + old.label());
    }

    private void land(Wpt rw) {
        onGround = true;
        alt = rw.elev;
        tas = gs = vs = 0;
        appr = 0;
        warp = 1;
        hdgMode = false;
        legExtended = true;
        mark("LANDED");
    }

    private void holdGuide(double dt) {
        Wpt f = hold.fix;
        double inb = Geo.norm(hold.inbMag + var), outb = Geo.norm(inb + 180);
        distTo = Geo.dist(lat, lon, f.lat, f.lon);
        brgTo = Geo.brg(lat, lon, f.lat, f.lon);
        navValid = true;
        dtk = inb;
        int dir = hold.right ? 1 : -1;
        double[] start = Geo.dest(f.lat, f.lon, outb, 30);
        xtk = Geo.xtk(start[0], start[1], f.lat, f.lon, lat, lon);
        switch (hold.phase) {
            case 0:
                cmdTrk = outb;
                forcedTurn = dir;
                if (Math.abs(Geo.diff(trk, outb)) < 6) {
                    hold.phase = 1;
                    hold.timer = hold.legMin * 60;
                    forcedTurn = 0;
                }
                break;
            case 1:
                cmdTrk = outb;
                hold.timer -= dt;
                if (hold.timer <= 0) hold.phase = 2;
                break;
            case 2:
                cmdTrk = inb;
                forcedTurn = dir;
                if (Math.abs(Geo.diff(trk, inb)) < 40) {
                    hold.phase = 3;
                    forcedTurn = 0;
                }
                break;
            default:
                cmdTrk = Geo.norm(inb - Geo.clamp(xtk * 25, -45, 45));
                double al = Geo.along(start[0], start[1], f.lat, f.lon, lat, lon);
                if (al >= 29.9 || distTo < 0.15) {
                    mark("HOLD_LAP");
                    if (hold.exit) {
                        hold = null;
                        forcedTurn = 0;
                        fromLat = start[0];
                        fromLon = start[1];
                        if (toIdx < fpl.size() - 1 && fpl.get(toIdx + 1).type < Leg.GAP) sequence(false);
                        else legExtended = true;
                        mark("HOLD_EXITED");
                    } else {
                        hold.phase = 0;
                    }
                }
                break;
        }
    }

    // ---- derived values for the pages ---------------------------------------------------------------------

    /** Distance along the flight plan from the aircraft to leg i (i at or after the TO waypoint). */
    public double distAlong(int i) {
        if (toIdx < 0 || i < toIdx) return 0;
        double d = 0, la = lat, lo = lon;
        for (int k = toIdx; k <= i && k < fpl.size(); k++) {
            Leg l = fpl.get(k);
            if (l.type != Leg.WPT) continue;
            d += Geo.dist(la, lo, l.wpt.lat, l.wpt.lon);
            la = l.wpt.lat;
            lo = l.wpt.lon;
        }
        return d;
    }

    public double distToDest() {
        return fpl.isEmpty() ? 0 : distAlong(fpl.size() - 1);
    }

    public int grossWeight() {
        return bow + pax * 190 + cargo + (int) fuel;
    }

    /** {distance to top of descent in nm, vertical speed required in ft/min}; null when no target. */
    public double[] vnav() {
        if (vnavLeg == null || toIdx < 0) return null;
        int i = fpl.indexOf(vnavLeg);
        if (i < toIdx) return null;
        double d = distAlong(i) - vnavOffset;
        double dAlt = alt - vnavAlt;
        double tod = d - dAlt / 318.0;
        double vsr = gs > 50 && d > 0.1 ? -dAlt / (d / gs * 60) : 0;
        return new double[] {tod, vsr, d};
    }

    // ---- pilot data persistence ----------------------------------------------------------------------------

    public void savePilotData() {
        StringBuilder w = new StringBuilder();
        for (Wpt p : db.pilot) w.append(p.id).append(',').append(p.lat).append(',').append(p.lon).append(',').append(p.defn.replace(',', ' ').replace(';', ' ')).append(';');
        store.put("plt_wpts", w.toString());
        StringBuilder r = new StringBuilder();
        for (Route rt : routes) {
            r.append(rt.name).append('|');
            for (Leg l : rt.legs) {
                if (l.type == Leg.GAP) r.append("*GAP*,0,0 ");
                else if (l.type == Leg.WPT) r.append(l.wpt.id).append(',').append(l.wpt.lat).append(',').append(l.wpt.lon).append(l.flyover ? ",1 " : ",0 ");
            }
            r.append(';');
        }
        store.put("plt_rtes", r.toString());
    }

    private void loadPilotData() {
        try {
            String w = store.get("plt_wpts");
            if (w != null) for (String s : w.split(";")) {
                String[] f = s.split(",", -1);
                if (f.length < 3) continue;
                Wpt p = new Wpt(f[0], NavDb.PLT, Double.parseDouble(f[1]), Double.parseDouble(f[2]));
                p.defn = f.length > 3 ? f[3] : "";
                p.var = db.magvar(p.lat, p.lon);
                db.addPilot(p);
            }
            String r = store.get("plt_rtes");
            if (r != null) for (String s : r.split(";")) {
                int bar = s.indexOf('|');
                if (bar < 0) continue;
                Route rt = new Route();
                rt.name = s.substring(0, bar);
                for (String t : s.substring(bar + 1).trim().split(" ")) {
                    String[] f = t.split(",");
                    if (f.length < 3) continue;
                    if (f[0].equals("*GAP*")) {
                        rt.legs.add(new Leg(Leg.GAP));
                        continue;
                    }
                    Wpt x = db.first(f[0], Double.parseDouble(f[1]), Double.parseDouble(f[2]));
                    if (x == null) continue;
                    Leg l = new Leg(x);
                    l.flyover = f.length > 3 && f[3].equals("1");
                    rt.legs.add(l);
                }
                if (!rt.legs.isEmpty()) routes.add(rt);
            }
        } catch (RuntimeException e) {
            // damaged saved data is dropped
        }
    }

    public static List<Leg> copyLegs(List<Leg> src, boolean plainOnly) {
        List<Leg> out = new ArrayList<>();
        for (Leg l : src) {
            if (plainOnly && (l.type == Leg.HDG_ALT || l.type == Leg.NOLINK || !l.tag.isEmpty())) continue;
            Leg c = l.copy();
            out.add(c);
        }
        return out;
    }
}
