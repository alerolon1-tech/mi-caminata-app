package ar.com.alerolon.caminata;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Notificaciones, vibración y voz de los avisos. */
final class Notifier {
    static final String CH_SERV = "servicio", CH_AVISO = "avisos";
    static final int ID_SERV = 1, ID_AVISO = 2;
    private static final long[] PATRON = {0, 350, 150, 350, 150, 350};

    private Notifier() {}

    static void canales(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CH_SERV) == null) {
            NotificationChannel ch = new NotificationChannel(CH_SERV, "Caminata en curso",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Indica que la caminata se está registrando");
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_AVISO) == null) {
            NotificationChannel ch = new NotificationChannel(CH_AVISO, "Avisos de la caminata",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Te avisa cada tanto que el registro sigue activo");
            ch.setSound(null, null);
            ch.enableVibration(false); // la vibración la manejamos aparte
            nm.createNotificationChannel(ch);
        }
    }

    static PendingIntent abrirApp(Context c) {
        Intent i = new Intent(c, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Muestra el aviso según los ajustes: notificación, vibración y/o voz. */
    static void aviso(Context c, String titulo, String cuerpo, String voz) {
        try {
            canales(c);
            if (Cfg.notif(c)) {
                Notification n = new Notification.Builder(c, CH_AVISO)
                        .setSmallIcon(R.drawable.ic_stat)
                        .setContentTitle(titulo)
                        .setContentText(cuerpo)
                        .setStyle(new Notification.BigTextStyle().bigText(cuerpo))
                        .setAutoCancel(true)
                        .setContentIntent(abrirApp(c))
                        .build();
                c.getSystemService(NotificationManager.class).notify(ID_AVISO, n);
            }
        } catch (Exception e) {
            Diag.log(c, "No pude mostrar la notificación: " + e);
        }
        if (Cfg.vibra(c)) vibrar(c);
        if (Cfg.voz(c)) Voz.decir(c, voz);
    }

    @SuppressWarnings("deprecation")
    static void vibrar(Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                AudioAttributes a = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                v.vibrate(VibrationEffect.createWaveform(PATRON, -1), a);
            }
        } catch (Exception e) {
            Diag.log(c, "No pude vibrar: " + e);
        }
    }
}
