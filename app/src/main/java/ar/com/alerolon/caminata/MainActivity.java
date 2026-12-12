package ar.com.alerolon.caminata;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    // Paleta: naranja quemado (principal), naranja profundo (barras y títulos), crema (fondo), naranja y amarillo (acentos)
    static final int PET = 0xFFC84B0B, PET2 = 0xFFA63A08, ARENA = 0xFFFFF4D6, NAR = 0xFFF26B1D,
            CIR = 0xFFA63A08, INK = 0xFF4A2616, INK2 = 0xFF5E4B40, BLANCO = 0xFFFFFFFF;
    static final int TAB_TXT = 0xFFFFF4D6, TAB_ON = 0xFFFFC107;
    static final int[] VALORES = {5, 10, 15, 20, 30, 0};
    static final String[] ETIQUETAS = {"5 minutos", "10 minutos", "15 minutos", "20 minutos", "30 minutos", "No avisar"};

    private FrameLayout contenido;
    private ScrollView vCaminar, vHist, vDet, vAj;
    private final TextView[] tabs = new TextView[3];

    // caminar
    private TextView tvGps, tvReloj, tvKm, tvRit, tvMapas, tvRecTxt;
    private RouteView rv;
    private Button bEmpezar, bPausa, bSeguir, bTerminar;
    private LinearLayout cardRec, cardBat, guia;
    // historial / detalle
    private TextView tvSem, detTitulo;
    private LinearLayout listaHist, detStats;
    private RouteView rv2;
    private Button detMaps;
    private long detId = 0;
    private String detUrl;
    // ajustes
    private Spinner spInt;
    private CheckBox cbVib, cbVoz, cbNot;
    private EditText etPlaylist;
    private boolean cargandoAjustes = false;

    private String vista = "caminar";
    private boolean estabaActiva = false;
    private int ultimoN = -1, ultimoEstado = -1;
    // GPS "previo": busca señal mientras la pantalla Caminar está abierta, antes de empezar
    private LocationManager lmPrevio;
    private LocationListener escuchaPrevia;
    private long previoMs = 0, previoInicioMs = 0;
    private float previoAcc = -1;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refrescar();
            h.postDelayed(this, 1000);
        }
    };

    /* ================= ayudas de interfaz ================= */

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable caja(int color, int radioDp, int trazo) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radioDp));
        if (trazo != 0) g.setStroke(dp(2), trazo);
        return g;
    }

    private TextView tv(String t, int sp, int color, boolean negrita) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (negrita) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private Button btn(String t, int fondo, int color, int trazo, View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(t);
        b.setTextSize(18);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(color);
        b.setBackground(caja(fondo, 16, trazo));
        b.setMinHeight(dp(58));
        b.setMinimumHeight(dp(58));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout columna() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout tarjeta() {
        LinearLayout l = columna();
        l.setBackground(caja(BLANCO, 16, 0));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    private void agregar(LinearLayout padre, View v, int arribaDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(arribaDp);
        padre.addView(v, p);
    }

    private ScrollView scroll(LinearLayout contenidoInterno) {
        ScrollView sv = new ScrollView(this);
        contenidoInterno.setPadding(dp(16), dp(14), dp(16), dp(16));
        sv.addView(contenidoInterno, new ScrollView.LayoutParams(-1, -2));
        return sv;
    }

    private void aviso(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    private void abrirUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            aviso("No encontré una app para abrir el enlace.");
        }
    }

    /* ================= armado de pantallas ================= */

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(PET2);
        getWindow().setNavigationBarColor(PET2);

        LinearLayout raiz = columna();
        raiz.setBackgroundColor(ARENA);
        contenido = new FrameLayout(this);
        raiz.addView(contenido, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(PET2);
        String[] nombres = {"Caminar", "Historial", "Ajustes"};
        final String[] destinos = {"caminar", "historial", "ajustes"};
        for (int i = 0; i < 3; i++) {
            final String destino = destinos[i];
            TextView t = tv(nombres[i], 16, TAB_TXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(16), 0, dp(16));
            t.setOnClickListener(v -> ir(destino));
            tabs[i] = t;
            nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        raiz.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(raiz);

        vCaminar = armarCaminar();
        vHist = armarHistorial();
        vDet = armarDetalle();
        vAj = armarAjustes();
        for (View v : new View[]{vCaminar, vHist, vDet, vAj}) {
            contenido.addView(v, new FrameLayout.LayoutParams(-1, -1));
        }
        ir("caminar");
        if (b == null && !TrackingService.activo()) mostrarBienvenida();
    }

    /** Pantalla de bienvenida de un par de segundos; no se muestra si hay una caminata en marcha. */
    private void mostrarBienvenida() {
        final android.view.ViewGroup cont = findViewById(android.R.id.content);
        final SplashView sv = new SplashView(this);
        cont.addView(sv, new android.view.ViewGroup.LayoutParams(-1, -1));
        h.postDelayed(() -> sv.animate().alpha(0f).setDuration(300)
                .withEndAction(() -> cont.removeView(sv)).start(), 1700);
    }

    private ScrollView armarCaminar() {
        LinearLayout c = columna();
        c.addView(tv("Mi caminata", 22, PET2, true));

        // caminata sin terminar
        cardRec = tarjeta();
        cardRec.addView(tv("Tenés una caminata sin terminar", 17, PET2, true));
        tvRecTxt = tv("", 16, INK, false);
        cardRec.addView(tvRecTxt);
        LinearLayout filaRec = new LinearLayout(this);
        Button r1 = btn("Retomar", PET, BLANCO, 0, v -> retomar());
        Button r2 = btn("Guardarla así", BLANCO, PET2, PET, v -> guardarSinTerminar());
        filaRec.addView(r1, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, -2, 1f);
        p2.leftMargin = dp(10);
        filaRec.addView(r2, p2);
        agregar(cardRec, filaRec, 10);
        TextView desc = tv("Descartarla", 16, PET, false);
        desc.setPaintFlags(desc.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        desc.setPadding(0, dp(10), 0, dp(4));
        desc.setOnClickListener(v -> { Store.borrarActual(this); refrescar(); });
        cardRec.addView(desc);
        agregar(c, cardRec, 12);

        tvGps = tv("GPS apagado", 16, INK, true);
        tvGps.setPadding(dp(14), dp(10), dp(14), dp(10));
        tvGps.setOnClickListener(v -> tocarEstadoGps());
        agregar(c, tvGps, 12);

        tvReloj = tv("00:00", 60, PET2, true);
        tvReloj.setGravity(Gravity.CENTER);
        agregar(c, tvReloj, 8);

        LinearLayout datos = new LinearLayout(this);
        tvKm = tv("0,00", 28, PET, true);
        tvRit = tv("--:--", 28, PET, true);
        datos.addView(caja2(tvKm, "kilómetros"), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pd = new LinearLayout.LayoutParams(0, -2, 1f);
        pd.leftMargin = dp(10);
        datos.addView(caja2(tvRit, "minutos por km"), pd);
        agregar(c, datos, 6);

        rv = new RouteView(this);
        LinearLayout.LayoutParams prv = new LinearLayout.LayoutParams(-1, dp(210));
        prv.topMargin = dp(12);
        c.addView(rv, prv);

        LinearLayout botones = new LinearLayout(this);
        bEmpezar = btn("Empezar a caminar", PET, BLANCO, 0, v -> empezar());
        bPausa = btn("Pausar", BLANCO, PET2, PET, v -> enviar(TrackingService.A_PAUSE));
        bSeguir = btn("Seguir", PET, BLANCO, 0, v -> enviar(TrackingService.A_RESUME));
        bTerminar = btn("Terminar", CIR, BLANCO, 0, v -> confirmarTerminar());
        botones.addView(bEmpezar, new LinearLayout.LayoutParams(0, -2, 1f));
        botones.addView(bPausa, new LinearLayout.LayoutParams(0, -2, 1f));
        botones.addView(bSeguir, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pt = new LinearLayout.LayoutParams(0, -2, 1f);
        pt.leftMargin = dp(10);
        botones.addView(bTerminar, pt);
        agregar(c, botones, 14);
        agregar(c, btn("Abrir mi playlist", BLANCO, PET2, PET, v -> abrirPlaylist()), 10);

        tvMapas = tv("Ver dónde estoy en Google Maps", 16, PET, false);
        tvMapas.setPaintFlags(tvMapas.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        tvMapas.setPadding(0, dp(12), 0, dp(8));
        tvMapas.setOnClickListener(v -> {
            TrackingService s = TrackingService.inst;
            if (s != null && !s.pts.isEmpty()) {
                double[] l = s.pts.get(s.pts.size() - 1);
                abrirUrl("https://www.google.com/maps/search/?api=1&query=" + l[0] + "," + l[1]);
            }
        });
        agregar(c, tvMapas, 4);

        cardBat = tarjeta();
        cardBat.addView(tv("Un paso importante", 17, PET2, true));
        cardBat.addView(tv("Para que Android no corte el registro con la pantalla apagada, permití que Mi Caminata funcione sin restricciones de batería.", 15, INK, false));
        agregar(cardBat, btn("Permitir sin restricciones", PET, BLANCO, 0, v -> pedirBateria()), 10);
        agregar(c, cardBat, 12);

        guia = tarjeta();
        guia.addView(tv("Para caminar con música", 17, PET2, true));
        guia.addView(tv("1. Abrí tu app de música y dale play.\n2. Volvé acá y tocá Empezar a caminar.\n3. Guardá el celular y apagá la pantalla: el registro sigue solo.", 16, INK, false));
        TextView g2 = tv("Cada tanto vas a sentir una vibración y escuchar un aviso de que sigue conectada. La música baja un momento mientras habla.", 14, INK2, false);
        g2.setPadding(0, dp(8), 0, 0);
        guia.addView(g2);
        agregar(c, guia, 12);

        return scroll(c);
    }

    private LinearLayout caja2(TextView grande, String etiqueta) {
        LinearLayout l = columna();
        l.setBackground(caja(BLANCO, 14, 0));
        l.setPadding(dp(8), dp(10), dp(8), dp(10));
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        grande.setGravity(Gravity.CENTER);
        l.addView(grande);
        TextView e = tv(etiqueta, 13, INK2, false);
        e.setGravity(Gravity.CENTER);
        l.addView(e);
        return l;
    }

    private ScrollView armarHistorial() {
        LinearLayout c = columna();
        c.addView(tv("Historial", 22, PET2, true));
        tvSem = tv("", 17, BLANCO, false);
        tvSem.setBackground(caja(PET, 16, 0));
        tvSem.setPadding(dp(16), dp(14), dp(16), dp(14));
        agregar(c, tvSem, 12);
        listaHist = columna();
        agregar(c, listaHist, 12);
        return scroll(c);
    }

    private ScrollView armarDetalle() {
        LinearLayout c = columna();
        TextView volver = tv("← Volver al historial", 16, PET, false);
        volver.setPadding(0, dp(4), 0, dp(8));
        volver.setOnClickListener(v -> ir("historial"));
        c.addView(volver);
        detTitulo = tv("", 21, PET2, true);
        c.addView(detTitulo);
        detStats = columna();
        agregar(c, detStats, 10);
        rv2 = new RouteView(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(230));
        p.topMargin = dp(10);
        c.addView(rv2, p);
        detMaps = btn("Ver recorrido en Google Maps", PET, BLANCO, 0, v -> { if (detUrl != null) abrirUrl(detUrl); });
        agregar(c, detMaps, 14);
        agregar(c, btn("Borrar esta caminata", BLANCO, 0xFF8C2F0A, 0xFF8C2F0A, v -> confirmarBorrarCaminata()), 10);
        TextView nota = tv("El trazado de arriba es el recorrido real que midió el GPS. En Google Maps se ve aproximado, porque lo ajusta a las calles.", 14, INK2, false);
        agregar(c, nota, 10);
        return scroll(c);
    }

    private ScrollView armarAjustes() {
        LinearLayout c = columna();
        c.addView(tv("Ajustes", 22, PET2, true));

        LinearLayout t = tarjeta();
        t.addView(tv("Avisarme que sigo conectada cada", 17, INK, true));
        spInt = new Spinner(this);
        spInt.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, ETIQUETAS));
        spInt.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (cargandoAjustes) return;
                Cfg.setIntervalo(MainActivity.this, VALORES[pos]);
                TrackingService.cfgCambio(MainActivity.this);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        agregar(t, spInt, 6);
        cbVib = casilla("Vibrar");
        cbVoz = casilla("Decirlo en voz alta");
        cbNot = casilla("Mostrar notificación");
        cbVib.setOnCheckedChangeListener((b, on) -> { if (!cargandoAjustes) Cfg.setVibra(this, on); });
        cbVoz.setOnCheckedChangeListener((b, on) -> { if (!cargandoAjustes) Cfg.setVoz(this, on); });
        cbNot.setOnCheckedChangeListener((b, on) -> { if (!cargandoAjustes) Cfg.setNotif(this, on); });
        agregar(t, cbVib, 8);
        agregar(t, cbVoz, 4);
        agregar(t, cbNot, 4);
        agregar(c, t, 12);

        LinearLayout pl = tarjeta();
        pl.addView(tv("Mi playlist de Spotify", 17, INK, true));
        pl.addView(tv("En Spotify tocá Compartir → Copiar enlace, volvé acá y tocá “Pegar el enlace copiado”.", 14, INK2, false));
        etPlaylist = new EditText(this);
        etPlaylist.setSingleLine(true);
        etPlaylist.setHint("https://open.spotify.com/playlist/…");
        etPlaylist.setTextSize(14);
        agregar(pl, etPlaylist, 8);
        agregar(pl, btn("Pegar el enlace copiado", BLANCO, PET2, PET, v -> pegarPlaylist()), 8);
        agregar(pl, btn("Guardar enlace", PET, BLANCO, 0, v -> guardarPlaylist()), 8);
        agregar(c, pl, 12);

        agregar(c, btn("Probar el aviso", BLANCO, PET2, PET, v ->
                Notifier.aviso(this, "Aviso de prueba", "Así te voy a avisar mientras caminás.",
                        "Así te voy a avisar mientras caminás.")), 14);
        agregar(c, btn("Permitir sin restricciones de batería", BLANCO, PET2, PET, v -> pedirBateria()), 10);
        agregar(c, btn("Ver diagnóstico", BLANCO, PET2, PET, v -> verDiagnostico()), 10);
        agregar(c, btn("Borrar todo el historial", BLANCO, 0xFF8C2F0A, 0xFF8C2F0A, v -> confirmarBorrarTodo()), 10);
        TextView nota = tv("Todo queda guardado solo en este celular. No se envía nada a ningún lado.", 14, INK2, false);
        agregar(c, nota, 12);
        return scroll(c);
    }

    private CheckBox casilla(String texto) {
        CheckBox cb = new CheckBox(this);
        cb.setText(texto);
        cb.setTextSize(18);
        cb.setTextColor(INK);
        cb.setMinHeight(dp(48));
        return cb;
    }

    /* ================= navegación ================= */

    private void ir(String v) {
        vista = v;
        vCaminar.setVisibility(v.equals("caminar") ? View.VISIBLE : View.GONE);
        vHist.setVisibility(v.equals("historial") ? View.VISIBLE : View.GONE);
        vDet.setVisibility(v.equals("detalle") ? View.VISIBLE : View.GONE);
        vAj.setVisibility(v.equals("ajustes") ? View.VISIBLE : View.GONE);
        String pestana = v.equals("detalle") ? "historial" : v;
        String[] ids = {"caminar", "historial", "ajustes"};
        for (int i = 0; i < 3; i++) {
            boolean sel = ids[i].equals(pestana);
            tabs[i].setTextColor(sel ? INK : TAB_TXT);
            tabs[i].setBackgroundColor(sel ? TAB_ON : PET2);
        }
        if (v.equals("historial")) renderHistorial();
        if (v.equals("ajustes")) cargarAjustes();
    }

    @Override
    public void onBackPressed() {
        if (vista.equals("detalle")) ir("historial");
        else if (!vista.equals("caminar")) ir("caminar");
        else super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        h.removeCallbacks(ticker);
        h.post(ticker);
    }

    @Override protected void onPause() {
        h.removeCallbacks(ticker);
        detenerPrevia();
        super.onPause();
    }

    /* ================= pantalla Caminar ================= */

    private void refrescar() {
        TrackingService s = TrackingService.inst;
        boolean act = s != null && s.active;
        boolean cor = act && s.corriendo;

        if (estabaActiva && !act) {
            long id = TrackingService.lastSavedId;
            TrackingService.lastSavedId = 0;
            if (id != 0) abrirDetalle(id);
        }
        estabaActiva = act;

        bEmpezar.setVisibility(act ? View.GONE : View.VISIBLE);
        bPausa.setVisibility(cor ? View.VISIBLE : View.GONE);
        bSeguir.setVisibility(act && !cor ? View.VISIBLE : View.GONE);
        bTerminar.setVisibility(act ? View.VISIBLE : View.GONE);
        guia.setVisibility(act ? View.GONE : View.VISIBLE);

        boolean hayRec = !act && Store.hayActual(this);
        if (hayRec && cardRec.getVisibility() != View.VISIBLE) {
            Store.Actual a = Store.cargarActual(this);
            tvRecTxt.setText(a == null ? "" : "Llevabas " + Util.fDur(a.acum) + " y " + Util.fKm(a.d, 2) + " km.");
        }
        cardRec.setVisibility(hayRec ? View.VISIBLE : View.GONE);
        cardBat.setVisibility(!act && !sinRestriccionesBateria() ? View.VISIBLE : View.GONE);

        if (act) {
            detenerPrevia();
            setChip(s.gpsEstado(), s.gpsTexto());
        } else if (!"caminar".equals(vista)) {
            detenerPrevia();
        } else {
            estadoPrevio();
        }

        long e = act ? s.elapsed() : 0;
        double d = act ? s.d : 0;
        tvReloj.setText(Util.fT(e));
        tvKm.setText(Util.fKm(d, 2));
        tvRit.setText(Util.fRit(e, d));

        int n = act ? s.pts.size() : 0;
        if (n != ultimoN) {
            ultimoN = n;
            rv.setPoints(act ? new ArrayList<>(s.pts) : new ArrayList<double[]>(), "Tu recorrido va a aparecer acá");
        }
        tvMapas.setVisibility(act && n > 0 ? View.VISIBLE : View.GONE);
    }

    private void setChip(int est, String texto) {
        if (est != ultimoEstado) {
            ultimoEstado = est;
            int fondo, letra;
            switch (est) {
                case 1: fondo = 0xFFFBEBC8; letra = 0xFF6B4300; break;
                case 2: fondo = 0xFFDDF1E5; letra = 0xFF0F5233; break;
                case 3: case 5: fondo = 0xFFF9DEDC; letra = 0xFF7C1913; break;
                case 4: fondo = 0xFFE8DCEB; letra = 0xFF4F1D39; break;
                default: fondo = 0xFFE6E1D6; letra = INK; break;
            }
            tvGps.setBackground(caja(fondo, 14, 0));
            tvGps.setTextColor(letra);
        }
        if (!texto.contentEquals(tvGps.getText())) tvGps.setText(texto);
    }

    private boolean permisoUbicacion() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Estado del GPS antes de empezar: busca señal sola y avisa cuando está lista. */
    private void estadoPrevio() {
        if (!permisoUbicacion()) {
            detenerPrevia();
            setChip(0, "Falta el permiso de ubicación. Tocá acá para darlo");
            return;
        }
        if (!gpsPrendido()) {
            detenerPrevia();
            setChip(0, "GPS apagado. Tocá acá para prenderlo");
            return;
        }
        iniciarPrevia();
        long hace = previoMs == 0 ? Long.MAX_VALUE : SystemClock.elapsedRealtime() - previoMs;
        if (hace > 10000) setChip(1, "Buscando señal GPS… puede tardar un minuto");
        else if (previoAcc <= 35) setChip(2, "GPS listo · precisión " + Math.round(previoAcc) + " m");
        else setChip(1, "Señal GPS débil · precisión " + Math.round(previoAcc) + " m");
    }

    private void tocarEstadoGps() {
        TrackingService s = TrackingService.inst;
        if (s != null && s.active) return;
        if (!permisoUbicacion()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
        } else if (!gpsPrendido()) {
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        }
    }

    private void iniciarPrevia() {
        if (escuchaPrevia != null) return;
        try {
            lmPrevio = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            escuchaPrevia = new LocationListener() {
                @Override public void onLocationChanged(Location l) {
                    if (previoMs == 0) {
                        Diag.log(MainActivity.this, "GPS previo: primera señal en "
                                + (SystemClock.elapsedRealtime() - previoInicioMs) / 1000 + " s (precisión "
                                + (l.hasAccuracy() ? (int) l.getAccuracy() : -1) + " m)");
                    }
                    previoMs = SystemClock.elapsedRealtime();
                    previoAcc = l.hasAccuracy() ? l.getAccuracy() : 99;
                }
                @Override public void onStatusChanged(String p, int status, Bundle extras) { }
                @Override public void onProviderEnabled(String p) { }
                @Override public void onProviderDisabled(String p) { }
            };
            previoMs = 0;
            previoAcc = -1;
            previoInicioMs = SystemClock.elapsedRealtime();
            lmPrevio.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, escuchaPrevia);
        } catch (Exception e) {
            escuchaPrevia = null;
            Diag.log(this, "No pude buscar la señal GPS antes de empezar: " + e);
        }
    }

    private void detenerPrevia() {
        if (escuchaPrevia == null) return;
        try {
            lmPrevio.removeUpdates(escuchaPrevia);
        } catch (Exception ignorar) { }
        escuchaPrevia = null;
        previoMs = 0;
        previoAcc = -1;
    }

    private void empezar() {
        List<String> faltan = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            faltan.add(Manifest.permission.ACCESS_FINE_LOCATION);
            faltan.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            faltan.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!faltan.isEmpty()) {
            requestPermissions(faltan.toArray(new String[0]), 1);
            return;
        }
        lanzar(TrackingService.A_START);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(code, permisos, resultados);
        if (code == 2) return; // permiso pedido desde el aviso del GPS: no empieza la caminata
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            lanzar(TrackingService.A_START);
        } else {
            aviso("Sin permiso de ubicación no puedo registrar el recorrido. Activalo en Ajustes del celular → Aplicaciones → Mi Caminata → Permisos.");
        }
    }

    private boolean gpsPrendido() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    private void lanzar(String accion) {
        if (!gpsPrendido()) {
            new AlertDialog.Builder(this)
                    .setTitle("El GPS está apagado")
                    .setMessage("Prendé la ubicación del celular para poder registrar el recorrido.")
                    .setPositiveButton("Abrir ajustes", (d, w) -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        detenerPrevia();
        try {
            startForegroundService(new Intent(this, TrackingService.class).setAction(accion));
        } catch (Exception e) {
            Diag.log(this, "No pude iniciar el servicio: " + e);
            aviso("No pude iniciar el registro: " + e.getMessage());
        }
    }

    private void enviar(String accion) {
        try {
            startService(new Intent(this, TrackingService.class).setAction(accion));
        } catch (Exception e) {
            Diag.log(this, "No pude enviar la orden " + accion + ": " + e);
        }
    }

    private void retomar() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            empezar();
            return;
        }
        lanzar(TrackingService.A_RESTORE);
    }

    private void guardarSinTerminar() {
        long id = Store.cerrarActual(this);
        refrescar();
        if (id != 0) abrirDetalle(id);
    }

    private void confirmarTerminar() {
        final TrackingService s = TrackingService.inst;
        if (s == null || !s.active) return;
        final boolean corta = s.d < 100;
        new AlertDialog.Builder(this)
                .setTitle("¿Terminar la caminata?")
                .setMessage("Llevás " + Util.fDur(s.elapsed()) + " y " + Util.fKm(s.d, 2) + " km.")
                .setPositiveButton("Terminar y guardar", (d, w) -> {
                    if (!corta) {
                        terminarConGuardado(true);
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Casi no te moviste")
                                .setMessage("Hiciste menos de 100 metros. ¿La guardo igual?")
                                .setPositiveButton("Guardarla igual", (d2, w2) -> terminarConGuardado(true))
                                .setNegativeButton("No guardar", (d2, w2) -> terminarConGuardado(false))
                                .show();
                    }
                })
                .setNegativeButton("Seguir caminando", null)
                .show();
    }

    private void terminarConGuardado(boolean guardar) {
        try {
            startService(new Intent(this, TrackingService.class)
                    .setAction(TrackingService.A_STOP).putExtra(TrackingService.X_GUARDAR, guardar));
        } catch (Exception e) {
            Diag.log(this, "No pude terminar: " + e);
        }
    }

    /* ================= batería ================= */

    private boolean sinRestriccionesBateria() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return true;
        }
    }

    private void pedirBateria() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                aviso("Buscá Mi Caminata en Ajustes → Batería y elegí “Sin restricciones”.");
            }
        }
    }

    /* ================= historial y detalle ================= */

    private void renderHistorial() {
        List<Store.Walk> l = Store.cargar(this);
        long s0 = Util.inicioSemana();
        int cant = 0;
        double km = 0;
        long ms = 0;
        for (Store.Walk w : l) {
            if (w.f >= s0) { cant++; km += w.d; ms += w.dur; }
        }
        tvSem.setText(cant > 0
                ? "Esta semana\n" + Util.fKm(km, 1) + " km en " + cant + (cant == 1 ? " caminata" : " caminatas") + " · " + Util.fDur(ms)
                : "Esta semana todavía no caminaste.\n¡Es un buen momento para empezar!");
        listaHist.removeAllViews();
        if (l.isEmpty()) {
            LinearLayout t = tarjeta();
            t.addView(tv("Todavía no guardaste ninguna caminata. Cuando termines la primera, aparece acá.", 16, INK, false));
            agregar(listaHist, t, 0);
        }
        for (Store.Walk w : l) {
            LinearLayout it = tarjeta();
            it.addView(tv(Util.fFecha(w.f) + " · " + Util.fHora(w.f), 17, PET2, true));
            it.addView(tv(Util.fDur(w.dur) + " · " + Util.fKm(w.d, 2) + " km · " + Util.fRit(w.dur, w.d) + " min/km", 15, INK2, false));
            final long id = w.id;
            it.setOnClickListener(v -> abrirDetalle(id));
            agregar(listaHist, it, 10);
        }
    }

    private void abrirDetalle(long id) {
        Store.Walk w = null;
        for (Store.Walk x : Store.cargar(this)) if (x.id == id) w = x;
        if (w == null) return;
        detId = id;
        detTitulo.setText(Util.fFecha(w.f) + " · " + Util.fHora(w.f));
        detStats.removeAllViews();
        LinearLayout f1 = new LinearLayout(this), f2 = new LinearLayout(this);
        f1.addView(statDetalle("Duración", Util.fDur(w.dur)), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(0, -2, 1f);
        pa.leftMargin = dp(10);
        f1.addView(statDetalle("Distancia", Util.fKm(w.d, 2) + " km"), pa);
        f2.addView(statDetalle("Ritmo", Util.fRit(w.dur, w.d) + " min/km"), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams pb = new LinearLayout.LayoutParams(0, -2, 1f);
        pb.leftMargin = dp(10);
        f2.addView(statDetalle("Velocidad", Util.fVel(w.dur, w.d) + " km/h"), pb);
        agregar(detStats, f1, 0);
        agregar(detStats, f2, 10);
        rv2.setPoints(w.p, "Sin recorrido registrado");
        detUrl = Util.urlMaps(w.p);
        detMaps.setVisibility(detUrl != null ? View.VISIBLE : View.GONE);
        ir("detalle");
    }

    private LinearLayout statDetalle(String etiqueta, String valor) {
        LinearLayout l = columna();
        l.setBackground(caja(BLANCO, 14, 0));
        l.setPadding(dp(12), dp(10), dp(12), dp(10));
        l.addView(tv(etiqueta, 13, INK2, false));
        l.addView(tv(valor, 19, PET, true));
        return l;
    }

    private void confirmarBorrarCaminata() {
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar esta caminata?")
                .setMessage("No se puede deshacer.")
                .setPositiveButton("Sí, borrarla", (d, w) -> {
                    List<Store.Walk> l = Store.cargar(this);
                    List<Store.Walk> nuevo = new ArrayList<>();
                    for (Store.Walk x : l) if (x.id != detId) nuevo.add(x);
                    Store.guardar(this, nuevo);
                    ir("historial");
                })
                .setNegativeButton("No, dejarla", null)
                .show();
    }

    private void confirmarBorrarTodo() {
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar todo el historial?")
                .setMessage("Se pierden todas las caminatas guardadas. No se puede deshacer.")
                .setPositiveButton("Sí, borrar todo", (d, w) -> {
                    Store.guardar(this, new ArrayList<Store.Walk>());
                    aviso("Historial borrado.");
                })
                .setNegativeButton("No, dejarlo", null)
                .show();
    }

    /* ================= ajustes y diagnóstico ================= */

    private static boolean enlaceValido(String s) {
        return s.startsWith("spotify:") || ((s.startsWith("https://") || s.startsWith("http://")) && s.contains("spotify"));
    }

    private void pegarPlaylist() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData cd = cm.getPrimaryClip();
            CharSequence t = (cd != null && cd.getItemCount() > 0) ? cd.getItemAt(0).coerceToText(this) : null;
            if (t == null || t.toString().trim().isEmpty()) { aviso("No hay ningún enlace copiado."); return; }
            etPlaylist.setText(t.toString().trim());
        } catch (Exception e) {
            aviso("No pude leer lo copiado. Pegalo a mano en el campo.");
        }
    }

    private void guardarPlaylist() {
        String s = etPlaylist.getText().toString().trim();
        if (s.isEmpty()) { Cfg.setPlaylist(this, ""); aviso("Enlace borrado."); return; }
        if (!enlaceValido(s)) { aviso("Ese enlace no parece de Spotify. Copialo de nuevo desde Compartir → Copiar enlace."); return; }
        Cfg.setPlaylist(this, s);
        aviso("Listo, guardé tu playlist.");
    }

    private void abrirPlaylist() {
        String s = Cfg.playlist(this);
        if (s.isEmpty()) {
            aviso("Primero guardá el enlace de tu playlist en Ajustes.");
            ir("ajustes");
            return;
        }
        abrirUrl(s);
    }

    private void cargarAjustes() {
        cargandoAjustes = true;
        int iv = Cfg.intervalo(this), pos = 2;
        for (int i = 0; i < VALORES.length; i++) if (VALORES[i] == iv) pos = i;
        spInt.setSelection(pos);
        cbVib.setChecked(Cfg.vibra(this));
        cbVoz.setChecked(Cfg.voz(this));
        cbNot.setChecked(Cfg.notif(this));
        etPlaylist.setText(Cfg.playlist(this));
        cargandoAjustes = false;
    }

    private String cabecera() {
        boolean loc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean notif = getSystemService(NotificationManager.class).areNotificationsEnabled();
        return "Mi Caminata 1.7 · " + Build.MANUFACTURER + " " + Build.MODEL
                + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nPermiso de ubicación: " + (loc ? "sí" : "NO")
                + " · GPS del celular: " + (gpsPrendido() ? "prendido" : "APAGADO")
                + "\nNotificaciones: " + (notif ? "sí" : "NO")
                + " · Batería sin restricciones: " + (sinRestriccionesBateria() ? "sí" : "NO")
                + "\nRegistro activo ahora: " + (TrackingService.activo() ? "sí" : "no");
    }

    private void verDiagnostico() {
        final String texto = cabecera() + "\n\n" + Diag.leer(this, 20000);
        TextView v = tv(texto, 12, INK, false);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextIsSelectable(true);
        v.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        new AlertDialog.Builder(this)
                .setTitle("Diagnóstico")
                .setView(sv)
                .setPositiveButton("Compartir", (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
                    startActivity(Intent.createChooser(i, "Compartir diagnóstico"));
                })
                .setNeutralButton("Copiar", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("diagnóstico", texto));
                    aviso("Copiado.");
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }
}
