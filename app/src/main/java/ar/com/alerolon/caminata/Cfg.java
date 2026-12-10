package ar.com.alerolon.caminata;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes de la app. */
final class Cfg {
    private Cfg() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static int intervalo(Context c) { return sp(c).getInt("intervalo", 15); }
    static boolean vibra(Context c) { return sp(c).getBoolean("vibra", true); }
    static boolean voz(Context c) { return sp(c).getBoolean("voz", true); }
    static boolean notif(Context c) { return sp(c).getBoolean("notif", true); }

    static String playlist(Context c) { return sp(c).getString("playlist", ""); }
    static void setPlaylist(Context c, String v) { sp(c).edit().putString("playlist", v).apply(); }

    static void setIntervalo(Context c, int v) { sp(c).edit().putInt("intervalo", v).apply(); }
    static void setVibra(Context c, boolean v) { sp(c).edit().putBoolean("vibra", v).apply(); }
    static void setVoz(Context c, boolean v) { sp(c).edit().putBoolean("voz", v).apply(); }
    static void setNotif(Context c, boolean v) { sp(c).edit().putBoolean("notif", v).apply(); }
}
