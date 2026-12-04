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
            "DATA L1 R5 NEXT NEXT NEXT PREV PREV PREV",
            "DATA L1 R1 =YWG ENTER R5 R1 =CYWX BACK =G ENTER",
            "NAV FPL FUEL PERF TUNE VNAV DTO MSG",
            "ONOFF L2 L2 L1 L1 L3 ONOFF L5 L5 ONOFF fly:5 L5",
            "DATA L1 R1 =BR ENTER NEXT R5 R1 =CYQT ENTER",
            "DATA L1 L4 =CYQT ENTER pick:07 ENTER R5",
            "DATA L1 L3 =CYQT ENTER pick:RNV_25 ENTER =1 ENTER L5 NEXT",
            "DATA L1 L5 =YWG ENTER ENTER pick:V919 ENTER R5 R5",
            "FPL L2 =CYBR ENTER L5 BACK",
            "L2 =YPG ENTER L5 L2 R1 R1 L2 =YPG ENTER L5 =YBR ENTER L5 L2 =4 ENTER",
            "L2 LIST R1 pick:YPG ENTER L5",
            "L2 =YWG ENTER L5 LIST R2 pick:V919 ENTER pick:YBR ENTER =CYBR ENTER L5",
            "L2 =WG30 ENTER L1 =YWG ENTER L5 =270 ENTER =30 ENTER L5 L3 =PRAC1 ENTER R2 =N4950 ENTER =W09830 ENTER L5 DATA L2 R3",
            "MENU L2 R5 L3 R5 R1",
            "MENU L4 pick:18 ENTER =1 ENTER pick:YPG ENTER R5",
            "MENU R4 pick:26 ENTER =1 ENTER =1 ENTER pick:RNV_26 ENTER =1 ENTER R5 curon:*NO_LINK* R1 R1",
            "MENU R3 L5 L5 L4 pick:CYWG_CYBR ENTER DATA L2 R4",
            "L3 LIST R3 L3 R1 R1 L2 R4 R4",
            "FUEL R1 =30 ENTER L2 =800 ENTER R2 =4500 ENTER NEXT",
            "NAV to NEXT NEXT PREV PREV warp:16 step",
            "DTO pick:YBR ENTER DTO =YDN ENTER L5 DTO pick:YBR ENTER",
            "L5 =300 ENTER warp:8 step L4 =230 ENTER R3 step",
            "R5 L3 =R5 ENTER NAV warp:8 step R5 L4",
            "R5 L1 R1 =270 ENTER L2 L5 warp:8 step L5 step",
            "VNAV L1 =YBR ENTER =6000 ENTER L2 =10 ENTER alt:6000 warp:8 step",
            "TUNE R1 =1215 ENTER L1 R2 =YBR ENTER L4 =4521 ENTER",
            "FPL NEXT NAV warp:16 untilarm R4 alt:3000 step step",
            "R4 R4 warp:4 step untileoa R4 step",
            "warp:4 untilmsg MSG R5 step DTO pick:YBR ENTER",
            "ONOFF fly:5 L5 =YWG ENTER L5 LIST R2 pick:V931 ENTER pick:YDN ENTER =CYDN ENTER L5 MENU R4 R4 =1 ENTER =1 ENTER R5 "
                    + "FUEL R1 =20 ENTER R2 =5000 ENTER to DTO pick:VLR ENTER NAV R5 L1 L1 =GIBUL ENTER L5 =310 ENTER L5 warp:8 step L5 step "
                    + "untilarm R4 altfaf step",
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

    void run(String script) throws Exception {
        for (String w : script.trim().split("\\s+")) {
            if (w.startsWith("=")) {
                type(w.substring(1));
            } else if (w.startsWith("pick:")) {
                String t = w.substring(5).replace('_', ' ');
                c.render();
                Matcher m = null;
                boolean found = false;
                for (int r = 0; r < Screen.ROWS && !found; r++) {
                    m = Pattern.compile("(\\d+)\\s+" + Pattern.quote(t) + "(\\s|$)").matcher(c.s.row(r));
                    found = m.find();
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
    public void lessonTextFitsAndStepsDoNotPassThemselves() {
        for (int i = 0; i < ls.all.size(); i++) {
            ls.start(i);
            tick(0.5);
            assertEquals("lesson " + (i + 1) + " advanced with no input", 0, ls.step);
            for (Lessons.Step s : ls.all.get(i).steps) assertTrue("step text too long: " + s.text, s.text.length() <= 330);
        }
    }
}
