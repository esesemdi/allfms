package io.github.esesemdi.allfms.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plays every lesson with a scripted solution: proves each task can be completed on the unit. */
public class LessonsTest {
    static NavDb db;
    Fms f;
    Cdu c;
    Lessons ls;

    /** One solution per lesson, in order. See run() for the words. */
    static final String[] SOLUTIONS = {
            "ONOFF fly:5 L5",
            "mark:HELP:DATA mark:HELP:L1 mark:HELP:SCREEN mark:HELP:S_TO mark:OVERVIEW",
            "DATA L1 R5 NEXT NEXT NEXT PREV PREV PREV",
            "DATA L1 R1 =YWG ENTER R5 R1 =CYWX BACK =G ENTER",
            "NAV FPL FUEL PERF TUNE VNAV DTO MSG",
            "ONOFF L2 L2 L1 L1 L3 ONOFF L5 L5 ONOFF fly:5 L5",
            "ONOFF fly:5 L1 =CYQT ENTER L5",
            "DATA NEXT NEXT NEXT",
            "FUEL R1 =99 ENTER =50 ENTER DATA L1 R1 =ZZZZZ ENTER FPL L2 =ZZZZZ ENTER R5",
            "DATA L1 R1 =BR ENTER NEXT R5 R1 =CYQT ENTER",
            "DATA L1 L4 =CYQT ENTER pick:07 ENTER R5",
            "DATA L1 L3 =CYQT ENTER pick:RNV_25 ENTER =1 ENTER L5 NEXT",
            "DATA L1 L5 =YWG ENTER ENTER pick:V919 ENTER R5 R5",
            "DATA L1 L1 =CYWG ENTER pick:36 ENTER =1 ENTER pick:YPG ENTER L5 R5 R5 L2 =CYWG ENTER ENTER =1 ENTER =1 ENTER L5",
            "DATA L4 R5 mark:HELP:R4 L2 mark:HELP:R2",
            "FPL L2 =CYBR ENTER L5 BACK",
            "L2 =YPG ENTER L5 L2 R1 R1 L2 =YPG ENTER L5 =YBR ENTER L5 L2 =4 ENTER",
            "L2 LIST R1 pick:YPG ENTER L5",
            "L2 LIST L2 L3 R1 R1 L1 pick:CYPG ENTER L5 LIST L5 R5 R5",
            "L2 =BR ENTER NEXT PREV L5",
            "L2 =YWG ENTER L5 LIST R2 pick:V919 ENTER pick:YBR ENTER =CYBR ENTER L5",
            "L2 =WG30 ENTER L1 =YWG ENTER L5 =270 ENTER =30 ENTER L5 L3 =PRAC1 ENTER R2 =N4950 ENTER =W09830 ENTER L5 DATA L2 R3",
            "L2 =CROSS ENTER L1 =YWG ENTER L5 =290 ENTER ENTER =YBR ENTER L5 =040 ENTER L5 DATA L2 R3 =HERE1 ENTER R3 L5 FPL L3 =50N098W ENTER L5",
            "DATA L2 R3 pick:TEMP1 ENTER R4 R2 =N5010 ENTER =W09800 ENTER L5 L5 L5",
            "MENU L2 R5 L3 R5 R1",
            "R2 =8000 ENTER R3 =120 ENTER R2 =0 ENTER",
            "MENU L4 pick:18 ENTER =1 ENTER pick:YPG ENTER R5",
            "MENU R4 pick:26 ENTER =1 ENTER =1 ENTER pick:RNV_26 ENTER =1 ENTER R5 curon:*NO_LINK* R1 R1",
            "MENU L4 R2 pick:36 ENTER R5 MENU R4 R2 pick:08 ENTER R4 pick:RNV_08 ENTER =1 ENTER R5",
            "MENU R3 L5 L5 L4 pick:CYWG_CYBR ENTER DATA L2 R4",
            "DATA L2 R4 R3 =CYWG ENTER L5 =YDN ENTER L5 =CYDN ENTER L5 MENU R3 pick:CYWG_CYDN ENTER MENU L5 L5",
            "L3 LIST R3 L3 R1 R1 L2 R4 R4",
            "L2 =99 ENTER =CYWG ENTER L5 =CYDN ENTER L5 L2 R1 R1 =CYBR ENTER L5",
            "FUEL R1 =30 ENTER L2 =800 ENTER R2 =4500 ENTER NEXT",
            "NAV to NEXT NEXT PREV PREV warp:16 step",
            "DTO pick:YBR ENTER DTO =YDN ENTER L5 DTO pick:YBR ENTER",
            "DTO L3 =YWG ENTER L5 warp:4 step",
            "L5 =300 ENTER warp:8 step L4 =230 ENTER R3 step",
            "L5 =290 ENTER fly:20 L5 ap bug+3 warp:8 step DTO pick:YBR ENTER ap",
            "R5 L3 =R5 ENTER NAV warp:8 step R5 L4",
            "R5 L2 R1 =240 ENTER L5 warp:8 step",
            "R5 L1 R1 =270 ENTER L2 L5 warp:8 step L5 step",
            "R5 L1 L1 =YBR ENTER L5 =090 ENTER R2 =15 ENTER L5 L5 L5 warp:16 step L5 L5 L5 step",
            "VNAV L1 =YBR ENTER =6000 ENTER L2 =10 ENTER alt:6000 warp:8 step",
            "VNAV L1 =3 ENTER =100 ENTER L5",
            "TUNE R1 =1215 ENTER L1 R2 =YBR ENTER L4 =4521 ENTER",
            "TUNE R2 =1146 ENTER L2 L3 =365 ENTER PERF FUEL NEXT NEXT",
            "FPL NEXT NAV warp:16 untilarm R4 alt:3000 step step",
            "R4 R4 warp:4 step untileoa R4 step",
            "DTO =CF26 ENTER warp:4 untilarm R4 alt:3000 step",
            "FPL MENU R4 R2 pick:08 ENTER R4 pick:RNV_08 ENTER =1 ENTER R5 DTO typerole:IAF ENTER warp:8 untilarm R4 altfaf step",
            "warp:4 untilmsg MSG R5 step DTO pick:YBR ENTER",
            "FPL page:*NO_LINK* NAV warp:8 step MSG L5 R5 DTO typerole:IAF ENTER",
            "FPL curon:CYBR R1 R1 =CYDN ENTER L5 DTO pick:CYDN ENTER FUEL NEXT FPL MENU R4 R4 =1 ENTER =1 ENTER DTO typerole:IAF ENTER",
            "DTO =CYWG ENTER FPL L2 R1 R1 L2 R1 R1 L2 R1 R1 MENU R4 R4 =1 ENTER =1 ENTER DTO typerole:IAF ENTER warp:8 untilarm R4 altfaf step",
            "ONOFF fly:5 L5 DTO =YBR ENTER L5 FPL L2 =CYBR ENTER L5 FUEL R2 =4000 ENTER",
            "ONOFF fly:5 L5 =YWG ENTER L5 LIST R2 pick:V931 ENTER pick:YDN ENTER =CYDN ENTER L5 MENU R4 R4 =1 ENTER =1 ENTER R5 FUEL R1 =20 ENTER R2 =5000 ENTER to DTO pick:VLR ENTER NAV R5 L1 L1 =GIBUL ENTER L5 =310 ENTER L5 warp:8 step L5 step untilarm R4 altfaf step",
            "ONOFF fly:5 L5 =YPG ENTER L5 =YBR ENTER L5 =CYBR ENTER L5 MENU L4 pick:36 ENTER =1 ENTER pick:YPG ENTER R5 MENU R4 pick:26 ENTER R4 pick:RNV_26 ENTER =1 ENTER R5 FUEL R2 =4800 ENTER to NAV L5 =300 ENTER DTO pick:YPG ENTER NAV R5 L3 =R3 ENTER L4 VNAV L1 =YBR ENTER =6000 ENTER FPL MENU R4 R2 pick:08 ENTER R4 pick:RNV_08 ENTER =1 ENTER R5 DTO typerole:IAF ENTER warp:8 untilarm R4 altfaf step",
    };


    @Before
    public void setUp() throws Exception {
        if (db == null) {
            db = new NavDb();
            try (BufferedReader in = new BufferedReader(new FileReader("src/main/assets/navdata.tsv"))) {
                db.load(in);
            }
        }
        for (int i = db.pilot.size() - 1; i >= 0; i--) db.removePilot(db.pilot.get(i));
        final Map<String, String> m = new HashMap<>();
        f = new Fms(db, new Fms.Store() {
            @Override
            public String get(String k) {
                return m.get(k);
            }

            @Override
            public void put(String k, String v) {
                m.put(k, v);
            }
        });
        f.clock = 1796355774;
        c = new Cdu(f);
        ls = new Lessons(f, c);
    }

    void tick(double sec) {
        for (double t = 0; t < sec; t += 0.1) {
            f.tick(0.1);
            c.tick(0.1);
            c.render();
            ls.tick(0.1);
        }
    }

    void type(String s) {
        for (char ch : s.toCharArray()) c.key("" + ch);
    }

    void until(String what, java.util.concurrent.Callable<Boolean> cond) throws Exception {
        for (int i = 0; i < 3 * 3600 * 10 / Math.max(1, f.warp) + 600; i++) {
            if (cond.call()) return;
            tick(0.1);
        }
        fail("lesson " + (ls.current + 1) + " step " + (ls.step + 1) + ": gave up waiting for " + what + "\n" + c.s.dump());
    }

    final java.util.Set<String> noHelp = new java.util.TreeSet<>();

    void checkHelp() {
        if (f.power != 2) return;
        c.render();
        java.util.Set<String> keys = new java.util.TreeSet<>(c.act.keySet());
        keys.addAll(c.sel.keySet());
        for (String k : keys) {
            Help.Card card = Help.lookup(c, k);
            if (card == null || card.full.equals("Line select key")) noHelp.add(CduBase.PAGE_NAME[c.page] + " " + k + " [" + c.tip.get(k) + "]");
        }
        if (Help.lookup(c, "SCREEN").full.equals("This page")) noHelp.add("page " + CduBase.PAGE_NAME[c.page]);
    }

    void run(String script) throws Exception {
        for (String w : script.trim().split("\\s+")) {
            checkHelp();
            if (w.startsWith("=")) {
                type(w.substring(1));
            } else if (w.startsWith("pick:")) {
                String t = w.substring(5).replace('_', ' ');
                c.render();
                Matcher m = null;
                boolean found = false;
                for (int pg = 0; pg < 8 && !found; pg++) {
                    if (pg > 0) c.key("NEXT");
                    c.render();
                    for (int r = 0; r < Screen.ROWS && !found; r++) {
                        m = Pattern.compile("(\\d+)\\s+" + Pattern.quote(t) + "(\\s|$)").matcher(c.s.row(r));
                        found = m.find();
                    }
                }
                assertTrue("lesson " + (ls.current + 1) + ": '" + t + "' is not on the screen\n" + c.s.dump(), found);
                type(m.group(1));
            } else if (w.startsWith("curon:")) {
                String t = w.substring(6).replace('_', ' ');
                int idx = -1;
                for (int i = 0; i < f.fpl.size(); i++) if (f.fpl.get(i).label().equals(t)) idx = i;
                assertTrue(t + " not in the flight plan", idx >= 0);
                for (int k = 0; k < 20 && c.sub != idx / 5; k++) c.key("NEXT");
                tick(0.3);
                c.key("L" + (idx % 5 + 1));
            } else if (w.startsWith("mark:")) {
                f.mark(w.substring(5));
            } else if (w.startsWith("page:")) {
                String t = w.substring(5).replace('_', ' ');
                c.render();
                for (int k = 0; k < 20 && !c.s.contains(t); k++) c.key("NEXT");
            } else if (w.startsWith("typerole:")) {
                int i = f.indexOfRole(w.substring(9));
                assertTrue("no approach leg with that role", i >= 0);
                type(f.fpl.get(i).label());
            } else if (w.equals("ap")) {
                f.apNav = !f.apNav;
                if (!f.apNav) f.selHdg = Geo.norm(Math.round((f.hdg - f.var) / 5) * 5);
            } else if (w.startsWith("bug+")) {
                f.selHdg = Geo.norm(f.selHdg + 10 * Integer.parseInt(w.substring(4)));
            } else if (w.startsWith("fly:")) {
                tick(Double.parseDouble(w.substring(4)));
            } else if (w.startsWith("warp:")) {
                f.warp = Integer.parseInt(w.substring(5));
            } else if (w.startsWith("alt:")) {
                f.selAlt = Integer.parseInt(w.substring(4));
            } else if (w.equals("altfaf")) {
                f.selAlt = f.fpl.get(f.indexOfRole("FAF")).alt;
            } else if (w.equals("to")) {
                f.takeoff();
            } else if (w.equals("step")) {
                final int s0 = ls.step;
                until("the step to complete", () -> ls.step > s0);
            } else if (w.equals("untilarm")) {
                until("ARM APPR", () -> f.canArmApproach());
                c.key("NAV");
            } else if (w.equals("untileoa")) {
                until("RW as TO waypoint", () -> f.toLeg() != null && "EOA".equals(f.toLeg().role));
            } else if (w.equals("untilmsg")) {
                until("a message", () -> f.msgNew);
            } else {
                c.key(w);
            }
            tick(0.3);
        }
    }

    @Test
    public void everyLessonHasASolution() {
        assertEquals(ls.all.size(), SOLUTIONS.length);
    }

    @Test
    public void everyLessonCanBeCompleted() throws Exception {
        for (int i = 0; i < ls.all.size(); i++) {
            ls.start(i);
            run(SOLUTIONS[i]);
            tick(1);
            assertTrue("lesson " + (i + 1) + " '" + ls.all.get(i).title + "' stopped at step " + (ls.step + 1) + " of "
                    + ls.all.get(i).steps.size() + ": " + (ls.finished() ? "" : ls.all.get(i).steps.get(ls.step).text) + "\n" + c.s.dump(), ls.finished());
            assertTrue(ls.done[i]);
        }
    }

    @Test
    public void everythingPressableExplainsItself() throws Exception {
        for (int i = 0; i < ls.all.size(); i++) {
            ls.start(i);
            run(SOLUTIONS[i]);
        }
        assertTrue("no press-and-hold help for: " + noHelp, noHelp.isEmpty());
        for (String k : new String[] {"DATA", "NAV", "VNAV", "DTO", "LIST", "PREV", "FUEL", "FPL", "PERF", "TUNE", "MENU", "NEXT", "BACK", "MSG", "ONOFF", "PM",
                "ENTER", "A", "7", "S_TO", "S_AP", "S_HL", "S_HR", "S_AD", "S_AU", "S_SPD", "S_PAUSE", "S_MAP"}) {
            assertTrue("no help for " + k, Help.lookup(c, k) != null);
        }
    }

    @Test
    public void lessonTextFitsAndStepsDoNotPassThemselves() {
        for (int i = 0; i < ls.all.size(); i++) {
            ls.start(i);
            tick(0.5);
            assertEquals("lesson " + (i + 1) + " advanced with no input", 0, ls.step);
            for (Lessons.Step s : ls.all.get(i).steps) assertTrue("step text too long: " + s.text, s.text.length() <= 330);
        }
    }
}
