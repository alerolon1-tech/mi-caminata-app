package ar.com.alerolon.caminata;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Se ejecuta cada vez que arranca el proceso de la app: deja anotado por qué se cerró la vez anterior. */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        instalarRegistroDeErrores(this);
        Diag.log(this, "— Arranca el proceso de la app (v1.3, pid " + android.os.Process.myPid() + ")");
        registrarCierresAnteriores(this);
    }

    /** Si algo se rompe, queda anotado el error completo antes de que la app se cierre. */
    static void instalarRegistroDeErrores(final Context c) {
        final Thread.UncaughtExceptionHandler anterior = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                Diag.log(c, "ERROR GRAVE en " + t.getName() + ": " + recortar(trazaDe(e), 1800));
            } catch (Throwable ignorar) { }
            if (anterior != null) anterior.uncaughtException(t, e);
        });
    }

    static String trazaDe(Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    static String recortar(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    /** Android guarda los motivos por los que cerró la app; los copiamos al diagnóstico. */
    static void registrarCierresAnteriores(Context c) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            List<ApplicationExitInfo> l = am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 8);
            SharedPreferences sp = c.getSharedPreferences("salidas", Context.MODE_PRIVATE);
            long visto = sp.getLong("visto", 0), max = visto;
            SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US);
            for (int i = l.size() - 1; i >= 0; i--) {
                ApplicationExitInfo e = l.get(i);
                long t = e.getTimestamp();
                if (t <= visto) continue;
                if (t > max) max = t;
                Diag.log(c, "Android cerró la app (" + f.format(new Date(t)) + "): " + motivo(e.getReason())
                        + " · detalle: " + e.getDescription() + " · importancia " + e.getImportance());
            }
            sp.edit().putLong("visto", max).apply();
        } catch (Exception ex) {
            Diag.log(c, "No pude leer los cierres anteriores: " + ex);
        }
    }

    private static String motivo(int r) {
        if (r == ApplicationExitInfo.REASON_CRASH) return "ERROR de la app (crash)";
        if (r == ApplicationExitInfo.REASON_CRASH_NATIVE) return "ERROR nativo (crash)";
        if (r == ApplicationExitInfo.REASON_ANR) return "app trabada (ANR)";
        if (r == ApplicationExitInfo.REASON_LOW_MEMORY) return "poca memoria del celular";
        if (r == ApplicationExitInfo.REASON_USER_REQUESTED) return "cerrada desde Ajustes o con 'Forzar detención'";
        if (r == ApplicationExitInfo.REASON_USER_STOPPED) return "detenida por el usuario";
        if (r == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE) return "uso excesivo de recursos";
        if (r == ApplicationExitInfo.REASON_PERMISSION_CHANGE) return "cambio de permisos";
        if (r == ApplicationExitInfo.REASON_SIGNALED) return "el sistema la cortó (señal)";
        if (r == ApplicationExitInfo.REASON_EXIT_SELF) return "se cerró sola";
        if (r == ApplicationExitInfo.REASON_DEPENDENCY_DIED) return "murió un servicio del que depende";
        if (r == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE) return "falló al iniciar";
        if (r == ApplicationExitInfo.REASON_OTHER) return "otro motivo";
        if (r == ApplicationExitInfo.REASON_UNKNOWN) return "motivo desconocido";
        return "código " + r;
    }
}
