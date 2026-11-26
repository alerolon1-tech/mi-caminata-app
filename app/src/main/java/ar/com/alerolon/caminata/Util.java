package ar.com.alerolon.caminata;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Funciones de cálculo y formato. Los puntos son double[]{lat, lng, segundos, corte}. */
final class Util {
    static final double RAD = Math.PI / 180, R = 6371000;
    static final Locale AR = Locale.forLanguageTag("es-AR");

    private Util() {}

    static double dist(double la1, double lo1, double la2, double lo2) {
        double x = (la2 - la1) * RAD, y = (lo2 - lo1) * RAD;
        double s = Math.sin(x / 2) * Math.sin(x / 2)
                + Math.cos(la1 * RAD) * Math.cos(la2 * RAD) * Math.sin(y / 2) * Math.sin(y / 2);
        return 2 * R * Math.asin(Math.sqrt(s));
    }

    static String p2(long n) { return n < 10 ? "0" + n : String.valueOf(n); }

    static String fT(long ms) {
        long s = ms / 1000, h = s / 3600, m = s % 3600 / 60, x = s % 60;
        return h > 0 ? h + ":" + p2(m) + ":" + p2(x) : p2(m) + ":" + p2(x);
    }

    static String fDur(long ms) {
        long s = Math.round(ms / 1000.0), h = s / 3600, m = s % 3600 / 60;
        return h > 0 ? h + " h " + p2(m) + " min" : m + " min " + p2(s % 60) + " s";
    }

    static String fKm(double metros, int dec) {
        return String.format(AR, "%." + dec + "f", metros / 1000.0);
    }

    static String fRit(long ms, double metros) {
        if (metros < 100) return "--:--";
        long s = Math.round(ms / 1000.0 / (metros / 1000.0));
        return (s / 60) + ":" + p2(s % 60);
    }

    static String fVel(long ms, double metros) {
        if (ms <= 0) return "0,0";
        return String.format(AR, "%.1f", (metros / 1000.0) / (ms / 3600000.0));
    }

    static String fFecha(long ms) {
        String t = new SimpleDateFormat("EEEE d 'de' MMMM", AR).format(new Date(ms));
        return t.substring(0, 1).toUpperCase(AR) + t.substring(1);
    }

    static String fHora(long ms) {
        return new SimpleDateFormat("HH:mm", AR).format(new Date(ms));
    }

    static long inicioSemana() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // lunes = 0
        c.add(Calendar.DAY_OF_MONTH, -dow);
        return c.getTimeInMillis();
    }

    /** Reduce la cantidad de puntos sin cambiar la forma del recorrido (tolerancia en metros). */
    static List<double[]> simplificar(List<double[]> pts, double tol) {
        List<double[]> out = new ArrayList<>();
        List<double[]> seg = new ArrayList<>();
        for (double[] p : pts) {
            if (p[3] == 1 && !seg.isEmpty()) {
                out.addAll(rdp(seg, tol));
                seg = new ArrayList<>();
            }
            seg.add(p);
        }
        if (!seg.isEmpty()) out.addAll(rdp(seg, tol));
        return out;
    }

    private static List<double[]> rdp(List<double[]> g, double tol) {
        int n = g.size();
        if (n < 3) return g;
        double kx = Math.cos(g.get(0)[0] * RAD) * 111320, ky = 110540;
        boolean[] keep = new boolean[n];
        keep[0] = true;
        keep[n - 1] = true;
        ArrayList<int[]> st = new ArrayList<>();
        st.add(new int[]{0, n - 1});
        while (!st.isEmpty()) {
            int[] r = st.remove(st.size() - 1);
            int a = r[0], b = r[1], ix = -1;
            double mx = 0;
            double ax = g.get(a)[1] * kx, ay = g.get(a)[0] * ky;
            double dx = g.get(b)[1] * kx - ax, dy = g.get(b)[0] * ky - ay;
            double len = dx * dx + dy * dy;
            for (int i = a + 1; i < b; i++) {
                double px = g.get(i)[1] * kx, py = g.get(i)[0] * ky;
                double t = len > 0 ? ((px - ax) * dx + (py - ay) * dy) / len : 0;
                t = Math.max(0, Math.min(1, t));
                double d = Math.hypot(ax + t * dx - px, ay + t * dy - py);
                if (d > mx) { mx = d; ix = i; }
            }
            if (mx > tol && ix > 0) {
                keep[ix] = true;
                st.add(new int[]{a, ix});
                st.add(new int[]{ix, b});
            }
        }
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (keep[i]) out.add(g.get(i));
        return out;
    }

    private static String ll(double[] p) {
        return String.format(Locale.US, "%.5f,%.5f", p[0], p[1]);
    }

    /** Enlace de Google Maps con el recorrido (aproximado: usa hasta 8 puntos intermedios). */
    static String urlMaps(List<double[]> p) {
        int n = p.size();
        if (n < 2) return null;
        String o = ll(p.get(0)), dst = ll(p.get(n - 1));
        StringBuilder sb = new StringBuilder("https://www.google.com/maps/dir/?api=1&travelmode=walking&origin=")
                .append(o).append("&destination=").append(dst);
        int k = Math.min(8, n - 2);
        LinkedHashSet<String> mid = new LinkedHashSet<>();
        for (int i = 1; i <= k; i++) {
            int j = (int) Math.round(i * (n - 1.0) / (k + 1));
            if (j > 0 && j < n - 1) {
                String s = ll(p.get(j));
                if (!s.equals(o) && !s.equals(dst)) mid.add(s);
            }
        }
        if (!mid.isEmpty()) {
            sb.append("&waypoints=");
            boolean primero = true;
            for (String s : mid) {
                if (!primero) sb.append("%7C");
                sb.append(s);
                primero = false;
            }
        }
        return sb.toString();
    }
}
