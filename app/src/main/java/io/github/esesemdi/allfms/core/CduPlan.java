package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.Fms.Leg;
import io.github.esesemdi.allfms.core.Fms.Route;
import io.github.esesemdi.allfms.core.NavDb.Airway;
import io.github.esesemdi.allfms.core.NavDb.PLeg;
import io.github.esesemdi.allfms.core.NavDb.Proc;
import io.github.esesemdi.allfms.core.NavDb.Runway;
import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.List;

/** Initialization, data, database review, pilot data and flight planning pages. */
abstract class CduPlan extends CduBase {
    // waypoint identification page
    List<Wpt> wc = new ArrayList<>();
    WptSink wsink;
    // database review
    int rvKind, rvStep;
    Wpt rvApt;
    String rvRwy = "", rvProc = "", rvTrans = "";
    Wpt awRef;
    Airway awSel;
    // flight plan / route editing
    Route editRoute;
    boolean routeCtx;
    int selStep;
    // list
    int listKind;
    Airway termAwy;
    Wpt termRef;
    // define waypoint
    String defId = "";
    Wpt defRef, defRef2, defEdit;
    double defRad = Double.NaN, defDist = Double.NaN, defRad2 = Double.NaN, defLat = Double.NaN, defLon = Double.NaN;
    WptSink defSink;
    Wpt pltShown;

    CduPlan(Fms f) {
        super(f);
    }

    List<Leg> edit() {
        return routeCtx && editRoute != null ? editRoute.legs : f.fpl;
    }

    void changed(Leg prevTo) {
        if (routeCtx) f.savePilotData();
        else f.fplChanged(prevTo);
    }

    /** Position used to pick the nearest of several waypoints with the same identifier. */
    double[] ref() {
        if (cur != null && cur.startsWith("W")) {
            int i = Integer.parseInt(cur.substring(1));
            List<Leg> l = edit();
            for (int k = Math.min(i, l.size()) - 1; k >= 0; k--) {
                if (l.get(k).type == Leg.WPT) return new double[] {l.get(k).wpt.lat, l.get(k).wpt.lon};
            }
        }
        return new double[] {f.lat, f.lon};
    }

    /** Looks an identifier up; shows the waypoint page to confirm it, or the define page when unknown. */
    void enterWpt(String id, WptSink sink) {
        double[] r = ref();
        List<Wpt> c = f.db.find(id, r[0], r[1]);
        if (c.isEmpty()) {
            if (sink == null || id.length() > 7) {
                note("NOT IN DATABASE");
                buf = "";
                return;
            }
            startDefine(id, sink, null);
            return;
        }
        wc = c;
        wsink = sink;
        push(P_WPT);
    }

    void startDefine(String id, WptSink sink, Wpt editing) {
        defId = id;
        defSink = sink;
        defEdit = editing;
        defRef = defRef2 = null;
        defRad = defDist = defRad2 = defLat = defLon = Double.NaN;
        if (editing != null) {
            defLat = editing.lat;
            defLon = editing.lon;
        } else {
            double[] ll = parseLatLonName(id);
            if (ll != null) {
                defLat = ll[0];
                defLon = ll[1];
            }
        }
        push(P_DEFWPT);
        f.mark("DEFINE_WPT");
    }

    /** "54N027W" or the ARINC form "5427N". */
    static double[] parseLatLonName(String id) {
        try {
            if (id.length() == 7 && (id.charAt(2) == 'N' || id.charAt(2) == 'S') && (id.charAt(6) == 'W' || id.charAt(6) == 'E')) {
                double la = Integer.parseInt(id.substring(0, 2)), lo = Integer.parseInt(id.substring(3, 6));
                return new double[] {id.charAt(2) == 'N' ? la : -la, id.charAt(6) == 'E' ? lo : -lo};
            }
            if (id.length() == 5 && digits(id.substring(0, 4)) && id.charAt(4) == 'N') {
                return new double[] {Integer.parseInt(id.substring(0, 2)), -Integer.parseInt(id.substring(2, 4))};
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return null;
    }

    // ---- INIT -------------------------------------------------------------------------------------------

    void rInit() {
        title("INIT", 1);
        Wpt a = f.nearestAirport();
        boolean at = a != null && Geo.dist(f.lat, f.lon, a.lat, a.lon) < 5;
        LF(1, "INITID", "initial pos", at ? a.id : "(GPS)", 5);
        s.put(1, 0, "initial pos", false, W);
        s.put(3, 1, Geo.lat(f.lat), true, G);
        s.put(4, 1, Geo.lon(f.lon), true, G);
        R(1, "date", date(), G);
        R(2, "utc", hhmmss(f.clock), G);
        s.put(6, 0, "nav data", false, W);
        s.put(7, 1, "CANADA TRNG", true, G);
        s.putR(6, "expires", false, W);
        s.putR(7, "31-DEC-99", true, G);
        s.putR(8, "scn 1000.0", false, W);
        LA(5, "ACCEPT", new Runnable() {
            @Override
            public void run() {
                acceptInit();
            }
        });
    }

    void acceptInit() {
        f.acceptInit();
        Wpt a = f.nearestAirport();
        if (f.fpl.isEmpty() && a != null && Geo.dist(f.lat, f.lon, a.lat, a.lon) < 5) {
            f.fpl.add(new Leg(a));
            f.fplChanged(null);
        }
        goTo(P_FPL);
        cur = "W" + f.fpl.size();
    }

    // ---- DATA ----------------------------------------------------------------------------------------------

    void go(final int p) {
        push(p);
    }

    Runnable to(final int p) {
        return new Runnable() {
            @Override
            public void run() {
                push(p);
            }
        };
    }

    Runnable ret() {
        return new Runnable() {
            @Override
            public void run() {
                pop();
            }
        };
    }

    Runnable none() {
        return new Runnable() {
            @Override
            public void run() {
                note("NOT INSTALLED");
            }
        };
    }

    void rData() {
        title("DATA", 4);
        if (sub == 0) {
            LA(1, "NAV DATA", to(P_DATANAV));
            LA(2, "PILOT DATA", to(P_PLT));
            LA(3, "CO DATA", none());
            LA(4, "DISK", to(P_DISK));
            LA(5, "TAWS", none());
            RA(1, "CABIN DISP", none());
            RA(2, "EFIS DISP", none());
            RA(3, "UNILINK", none());
            RA(4, "MSTR XFILL", none());
            RA(5, "MAINT", none());
        } else if (sub == 1) {
            s.put(1, 0, "nav sensors", false, W);
            s.put(2, 1, "GPS 1", true, G);
            s.putR(2, "NAV  SBAS", true, G);
            s.put(4, 1, "DME", true, G);
            s.putR(4, f.onGround ? "(D)" : "SCAN", true, G);
            s.put(6, 1, "VOR", true, G);
            s.putR(6, f.onGround ? "(D)" : f.nav1, true, G);
            s.put(8, 1, "ADC", true, G);
            s.putR(8, f.onGround ? "(D)" : "TAS " + Math.round(f.tas), true, G);
            s.put(9, 0, "(d) deselected on ground", false, W);
        } else if (sub == 2) {
            s.put(1, 0, "fms1 pos", false, W);
            s.put(2, 1, Geo.lat(f.lat), true, G);
            s.put(3, 1, Geo.lon(f.lon), true, G);
            s.put(5, 0, "gps1 pos           diff", false, W);
            s.put(6, 1, Geo.lat(f.lat), true, G);
            s.putR(6, "0.0", true, G);
            s.put(7, 1, Geo.lon(f.lon), true, G);
            s.put(9, 0, "anp          rnp", false, W);
            s.put(10, 1, "0.05         " + (f.appr == 2 ? "0.30" : "2.00"), true, G);
        } else {
            s.put(1, 0, "date", false, W);
            s.put(2, 1, date(), true, G);
            s.putR(1, "utc", false, W);
            s.putR(2, hhmmss(f.clock), true, G);
            s.put(3, 0, "software", false, W);
            s.put(4, 1, "SCN 1000.0", true, G);
            s.put(5, 0, "aircraft", false, W);
            s.put(6, 1, "DHC-8-300", true, G);
            s.put(8, 1, "ALLFMS TRAINER", true, A);
            s.put(9, 1, "NOT FOR NAVIGATION", true, A);
        }
    }

    void rDataNav() {
        title("DATA/NAV", 2);
        if (sub == 0) {
            LA(1, "SID", review(0));
            LA(2, "STAR", review(1));
            LA(3, "APPROACH", review(2));
            LA(4, "RUNWAY", review(3));
            LA(5, "AIRWAY", new Runnable() {
                @Override
                public void run() {
                    awRef = null;
                    awSel = null;
                    push(P_AIRWAY);
                    cur = "AWREF";
                }
            });
            RF(1, "NAVID", "wpt ident", "-----", 5);
            s.putR(3, "exp 0901z", false, W);
            s.putR(4, "31-DEC-99", true, G);
            s.putR(5, "region", false, W);
            s.putR(6, "CANADA TRNG", true, G);
            s.putR(7, "2000ft", false, G);
            s.putR(8, "not for nav", false, A);
            RA(5, "RETURN", ret());
        } else {
            s.put(1, 0, "inactive", false, W);
            s.putR(1, "active", false, W);
            s.put(2, 0, "(EMPTY)", true, G);
            s.putR(3, "exp", false, W);
            s.putR(4, "31-DEC-99", true, G);
            s.putR(5, "region", false, W);
            s.putR(6, "CANADA TRNG", true, G);
            s.putR(7, "2000ft", false, G);
            RA(5, "RETURN", ret());
        }
    }

    Runnable review(final int kind) {
        return new Runnable() {
            @Override
            public void run() {
                rvKind = kind;
                rvStep = 0;
                rvApt = null;
                rvRwy = rvProc = rvTrans = "";
                push(P_REVIEW);
            }
        };
    }

    // ---- waypoint identification --------------------------------------------------------------------

    void rWpt() {
        if (wc.isEmpty()) {
            pop();
            return;
        }
        subMax = wc.size();
        if (sub >= subMax) sub = 0;
        Wpt w = wc.get(sub);
        s.center(0, w.id + "  " + (sub + 1) + "/" + wc.size(), true, W);
        s.put(2, 1, NavDb.KIND[w.kind], true, G);
        s.put(2, 7, Geo.lat(w.lat), true, G);
        s.put(3, 7, Geo.lon(w.lon), true, G);
        if (!w.name.isEmpty()) s.put(4, 1, w.name.length() > 22 ? w.name.substring(0, 22) : w.name, true, G);
        if (w.kind == NavDb.APT) {
            s.put(5, 0, "elev        mag var", false, W);
            s.put(6, 1, fmt("%-11d%s%.0f", w.elev, w.var >= 0 ? "E" : "W", Math.abs(w.var)), true, G);
        } else if (w.kind == NavDb.VOR || w.kind == NavDb.NDB) {
            s.put(5, 0, "type        freq", false, W);
            String fr = w.kind == NavDb.NDB ? fmt("%d", w.freqKhz) : fmt("%.2f", w.freqKhz / 1000.0);
            s.put(6, 1, fmt("%-11s%s", w.navType, fr), true, G);
            s.put(7, 0, "elev        decl", false, W);
            s.put(8, 1, fmt("%-11d%s%.0f", w.elev, w.var >= 0 ? "E" : "W", Math.abs(w.var)), true, G);
        } else if (w.kind == NavDb.PLT && !w.defn.isEmpty()) {
            s.put(5, 0, "defined by", false, W);
            s.put(6, 1, w.defn, true, C);
        }
        if (wsink != null) {
            LA(5, "ACCEPT", new Runnable() {
                @Override
                public void run() {
                    acceptWpt();
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void acceptWpt() {
        Wpt w = wc.get(Math.min(sub, wc.size() - 1));
        WptSink k = wsink;
        wsink = null;
        pop();
        f.mark("WPT_ACCEPT:" + w.id);
        if (k != null) k.got(w);
    }

    // ---- SID / STAR / approach / runway review -----------------------------------------------------

    static final String[] RV_TITLE = {"NAV/SID", "NAV/STAR", "NAV/APPR", "NAV/RNWY"};

    List<String> rvItems() {
        List<String> l = new ArrayList<>();
        if (rvApt == null) return l;
        if (rvStep == 1) {
            for (Runway r : rvApt.rwys) l.add(r.id);
        } else if (rvStep == 2) {
            for (Proc p : rvProcs()) if (rvKind != 2 || rvRwy.isEmpty() || p.rwy.equals(rvRwy)) l.add(p.name);
        } else if (rvStep == 3) {
            Proc p = f.findProc(rvProcs(), rvProc);
            if (p != null) l.addAll(p.trans);
        }
        return l;
    }

    List<Proc> rvProcs() {
        return rvKind == 0 ? f.db.sids(rvApt) : rvKind == 1 ? f.db.stars(rvApt) : f.db.approaches(rvApt);
    }

    void selList(String hdr, List<String> items) {
        s.put(1, 0, hdr, false, W);
        if (items.isEmpty()) {
            s.put(2, 1, "(NONE)", false, G);
            return;
        }
        for (int k = 0; k < 8; k++) {
            int i = sub * 8 + k;
            if (i >= items.size()) break;
            s.put(2 + k, 0, fmt("%2d", i + 1), false, W);
            s.put(2 + k, 4, items.get(i), false, G);
        }
    }

    void selField(int n, String label, String val, boolean active) {
        s.putR(lab(n), label, false, W);
        String t = active && !buf.isEmpty() ? buf : (val.isEmpty() ? (active ? "  " : "---") : val);
        s.putR(dat(n), t, true, G);
        if (active) s.invert(dat(n), Screen.COLS - Math.max(t.length(), 2), Math.max(t.length(), 2));
    }

    static int pagesOf(List<String> items) {
        return Math.max(1, (items.size() + 7) / 8);
    }

    void rReview() {
        List<String> items = rvItems();
        if (rvKind == 3 && rvStep >= 2 && rvApt != null) {
            Runway r = rvApt.rwy(rvRwy);
            title(RV_TITLE[3], 1);
            s.put(1, 0, "airport", false, W);
            s.put(2, 0, rvApt.id, true, G);
            s.put(3, 0, "rnwy number", false, W);
            s.putR(3, "appr end", false, W);
            s.put(4, 0, r.id, true, G);
            s.putR(4, Geo.lat(r.lat), true, G);
            s.put(5, 0, "rnwy hdg", false, W);
            s.putR(5, Geo.lon(r.lon), true, G);
            s.put(6, 0, fmt("%.1f", r.hdg) + DEG, true, G);
            s.put(7, 0, "elevation", false, W);
            s.putR(7, "rnwy length", false, W);
            s.put(8, 3, fmt("%d", r.elev), true, G);
            s.putR(8, fmt("%d", r.len), true, G);
            RA(5, "RETURN", ret());
            return;
        }
        title(RV_TITLE[rvKind], pagesOf(items));
        String[] hdr = {"", "sel  runway", rvKind == 0 ? "sel  sid" : rvKind == 1 ? "sel  star" : "sel  approach", "sel  trans"};
        if (rvStep > 0) selList(hdr[Math.min(rvStep, 3)], items);
        selField(1, "airport", rvApt == null ? "" : rvApt.id, rvStep == 0);
        if (rvKind != 2) selField(2, "runway", rvRwy, rvStep == 1);
        if (rvKind != 3) {
            selField(3, rvKind == 0 ? "sid" : rvKind == 1 ? "star" : "appr", rvProc, rvStep == 2);
            selField(4, "trans", rvTrans, rvStep == 3);
        }
        implicit = rvStep <= 3 ? "RV" : null;
        if (rvKind != 3 && rvApt != null && !rvProc.isEmpty()) {
            LA(5, RV_TITLE[rvKind].substring(4) + " LEGS", to(P_REVLEGS));
        }
        RA(5, "RETURN", ret());
    }

    boolean cReview(String v) {
        if (rvStep == 0) {
            Wpt a = f.db.airport(v);
            if (a == null) return false;
            rvApt = a;
            rvRwy = rvProc = rvTrans = "";
            rvStep = rvKind == 2 ? 2 : 1;
            sub = 0;
            f.mark("REVIEW_APT:" + a.id);
            return true;
        }
        List<String> items = rvItems();
        if (v.isEmpty()) {
            rvStep = Math.min(4, rvStep + 1);
            return true;
        }
        if (!digits(v)) return false;
        int n = Integer.parseInt(v);
        if (n < 1 || n > items.size()) return false;
        String it = items.get(n - 1);
        if (rvStep == 1) rvRwy = it;
        else if (rvStep == 2) rvProc = it;
        else rvTrans = it;
        rvStep++;
        sub = 0;
        if (rvStep == 3 && rvItems().isEmpty()) rvStep = 4;
        f.mark("REVIEW:" + RV_TITLE[rvKind] + ":" + it);
        return true;
    }

    List<PLeg> rvLegs() {
        List<PLeg> l = new ArrayList<>();
        Proc p = rvApt == null ? null : f.findProc(rvProcs(), rvProc);
        if (p == null) return l;
        if (rvKind == 0) {
            List<PLeg> r = p.rwyLegs.get(rvRwy);
            if (r == null && !p.rwyLegs.isEmpty()) r = p.rwyLegs.values().iterator().next();
            if (r != null) l.addAll(r);
            if (p.transLegs.get(rvTrans) != null) l.addAll(p.transLegs.get(rvTrans));
        } else {
            if (p.transLegs.get(rvTrans) != null) l.addAll(p.transLegs.get(rvTrans));
            l.addAll(p.common);
            l.addAll(p.missed);
        }
        return l;
    }

    void rRevLegs() {
        List<PLeg> l = rvLegs();
        Proc p = f.findProc(rvProcs(), rvProc);
        boolean ap = rvKind == 2 && p != null;
        int pages = Math.max(1, (l.size() + 3) / 4) + (ap ? 1 : 0);
        title(RV_TITLE[rvKind], pages);
        if (ap && sub == 0) {
            s.put(1, 0, "approach", false, W);
            s.put(2, 0, rvApt.id + "  " + p.name, true, G);
            s.put(3, 0, "facility", false, W);
            s.put(4, 0, "-----", true, G);
            s.putR(4, "GPS REQD", true, G);
            s.put(5, 0, "chan id", false, W);
            s.putR(5, "faf", false, W);
            s.put(6, 0, "-----", true, G);
            s.putR(6, "FF" + p.rwy, true, G);
            s.put(7, 0, "inbd crs", false, W);
            s.putR(7, "eoa", false, W);
            s.put(8, 0, Geo.deg3(p.inbdCrsMag) + DEG, true, G);
            s.putR(8, "RW" + p.rwy, true, G);
        } else {
            int base = (sub - (ap ? 1 : 0)) * 4;
            for (int k = 0; k < 4; k++) {
                int i = base + k;
                if (i >= l.size()) break;
                PLeg g = l.get(i);
                int row = 2 + 2 * k;
                s.put(row - 1, 4, g.type == PLeg.HDG_ALT ? "hdg" + Geo.deg3(g.hdgMag) + DEG : "----------", false, W);
                s.put(row, 0, fmt("%2d", i + 1), false, W);
                s.put(row, 4, g.type == PLeg.HDG_ALT ? "(" + g.alt + "FT)" : g.wpt.id, true, G);
                if (!g.role.isEmpty()) s.put(row, 12, g.role, false, W);
                if (g.alt > 0 && g.type != PLeg.HDG_ALT) s.putR(row, (g.altType == 2 ? "" + Screen.UP : "") + g.alt, true, G);
            }
        }
        RA(5, "RETURN", ret());
    }

    // ---- airway review ------------------------------------------------------------------------------------

    void rAirway() {
        if (awSel != null) {
            List<String> ids = awSel.ids;
            title("AIRWAYS", Math.max(1, (ids.size() + 15) / 16));
            s.center(1, awSel.id, true, G);
            for (int k = 0; k < 16; k++) {
                int i = sub * 16 + k;
                if (i >= ids.size()) break;
                int row = 2 + (k % 8), col = k < 8 ? 0 : 12;
                s.put(row, col, fmt("%2d", i + 1), false, W);
                s.put(row, col + 4, ids.get(i), false, G);
            }
            RA(5, "RETURN", new Runnable() {
                @Override
                public void run() {
                    awSel = null;
                    sub = 0;
                }
            });
            return;
        }
        title("AIRWAYS", 1);
        LF(1, "AWREF", "ref wpt", awRef == null ? "-----" : awRef.id, 5);
        List<Airway> l = awRef == null ? new ArrayList<Airway>() : f.db.airwaysAt(awRef.id);
        LF(2, "AWSEL", "airway ident", "-", 2);
        for (int i = 0; i < l.size() && i < 8; i++) {
            s.put(2 + i, 13, fmt("%2d", i + 1), false, W);
            s.put(2 + i, 17, l.get(i).id, false, G);
        }
        if (awRef != null && l.isEmpty()) s.put(2, 14, "(NONE)", false, G);
        RA(5, "RETURN", ret());
    }

    // ---- pilot data ---------------------------------------------------------------------------------------

    void rPlt() {
        title("DATA/PLT", 0);
        Runnable ns = new Runnable() {
            @Override
            public void run() {
                note("NOT SIMULATED");
            }
        };
        LA(1, "SID", ns);
        LA(2, "STAR", ns);
        LA(3, "APPROACH", ns);
        LA(4, "RUNWAY", ns);
        LA(5, "CO ROUTE", ns);
        RA(1, "AIRPORT", ns);
        RA(2, "ALIGN PT", ns);
        RA(3, "WAYPOINT", to(P_PLTWPT));
        RA(4, "ROUTE", to(P_PLTRTES));
        RA(5, "RETURN", ret());
    }

    void rPltWpt() {
        List<Wpt> l = f.db.pilot;
        title("PLT WPTS", Math.max(1, (l.size() + 7) / 8));
        for (int k = 0; k < 8; k++) {
            int i = sub * 8 + k;
            if (i >= l.size()) break;
            s.put(2 + k, 1, fmt("%2d", i + 1), false, W);
            s.put(2 + k, 5, l.get(i).id, false, C);
        }
        RF(1, "PWID", "wpt", "-----", 5);
        implicit = "PWID";
        RA(5, "RETURN", ret());
    }

    void rPltWptId() {
        final Wpt w = pltShown;
        if (w == null || !f.db.pilot.contains(w)) {
            pop();
            return;
        }
        s.center(0, w.id + "  1/1", true, W);
        s.put(2, 1, "PLT", true, G);
        s.put(3, 1, "WPT", true, G);
        s.put(2, 7, Geo.lat(w.lat), true, C);
        s.put(3, 7, Geo.lon(w.lon), true, C);
        if (!w.defn.isEmpty()) {
            s.put(5, 0, "defined by", false, W);
            s.put(6, 1, w.defn, true, C);
        }
        boolean used = false;
        for (Leg l : f.fpl) if (l.wpt == w) used = true;
        String where = used ? "FPL" : "";
        for (Route r : f.routes) for (Leg l : r.legs) if (l.wpt == w) { used = true; if (where.isEmpty()) where = "RTE"; }
        if (used) {
            s.putR(8, "IN USE " + where, true, A);
        } else {
            RA(4, "MODIFY", new Runnable() {
                @Override
                public void run() {
                    startDefine(w.id, null, w);
                }
            });
            LA(5, confirm.equals("PDEL") ? "CONFIRM DEL" : "DELETE", new Runnable() {
                @Override
                public void run() {
                    if (!confirm.equals("PDEL")) {
                        confirm = "PDEL";
                        return;
                    }
                    f.db.removePilot(w);
                    f.savePilotData();
                    f.mark("PLT_WPT_DELETED");
                    pop();
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void purgeRoutes() {
        for (int i = f.routes.size() - 1; i >= 0; i--) {
            if (f.routes.get(i).legs.isEmpty() && f.routes.get(i) != editRoute) f.routes.remove(i);
        }
    }

    void rPltRtes() {
        editRoute = null;
        purgeRoutes();
        List<Route> l = f.routes;
        title("PLT RTES", Math.max(1, (l.size() + 7) / 8));
        for (int k = 0; k < 8; k++) {
            int i = sub * 8 + k;
            if (i >= l.size()) break;
            s.put(2 + k, 0, fmt("%2d", i + 1), false, W);
            String t = l.get(i).title();
            s.put(2 + k, 4, t.length() > 11 ? t.substring(0, 11) : t, false, G);
        }
        s.putR(1, "select", false, W);
        s.putR(2, "route", false, W);
        String t = "#" + (buf.isEmpty() ? "-" : buf);
        s.putR(3, t, true, G);
        s.invert(3, Screen.COLS - t.length() + 1, t.length() - 1);
        implicit = "RSEL";
        s.putR(6, "CREATE" + RA, true, W);
        s.putR(7, "ROUTE ", true, W);
        act.put("R3", new Runnable() {
            @Override
            public void run() {
                Route r = new Route();
                f.routes.add(r);
                editRoute = r;
                push(P_ROUTE);
                cur = "W0";
                f.mark("ROUTE_CREATE");
            }
        });
        RA(5, "RETURN", ret());
    }

    void rCopyRte() {
        purgeRoutes();
        List<Route> l = f.routes;
        title("COPY ROUTE", Math.max(1, (l.size() + 7) / 8));
        if (l.isEmpty()) s.put(3, 1, "NO PILOT ROUTES", true, G);
        for (int k = 0; k < 8; k++) {
            int i = sub * 8 + k;
            if (i >= l.size()) break;
            s.put(2 + k, 0, fmt("%2d", i + 1), false, W);
            String t = l.get(i).title();
            s.put(2 + k, 4, t.length() > 11 ? t.substring(0, 11) : t, false, G);
        }
        s.putR(1, "select", false, W);
        s.putR(2, "route", false, W);
        String t = "#" + (buf.isEmpty() ? "-" : buf);
        s.putR(3, t, true, G);
        s.invert(3, Screen.COLS - t.length() + 1, t.length() - 1);
        implicit = "CSEL";
        RA(5, "RETURN", ret());
    }

    void rDisk() {
        title("DISK MENU", 0);
        Runnable nd = new Runnable() {
            @Override
            public void run() {
                note("NO DISK IN DTU");
            }
        };
        LA(1, "DISK CONTENTS", nd);
        LA(2, "DISK LOAD", nd);
        s.put(5, 1, "plt data", false, W);
        LA(3, "SAVE", nd);
        s.put(7, 1, "data recording", false, W);
        LA(4, "START", nd);
        LA(5, "FORMAT DISK", nd);
        RA(1, "ERR MSG", nd);
        RA(2, "MAINT DNLD", nd);
        RA(3, "FLT LOG DNLD", nd);
        s.putR(7, "config ", false, W);
        RA(4, "SAVE", nd);
        RA(5, "RETURN", ret());
    }

    // ---- flight plan and route pages --------------------------------------------------------------

    String legInfo(List<Leg> list, int i) {
        Leg l = list.get(i);
        if (l.type == Leg.HDG_ALT) return "hdg" + Geo.deg3(l.hdgMag) + DEG;
        if (i == 0 || l.type != Leg.WPT) return "";
        Leg p = list.get(i - 1);
        if (p.type != Leg.WPT) return p.type == Leg.HDG_ALT ? "direct" : "";
        double d = Geo.dist(p.wpt.lat, p.wpt.lon, l.wpt.lat, l.wpt.lon);
        double c = Geo.brg(p.wpt.lat, p.wpt.lon, l.wpt.lat, l.wpt.lon) - p.wpt.var;
        return Geo.deg3(c) + DEG + "  " + nm(d) + "nm";
    }

    void rFpl() {
        final List<Leg> list = edit();
        final boolean isFpl = !routeCtx;
        final int n = list.size();
        title(isFpl ? "FPL" : "ROUTE", Math.max(1, (n + 5) / 5));
        if (isFpl) s.putR(1, "alt/fl", false, W);
        final int curIdx = cur != null && cur.startsWith("W") ? Integer.parseInt(cur.substring(1)) : -1;
        final boolean altCur = cur != null && cur.startsWith("A");
        for (int j = 0; j < 5; j++) {
            final int i = sub * 5 + j;
            if (i > n) break;
            int row = 2 + 2 * j;
            s.put(row, 0, fmt("%2d", i + 1), false, W);
            if (i < n) {
                Leg l = list.get(i);
                String label = l.label() + (l.flyover && l.type == Leg.WPT && !"EOA".equals(l.role) ? "*" : "");
                int color = isFpl && i == f.toIdx ? M : l.type >= Leg.GAP ? A : (l.wpt != null && l.wpt.kind == NavDb.PLT ? C : G);
                s.put(row, 3, label, true, color);
                s.put(row - 1, 3, legInfo(list, i), false, W);
                if (isFpl && curIdx < 0) {
                    if (l.type == Leg.WPT && i > 0) {
                        String eta = i >= f.toIdx && f.toIdx >= 0 && f.gs > 50 ? hhmm(f.clock + f.distAlong(i) / f.gs * 3600) : "--:--";
                        s.put(row, 12, eta, false, G);
                    }
                    String a = l.alt > 0 ? (l.altType == 2 ? "" + Screen.UP : "") + l.alt : (l.type == Leg.WPT && i > 0 ? "------" : "");
                    if (("A" + i).equals(cur)) {
                        field(row, 18, cur, a, 6, true);
                    } else {
                        s.putR(row, a, true, G);
                    }
                    if (l.type == Leg.WPT && i > 0 && !altCur) sel.put("R" + (j + 1), "A" + i);
                }
            }
            if (curIdx == i) {
                String t = !buf.isEmpty() ? buf : (i < n ? list.get(i).label() : "");
                int w = Math.max(5, t.length());
                StringBuilder b = new StringBuilder(t);
                while (b.length() < w) b.append(' ');
                s.put(row, 3, b.toString(), true, G);
                s.invert(row, 3, w);
            }
            act.put("L" + (j + 1), new Runnable() {
                @Override
                public void run() {
                    buf = "";
                    confirm = "";
                    cur = "W" + i;
                }
            });
        }
        if (curIdx >= 0 && curIdx < n) {
            final Leg l = list.get(curIdx);
            s.put(2, 13, "           ", true, W);
            s.putR(2, (confirm.equals("DEL") ? "CNFM DEL" : "DEL") + RA, true, W);
            act.put("R1", new Runnable() {
                @Override
                public void run() {
                    if (!confirm.equals("DEL")) {
                        confirm = "DEL";
                        return;
                    }
                    confirm = "";
                    Leg to = f.toLeg();
                    list.remove(l);
                    changed(to);
                    f.mark("FPL_DEL");
                    if (curIdx > list.size()) cur = "W" + list.size();
                }
            });
            if (l.type == Leg.WPT) {
                s.put(8, 11, "             ", true, W);
                s.putR(8, (l.flyover ? "CNCL OVFLY" : "OVFLY") + RA, true, W);
                act.put("R4", new Runnable() {
                    @Override
                    public void run() {
                        l.flyover = !l.flyover;
                        f.mark(l.flyover ? "OVFLY_SET" : "OVFLY_CNCL");
                        if (routeCtx) f.savePilotData();
                    }
                });
            }
        }
        if (n == 0 && isFpl) {
            s.put(7, 0, "copy", false, W);
            LA(4, "PLT RTE", to(P_COPYRTE));
        }
    }

    boolean cFplWpt(final int i, String v) {
        final List<Leg> list = edit();
        int n = list.size();
        if (v.isEmpty()) return true;
        if (digits(v) && v.length() <= 2) {
            int refN = Integer.parseInt(v);
            if (i >= n) return false;
            Leg to = f.toLeg();
            if (refN == 99) {
                if (routeCtx) list.clear();
                else {
                    f.deleteFpl();
                    cur = "W0";
                    return true;
                }
            } else if (refN > i + 1) {
                int end = Math.min(refN - 2, n - 1);
                for (int k = end; k >= i; k--) list.remove(k);
            } else {
                return false;
            }
            changed(to);
            f.mark("FPL_DEL_RANGE");
            cur = "W" + Math.min(i, list.size());
            return true;
        }
        enterWpt(v, new WptSink() {
            @Override
            public void got(Wpt w) {
                Leg to = f.toLeg();
                list.add(Math.min(i, list.size()), new Leg(w));
                changed(to);
                cur = "W" + (i + 1);
                sub = (i + 1) / 5;
                f.mark("FPL_ADD:" + w.id);
            }
        });
        return true;
    }

    boolean cAlt(int i, String v) {
        List<Leg> list = f.fpl;
        if (i >= list.size()) return false;
        int a = parseAlt(v);
        if (a < 0) return false;
        Leg l = list.get(i);
        l.alt = a;
        l.altType = a == 0 ? 0 : 1;
        cur = null;
        f.mark("ALT_SET:" + l.label() + ":" + a);
        return true;
    }

    static int parseAlt(String v) {
        String t = v.startsWith("FL") ? v.substring(2) : v;
        if (!digits(t)) return -1;
        int a = Integer.parseInt(t);
        if (v.startsWith("FL") || (a > 0 && a < 1000 && t.length() == 3)) a *= 100;
        return a > 45000 ? -1 : a;
    }

    void rFplMenu() {
        final boolean isFpl = !routeCtx;
        title(isFpl ? "FPL MENU" : "PLT RTE MENU", 0);
        LA(1, "NORMAL", ret());
        LA(2, "COMPRESSED", to(P_COMPR));
        LA(3, "CLEARANCE", to(P_CLEAR));
        LA(4, "DEPART", new Runnable() {
            @Override
            public void run() {
                if (!isFpl) { note("USE FPL MENU"); return; }
                selStep = 0;
                push(P_DEPART);
            }
        });
        LA(5, confirm.equals("DELFPL") ? "CONFIRM DELETE" : (isFpl ? "DELETE FPL" : "DELETE RTE"), new Runnable() {
            @Override
            public void run() {
                if (!confirm.equals("DELFPL")) {
                    confirm = "DELFPL";
                    return;
                }
                if (isFpl) {
                    f.deleteFpl();
                    goTo(P_FPL);
                    cur = "W0";
                } else {
                    f.routes.remove(editRoute);
                    editRoute = null;
                    f.savePilotData();
                    f.mark("ROUTE_DELETED");
                    goTo(P_DATA);
                    push(P_PLT);
                    push(P_PLTRTES);
                }
            }
        });
        RA(1, "WPT TO DEST", to(P_W2D));
        RA(2, "WPT DEFN", to(P_WDEFN));
        if (isFpl) {
            RA(3, "STORE FPL", new Runnable() {
                @Override
                public void run() {
                    if (f.fpl.size() < 2) { note("NO FLIGHT PLAN"); return; }
                    Route r = new Route();
                    r.legs = Fms.copyLegs(f.fpl, true);
                    f.routes.add(r);
                    f.savePilotData();
                    f.mark("FPL_STORED");
                    note("FPL STORED AS ROUTE");
                }
            });
        } else {
            RA(3, "PLT ROUTES", new Runnable() {
                @Override
                public void run() {
                    goTo(P_DATA);
                    push(P_PLT);
                    push(P_PLTRTES);
                }
            });
        }
        RA(4, "ARRIVE", new Runnable() {
            @Override
            public void run() {
                if (!isFpl) { note("USE FPL MENU"); return; }
                selStep = 0;
                push(P_ARRIVE);
            }
        });
        RA(5, "RETURN", ret());
    }

    void rCompr() {
        List<Leg> l = edit();
        title(routeCtx ? "ROUTE" : "FPL", Math.max(1, (l.size() + 23) / 24));
        for (int k = 0; k < 24; k++) {
            int i = sub * 24 + k;
            if (i >= l.size()) break;
            String t = l.get(i).label();
            s.put(2 + k / 3, (k % 3) * 8, t.length() > 7 ? t.substring(0, 7) : t, false, !routeCtx && i == f.toIdx ? M : G);
        }
        RA(5, "RETURN", ret());
    }

    void rClear() {
        title(routeCtx ? "ROUTE" : "FPL", 1);
        s.put(1, 0, "clearance", false, W);
        List<Leg> l = edit();
        StringBuilder b = new StringBuilder();
        String last = "";
        for (Leg g : l) {
            String t;
            if (g.tag.equals("SID")) t = f.sidName + (f.sidTrans.isEmpty() ? "" : "." + f.sidTrans);
            else if (g.tag.equals("STAR")) t = (f.starTrans.isEmpty() ? "" : f.starTrans + ".") + f.starName;
            else if (g.tag.equals("APPR")) t = f.apprName.replace(" ", "");
            else if (g.tag.equals("MISSED")) continue;
            else t = g.label();
            if (t.equals(last)) continue;
            last = t;
            b.append(t).append(' ');
        }
        String[] words = b.toString().trim().split(" ");
        int row = 2;
        StringBuilder line = new StringBuilder();
        for (String w : words) {
            if (line.length() + w.length() + 1 > 23) {
                if (row <= 8) s.put(row++, 1, line.toString(), true, G);
                line = new StringBuilder();
            }
            if (line.length() > 0) line.append(' ');
            line.append(w);
        }
        if (row <= 8) s.put(row, 1, line.toString(), true, G);
        RA(5, "RETURN", ret());
    }

    void rW2D() {
        List<Leg> l = edit();
        title("WPT TO DEST", Math.max(1, (l.size() + 7) / 8));
        s.put(1, 0, "   wpt       dist   ete", false, W);
        double[] rem = new double[l.size()];
        double acc = 0;
        for (int i = l.size() - 1; i > 0; i--) {
            rem[i] = acc;
            Leg a = l.get(i), p = l.get(i - 1);
            if (a.type == Leg.WPT) {
                Leg q = p;
                int k = i - 1;
                while (q.type != Leg.WPT && k > 0) q = l.get(--k);
                if (q.type == Leg.WPT) acc += Geo.dist(q.wpt.lat, q.wpt.lon, a.wpt.lat, a.wpt.lon);
            }
        }
        if (!l.isEmpty()) rem[0] = acc;
        double spd = f.gs > 50 ? f.gs : 240;
        for (int k = 0; k < 8; k++) {
            int i = sub * 8 + k;
            if (i >= l.size()) break;
            s.put(2 + k, 0, fmt("%2d", i + 1), false, W);
            s.put(2 + k, 3, l.get(i).label(), false, G);
            s.put(2 + k, 12, fmt("%5s", nm(rem[i])), false, G);
            s.put(2 + k, 19, dur(rem[i] / spd * 3600), false, G);
        }
        RA(5, "RETURN", ret());
    }

    void rWDefn() {
        List<Leg> l = edit();
        List<Leg> w = new ArrayList<>();
        for (Leg g : l) if (g.type == Leg.WPT) w.add(g);
        title("WPT DEFN", Math.max(1, (w.size() + 3) / 4));
        for (int k = 0; k < 4; k++) {
            int i = sub * 4 + k;
            if (i >= w.size()) break;
            Wpt x = w.get(i).wpt;
            s.put(1 + 2 * k, 0, x.id, true, x.kind == NavDb.PLT ? C : G);
            s.put(1 + 2 * k, 10, Geo.lat(x.lat), false, G);
            s.put(2 + 2 * k, 10, Geo.lon(x.lon), false, G);
            s.put(2 + 2 * k, 1, NavDb.KIND[x.kind], false, W);
        }
        RA(5, "RETURN", ret());
    }

    // ---- departure and arrival ---------------------------------------------------------------------

    List<String> departItems() {
        List<String> l = new ArrayList<>();
        Wpt o = f.origin();
        if (o == null) return l;
        if (selStep == 0) {
            for (Runway r : o.rwys) l.add(r.id);
        } else if (selStep == 1) {
            for (Proc p : f.db.sids(o)) if (f.depRwy.isEmpty() || p.rwyLegs.containsKey(f.depRwy)) l.add(p.name);
        } else if (selStep == 2) {
            Proc p = f.findProc(f.db.sids(o), f.sidName);
            if (p != null) l.addAll(p.trans);
        }
        return l;
    }

    void rDepart() {
        Wpt o = f.origin();
        Runnable back = new Runnable() {
            @Override
            public void run() {
                goTo(P_FPL);
            }
        };
        if (o == null) {
            title("DEPART", 1);
            s.put(3, 1, "NO DEPARTURE AIRPORT", true, A);
            RA(5, "FPL", back);
            return;
        }
        List<String> items = departItems();
        title("DEPART", pagesOf(items));
        String[] hdr = {"sel  runway", "sel  sid", "sel  trans"};
        if (selStep < 3) selList(hdr[selStep], items);
        R(1, "depart", o.id, G);
        selField(2, "runway", f.depRwy, selStep == 0);
        selField(3, "sid", f.sidName, selStep == 1);
        selField(4, "trans", f.sidTrans, selStep == 2);
        implicit = selStep < 3 ? "DSEL" : null;
        for (int k = 0; k < 3; k++) {
            final int st = k;
            act.put("R" + (k + 2), new Runnable() {
                @Override
                public void run() {
                    selStep = st;
                    buf = "";
                    sub = 0;
                }
            });
        }
        RA(5, "FPL", back);
    }

    boolean cDepart(String v) {
        List<String> items = departItems();
        if (!v.isEmpty()) {
            if (!digits(v)) return false;
            int n = Integer.parseInt(v);
            if (n < 1 || n > items.size()) return false;
            String it = items.get(n - 1);
            if (selStep == 0) {
                f.depRwy = it;
                Proc p = f.findProc(f.db.sids(f.origin()), f.sidName);
                if (p != null && !p.rwyLegs.containsKey(it)) f.sidName = f.sidTrans = "";
            } else if (selStep == 1) {
                f.sidName = it;
                f.sidTrans = "";
            } else {
                f.sidTrans = it;
            }
            f.applyDeparture();
        }
        selStep++;
        sub = 0;
        while (selStep < 3 && departItems().isEmpty()) selStep++;
        return true;
    }

    List<String> arriveItems() {
        List<String> l = new ArrayList<>();
        Wpt d = f.destination();
        if (d == null) return l;
        if (selStep == 0) {
            for (Runway r : d.rwys) l.add(r.id);
        } else if (selStep == 1) {
            for (Proc p : f.db.stars(d)) l.add(p.name);
        } else if (selStep == 2) {
            Proc p = f.findProc(f.db.stars(d), f.starName);
            if (p != null) l.addAll(p.trans);
        } else if (selStep == 3) {
            for (Proc p : f.db.approaches(d)) if (f.arrRwy.isEmpty() || p.rwy.equals(f.arrRwy)) l.add(p.name);
        } else if (selStep == 4) {
            Proc p = f.findProc(f.db.approaches(d), f.apprName);
            if (p != null) l.addAll(p.trans);
        }
        return l;
    }

    void rArrive() {
        Wpt d = f.destination();
        Runnable back = new Runnable() {
            @Override
            public void run() {
                goTo(P_FPL);
            }
        };
        if (d == null) {
            title("ARRIVE", 1);
            s.put(3, 1, "NO ARRIVAL AIRPORT", true, A);
            s.put(5, 0, "the last fpl waypoint", false, W);
            s.put(6, 0, "must be an airport", false, W);
            RA(5, "FPL", back);
            return;
        }
        List<String> items = arriveItems();
        title("ARRIVE", pagesOf(items));
        String[] hdr = {"sel  runway", "sel  star", "sel  trans", "sel  approach", "sel  trans"};
        if (selStep < 5) selList(hdr[selStep], items);
        R(1, "arrive", d.id, G);
        selField(2, "runway", f.arrRwy, selStep == 0);
        String st = f.starName.isEmpty() ? "" : f.starName + (f.starTrans.isEmpty() ? "" : "." + f.starTrans);
        selField(3, selStep == 2 ? "star trans" : "star", st, selStep == 1 || selStep == 2);
        String ap = f.apprName.isEmpty() ? "" : f.apprName.replace(" ", "") + (f.apprTrans.isEmpty() ? "" : "." + f.apprTrans);
        selField(4, selStep == 4 ? "appr trans" : "appr", ap, selStep == 3 || selStep == 4);
        implicit = selStep < 5 ? "ASEL" : null;
        final int[] stepFor = {0, 1, 3};
        for (int k = 0; k < 3; k++) {
            final int target = stepFor[k];
            act.put("R" + (k + 2), new Runnable() {
                @Override
                public void run() {
                    selStep = target;
                    buf = "";
                    sub = 0;
                }
            });
        }
        RA(5, "FPL", back);
    }

    boolean cArrive(String v) {
        List<String> items = arriveItems();
        if (!v.isEmpty()) {
            if (!digits(v)) return false;
            int n = Integer.parseInt(v);
            if (n < 1 || n > items.size()) return false;
            String it = items.get(n - 1);
            switch (selStep) {
                case 0:
                    f.arrRwy = it;
                    Proc p = f.findProc(f.db.approaches(f.destination()), f.apprName);
                    if (p != null && !p.rwy.equals(it)) f.apprName = f.apprTrans = "";
                    break;
                case 1:
                    f.starName = it;
                    f.starTrans = "";
                    break;
                case 2:
                    f.starTrans = it;
                    break;
                case 3:
                    f.apprName = it;
                    f.apprTrans = "";
                    Proc q = f.findProc(f.db.approaches(f.destination()), it);
                    if (q != null) f.arrRwy = q.rwy;
                    break;
                default:
                    f.apprTrans = it;
                    break;
            }
            f.applyArrival();
        }
        selStep++;
        sub = 0;
        while (selStep < 5 && arriveItems().isEmpty()) selStep++;
        return true;
    }

    // ---- LIST -----------------------------------------------------------------------------------------------

    static final String[] LIST_TITLE = {"APT", "NDB", "INT", "VOR", "PLT", "AIRWAYS"};
    static final int[] LIST_KIND = {NavDb.APT, NavDb.NDB, NavDb.INT, NavDb.VOR, NavDb.PLT};

    /** The flight plan index the LIST page was opened for, or -1. */
    int listIdx() {
        String c = stackCur();
        return c != null && c.startsWith("W") ? Integer.parseInt(c.substring(1)) : -1;
    }

    abstract String stackCur();

    Wpt listRef() {
        int i = listIdx();
        List<Leg> l = edit();
        if (i > 0 && i <= l.size() && l.get(i - 1).type == Leg.WPT) return l.get(i - 1).wpt;
        return null;
    }

    List<String> listItems() {
        List<String> out = new ArrayList<>();
        if (listKind == 5) {
            Wpt r = listRef();
            if (r != null) for (Airway a : f.db.airwaysAt(r.id)) out.add(a.id);
            return out;
        }
        Wpt r = listRef();
        double la = r != null ? r.lat : f.lat, lo = r != null ? r.lon : f.lon;
        for (Wpt w : f.db.near(LIST_KIND[listKind], la, lo, 42)) out.add(w.id);
        return out;
    }

    void rList() {
        List<String> items = listItems();
        title("LIST", Math.max(1, (items.size() + 6) / 7));
        final Wpt r = listRef();
        final boolean awyOk = r != null && !f.db.airwaysAt(r.id).isEmpty();
        Runnable[] k = new Runnable[6];
        for (int i = 0; i < 6; i++) {
            final int kind = i;
            k[i] = new Runnable() {
                @Override
                public void run() {
                    if (kind == 5 && !awyOk) { note("NO AIRWAYS HERE"); return; }
                    listKind = kind;
                    sub = 0;
                    buf = "";
                }
            };
        }
        LA(1, "APT", k[0]);
        LA(2, "NDB", k[1]);
        LA(3, "INT", k[2]);
        s.put(9, 0, "copy", false, W);
        LA(5, "RTE", to(P_COPYRTE));
        s.putR(2, "VOR" + RA, true, W);
        s.putR(3, "/plt ", false, W);
        act.put("R1", new Runnable() {
            @Override
            public void run() {
                listKind = listKind == 3 ? 4 : 3;
                sub = 0;
                buf = "";
            }
        });
        s.putR(4, "AIR" + RA, true, awyOk ? W : G);
        s.putR(5, "ways ", false, awyOk ? W : G);
        act.put("R2", k[5]);
        if (listIdx() >= 0) {
            s.putR(6, "GAP" + RA, true, W);
            act.put("R3", new Runnable() {
                @Override
                public void run() {
                    int i = listIdx();
                    pop();
                    List<Leg> l = edit();
                    Leg to = f.toLeg();
                    l.add(Math.min(i, l.size()), new Leg(Leg.GAP));
                    changed(to);
                    cur = "W" + (i + 1);
                    f.mark("GAP_INSERTED");
                }
            });
        }
        s.putR(10, "RTN" + RA, true, W);
        act.put("R5", ret());
        s.put(2, 6, LIST_TITLE[listKind], true, W);
        String t = "#" + (buf.isEmpty() ? " " : buf);
        s.put(2, 14, t, true, G);
        s.invert(2, 15, Math.max(1, t.length() - 1));
        if (listKind == 5 && r != null) s.put(3, 6, "from " + r.id, false, W);
        for (int j = 0; j < 7; j++) {
            int i = sub * 7 + j;
            if (i >= items.size()) break;
            s.put(3 + j + (listKind == 5 ? 1 : 0) > 9 ? 9 : 3 + j + (listKind == 5 ? 1 : 0), 6, fmt("%2d %s", i + 1, items.get(i)), false, G);
        }
        implicit = "LSEL";
    }

    boolean cList(String v) {
        List<String> items = listItems();
        if (!digits(v)) return false;
        int n = Integer.parseInt(v);
        if (n < 1 || n > items.size()) return false;
        String it = items.get(n - 1);
        if (listKind == 5) {
            termAwy = f.db.airways.get(it);
            termRef = listRef();
            push(P_AWYTERM);
            return true;
        }
        pop();
        if (cur == null) return true;
        buf = it;
        f.mark("LIST_PICK:" + it);
        return commit(cur, it);
    }

    abstract boolean commit(String id, String v);

    List<String> termItems() {
        List<String> out = new ArrayList<>();
        if (termAwy == null || termRef == null) return out;
        int at = termAwy.ids.indexOf(termRef.id);
        for (int d = 1; d < termAwy.ids.size(); d++) {
            if (at - d >= 0) out.add(termAwy.ids.get(at - d));
            if (at + d < termAwy.ids.size()) out.add(termAwy.ids.get(at + d));
        }
        return out;
    }

    void rAwyTerm() {
        List<String> items = termItems();
        title("AIRWAYS", Math.max(1, (items.size() + 11) / 12));
        s.put(1, 0, termAwy.id + " from " + termRef.id, false, W);
        s.putR(1, "term #" + (buf.isEmpty() ? "-" : buf), false, W);
        for (int k = 0; k < 12; k++) {
            int i = sub * 12 + k;
            if (i >= items.size()) break;
            s.put(2 + (k % 6), k < 6 ? 1 : 13, fmt("%2d %s", i + 1, items.get(i)), false, G);
        }
        implicit = "TSEL";
        RA(5, "RETURN", ret());
    }

    boolean cAwyTerm(String v) {
        List<String> items = termItems();
        String end;
        if (digits(v)) {
            int n = Integer.parseInt(v);
            if (n < 1 || n > items.size()) return false;
            end = items.get(n - 1);
        } else if (items.contains(v)) {
            end = v;
        } else {
            return false;
        }
        int a = termAwy.ids.indexOf(termRef.id), b = termAwy.ids.indexOf(end);
        int step = b > a ? 1 : -1;
        pop();
        pop();
        int i = listIdxFromCur();
        List<Leg> l = edit();
        Leg to = f.toLeg();
        int at = Math.min(i, l.size());
        Wpt prev = termRef;
        for (int k = a + step; k != b + step; k += step) {
            Wpt w = f.db.first(termAwy.ids.get(k), prev.lat, prev.lon);
            if (w == null) continue;
            l.add(at++, new Leg(w));
            prev = w;
        }
        changed(to);
        cur = "W" + at;
        sub = at / 5;
        f.mark("AIRWAY_ADDED:" + termAwy.id);
        return true;
    }

    int listIdxFromCur() {
        return cur != null && cur.startsWith("W") ? Integer.parseInt(cur.substring(1)) : edit().size();
    }

    // ---- DEFINE WPT -----------------------------------------------------------------------------------------

    void defCompute() {
        if (defRef != null && !Double.isNaN(defRad) && !Double.isNaN(defDist)) {
            double[] p = Geo.dest(defRef.lat, defRef.lon, defRad + defRef.var, defDist);
            defLat = p[0];
            defLon = p[1];
        } else if (defRef != null && defRef2 != null && !Double.isNaN(defRad) && !Double.isNaN(defRad2)) {
            double[] p = Geo.intersect(defRef.lat, defRef.lon, defRad + defRef.var, defRef2.lat, defRef2.lon, defRad2 + defRef2.var);
            if (p != null) {
                defLat = p[0];
                defLon = p[1];
            } else {
                note("RADIALS DO NOT CROSS");
            }
        }
    }

    void rDefWpt() {
        title("DEFINE WPT", 0);
        LF(1, "DREF", "ref wpt", defRef == null ? "-----" : defRef.id, 5);
        R(1, "wpt", defId, C);
        boolean have = !Double.isNaN(defLat) && !Double.isNaN(defLon);
        if (defRef != null) {
            s.put(3, 0, Geo.lat(defRef.lat), false, G);
            s.put(4, 0, Geo.lon(defRef.lon), false, G);
        } else {
            s.put(3, 0, "N -- --.--", false, G);
            s.put(4, 0, "W--- --.--", false, G);
        }
        field(4, 13, "DLAT", Double.isNaN(defLat) ? "N -- --.--" : Geo.lat(defLat), 11, true);
        field(5, 13, "DLON", Double.isNaN(defLon) ? "W--- --.--" : Geo.lon(defLon), 11, true);
        sel.put("R2", "DLAT");
        s.put(5, 0, "radial/dist", false, W);
        String rd = (Double.isNaN(defRad) ? "---.-" : fmt("%05.1f", defRad)) + DEG + "/";
        String dd = Double.isNaN(defDist) ? "---.-" : fmt("%.1f", defDist);
        if ("DRAD".equals(cur)) field(6, 0, "DRAD", rd, 6, false);
        else s.put(6, 0, rd, true, G);
        if ("DDIST".equals(cur)) field(6, 7, "DDIST", dd, 5, false);
        else s.put(6, 7, dd, true, G);
        sel.put("L3", "DRAD");
        s.put(7, 0, "wpt/radial", false, W);
        String w2 = (defRef2 == null ? "-----" : defRef2.id);
        String r2 = Double.isNaN(defRad2) ? "---.-" + DEG : fmt("%05.1f", defRad2) + DEG;
        if ("DWPT2".equals(cur)) field(8, 0, "DWPT2", w2, 5, false);
        else s.put(8, 0, w2, true, G);
        s.put(8, 5, "/", true, G);
        if ("DRAD2".equals(cur)) field(8, 6, "DRAD2", r2, 6, false);
        else s.put(8, 6, r2, true, G);
        sel.put("L4", "DWPT2");
        Runnable pos = new Runnable() {
            @Override
            public void run() {
                defLat = f.lat;
                defLon = f.lon;
                cur = null;
            }
        };
        s.putR(6, "GPS POS" + RA, true, W);
        act.put("R3", pos);
        s.putR(8, "FMS1 POS" + RA, true, W);
        act.put("R4", pos);
        if (have) {
            LA(5, "ACCEPT", new Runnable() {
                @Override
                public void run() {
                    acceptDefine();
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void acceptDefine() {
        Wpt w = defEdit;
        if (w == null) {
            w = new Wpt(defId, NavDb.PLT, defLat, defLon);
            f.db.addPilot(w);
        }
        w.lat = defLat;
        w.lon = defLon;
        w.var = f.db.magvar(w.lat, w.lon);
        if (defRef != null && defRef2 != null && Double.isNaN(defDist)) {
            w.defn = defRef.id + fmt("%03.0f/", defRad) + defRef2.id + fmt("%03.0f", defRad2);
        } else if (defRef != null && !Double.isNaN(defDist)) {
            w.defn = defRef.id + fmt(" %03.0f", defRad) + DEG + fmt("/%.1f", defDist);
        } else {
            w.defn = "LAT/LONG";
        }
        f.savePilotData();
        f.mark("PLT_WPT:" + w.id);
        f.mark("PLT_WPT_DEFN:" + (w.defn.equals("LAT/LONG") ? "LL" : Double.isNaN(defDist) ? "RR" : "RD"));
        WptSink k = defSink;
        defSink = null;
        pop();
        if (k != null) k.got(w);
    }

    boolean cDefine(String id, String v) {
        if (id.equals("DREF") || id.equals("DWPT2")) {
            final boolean first = id.equals("DREF");
            if (v.isEmpty()) return true;
            List<Wpt> c = f.db.find(v, f.lat, f.lon);
            if (c.isEmpty()) return false;
            wc = c;
            wsink = new WptSink() {
                @Override
                public void got(Wpt w) {
                    if (first) defRef = w;
                    else defRef2 = w;
                    cur = first ? "DRAD" : "DRAD2";
                    defCompute();
                }
            };
            push(P_WPT);
            return true;
        }
        if (id.equals("DRAD") || id.equals("DRAD2")) {
            double r = num(v);
            if (Double.isNaN(r) || r < 0 || r > 360) return false;
            if (id.equals("DRAD")) {
                defRad = r;
                cur = "DDIST";
            } else {
                defRad2 = r;
                cur = null;
            }
            defCompute();
            return true;
        }
        if (id.equals("DDIST")) {
            if (v.isEmpty()) {
                cur = "DWPT2";
                return true;
            }
            double d = num(v);
            if (Double.isNaN(d) || d <= 0 || d > 999) return false;
            defDist = d;
            cur = null;
            defCompute();
            return true;
        }
        if (id.equals("DLAT")) {
            double la = parseCoord(v, true);
            if (Double.isNaN(la)) return false;
            defLat = la;
            defRef = defRef2 = null;
            defRad = defDist = defRad2 = Double.NaN;
            cur = "DLON";
            return true;
        }
        if (id.equals("DLON")) {
            double lo = parseCoord(v, false);
            if (Double.isNaN(lo)) return false;
            defLon = lo;
            cur = null;
            return true;
        }
        return false;
    }

    /** "N4954.60", "4954.6" (north assumed), "W09714.39", "09714" (west assumed). */
    static double parseCoord(String v, boolean lat) {
        if (v.isEmpty()) return Double.NaN;
        char h = v.charAt(0);
        boolean neg = lat ? h == 'S' : h != 'E';
        String t = (h >= 'A' && h <= 'Z') ? v.substring(1) : v;
        int dl = lat ? 2 : 3;
        if (t.length() < dl || !digits(t.substring(0, dl))) return Double.NaN;
        double deg = Integer.parseInt(t.substring(0, dl));
        double min = t.length() > dl ? dec(t.substring(dl), 2) : 0;
        if (Double.isNaN(min) || min >= 60 || deg > (lat ? 90 : 180)) return Double.NaN;
        double x = deg + min / 60;
        return neg ? -x : x;
    }
}
