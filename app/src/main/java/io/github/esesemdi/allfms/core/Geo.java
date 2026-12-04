package io.github.esesemdi.allfms.core;

import java.util.Locale;

/** Great-circle maths in nautical miles and degrees. */
public final class Geo {
    public static final double R_NM = 3440.065;

    private Geo() {}

    public static double dist(double lat1, double lon1, double lat2, double lon2) {
        double a1 = Math.toRadians(lat1), a2 = Math.toRadians(lat2);
        double dla = a2 - a1, dlo = Math.toRadians(lon2 - lon1);
        double h = Math.sin(dla / 2) * Math.sin(dla / 2) + Math.cos(a1) * Math.cos(a2) * Math.sin(dlo / 2) * Math.sin(dlo / 2);
        return 2 * R_NM * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** True bearing from point 1 to point 2, 0..360. */
    public static double brg(double lat1, double lon1, double lat2, double lon2) {
        double a1 = Math.toRadians(lat1), a2 = Math.toRadians(lat2), dlo = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dlo) * Math.cos(a2);
        double x = Math.cos(a1) * Math.sin(a2) - Math.sin(a1) * Math.cos(a2) * Math.cos(dlo);
        return norm(Math.toDegrees(Math.atan2(y, x)));
    }

    /** Point at a true bearing and distance; returns {lat, lon}. */
    public static double[] dest(double lat, double lon, double brgTrue, double distNm) {
        double a1 = Math.toRadians(lat), l1 = Math.toRadians(lon), b = Math.toRadians(brgTrue), d = distNm / R_NM;
        double a2 = Math.asin(Math.sin(a1) * Math.cos(d) + Math.cos(a1) * Math.sin(d) * Math.cos(b));
        double l2 = l1 + Math.atan2(Math.sin(b) * Math.sin(d) * Math.cos(a1), Math.cos(d) - Math.sin(a1) * Math.sin(a2));
        return new double[] {Math.toDegrees(a2), (Math.toDegrees(l2) + 540) % 360 - 180};
    }

    /** Signed cross-track distance of P from the track A to B: positive when P is right of track. */
    public static double xtk(double latA, double lonA, double latB, double lonB, double latP, double lonP) {
        double d13 = dist(latA, lonA, latP, lonP) / R_NM;
        double t13 = Math.toRadians(brg(latA, lonA, latP, lonP)), t12 = Math.toRadians(brg(latA, lonA, latB, lonB));
        return Math.asin(Math.sin(d13) * Math.sin(t13 - t12)) * R_NM;
    }

    /** Distance flown along the track A to B up to the point abeam P (negative before A). */
    public static double along(double latA, double lonA, double latB, double lonB, double latP, double lonP) {
        double d13 = dist(latA, lonA, latP, lonP);
        double diff = Math.toRadians(brg(latA, lonA, latP, lonP) - brg(latA, lonA, latB, lonB));
        return d13 * Math.cos(diff);
    }

    /** Where the radial from A crosses the radial from B (true bearings); null when they do not meet. */
    public static double[] intersect(double lat1, double lon1, double b13, double lat2, double lon2, double b23) {
        double p1 = Math.toRadians(lat1), l1 = Math.toRadians(lon1), p2 = Math.toRadians(lat2), l2 = Math.toRadians(lon2);
        double t13 = Math.toRadians(b13), t23 = Math.toRadians(b23);
        double dp = p2 - p1, dl = l2 - l1;
        double d12 = 2 * Math.asin(Math.sqrt(Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)));
        if (d12 < 1e-9) return null;
        double ta = Math.acos(clamp((Math.sin(p2) - Math.sin(p1) * Math.cos(d12)) / (Math.sin(d12) * Math.cos(p1)), -1, 1));
        double tb = Math.acos(clamp((Math.sin(p1) - Math.sin(p2) * Math.cos(d12)) / (Math.sin(d12) * Math.cos(p2)), -1, 1));
        double t12 = Math.sin(dl) > 0 ? ta : 2 * Math.PI - ta;
        double t21 = Math.sin(dl) > 0 ? 2 * Math.PI - tb : tb;
        double a1 = t13 - t12, a2 = t21 - t23;
        if (Math.sin(a1) == 0 && Math.sin(a2) == 0) return null;
        if (Math.sin(a1) * Math.sin(a2) < 0) return null;
        double a3 = Math.acos(clamp(-Math.cos(a1) * Math.cos(a2) + Math.sin(a1) * Math.sin(a2) * Math.cos(d12), -1, 1));
        double d13 = Math.atan2(Math.sin(d12) * Math.sin(a1) * Math.sin(a2), Math.cos(a2) + Math.cos(a1) * Math.cos(a3));
        double p3 = Math.asin(clamp(Math.sin(p1) * Math.cos(d13) + Math.cos(p1) * Math.sin(d13) * Math.cos(t13), -1, 1));
        double l3 = l1 + Math.atan2(Math.sin(t13) * Math.sin(d13) * Math.cos(p1), Math.cos(d13) - Math.sin(p1) * Math.sin(p3));
        return new double[] {Math.toDegrees(p3), (Math.toDegrees(l3) + 540) % 360 - 180};
    }

    public static double norm(double deg) {
        double d = deg % 360;
        return d < 0 ? d + 360 : d;
    }

    /** Smallest signed difference a - b, in -180..180. */
    public static double diff(double a, double b) {
        return (a - b + 540) % 360 - 180;
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** "N 49 54.60" */
    public static String lat(double lat) {
        double a = Math.abs(lat);
        int d = (int) a;
        double m = (a - d) * 60;
        if (m >= 59.995) { d++; m = 0; }
        return String.format(Locale.US, "%s %02d %05.2f", lat >= 0 ? "N" : "S", d, m);
    }

    /** "W097 14.39" */
    public static String lon(double lon) {
        double a = Math.abs(lon);
        int d = (int) a;
        double m = (a - d) * 60;
        if (m >= 59.995) { d++; m = 0; }
        return String.format(Locale.US, "%s%03d %05.2f", lon >= 0 ? "E" : "W", d, m);
    }

    /** Three-digit course, 360 for north. */
    public static String deg3(double deg) {
        int d = (int) Math.round(norm(deg));
        if (d == 0) d = 360;
        return String.format(Locale.US, "%03d", d);
    }
}
