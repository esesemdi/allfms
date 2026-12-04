package io.github.esesemdi.allfms.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;

public class FmsTest {
    static NavDb db;
    Fms f;
    Cdu c;
    final Map<String, String> saved = new HashMap<>();

    @Before
    public void setUp() throws Exception {
        if (db == null) {
            db = new NavDb();
            try (BufferedReader in = new BufferedReader(new FileReader("src/main/assets/navdata.tsv"))) {
                db.load(in);
            }
        }
        for (int i = db.pilot.size() - 1; i >= 0; i--) db.removePilot(db.pilot.get(i));
        f = new Fms(db, new Fms.Store() {
            @Override
            public String get(String k) {
                return saved.get(k);
            }

            @Override
            public void put(String k, String v) {
                saved.put(k, v);
            }
        });
        c = new Cdu(f);
    }

    void keys(String script) {
        for (String w : script.split(" ")) {
            if (w.startsWith("=")) for (char ch : w.substring(1).toCharArray()) c.key("" + ch);
            else c.key(w);
        }
    }

    void fly(double sec) {
        for (double t = 0; t < sec; t += 0.5) {
            f.tick(0.5);
            c.render();
        }
    }

    @Test
    public void geometry() {
        // Winnipeg to Brandon is about 105 nm, a little south of west
        double d = Geo.dist(49.91, -97.2399, 49.91, -99.9519), b = Geo.brg(49.91, -97.2399, 49.91, -99.9519);
        assertEquals(104.8, d, 0.5);
        assertEquals(271.0, b, 1.0);
        double[] p = Geo.dest(49.91, -97.2399, b, d);
        assertEquals(49.91, p[0], 0.01);
        assertEquals(-99.9519, p[1], 0.01);
        assertEquals(1.0, Geo.xtk(0, 0, 0, 1, -1.0 / 60, 0.5), 0.01);
        double[] x = Geo.intersect(0, 0, 90, -1, 1, 0);
        assertNotNull(x);
        assertEquals(0, x[0], 0.001);
        assertEquals(1, x[1], 0.001);
        assertEquals("N 49 54.60", Geo.lat(49.91));
        assertEquals("W097 14.39", Geo.lon(-97.2399));
    }

    @Test
    public void databaseIsThePrairiesAndBeyond() {
        assertNotNull(db.airport("CYWG"));
        assertEquals(4, db.airport("CYWG").rwys.size());
        assertEquals(2, db.find("BR", 49.9, -97.2).size());
        assertEquals("BRANDON", db.find("BR", 49.9, -97.2).get(0).name);
        assertFalse(db.approaches(db.airport("CYBR")).isEmpty());
        assertFalse(db.sids(db.airport("CYWG")).isEmpty());
        assertEquals(4.2, db.magvar(49.9, -97.2), 0.1);
    }

    @Test
    public void nothingButDataBeforeThePositionIsAccepted() {
        keys("ONOFF");
        fly(5);
        c.render();
        assertTrue(c.s.dump(), c.s.contains("INIT"));
        keys("FPL");
        assertEquals(CduBase.P_INIT, c.page);
        keys("DATA");
        assertEquals(CduBase.P_DATA, c.page);
        keys("L5");
        assertEquals(CduBase.P_DATA, c.page);
    }

    @Test
    public void aWholeFlightLandsAtTheDestination() {
        keys("ONOFF");
        fly(5);
        keys("L5 =YPG ENTER ENTER =CYBR ENTER ENTER MENU R4 R4 =3 ENTER =1 ENTER R5");
        assertEquals("RNV 26", f.apprName);
        assertEquals(CduBase.P_FPL, c.page);
        f.takeoff();
        f.warp = 10;
        boolean armed = false;
        for (int i = 0; i < 4000 && !f.onGround; i++) {
            fly(1);
            if (f.canArmApproach()) {
                keys("NAV R4");
                armed = true;
                f.selAlt = 3000;
            }
        }
        assertTrue(armed);
        assertTrue("never landed; to=" + f.toLeg().label() + " alt=" + f.alt, f.onGround);
        assertTrue(f.events.contains("LANDED"));
        NavDb.Runway r = db.airport("CYBR").rwy("26");
        assertEquals(0, Geo.dist(f.lat, f.lon, r.lat, r.lon), 0.3);
        assertTrue("the aircraft stayed on the route", Math.abs(f.xtk) < 0.3);
    }

    @Test
    public void theHoldIsARacetrackOnTheRightSide() {
        Lessons.flying(f, c, 1, 15, 9000, "CYWG", "YPG", "YBR", "CYBR");
        keys("MENU L1 R1 =270 ENTER L5");
        assertEquals(1, f.hold.state);
        f.warp = 4;
        NavDb.Wpt ypg = db.first("YPG", f.lat, f.lon);
        double north = 0, south = 0, far = 0;
        for (int i = 0; i < 1500 && !f.events.contains("HOLD_LAP"); i++) {
            fly(1);
            if (f.hold.state == 2) {
                double d = Geo.dist(ypg.lat, ypg.lon, f.lat, f.lon);
                far = Math.max(far, d);
                north = Math.max(north, f.lat - ypg.lat);
                south = Math.max(south, ypg.lat - f.lat);
            }
        }
        assertTrue("one lap flown", f.events.contains("HOLD_LAP"));
        // inbound 270 with right turns: the racetrack lies north of the inbound track, east of the fix
        assertTrue("racetrack on the north side " + north + " " + south, north * 60 > 2.0 && south * 60 < 1.0);
        assertTrue("about a one minute leg: " + far, far > 3 && far < 9);
        keys("NAV L4");
        assertTrue(f.hold.exit);
        for (int i = 0; i < 1500 && f.hold != null; i++) fly(1);
        assertEquals("YBR", f.toLeg().label());
    }

    @Test
    public void directToInsertsAnOffRouteWaypointAndFliesThere() {
        Lessons.flying(f, c, 1, 20, 9000, "CYWG", "YPG", "YBR", "CYBR");
        keys("DTO =YDN ENTER L5");
        assertEquals("YDN", f.toLeg().label());
        assertEquals("(PPOS)", f.fromName);
        assertEquals("YPG", f.fpl.get(f.toIdx + 1).label());
        f.warp = 20;
        for (int i = 0; i < 2000 && f.toLeg().label().equals("YDN"); i++) fly(1);
        assertEquals("YPG", f.toLeg().label());
    }

    @Test
    public void pilotDataSurvivesARestart() {
        Lessons.ready(f, c, CduBase.P_FPL, "CYWG", "CYBR");
        keys("L2 =WG30 ENTER L1 =YWG ENTER L5 =270 ENTER =30 ENTER L5 MENU R3");
        assertEquals(1, f.routes.size());
        for (int i = db.pilot.size() - 1; i >= 0; i--) db.removePilot(db.pilot.get(i));
        Fms again = new Fms(db, f.store);
        assertEquals(1, db.pilot.size());
        assertEquals("WG30", db.pilot.get(0).id);
        assertEquals(30, Geo.dist(db.pilot.get(0).lat, db.pilot.get(0).lon, db.first("YWG", 49.9, -97.2).lat, db.first("YWG", 49.9, -97.2).lon), 0.1);
        assertEquals(1, again.routes.size());
        assertEquals(3, again.routes.get(0).legs.size());
    }

    @Test
    public void entriesWithoutADecimalPointKey() {
        assertEquals(121.5, CduBase.dec("1215", 3), 1e-9);
        assertEquals(113.8, CduBase.dec("11380", 3), 1e-9);
        assertEquals(49 + 50.67 / 60, CduPlan.parseCoord("N495067", true), 1e-9);
        assertEquals(-(98 + 30 / 60.0), CduPlan.parseCoord("W09830", false), 1e-9);
        assertEquals(18000, CduPlan.parseAlt("FL180"));
        assertEquals(18000, CduPlan.parseAlt("180"));
        assertEquals(6000, CduPlan.parseAlt("6000"));
    }
}
