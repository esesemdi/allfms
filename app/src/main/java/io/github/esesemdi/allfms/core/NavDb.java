package io.github.esesemdi.allfms.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The training navigation database. Airports, runways and navaids are real (OurAirports);
 * airways, intersections, SIDs, STARs and approaches are invented for training.
 */
public final class NavDb {
    public static final int APT = 0, VOR = 1, NDB = 2, INT = 3, TER = 4, PLT = 5;
    public static final String[] KIND = {"APT", "NAV", "NDB", "ENR", "TER", "PLT"};

    public static final class Runway {
        public String id;
        public double lat, lon, hdg;
        public int elev, len;
    }

    public static final class Wpt {
        public String id, name = "", navType = "", city = "";
        public int kind, elev, freqKhz;
        public double lat, lon, var;
        public boolean big;
        public List<Runway> rwys;
        /** for pilot waypoints: how it was defined, shown on its page */
        public String defn = "";

        public Wpt(String id, int kind, double lat, double lon) {
            this.id = id;
            this.kind = kind;
            this.lat = lat;
            this.lon = lon;
        }

        public Runway rwy(String id) {
            if (rwys != null) for (Runway r : rwys) if (r.id.equals(id)) return r;
            return null;
        }
    }

    public static final class Airway {
        public String id;
        public List<String> ids = new ArrayList<>();
    }

    /** One leg of a procedure. */
    public static final class PLeg {
        public static final int FIX = 0, HDG_ALT = 1;
        public int type;
        public Wpt wpt;
        public double hdgMag;
        public int alt;
        /** 0 none, 1 at, 2 at or above */
        public int altType;
        public boolean flyover;
        public String role = "";

        static PLeg fix(Wpt w, int alt, int altType, String role) {
            PLeg p = new PLeg();
            p.wpt = w;
            p.alt = alt;
            p.altType = altType;
            p.role = role;
            return p;
        }

        static PLeg hdgAlt(double hdgMag, int alt) {
            PLeg p = new PLeg();
            p.type = HDG_ALT;
            p.hdgMag = hdgMag;
            p.alt = alt;
            p.altType = 2;
            return p;
        }
    }

    /** A SID, STAR or approach. */
    public static final class Proc {
        public String name, type = "", rwy = "";
        public Wpt airport;
        public List<String> trans = new ArrayList<>();
        public Map<String, List<PLeg>> transLegs = new HashMap<>();
        /** SID: legs per runway come first */
        public Map<String, List<PLeg>> rwyLegs = new HashMap<>();
        public List<PLeg> common = new ArrayList<>();
        public List<PLeg> missed = new ArrayList<>();
        public double inbdCrsMag;
    }

    private final Map<String, List<Wpt>> byId = new HashMap<>();
    public final List<Wpt> apts = new ArrayList<>(), vors = new ArrayList<>(), ndbs = new ArrayList<>(), ints = new ArrayList<>();
    public final List<Wpt> pilot = new ArrayList<>();
    public final Map<String, Airway> airways = new LinkedHashMap<>();
    private final Map<String, List<Airway>> awyByWpt = new HashMap<>();
    private final Map<String, List<Proc>> sids = new HashMap<>(), stars = new HashMap<>(), apprs = new HashMap<>();

    public void load(BufferedReader in) throws IOException {
        String line;
        Wpt apt = null;
        while ((line = in.readLine()) != null) {
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] f = line.split("\t", -1);
            switch (line.charAt(0)) {
                case 'A': {
                    apt = new Wpt(f[1], APT, d(f[3]), d(f[4]));
                    apt.name = f[2];
                    apt.elev = (int) d(f[5]);
                    apt.var = d(f[6]);
                    apt.big = "1".equals(f[7]);
                    apt.city = f.length > 8 ? f[8] : "";
                    apt.rwys = new ArrayList<>();
                    apts.add(apt);
                    add(apt);
                    break;
                }
                case 'R': {
                    if (apt == null) break;
                    Runway r = new Runway();
                    r.id = f[1];
                    r.lat = d(f[2]);
                    r.lon = d(f[3]);
                    r.hdg = d(f[4]);
                    r.elev = (int) d(f[5]);
                    r.len = (int) d(f[6]);
                    apt.rwys.add(r);
                    break;
                }
                case 'N': {
                    boolean ndb = f[2].startsWith("NDB");
                    Wpt n = new Wpt(f[1], ndb ? NDB : VOR, d(f[4]), d(f[5]));
                    n.navType = f[2].replace("-", "/");
                    n.name = f[3];
                    n.freqKhz = (int) d(f[6]);
                    n.elev = (int) d(f[7]);
                    n.var = d(f[8]);
                    (ndb ? ndbs : vors).add(n);
                    add(n);
                    break;
                }
                case 'F': {
                    Wpt x = new Wpt(f[1], INT, d(f[2]), d(f[3]));
                    ints.add(x);
                    add(x);
                    break;
                }
                case 'W': {
                    Airway a = new Airway();
                    a.id = f[1];
                    for (String s : f[2].split(" ")) {
                        a.ids.add(s);
                        List<Airway> l = awyByWpt.get(s);
                        if (l == null) awyByWpt.put(s, l = new ArrayList<>());
                        l.add(a);
                    }
                    airways.put(a.id, a);
                    break;
                }
                default:
                    break;
            }
        }
        for (Wpt x : ints) x.var = magvar(x.lat, x.lon);
        for (Wpt a : apts) buildProcedures(a);
    }

    private static double d(String s) {
        return Double.parseDouble(s);
    }

    private void add(Wpt w) {
        List<Wpt> l = byId.get(w.id);
        if (l == null) byId.put(w.id, l = new ArrayList<>(1));
        l.add(w);
    }

    public void addPilot(Wpt w) {
        w.kind = PLT;
        pilot.add(w);
        add(w);
    }

    public void removePilot(Wpt w) {
        pilot.remove(w);
        List<Wpt> l = byId.get(w.id);
        if (l != null) l.remove(w);
    }

    /** Every waypoint with this identifier, nearest to the given position first. */
    public List<Wpt> find(String id, final double lat, final double lon) {
        List<Wpt> l = byId.get(id);
        List<Wpt> out = l == null ? new ArrayList<Wpt>() : new ArrayList<>(l);
        sortByDist(out, lat, lon);
        return out;
    }

    public Wpt first(String id, double lat, double lon) {
        List<Wpt> l = find(id, lat, lon);
        return l.isEmpty() ? null : l.get(0);
    }

    public Wpt airport(String id) {
        List<Wpt> l = byId.get(id);
        if (l != null) for (Wpt w : l) if (w.kind == APT) return w;
        return null;
    }

    public static void sortByDist(List<Wpt> l, final double lat, final double lon) {
        Collections.sort(l, new Comparator<Wpt>() {
            @Override
            public int compare(Wpt a, Wpt b) {
                return Double.compare(Geo.dist(lat, lon, a.lat, a.lon), Geo.dist(lat, lon, b.lat, b.lon));
            }
        });
    }

    /** The nearest waypoints of one kind, for the LIST function. */
    public List<Wpt> near(int kind, double lat, double lon, int max) {
        List<Wpt> src = kind == APT ? apts : kind == VOR ? vors : kind == NDB ? ndbs : kind == PLT ? pilot : ints;
        List<Wpt> out = new ArrayList<>();
        for (Wpt w : src) {
            if (Math.abs(w.lat - lat) < 6 && Math.abs(Geo.diff(w.lon, lon)) < 12) out.add(w);
        }
        if (out.size() < max) out = new ArrayList<>(src);
        sortByDist(out, lat, lon);
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /** Magnetic variation, east positive: taken from the nearest navaid. */
    public double magvar(double lat, double lon) {
        double best = Double.MAX_VALUE, var = 0, c = Math.cos(Math.toRadians(lat));
        for (Wpt n : vors) {
            double dy = n.lat - lat, dx = (n.lon - lon) * c, q = dx * dx + dy * dy;
            if (q < best) {
                best = q;
                var = n.var;
            }
        }
        return var;
    }

    public List<Airway> airwaysAt(String id) {
        List<Airway> l = awyByWpt.get(id);
        return l == null ? new ArrayList<Airway>() : l;
    }

    public List<Proc> sids(Wpt apt) {
        List<Proc> l = sids.get(apt.id);
        return l == null ? new ArrayList<Proc>() : l;
    }

    public List<Proc> stars(Wpt apt) {
        List<Proc> l = stars.get(apt.id);
        return l == null ? new ArrayList<Proc>() : l;
    }

    public List<Proc> approaches(Wpt apt) {
        List<Proc> l = apprs.get(apt.id);
        return l == null ? new ArrayList<Proc>() : l;
    }

    // ---- invented training procedures ---------------------------------------------------------

    private static String gen5(String seed) {
        final String cons = "BDGKLMNPRSTVZ", vow = "AEIOU";
        int h = 7;
        for (int i = 0; i < seed.length(); i++) h = h * 131 + seed.charAt(i);
        h &= 0x7fffffff;
        char[] c = new char[5];
        c[0] = cons.charAt(h % 13);
        h /= 13;
        c[1] = vow.charAt(h % 5);
        h /= 5;
        c[2] = cons.charAt(h % 13);
        h /= 13;
        c[3] = vow.charAt(h % 5);
        h /= 5;
        c[4] = cons.charAt(h % 13);
        return new String(c);
    }

    private Wpt ter(String id, double lat, double lon, double var) {
        Wpt w = new Wpt(id, TER, lat, lon);
        w.var = var;
        add(w);
        return w;
    }

    private static int up100(double ft) {
        return (int) (Math.ceil(ft / 100.0) * 100);
    }

    private void buildProcedures(Wpt a) {
        List<Proc> al = new ArrayList<>();
        for (Runway r : a.rwys) {
            if (r.len < 3000) continue;
            double back = Geo.norm(r.hdg + 180);
            double[] pf = Geo.dest(r.lat, r.lon, back, 5), pc = Geo.dest(r.lat, r.lon, back, 10);
            double[] pl = Geo.dest(pc[0], pc[1], Geo.norm(r.hdg - 90), 5), pr = Geo.dest(pc[0], pc[1], Geo.norm(r.hdg + 90), 5);
            double[] pm = Geo.dest(r.lat, r.lon, r.hdg, 10);
            Wpt cf = ter("CF" + r.id, pc[0], pc[1], a.var), ff = ter("FF" + r.id, pf[0], pf[1], a.var);
            Wpt rw = ter("RW" + r.id, r.lat, r.lon, a.var);
            rw.elev = r.elev;
            Wpt il = ter(gen5(a.id + r.id + "L"), pl[0], pl[1], a.var), ir = ter(gen5(a.id + r.id + "R"), pr[0], pr[1], a.var);
            Wpt mh = ter(gen5(a.id + r.id + "M"), pm[0], pm[1], a.var);
            int fafAlt = up100(r.elev + 1600);
            Proc p = new Proc();
            p.type = "RNV";
            p.rwy = r.id;
            p.name = "RNV " + r.id;
            p.airport = a;
            p.inbdCrsMag = Geo.norm(r.hdg - a.var);
            p.common.add(PLeg.fix(cf, fafAlt, 2, "FACF"));
            p.common.add(PLeg.fix(ff, fafAlt, 1, "FAF"));
            p.common.add(PLeg.fix(rw, r.elev + 50, 1, "EOA"));
            p.missed.add(PLeg.hdgAlt(p.inbdCrsMag, up100(r.elev + 1000)));
            p.missed.add(PLeg.fix(mh, up100(r.elev + 3000), 2, "MAHP"));
            for (Wpt iaf : new Wpt[] {il, ir}) {
                p.trans.add(iaf.id);
                List<PLeg> tl = new ArrayList<>();
                tl.add(PLeg.fix(iaf, fafAlt + 500, 2, "IAF"));
                p.transLegs.put(iaf.id, tl);
            }
            al.add(p);
        }
        if (!al.isEmpty()) apprs.put(a.id, al);
        if (!a.big || al.isEmpty()) return;

        List<Wpt> near = near(VOR, a.lat, a.lon, 14);
        List<Wpt> nv = new ArrayList<>();
        for (Wpt v : near) {
            double dd = Geo.dist(a.lat, a.lon, v.lat, v.lon);
            if (dd >= 20 && dd <= 260 && v.id.length() == 3 && !containsId(nv, v.id)) nv.add(v);
        }
        if (nv.isEmpty()) return;
        String stem = letters(a.city.isEmpty() ? a.name : a.city);
        if (stem.length() < 3) stem = a.id.substring(1);
        stem = stem.length() > 5 ? stem.substring(0, 5) : stem;

        Proc sid = new Proc();
        sid.name = stem + "1";
        sid.airport = a;
        for (Runway r : a.rwys) {
            if (r.len < 3000) continue;
            List<PLeg> rl = new ArrayList<>();
            rl.add(PLeg.hdgAlt(Geo.norm(r.hdg - a.var), up100(r.elev + 500)));
            sid.rwyLegs.put(r.id, rl);
        }
        for (int i = 0; i < nv.size() && i < 4; i++) {
            Wpt v = nv.get(i);
            sid.trans.add(v.id);
            List<PLeg> tl = new ArrayList<>();
            tl.add(PLeg.fix(v, 0, 0, ""));
            sid.transLegs.put(v.id, tl);
        }
        List<Proc> sl = new ArrayList<>();
        sl.add(sid);
        sids.put(a.id, sl);

        List<Proc> stl = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            double dir = side == 0 ? 90 : 270;
            double[] pa = Geo.dest(a.lat, a.lon, dir, 30), pb = Geo.dest(a.lat, a.lon, dir, 14);
            Proc st = new Proc();
            st.airport = a;
            for (Wpt v : nv) {
                double b = Geo.brg(a.lat, a.lon, v.lat, v.lon);
                if (Math.abs(Geo.diff(b, dir)) < 90 && Geo.dist(a.lat, a.lon, v.lat, v.lon) > 40 && st.trans.size() < 3) {
                    st.trans.add(v.id);
                    List<PLeg> tl = new ArrayList<>();
                    tl.add(PLeg.fix(v, 0, 0, ""));
                    st.transLegs.put(v.id, tl);
                }
            }
            if (st.trans.isEmpty()) continue;
            Wpt anchor = ter(gen5(a.id + "STAR" + side), pa[0], pa[1], a.var);
            Wpt inner = ter(gen5(a.id + "STIN" + side), pb[0], pb[1], a.var);
            st.name = anchor.id.substring(0, 4) + (side + 1);
            st.common.add(PLeg.fix(anchor, up100(a.elev + 7000), 2, ""));
            st.common.add(PLeg.fix(inner, up100(a.elev + 3500), 2, ""));
            stl.add(st);
        }
        if (!stl.isEmpty()) stars.put(a.id, stl);
    }

    private static boolean containsId(List<Wpt> l, String id) {
        for (Wpt w : l) if (w.id.equals(id)) return true;
        return false;
    }

    private static String letters(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') b.append(c);
        }
        return b.toString();
    }
}
