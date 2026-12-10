package ar.com.alerolon.caminata;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Vigilante: mientras el registro está en marcha, el servicio renueva una alarma cada 30 segundos.
 * Si Android cierra la app, la alarma deja de renovarse, salta a los 90 segundos y avisa o reinicia el registro.
 */
final class Watchdog {
    private static final long ESPERA = 90_000;

    private Watchdog() {}

    private static PendingIntent pi(Context c) {
        return PendingIntent.getBroadcast(c, 3, new Intent(c, WatchdogReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void armar(Context c) {
        try {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            long t = System.currentTimeMillis() + ESPERA;
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c));
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c));
            }
        } catch (Throwable e) {
            Diag.log(c, "No pude armar el vigilante: " + e);
        }
    }

    static void cancelar(Context c) {
        try {
            c.getSystemService(AlarmManager.class).cancel(pi(c));
        } catch (Throwable ignorar) { }
    }
}
