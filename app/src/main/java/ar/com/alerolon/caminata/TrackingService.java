package ar.com.alerolon.caminata;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.ArrayList;

/**
 * Servicio en primer plano: sigue registrando el recorrido con la pantalla apagada
 * y mientras suena la música. Todo corre en el hilo principal.
 */
public class TrackingService extends Service implements LocationListener {
    static final String A_START = "ar.com.alerolon.caminata.START";
    static final String A_RESTORE = "ar.com.alerolon.caminata.RESTORE";
    static final String A_PAUSE = "ar.com.alerolon.caminata.PAUSE";
    static final String A_RESUME = "ar.com.alerolon.caminata.RESUME";
    static final String A_STOP = "ar.com.alerolon.caminata.STOP";
    static final String X_GUARDAR = "guardar";

    static TrackingService inst;
    static long lastSavedId = 0;

    // estado de la caminata
    boolean active = false, corriendo = false;
    long ini, acum, seg;
    double d;
    int av;
    final ArrayList<double[]> pts = new ArrayList<>();
    boolean brk = true;

    // estado del GPS
    long lastFix = 0;
    double lastAcc = 99, lastPtRt = 0;
    boolean lostNotified = false, reinicioAuto = false, sinSenalLog = false;
    int okN, rejAcc, rejNear, rejJump, fixes;

    private LocationManager lm;
    private PowerManager.WakeLock wl;
    private long lastNotifMs, lastSaveMs, lastLogMs, lastAlarmMs;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            h.postDelayed(this, 1000);
        }
    };

    static boolean activo() { return inst != null && inst.active; }

    /** Se llama cuando cambia el intervalo de avisos, para no disparar uno de golpe. */
    static void cfgCambio(Context c) {
        TrackingService s = inst;
        if (s != null && s.active) {
            int iv = Cfg.intervalo(c);
            s.av = iv > 0 ? (int) (s.elapsed() / (iv * 60000L)) : 0;
        }
    }

    long elapsed() {
        return acum + (corriendo ? SystemClock.elapsedRealtime() - seg : 0);
    }

    /* ---------- ciclo de vida ---------- */

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        inst = this;
        Notifier.canales(this);
        String a = in == null ? A_RESTORE : in.getAction();
        if (a == null) a = A_START;
        if (in != null && in.getBooleanExtra("alarma", false)) {
            Diag.log(this, "El vigilante pidió reiniciar el registro");
        }
        if (in == null) {
            reinicioAuto = true;
            Diag.log(this, "ATENCIÓN: el sistema reinició el registro por su cuenta (la app estaba cerrada)");
        } else {
            reinicioAuto = false;
        }
        try {
            switch (a) {
                case A_START:
                    if (!active) comenzar(false);
                    else if (!corriendo) reanudar();
                    break;
                case A_RESTORE:
                    if (!active) comenzar(true);
                    break;
                case A_PAUSE:
                    pausar();
                    break;
                case A_RESUME:
                    reanudar();
                    break;
                case A_STOP:
                    terminar(in == null || in.getBooleanExtra(X_GUARDAR, true));
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            Diag.log(this, "ERROR al procesar la orden " + a + ": " + App.recortar(App.trazaDe(t), 1500));
        }
        return START_STICKY;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Diag.log(this, "Servicio creado");
    }

    private void comenzar(boolean restaurar) {
        if (!enPrimerPlano()) { Store.setEnCurso(this, false); Watchdog.cancelar(this); stopSelf(); return; }
        pts.clear();
        if (restaurar) {
            Store.Actual a = Store.cargarActual(this);
            if (a == null) {
                Diag.log(this, "Reinicio automático sin avance guardado: me detengo");
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                return;
            }
            ini = a.ini; acum = a.acum; d = a.d; av = a.av;
            pts.addAll(a.pts);
            Diag.log(this, "Retomo una caminata guardada: " + Util.fDur(acum) + ", " + (int) d + " m, "
                    + pts.size() + " puntos");
        } else {
            ini = System.currentTimeMillis();
            acum = 0; d = 0; av = 0;
            okN = rejAcc = rejNear = rejJump = fixes = 0;
            Diag.log(this, "Empieza la caminata (aviso cada " + Cfg.intervalo(this) + " min)");
        }
        active = true;
        corriendo = false;
        reanudar();
    }

    private boolean enPrimerPlano() {
        try {
            Notification n = construirNotif();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Notifier.ID_SERV, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(Notifier.ID_SERV, n);
            }
            return true;
        } catch (Exception e) {
            Diag.log(this, "No pude pasar a primer plano: " + e);
            Notifier.aviso(this, "Se interrumpió el registro",
                    "Abrí Mi Caminata y tocá Retomar para seguir con tu caminata.",
                    "Atención. Se interrumpió el registro de la caminata.");
            return false;
        }
    }

    private void reanudar() {
        if (!active || corriendo) return;
        corriendo = true;
        seg = SystemClock.elapsedRealtime();
        brk = true;
        lastFix = 0;
        lostNotified = false;
        sinSenalLog = false;
        fixes = 0;
        lastLogMs = seg;
        adquirirWl();
        pedirGps();
        Store.setEnCurso(this, true);
        Watchdog.armar(this);
        lastAlarmMs = seg;
        h.removeCallbacks(ticker);
        h.postDelayed(ticker, 1000);
        actualizarNotif();
        Diag.log(this, "Registro activo · " + proveedores()
                + (reinicioAuto ? " · INICIO AUTOMÁTICO del sistema (sin la app a la vista)" : " · iniciado desde la app"));
    }

    private String memoria() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return "RAM libre " + (mi.availMem / 1048576) + " MB" + (mi.lowMemory ? " (¡MUY BAJA!)" : "");
        } catch (Throwable t) {
            return "";
        }
    }

    private String proveedores() {
        try {
            LocationManager m = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            StringBuilder sb = new StringBuilder("ubicación del celular "
                    + (Build.VERSION.SDK_INT >= 28 ? (m.isLocationEnabled() ? "sí" : "NO") : "?") + ", proveedores:");
            for (String p : m.getAllProviders()) {
                sb.append(' ').append(p).append('=').append(m.isProviderEnabled(p) ? "on" : "off");
            }
            return sb.toString();
        } catch (Throwable e) {
            return "proveedores: error " + e;
        }
    }

    private void pausar() {
        if (!active || !corriendo) return;
        acum = elapsed();
        corriendo = false;
        Store.setEnCurso(this, false);
        Watchdog.cancelar(this);
        detenerGps();
        liberarWl();
        h.removeCallbacks(ticker);
        guardarActual();
        actualizarNotif();
        Diag.log(this, "En pausa a los " + Util.fDur(acum));
    }

    private void terminar(boolean guardar) {
        Store.setEnCurso(this, false);
        Watchdog.cancelar(this);
        if (!active) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return; }
        long dur = elapsed();
        detenerGps();
        liberarWl();
        h.removeCallbacks(ticker);
        if (guardar) {
            Store.Walk w = new Store.Walk();
            w.id = System.currentTimeMillis();
            w.f = ini;
            w.dur = dur;
            w.d = (int) Math.round(d);
            w.av = av;
            w.p = Util.simplificar(pts, 3);
            Store.agregar(this, w);
            lastSavedId = w.id;
        }
        Store.borrarActual(this);
        Diag.log(this, "Termina la caminata: " + Util.fDur(dur) + ", " + (int) d + " m, "
                + (guardar ? "guardada" : "descartada"));
        active = false;
        corriendo = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Diag.log(this, "Se cerró la ventana de la app; el registro sigue en segundo plano");
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        if (active) {
            guardarActual();
            Diag.log(this, "ATENCIÓN: el sistema detuvo el servicio con la caminata en curso");
        }
        detenerGps();
        liberarWl();
        h.removeCallbacksAndMessages(null);
        if (inst == this) inst = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /* ---------- GPS ---------- */

    private boolean gpsPrendido() {
        try {
            LocationManager m = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            return m != null && m.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    private void pedirGps() {
        try {
            lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper());
        } catch (SecurityException e) {
            Diag.log(this, "Sin permiso de ubicación: " + e.getMessage());
        } catch (Exception e) {
            Diag.log(this, "No pude pedir el GPS: " + e);
        }
    }

    private void detenerGps() {
        try {
            if (lm != null) lm.removeUpdates(this);
        } catch (Exception ignorar) { }
    }

    @Override
    public void onLocationChanged(Location l) {
        try {
            procesarUbicacion(l);
        } catch (Throwable t) {
            Diag.log(this, "ERROR al procesar una ubicación: " + App.recortar(App.trazaDe(t), 1200));
        }
    }

    private void procesarUbicacion(Location l) {
        long ahora = SystemClock.elapsedRealtime();
        if (fixes == 0) {
            Diag.log(this, "Primera señal GPS a los " + (ahora - seg) / 1000 + " s de empezar (precisión "
                    + (int) l.getAccuracy() + " m)");
        } else if (sinSenalLog) {
            Diag.log(this, "Señal GPS recuperada tras " + (ahora - lastFix) / 1000 + " s sin señal");
        }
        sinSenalLog = false;
        lastFix = ahora;
        lastAcc = l.getAccuracy();
        lostNotified = false;
        fixes++;
        if (!corriendo) return;
        if (l.getAccuracy() > 35) { rejAcc++; return; }

        double lat = Math.round(l.getLatitude() * 1e5) / 1e5;
        double lon = Math.round(l.getLongitude() * 1e5) / 1e5;
        double rt = l.getElapsedRealtimeNanos() / 1e9;
        double[] pt = {lat, lon, l.getTime() / 1000.0, 0};

        if (pts.isEmpty()) {
            pts.add(pt);
            lastPtRt = rt;
            brk = false;
            okN++;
        } else if (brk) {
            pt[3] = 1;
            pts.add(pt);
            lastPtRt = rt;
            brk = false;
            okN++;
        } else {
            double[] last = pts.get(pts.size() - 1);
            double dd = Util.dist(last[0], last[1], lat, lon);
            double dt = Math.max(1, rt - lastPtRt);
            if (dd < 5) {
                rejNear++;
            } else if (dt < 30 && dd / dt > 8) {
                rejJump++;
            } else {
                d += dd;
                pts.add(pt);
                lastPtRt = rt;
                okN++;
            }
        }
    }

    @Override public void onProviderEnabled(String p) {
        Diag.log(this, "GPS prendido");
    }

    @Override public void onProviderDisabled(String p) {
        Diag.log(this, "GPS APAGADO en el celular");
    }

    @Override @SuppressWarnings("deprecation")
    public void onStatusChanged(String p, int s, Bundle e) { }

    int gpsEstado() {
        if (!active) return 0;
        if (!corriendo) return 4;
        if (!gpsPrendido()) return 5;
        long now = SystemClock.elapsedRealtime();
        if (lastFix == 0) return now - seg > 90000 ? 3 : 1;
        return now - lastFix > 60000 ? 3 : 2;
    }

    String gpsTexto() {
        switch (gpsEstado()) {
            case 1: return "Buscando señal GPS…";
            case 2: return "GPS conectado · señal " + (lastAcc <= 15 ? "buena" : lastAcc <= 30 ? "regular" : "débil");
            case 3: return "Sin señal de GPS";
            case 4: return "En pausa";
            case 5: return "El GPS del celular está apagado";
            default: return "GPS apagado";
        }
    }

    /* ---------- reloj, avisos y guardado ---------- */

    private void tick() {
        try {
            tickInterno();
        } catch (Throwable t) {
            Diag.log(this, "ERROR en el reloj interno: " + App.recortar(App.trazaDe(t), 1500));
        }
    }

    private void tickInterno() {
        if (!corriendo) return;
        long now = SystemClock.elapsedRealtime();
        if (!sinSenalLog && lastFix > 0 && now - lastFix > 60000) {
            sinSenalLog = true;
            Diag.log(this, "Se perdió la señal GPS (última hace " + (now - lastFix) / 1000 + " s)");
        }
        if (reinicioAuto && lastFix == 0 && now - seg > 45000) {
            reinicioAuto = false;
            Notifier.aviso(this, "El registro se interrumpió",
                    "Android reinició el registro y el GPS no responde. Abrí Mi Caminata y tocá Retomar.",
                    "Atención. El registro se interrumpió. Abrí la aplicación para retomar.");
        }
        int iv = Cfg.intervalo(this);
        if (iv > 0) {
            int n = (int) (elapsed() / (iv * 60000L));
            if (n > av) {
                av = n;
                dispararAviso();
            }
        }
        long ref = lastFix > 0 ? lastFix : seg;
        if (!lostNotified && now - ref > 120000) {
            lostNotified = true;
            Diag.log(this, "Más de 2 minutos sin señal de GPS");
            Notifier.aviso(this, "Sin señal de GPS",
                    "Hace más de 2 minutos que no recibo tu ubicación. Si estás bajo techo o el GPS está apagado, el registro se corta.",
                    "Atención. Perdí la señal del GPS.");
        }
        if (now - lastAlarmMs >= 30000) {
            lastAlarmMs = now;
            Watchdog.armar(this);
        }
        if (now - lastNotifMs >= 10000) actualizarNotif();
        if (now - lastSaveMs >= 15000) guardarActual();
        if (now - lastLogMs >= 60000) {
            lastLogMs = now;
            Diag.log(this, "Registro OK · " + Util.fT(elapsed()) + " · " + (int) d + " m · puntos=" + pts.size()
                    + " · último GPS hace " + (lastFix == 0 ? "-" : String.valueOf((now - lastFix) / 1000)) + " s"
                    + " (precisión " + (int) lastAcc + " m) · " + memoria() + " · recibidos=" + fixes
                    + " · descartados: imprecisos=" + rejAcc + " muy cerca=" + rejNear + " saltos=" + rejJump);
        }
    }

    private void dispararAviso() {
        long e = elapsed();
        int min = (int) Math.round(e / 60000.0);
        String km = Util.fKm(d, 1);
        boolean ok = lastFix > 0 && SystemClock.elapsedRealtime() - lastFix < 60000;
        Diag.log(this, "Aviso de los " + min + " min (" + (ok ? "GPS ok" : "SIN GPS") + ")");
        if (ok) {
            Notifier.aviso(this, "Seguís conectada",
                    "Van " + min + " minutos y " + km + " km. El GPS funciona bien.",
                    "Seguís conectada. Van " + min + " minutos y " + km + " kilómetros.");
        } else {
            Notifier.aviso(this, "Atención: sin señal de GPS",
                    "Van " + min + " minutos, pero hace rato que no recibo tu ubicación.",
                    "Atención. Van " + min + " minutos, pero perdí la señal del GPS.");
        }
    }

    private void guardarActual() {
        if (!active) return;
        lastSaveMs = SystemClock.elapsedRealtime();
        Store.guardarActual(this, ini, elapsed(), d, av, pts);
    }

    /* ---------- notificación fija ---------- */

    private Notification construirNotif() {
        boolean cor = active && corriendo;
        Notification.Builder b = new Notification.Builder(this, Notifier.CH_SERV)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(active ? (cor ? "Caminando" : "Caminata en pausa") : "Mi Caminata")
                .setContentText(active ? Util.fKm(d, 2) + " km · " + gpsTexto() : "Iniciando…")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(Notifier.abrirApp(this));
        if (cor) {
            b.setUsesChronometer(true).setShowWhen(true)
                    .setWhen(System.currentTimeMillis() - elapsed());
        } else {
            b.setShowWhen(false);
        }
        if (active) {
            Intent i = new Intent(this, TrackingService.class).setAction(cor ? A_PAUSE : A_RESUME);
            PendingIntent pi = PendingIntent.getService(this, cor ? 1 : 2, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat), cor ? "Pausar" : "Seguir", pi).build());
        }
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    private void actualizarNotif() {
        lastNotifMs = SystemClock.elapsedRealtime();
        try {
            getSystemService(NotificationManager.class).notify(Notifier.ID_SERV, construirNotif());
        } catch (Exception ignorar) { }
    }

    /* ---------- que el celular no duerma el procesador ---------- */

    private void adquirirWl() {
        try {
            if (wl == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "micaminata:registro");
                wl.setReferenceCounted(false);
            }
            if (!wl.isHeld()) wl.acquire(6 * 60 * 60 * 1000L);
        } catch (Exception e) {
            Diag.log(this, "No pude mantener el procesador despierto: " + e);
        }
    }

    private void liberarWl() {
        try {
            if (wl != null && wl.isHeld()) wl.release();
        } catch (Exception ignorar) { }
    }
}
