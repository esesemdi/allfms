package io.github.esesemdi.allfms.core;

import io.github.esesemdi.allfms.core.Fms.Hold;
import io.github.esesemdi.allfms.core.Fms.Leg;
import io.github.esesemdi.allfms.core.Fms.Route;
import io.github.esesemdi.allfms.core.NavDb.Airway;
import io.github.esesemdi.allfms.core.NavDb.Wpt;

import java.util.ArrayList;
import java.util.List;

/** The control display unit: turns key presses into FMS actions and draws the pages. */
public final class Cdu extends CduPlan {
    int dtoTurn;
    Wpt pvWpt;
    double pvCrs = Double.NaN;

    public Cdu(Fms f) {
        super(f);
    }

    @Override
    String stackCur() {
        return peekCur();
    }

    @Override
    void opened(int p) {
        if (p == P_MSG) f.msgNew = false;
        if (p == P_FPL) routeCtx = false;
        if (p == P_ROUTE) routeCtx = true;
        if (p == P_LIST) listKind = 0;
        if (p == P_DTO) dtoTurn = 0;
        if (p == P_HOLD && f.hold == null) {
            Hold h = new Hold();
            Leg to = f.toLeg();
            if (to != null && to.type == Leg.WPT) {
                h.fix = to.wpt;
                h.inbMag = Math.round(Geo.norm((f.navValid ? f.dtk : Geo.brg(f.lat, f.lon, to.wpt.lat, to.wpt.lon)) - f.var));
            }
            f.hold = h;
        }
    }

    // ---- drawing ---------------------------------------------------------------------------------------------

    public void render() {
        s.clear();
        act.clear();
        sel.clear();
        tip.clear();
        implicit = null;
        if (f.power == 0) {
            page = P_OFF;
            return;
        }
        if (f.power == 1) {
            page = P_TEST;
            s.center(2, "UNIVERSAL", true, W);
            s.center(3, "flight management system", false, W);
            s.center(5, "UNS-1EW", true, G);
            s.center(7, "SELF TEST", true, G);
            s.center(8, "in progress", false, W);
            s.flash(7, 0, Screen.COLS);
            s.center(10, "scn 1000.0  trainer", false, W);
            return;
        }
        if (page == P_TEST || page == P_OFF) goTo(P_INIT);
        switch (page) {
            case P_INIT: rInit(); break;
            case P_DATA: rData(); break;
            case P_DATANAV: rDataNav(); break;
            case P_WPT: rWpt(); break;
            case P_REVIEW: rReview(); break;
            case P_REVLEGS: rRevLegs(); break;
            case P_AIRWAY: rAirway(); break;
            case P_PLT: rPlt(); break;
            case P_PLTWPT: rPltWpt(); break;
            case P_PLTWPTID: rPltWptId(); break;
            case P_PLTRTES: rPltRtes(); break;
            case P_COPYRTE: rCopyRte(); break;
            case P_DISK: rDisk(); break;
            case P_FPL:
            case P_ROUTE: rFpl(); break;
            case P_FPLMENU: rFplMenu(); break;
            case P_COMPR: rCompr(); break;
            case P_CLEAR: rClear(); break;
            case P_W2D: rW2D(); break;
            case P_WDEFN: rWDefn(); break;
            case P_DEPART: rDepart(); break;
            case P_ARRIVE: rArrive(); break;
            case P_LIST: rList(); break;
            case P_AWYTERM: rAwyTerm(); break;
            case P_DEFWPT: rDefWpt(); break;
            case P_NAV: rNav(); break;
            case P_MNVR: rMnvr(); break;
            case P_HOLD: rHold(); break;
            case P_DTO: rDto(); break;
            case P_VNAV: rVnav(); break;
            case P_FUEL: rFuel(); break;
            case P_PERF: rPerf(); break;
            case P_TUNE: rTune(); break;
            case P_MSG: rMsg(); break;
            case P_PWR: rPwr(); break;
            case P_PVOR: rPvor(); break;
            default: break;
        }
        drawNote();
    }

    String eta(int i) {
        return i >= f.toIdx && f.toIdx >= 0 && f.gs > 50 ? hhmm(f.clock + f.distAlong(i) / f.gs * 3600) : "--:--";
    }

    void rNav() {
        title("NAV", 3);
        Leg to = f.toLeg();
        if (to == null) {
            s.put(3, 1, "NO FLIGHT PLAN", true, A);
            s.put(5, 0, "enter one on the fpl page", false, W);
            RA(5, "MNVR", to(P_MNVR));
            return;
        }
        if (sub == 0) {
            s.put(1, 0, "fr", false, W);
            s.put(1, 3, f.fromName, true, G);
            s.put(3, 0, "to", false, W);
            s.put(3, 3, f.hold != null && f.hold.state == 2 ? f.hold.fix.id : to.label(), true, M);
            if (f.navValid) {
                String crs = to.type == Leg.HDG_ALT ? "hdg" + Geo.deg3(to.hdgMag) + DEG : mag(f.dtk) + "  " + nm(f.distTo) + "nm";
                s.put(2, 3, crs, false, W);
                if (to.type == Leg.WPT) s.put(3, 12, eta(f.toIdx), false, G);
            }
            if (f.toIdx + 1 < f.fpl.size()) {
                Leg nx = f.fpl.get(f.toIdx + 1);
                s.put(4, 3, legInfo(f.fpl, f.toIdx + 1), false, W);
                s.put(5, 0, "nx", false, W);
                s.put(5, 3, nx.label(), true, nx.type >= Leg.GAP ? A : G);
                if (nx.type == Leg.WPT) s.put(5, 12, eta(f.toIdx + 1), false, G);
            }
            s.putR(1, "xtk", false, W);
            s.putR(2, (f.xtk >= 0 ? "R" : "L") + fmt("%.2f", Math.abs(f.xtk)), true, G);
            s.putR(3, "wind", false, W);
            s.putR(4, fmt("%03.0fT/%02.0f", f.windDir, f.windSpd), true, G);
            if (f.hdgMode) {
                s.putR(6, (f.intercept ? "INTCPT ARMD" : "INTERCEPT" + RA), true, f.intercept ? A : W);
                act.put("R3", new Runnable() {
                    @Override
                    public void run() {
                        f.intercept = !f.intercept;
                        f.mark(f.intercept ? "INTERCEPT_ARMED" : "INTERCEPT_OFF");
                    }
                });
            } else {
                s.putR(5, "gs", false, W);
                s.putR(6, fmt("%.0f", f.gs), true, G);
            }
            String st = "";
            if (f.hold != null && f.hold.state == 2) st = f.hold.exit ? "HOLD EXIT ARMED" : "HOLDING";
            else if (f.hold != null && f.hold.state == 1) st = "HOLD ARMED " + f.hold.fix.id;
            else if (f.legExtended && !f.onGround) st = "LEG EXTENDED";
            else if (f.appr == 2) st = "APPR ACTIVE";
            else if (f.appr == 1) st = "APPR ARMED";
            else if (f.sxtk != 0) st = "SXTK " + (f.sxtk > 0 ? "R" : "L") + fmt("%.1f", Math.abs(f.sxtk));
            if (f.hdgMode) {
                LF(4, "CHDG", "cmd hdg", Geo.deg3(f.cmdHdgMag) + DEG, 4);
            } else if (f.hold != null && f.hold.state == 2 && !f.hold.exit) {
                s.put(7, 0, "holding at " + f.hold.fix.id, false, W);
                LA(4, "PROCEED", new Runnable() {
                    @Override
                    public void run() {
                        f.proceedHold();
                    }
                });
            } else if (!st.isEmpty()) {
                s.put(8, 1, st, true, A);
            }
            if (f.hdgMode && !st.isEmpty()) s.put(7, 9, st, false, A);
            if (f.canArmApproach()) {
                s.putR(8, "ARM APPR" + RA, true, W);
                act.put("R4", new Runnable() {
                    @Override
                    public void run() {
                        f.armApproach();
                    }
                });
            } else if (f.appr == 1) {
                s.putR(8, "ACT APPR" + RA, true, W);
                act.put("R4", new Runnable() {
                    @Override
                    public void run() {
                        f.activateApproach();
                    }
                });
            } else if (f.appr == 2) {
                s.putR(8, "MISSD APPR" + RA, true, W);
                act.put("R4", new Runnable() {
                    @Override
                    public void run() {
                        f.missedApproach();
                    }
                });
            }
            LA(5, f.hdgMode ? "CNCL HDG" : "HDG", new Runnable() {
                @Override
                public void run() {
                    f.setHdgMode(!f.hdgMode);
                    cur = f.hdgMode ? "CHDG" : null;
                }
            });
            RA(5, "MNVR", to(P_MNVR));
        } else if (sub == 1) {
            L(1, "to", " " + to.label(), M);
            R(1, "dist", nm(f.distTo) + "NM", G);
            L(2, "dtk/brg", " " + mag(f.dtk) + "/" + mag(f.brgTo), G);
            R(2, "ttg", f.gs > 50 ? dur(f.distTo / f.gs * 3600) : "--:--", G);
            L(3, "gs/tas", fmt(" %.0f/%.0f", f.gs, f.tas), G);
            R(3, "hdg/trk", mag(f.hdg) + "/" + mag(f.trk), G);
            L(4, "wind", fmt(" %03.0fT/%02.0f", f.windDir, f.windSpd), G);
            R(4, "alt/vs", fmt("%.0f/%+.0f", f.alt, f.vs), G);
            L(5, "dest dist", " " + nm(f.distToDest()) + "NM", G);
            R(5, "dest eta", eta(f.fpl.size() - 1), G);
        } else {
            s.put(1, 0, "fms1 pos", false, W);
            s.put(2, 1, Geo.lat(f.lat), true, G);
            s.put(3, 1, Geo.lon(f.lon), true, G);
            R(1, "anp/rnp", "0.05/" + (f.appr == 2 ? "0.30" : "2.00"), G);
            s.put(5, 0, "sensors used", false, W);
            s.put(6, 1, f.onGround ? "GPS" : "GPS DME-DME", true, G);
            s.put(7, 0, "nav mode", false, W);
            Wpt d = f.destination(), o = f.origin();
            boolean term = (d != null && Geo.dist(f.lat, f.lon, d.lat, d.lon) < 30) || (o != null && Geo.dist(f.lat, f.lon, o.lat, o.lon) < 30);
            s.put(8, 1, f.appr == 2 ? "APPROACH" : term ? "TERMINAL" : "ENROUTE", true, G);
            RA(5, "MNVR", to(P_MNVR));
        }
    }

    void rMnvr() {
        title("MANEUVER", 0);
        LA(1, "HOLDING DEFN", to(P_HOLD));
        LA(2, "PVOR", new Runnable() {
            @Override
            public void run() {
                Leg to = f.toLeg();
                pvWpt = to != null && to.type == Leg.WPT ? to.wpt : null;
                pvCrs = Double.NaN;
                push(P_PVOR);
            }
        });
        LF(3, "SXTK", "selected xtk", f.sxtk == 0 ? "-.-" : (f.sxtk > 0 ? "R" : "L") + fmt("%.1f", Math.abs(f.sxtk)), 5);
        if (f.sxtk != 0) {
            LA(4, "CNCL SXTK", new Runnable() {
                @Override
                public void run() {
                    f.sxtk = 0;
                    f.mark("SXTK_CNCL");
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void rPvor() {
        title("PVOR", 0);
        LF(1, "PWPT", "wpt", pvWpt == null ? "-----" : pvWpt.id, 5);
        RF(1, "PCRS", "desired trk", Double.isNaN(pvCrs) ? "---" + DEG : Geo.deg3(pvCrs) + DEG, 4);
        s.put(5, 0, "inbound course to the wpt", false, W);
        if (pvWpt != null && !Double.isNaN(pvCrs)) {
            LA(5, "ACCEPT", new Runnable() {
                @Override
                public void run() {
                    if (f.onGround) { note("NOT ON THE GROUND"); return; }
                    f.pvor(pvWpt, pvCrs);
                    goTo(P_NAV);
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void rHold() {
        final Hold h = f.hold;
        title("HOLDING", 1);
        if (h == null) return;
        LF(1, "HFIX", "fix", h.fix == null ? "-----" : h.fix.id, 5);
        RF(1, "HCRS", "inbd crs", Geo.deg3(h.inbMag) + DEG, 4);
        s.put(3, 0, "turn dir", false, W);
        s.put(4, 0, LA + (h.right ? "RIGHT" : "LEFT"), true, G);
        act.put("L2", new Runnable() {
            @Override
            public void run() {
                if (h.state == 2) { note("IN THE HOLD"); return; }
                h.right = !h.right;
                f.mark("HOLD_DIR");
            }
        });
        RF(2, "HTIME", "leg time", fmt("%.1f", h.legMin), 3);
        s.put(5, 0, "status", false, W);
        String[] ph = {"TURNING OUTBOUND", "OUTBOUND", "TURNING INBOUND", "INBOUND"};
        s.put(6, 1, h.state == 0 ? "NOT ARMED" : h.state == 1 ? "ARMED" : (h.exit ? "EXIT AT FIX" : ph[h.phase]), true, h.state == 0 ? G : A);
        if (h.fix != null) {
            String t = h.state == 0 ? "ARM HOLD" : h.state == 1 ? "DISARM HOLD" : (h.exit ? "CONTINUE HOLD" : "PROCEED");
            LA(5, t, new Runnable() {
                @Override
                public void run() {
                    if (h.state == 0) {
                        if (f.onGround) { note("NOT ON THE GROUND"); return; }
                        int i = -1;
                        for (int k = Math.max(0, f.toIdx); k < f.fpl.size(); k++) if (f.fpl.get(k).wpt == h.fix) i = k;
                        if (i < 0) f.directTo(h.fix, 0);
                        f.armHold();
                    } else if (h.state == 1) {
                        h.state = 0;
                        f.mark("HOLD_DISARMED");
                    } else if (h.exit) {
                        h.exit = false;
                        f.mark("HOLD_CONTINUE");
                    } else {
                        f.proceedHold();
                    }
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    List<Integer> dtoList() {
        List<Integer> l = new ArrayList<>();
        for (int i = Math.max(1, f.toIdx); i < f.fpl.size(); i++) if (f.fpl.get(i).type == Leg.WPT) l.add(i);
        return l;
    }

    void rDto() {
        List<Integer> l = dtoList();
        title("DTO", Math.max(1, (l.size() + 7) / 8));
        LF(1, "DTO", "direct", "-----", 5);
        implicit = "DTO";
        if (cur == null) s.invert(2, 1, 5);
        s.put(5, 0, "turn", false, W);
        s.put(6, 0, LA + "LEFT", true, dtoTurn < 0 ? A : W);
        s.put(8, 0, LA + "RIGHT", true, dtoTurn > 0 ? A : W);
        if (dtoTurn == 0) s.put(5, 5, "auto", false, G);
        act.put("L3", new Runnable() {
            @Override
            public void run() {
                dtoTurn = dtoTurn < 0 ? 0 : -1;
            }
        });
        act.put("L4", new Runnable() {
            @Override
            public void run() {
                dtoTurn = dtoTurn > 0 ? 0 : 1;
            }
        });
        s.put(1, 12, "fpl wpts", false, W);
        for (int k = 0; k < 8; k++) {
            int j = sub * 8 + k;
            if (j >= l.size()) break;
            int i = l.get(j);
            s.put(2 + k, 11, fmt("%2d", i + 1), false, W);
            s.put(2 + k, 14, f.fpl.get(i).label(), false, i == f.toIdx ? M : G);
        }
        RA(5, "RETURN", ret());
    }

    void rVnav() {
        title("VNAV", 1);
        LF(1, "VWPT", "to wpt", f.vnavLeg == null ? "-----" : f.vnavLeg.label(), 5);
        RF(1, "VALT", "tgt alt", f.vnavLeg == null ? "-----" : "" + f.vnavAlt, 5);
        LF(2, "VOFF", "offset nm", fmt("%.0f", f.vnavOffset), 4);
        R(2, "alt now", fmt("%.0f", f.alt), G);
        double[] v = f.vnav();
        if (v != null) {
            L(3, "top of descent", " " + (v[0] > 0 ? nm(v[0]) + "NM " + (f.gs > 50 ? dur(v[0] / f.gs * 3600) : "") : "PAST TOD"), v[0] > 0 ? G : A);
            L(4, "vs required", fmt(" %+.0f", v[1]), G);
            R(4, "path", "3.0" + DEG, G);
            LA(5, "CNCL VNAV", new Runnable() {
                @Override
                public void run() {
                    f.vnavLeg = null;
                    f.mark("VNAV_CNCL");
                }
            });
        } else {
            s.put(6, 1, "NO VNAV TARGET", true, G);
            s.put(7, 0, "select a waypoint at 1l", false, W);
        }
    }

    void rFuel() {
        title("FUEL", 3);
        double ff = f.fuelFlow();
        if (sub == 0) {
            LF(1, "FBOW", "basic wt", "" + f.bow, 6);
            RF(1, "FPAX", "pax x190", "" + f.pax, 3);
            LF(2, "FCARGO", "cargo", "" + f.cargo, 6);
            RF(2, "FFOB", "fuel onboard", fmt("%.0f", f.fuel), 6);
            L(3, "zfw", " " + (f.bow + f.pax * 190 + f.cargo), G);
            R(3, "gross wt", "" + f.grossWeight(), f.grossWeight() > 43000 ? A : G);
            s.put(9, 0, f.fuelConfirmed ? "" : "confirm fuel at 2r", false, A);
        } else if (sub == 1) {
            double d = f.distToDest(), spd = f.gs > 50 ? f.gs : 240;
            double req = d / spd * ff * (f.onGround ? 1180.0 / ff : 1);
            L(1, "flow pph", fmt(" %.0f", ff), G);
            R(1, "onboard", fmt("%.0f", f.fuel), G);
            L(2, "to dest nm", " " + nm(d), G);
            R(2, "ete", dur(d / spd * 3600), G);
            L(3, "fuel reqd", fmt(" %.0f", req), G);
            R(3, "at dest", fmt("%.0f", f.fuel - req), f.fuel - req < 800 ? A : G);
            L(4, "endurance", " " + dur(f.fuel / Math.max(ff, 1) * 3600), G);
            R(4, "range nm", fmt("%.0f", f.fuel / Math.max(ff, 1) * spd), G);
        } else {
            L(1, "eng 1 pph", fmt(" %.0f", ff / 2), G);
            R(1, "eng 2 pph", fmt("%.0f", ff / 2), G);
            L(2, "total pph", fmt(" %.0f", ff), G);
            R(2, "nm per lb", f.gs > 50 ? fmt("%.3f", f.gs / ff) : "-.---", G);
        }
    }

    void rPerf() {
        title("PERF", 1);
        double isa = 15 - 1.98 * f.alt / 1000;
        L(1, "tas", fmt(" %.0f", f.tas), G);
        R(1, "gs", fmt("%.0f", f.gs), G);
        L(2, "wind", fmt(" %03.0fT/%02.0f", f.windDir, f.windSpd), G);
        double hw = f.windSpd * Math.cos(Math.toRadians(f.windDir - f.trk));
        R(2, hw >= 0 ? "headwind" : "tailwind", fmt("%.0f", Math.abs(hw)), G);
        L(3, "sat", fmt(" %+.0fC", isa), G);
        R(3, "isa dev", "+0", G);
        L(4, "gross wt", " " + f.grossWeight(), G);
        R(4, "alt", fmt("%.0f", f.alt), G);
    }

    void rTune() {
        title("TUNE", 1);
        s.put(1, 0, "com 1", false, W);
        s.put(2, 0, LA + f.com1, true, G);
        act.put("L1", new Runnable() {
            @Override
            public void run() {
                String t = f.com1;
                f.com1 = f.com1Pre;
                f.com1Pre = t;
                f.mark("COM_SWAP");
            }
        });
        RF(1, "TCOMP", "presel", f.com1Pre, 7);
        s.put(3, 0, "nav 1", false, W);
        s.put(4, 0, LA + f.nav1, true, G);
        act.put("L2", new Runnable() {
            @Override
            public void run() {
                String t = f.nav1;
                f.nav1 = f.nav1Pre;
                f.nav1Pre = t;
                f.mark("NAV_SWAP");
            }
        });
        RF(2, "TNAVP", "presel", f.nav1Pre, 6);
        LF(3, "TADF", "adf", f.adf, 6);
        LF(4, "TATC", "atc", f.atc, 4);
    }

    void rMsg() {
        title("MESSAGE", 1);
        if (f.msgs.isEmpty()) s.put(3, 1, "NO MESSAGES", true, G);
        for (int i = 0; i < f.msgs.size() && i < 7; i++) s.put(2 + i, 0, f.msgs.get(i), true, A);
        if (!f.msgs.isEmpty()) {
            LA(5, "CLEAR", new Runnable() {
                @Override
                public void run() {
                    f.msgs.clear();
                }
            });
        }
        RA(5, "RETURN", ret());
    }

    void rPwr() {
        title("DISPLAY", 0);
        LA(1, "BRIGHT", new Runnable() {
            @Override
            public void run() {
                f.bright = Math.min(5, f.bright + 1);
                f.mark("BRIGHT");
            }
        });
        LA(2, "DIM", new Runnable() {
            @Override
            public void run() {
                f.bright = Math.max(1, f.bright - 1);
                f.mark("DIM");
            }
        });
        LA(3, "CANCEL", ret());
        LA(4, "DISPLAY", new Runnable() {
            @Override
            public void run() {
                note("VIDEO NOT INSTALLED");
            }
        });
        LA(5, confirm.equals("OFF") ? "CONFIRM OFF" : "OFF", new Runnable() {
            @Override
            public void run() {
                if (!confirm.equals("OFF")) {
                    confirm = "OFF";
                    return;
                }
                f.powerOff();
                page = P_OFF;
                clearStack();
            }
        });
        s.putR(2, "level " + f.bright, false, W);
    }

    // ---- keys ----------------------------------------------------------------------------------------------

    static boolean wptField(String id) {
        if (id == null) return false;
        if (id.length() > 1 && id.charAt(0) == 'W' && digits(id.substring(1))) return true;
        return id.equals("DTO") || id.equals("HFIX") || id.equals("PWPT") || id.equals("NAVID") || id.equals("DREF") || id.equals("DWPT2")
                || id.equals("AWREF") || id.equals("VWPT") || id.equals("INITID");
    }

    public void key(String k) {
        f.mark("KEY:" + k);
        if (f.power == 0) {
            if (k.equals("ONOFF")) {
                f.powerOn();
                page = P_TEST;
                clearStack();
            }
            return;
        }
        if (f.power == 1) return;
        render();
        if (k.length() == 1) {
            if ((cur != null || implicit != null) && buf.length() < 10) {
                buf += k;
                confirm = "";
            }
            render();
            return;
        }
        boolean needInit = !f.initialized;
        switch (k) {
            case "BACK":
                if (!buf.isEmpty()) buf = buf.substring(0, buf.length() - 1);
                else {
                    cur = null;
                    confirm = "";
                }
                break;
            case "PM":
                if (cur != null || implicit != null) buf = buf.startsWith("-") ? buf.substring(1) : "-" + buf;
                break;
            case "ENTER": {
                if (page == P_WPT && wsink != null) {
                    acceptWpt();
                    break;
                }
                String id = cur != null ? cur : implicit;
                if (id == null) break;
                String v = buf;
                buf = "";
                if (!commit(id, v)) {
                    note("INVALID ENTRY");
                    f.mark("INVALID");
                }
                break;
            }
            case "PREV":
            case "NEXT":
                sub = (sub + (k.equals("NEXT") ? 1 : subMax - 1)) % Math.max(1, subMax);
                if (cur != null && cur.length() > 1 && digits(cur.substring(1))) cur = null;
                buf = "";
                f.mark("PAGED");
                break;
            case "MSG":
                if (page != P_MSG) push(P_MSG);
                break;
            case "ONOFF":
                if (page != P_PWR) push(P_PWR);
                break;
            case "MENU":
                if (page == P_FPL || page == P_ROUTE) push(P_FPLMENU);
                else if (page == P_NAV) push(P_MNVR);
                break;
            case "LIST": {
                String id = cur != null ? cur : implicit;
                if (wptField(id)) {
                    cur = id;
                    push(P_LIST);
                } else {
                    note("SELECT A WPT FIELD");
                }
                break;
            }
            case "DATA": goTo(P_DATA); break;
            case "NAV": if (!needInit) goTo(P_NAV); break;
            case "VNAV": if (!needInit) goTo(P_VNAV); break;
            case "DTO": if (!needInit) goTo(P_DTO); break;
            case "FUEL": if (!needInit) goTo(P_FUEL); break;
            case "FPL":
                if (!needInit) {
                    goTo(P_FPL);
                    if (f.fpl.isEmpty()) cur = "W0";
                }
                break;
            case "PERF": if (!needInit) goTo(P_PERF); break;
            case "TUNE": if (!needInit) goTo(P_TUNE); break;
            default:
                if (k.length() == 2 && (k.charAt(0) == 'L' || k.charAt(0) == 'R')) {
                    Runnable r = act.get(k);
                    if (r != null) {
                        r.run();
                    } else {
                        String fid = sel.get(k);
                        if (fid != null) {
                            cur = fid;
                            buf = "";
                            confirm = "";
                        }
                    }
                }
                break;
        }
        if (needInit && !f.initialized && page != P_INIT && page != P_DATA && page != P_PWR && page != P_MSG
                && page != P_DATANAV && page != P_WPT && page != P_DISK && page != P_PLT && page != P_REVIEW
                && page != P_REVLEGS && page != P_AIRWAY && page != P_LIST) {
            // nothing else is available before the position is accepted
            if (page != P_OFF) goTo(P_INIT);
        }
        render();
    }

    @Override
    boolean commit(String id, String v) {
        if (id.length() > 1 && digits(id.substring(1))) {
            int i = Integer.parseInt(id.substring(1));
            if (id.charAt(0) == 'W') return cFplWpt(i, v);
            if (id.charAt(0) == 'A') return cAlt(i, v);
        }
        if (id.startsWith("D") && !id.equals("DTO") && !id.equals("DSEL")) return cDefine(id, v);
        switch (id) {
            case "INITID": {
                Wpt a = f.db.first(v, f.lat, f.lon);
                if (a == null || !f.onGround) return false;
                if (a.kind == NavDb.APT) f.reposition(a);
                else {
                    f.lat = a.lat;
                    f.lon = a.lon;
                }
                cur = null;
                f.mark("INIT_POS:" + a.id);
                return true;
            }
            case "NAVID":
                if (v.isEmpty()) return true;
                cur = null;
                enterWpt(v, null);
                f.mark("NAVID:" + v);
                return true;
            case "RV": return cReview(v);
            case "DSEL": return cDepart(v);
            case "ASEL": return cArrive(v);
            case "LSEL": return cList(v);
            case "TSEL": return cAwyTerm(v);
            case "AWREF": {
                List<Wpt> c = f.db.find(v, f.lat, f.lon);
                if (c.isEmpty()) return false;
                wc = c;
                wsink = new WptSink() {
                    @Override
                    public void got(Wpt w) {
                        awRef = w;
                        cur = "AWSEL";
                    }
                };
                push(P_WPT);
                return true;
            }
            case "AWSEL": {
                if (awRef == null || !digits(v)) return false;
                List<Airway> l = f.db.airwaysAt(awRef.id);
                int n = Integer.parseInt(v);
                if (n < 1 || n > l.size()) return false;
                awSel = l.get(n - 1);
                sub = 0;
                cur = null;
                f.mark("AIRWAY_REVIEW:" + awSel.id);
                return true;
            }
            case "PWID": {
                Wpt p = null;
                if (digits(v)) {
                    int n = Integer.parseInt(v);
                    if (n >= 1 && n <= f.db.pilot.size()) p = f.db.pilot.get(n - 1);
                } else {
                    for (Wpt w : f.db.pilot) if (w.id.equals(v)) p = w;
                }
                if (p != null) {
                    pltShown = p;
                    push(P_PLTWPTID);
                    return true;
                }
                if (v.isEmpty() || digits(v) || v.length() > 5 || !f.db.find(v, f.lat, f.lon).isEmpty()) return false;
                startDefine(v, null, null);
                return true;
            }
            case "RSEL": {
                if (!digits(v)) return false;
                int n = Integer.parseInt(v);
                if (n < 1 || n > f.routes.size()) return false;
                editRoute = f.routes.get(n - 1);
                push(P_ROUTE);
                f.mark("ROUTE_OPEN");
                return true;
            }
            case "CSEL": {
                if (!digits(v)) return false;
                int n = Integer.parseInt(v);
                if (n < 1 || n > f.routes.size()) return false;
                Route r = f.routes.get(n - 1);
                f.deleteFpl();
                f.fpl.addAll(Fms.copyLegs(r.legs, false));
                f.fplChanged(null);
                f.mark("COPY_RTE");
                goTo(P_FPL);
                return true;
            }
            case "CHDG": {
                double h = num(v);
                if (Double.isNaN(h) || h < 0 || h > 360) return false;
                f.cmdHdgMag = Geo.norm(h);
                cur = null;
                f.mark("CMD_HDG");
                return true;
            }
            case "SXTK": {
                String t = v;
                int sign = 1;
                if (t.startsWith("L") || t.startsWith("-")) {
                    sign = -1;
                    t = t.substring(1);
                } else if (t.startsWith("R")) {
                    t = t.substring(1);
                }
                double d = num(t);
                if (Double.isNaN(d) || d < 0 || d > 99) return false;
                f.sxtk = sign * d;
                cur = null;
                f.mark(d == 0 ? "SXTK_CNCL" : "SXTK");
                return true;
            }
            case "HFIX": {
                if (f.hold == null || f.hold.state != 0) return false;
                if (v.isEmpty()) return true;
                enterWpt(v, new WptSink() {
                    @Override
                    public void got(Wpt w) {
                        f.hold.fix = w;
                        cur = "HCRS";
                        f.mark("HOLD_FIX:" + w.id);
                    }
                });
                return true;
            }
            case "PWPT": {
                if (v.isEmpty()) return true;
                enterWpt(v, new WptSink() {
                    @Override
                    public void got(Wpt w) {
                        pvWpt = w;
                        cur = "PCRS";
                    }
                });
                return true;
            }
            case "PCRS": {
                double h = num(v);
                if (Double.isNaN(h) || h < 0 || h > 360) return false;
                pvCrs = Geo.norm(h);
                cur = null;
                return true;
            }
            case "HCRS": {
                double h = num(v);
                if (f.hold == null || f.hold.state == 2 || Double.isNaN(h) || h < 0 || h > 360) return false;
                f.hold.inbMag = Geo.norm(h);
                cur = null;
                f.mark("HOLD_CRS");
                return true;
            }
            case "HTIME": {
                double t = dec(v, 1);
                if (f.hold == null || Double.isNaN(t) || t < 0.5 || t > 5) return false;
                f.hold.legMin = t;
                cur = null;
                f.mark("HOLD_TIME");
                return true;
            }
            case "DTO": {
                if (v.isEmpty()) return true;
                if (f.onGround) {
                    note("NOT ON THE GROUND");
                    return true;
                }
                if (digits(v)) {
                    int n = Integer.parseInt(v);
                    if (n < 1 || n > f.fpl.size() || f.fpl.get(n - 1).type != Leg.WPT) return false;
                    f.directTo(f.fpl.get(n - 1).wpt, dtoTurn);
                    goTo(P_NAV);
                    return true;
                }
                int i = f.indexOfWpt(v);
                if (i >= 0) {
                    f.directTo(f.fpl.get(i).wpt, dtoTurn);
                    goTo(P_NAV);
                    return true;
                }
                cur = "DTO";
                enterWpt(v, new WptSink() {
                    @Override
                    public void got(Wpt w) {
                        f.directTo(w, dtoTurn);
                        goTo(P_NAV);
                    }
                });
                return true;
            }
            case "VWPT": {
                int i = digits(v) ? Integer.parseInt(v) - 1 : f.indexOfWpt(v);
                if (i < Math.max(1, f.toIdx) || i >= f.fpl.size() || f.fpl.get(i).type != Leg.WPT) return false;
                f.vnavLeg = f.fpl.get(i);
                f.vnavAlt = f.vnavLeg.alt > 0 ? f.vnavLeg.alt : 3000;
                cur = "VALT";
                f.mark("VNAV_WPT");
                return true;
            }
            case "VALT": {
                int a = parseAlt(v);
                if (a <= 0 || f.vnavLeg == null) return false;
                f.vnavAlt = a;
                cur = null;
                f.mark("VNAV_ALT");
                return true;
            }
            case "VOFF": {
                double d = num(v);
                if (Double.isNaN(d) || Math.abs(d) > 99) return false;
                f.vnavOffset = d;
                cur = null;
                return true;
            }
            case "FBOW":
            case "FPAX":
            case "FCARGO":
            case "FFOB": {
                if (!digits(v)) return false;
                int n = Integer.parseInt(v);
                if (id.equals("FBOW")) f.bow = n;
                else if (id.equals("FPAX")) {
                    if (n > 56) return false;
                    f.pax = n;
                } else if (id.equals("FCARGO")) f.cargo = n;
                else {
                    if (n > 5700) return false;
                    f.fuel = n;
                    f.fuelConfirmed = true;
                }
                cur = null;
                f.mark("FUEL_ENTRY:" + id);
                return true;
            }
            case "TCOMP": {
                double d = dec(v, 3);
                if (Double.isNaN(d) || d < 118 || d >= 137) return false;
                f.com1Pre = fmt("%.3f", d);
                cur = null;
                f.mark("COM_PRESEL");
                return true;
            }
            case "TNAVP": {
                double d = dec(v, 3);
                if (Double.isNaN(d)) {
                    Wpt w = f.db.first(v, f.lat, f.lon);
                    if (w == null || w.kind != NavDb.VOR) return false;
                    d = w.freqKhz / 1000.0;
                }
                if (d < 108 || d >= 118) return false;
                f.nav1Pre = fmt("%.2f", d);
                cur = null;
                f.mark("NAV_PRESEL");
                return true;
            }
            case "TADF": {
                double d = num(v);
                if (Double.isNaN(d) || d < 190 || d > 1800) return false;
                f.adf = fmt("%06.1f", d);
                cur = null;
                f.mark("ADF_SET");
                return true;
            }
            case "TATC": {
                if (v.length() != 4 || !digits(v) || v.indexOf('8') >= 0 || v.indexOf('9') >= 0) return false;
                f.atc = v;
                cur = null;
                f.mark("ATC_SET");
                return true;
            }
            default:
                return false;
        }
    }
}
