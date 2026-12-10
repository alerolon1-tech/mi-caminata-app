package ar.com.alerolon.caminata;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Salta cuando el servicio dejó de renovar la alarma: el registro se cortó. */
public class WatchdogReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        try {
            if (!Store.enCurso(c)) return;
            if (TrackingService.activo()) {
                Watchdog.armar(c);
                return;
            }
            Diag.log(c, "Vigilante: el registro dejó de responder (Android cerró la app). Intento reiniciarlo");
            try {
                c.startForegroundService(new Intent(c, TrackingService.class)
                        .setAction(TrackingService.A_RESTORE).putExtra("alarma", true));
                Diag.log(c, "Vigilante: reinicio pedido");
            } catch (Throwable t) {
                Diag.log(c, "Vigilante: Android no me deja reiniciarlo en segundo plano ("
                        + t.getClass().getSimpleName() + "). Te aviso para que lo retomes");
                Store.setEnCurso(c, false);
                Notifier.aviso(c, "Se interrumpió el registro",
                        "Abrí Mi Caminata y tocá Retomar para seguir con tu caminata.",
                        "Atención. Se interrumpió el registro de la caminata.");
            }
        } catch (Throwable t) {
            Diag.log(c, "Vigilante: error " + t);
        }
    }
}
