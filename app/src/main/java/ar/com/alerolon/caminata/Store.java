package ar.com.alerolon.caminata;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Guardado en el celular: historial de caminatas y la caminata en curso (por si el sistema cierra la app). */
final class Store {
    private static final String HIST = "historial.json", ACTUAL = "actual.json";

    private Store() {}

    static final class Walk {
        long id, f, dur;   // id, inicio (ms), duración (ms)
        int d, av;         // metros, avisos dados
        List<double[]> p = new ArrayList<>();
    }

    static final class Actual {
        long ini, acum;
        double d;
        int av;
        List<double[]> pts = new ArrayList<>();
    }

    /* ---------- historial ---------- */

    static synchronized List<Walk> cargar(Context c) {
        List<Walk> out = new ArrayList<>();
        String s = leer(c, HIST);
        if (s == null) return out;
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Walk w = new Walk();
                w.id = o.getLong("id");
                w.f = o.getLong("f");
                w.dur = o.getLong("dur");
                w.d = o.getInt("d");
                w.av = o.optInt("av");
                w.p = puntos(o.getJSONArray("p"));
                out.add(w);
            }
        } catch (Exception e) {
            Diag.log(c, "Historial ilegible, lo guardo aparte: " + e);
            new File(c.getFilesDir(), HIST).renameTo(new File(c.getFilesDir(), "historial.dañado"));
        }
        return out;
    }

    static synchronized void guardar(Context c, List<Walk> lista) {
        try {
            JSONArray a = new JSONArray();
            for (Walk w : lista) {
                JSONObject o = new JSONObject();
                o.put("id", w.id);
                o.put("f", w.f);
                o.put("dur", w.dur);
                o.put("d", w.d);
                o.put("av", w.av);
                o.put("p", puntosJson(w.p));
                a.put(o);
            }
            escribir(c, HIST, a.toString());
        } catch (Exception e) {
            Diag.log(c, "No pude guardar el historial: " + e);
        }
    }

    static synchronized void agregar(Context c, Walk w) {
        List<Walk> l = cargar(c);
        l.add(0, w);
        guardar(c, l);
    }

    /* ---------- caminata en curso ---------- */

    static synchronized void guardarActual(Context c, long ini, long acum, double d, int av, List<double[]> pts) {
        try {
            JSONObject o = new JSONObject();
            o.put("ini", ini);
            o.put("acum", acum);
            o.put("d", d);
            o.put("av", av);
            o.put("pts", puntosJson(pts));
            escribir(c, ACTUAL, o.toString());
        } catch (Exception e) {
            Diag.log(c, "No pude guardar el avance: " + e);
        }
    }

    static synchronized Actual cargarActual(Context c) {
        String s = leer(c, ACTUAL);
        if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s);
            Actual a = new Actual();
            a.ini = o.getLong("ini");
            a.acum = o.getLong("acum");
            a.d = o.getDouble("d");
            a.av = o.optInt("av");
            a.pts = puntos(o.getJSONArray("pts"));
            return a;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean hayActual(Context c) {
        return new File(c.getFilesDir(), ACTUAL).exists();
    }

    static synchronized void borrarActual(Context c) {
        new File(c.getFilesDir(), ACTUAL).delete();
        setEnCurso(c, false);
    }

    /** Marca si hay una caminata registrándose (lo consulta el vigilante cuando la app está cerrada). */
    static void setEnCurso(Context c, boolean v) {
        c.getSharedPreferences("estado", Context.MODE_PRIVATE).edit().putBoolean("en_curso", v).apply();
    }

    static boolean enCurso(Context c) {
        return c.getSharedPreferences("estado", Context.MODE_PRIVATE).getBoolean("en_curso", false);
    }

    /** Convierte la caminata sin terminar en una caminata guardada. Devuelve su id, o 0 si no había. */
    static synchronized long cerrarActual(Context c) {
        Actual a = cargarActual(c);
        if (a == null) { borrarActual(c); return 0; }
        Walk w = new Walk();
        w.id = System.currentTimeMillis();
        w.f = a.ini;
        w.dur = a.acum;
        w.d = (int) Math.round(a.d);
        w.av = a.av;
        w.p = Util.simplificar(a.pts, 3);
        agregar(c, w);
        borrarActual(c);
        return w.id;
    }

    /* ---------- utilidades ---------- */

    private static List<double[]> puntos(JSONArray a) throws Exception {
        List<double[]> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONArray q = a.getJSONArray(i);
            l.add(new double[]{q.getDouble(0), q.getDouble(1), q.getDouble(2), q.optDouble(3, 0)});
        }
        return l;
    }

    private static JSONArray puntosJson(List<double[]> pts) throws Exception {
        JSONArray a = new JSONArray();
        for (double[] p : pts) {
            a.put(new JSONArray().put(p[0]).put(p[1]).put((long) p[2]).put((int) p[3]));
        }
        return a;
    }

    private static String leer(Context c, String nombre) {
        File f = new File(c.getFilesDir(), nombre);
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return new String(b, 0, n, "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private static void escribir(Context c, String nombre, String contenido) throws Exception {
        File tmp = new File(c.getFilesDir(), nombre + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp, false)) {
            o.write(contenido.getBytes("UTF-8"));
            o.getFD().sync();
        }
        File dst = new File(c.getFilesDir(), nombre);
        if (!tmp.renameTo(dst)) {
            dst.delete();
            if (!tmp.renameTo(dst)) throw new java.io.IOException("no pude renombrar " + nombre);
        }
    }
}
