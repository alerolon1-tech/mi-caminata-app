package ar.com.alerolon.caminata;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Dibuja el trazado del recorrido (no es un mapa: es el camino medido por el GPS). */
final class RouteView extends View {
    private List<double[]> pts = new ArrayList<>();
    private String vacio = "Tu recorrido va a aparecer acá";
    private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint relleno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borde = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    RouteView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable fondo = new GradientDrawable();
        fondo.setColor(0xFFFFFFFF);
        fondo.setCornerRadius(16 * d);
        setBackground(fondo);
        linea.setStyle(Paint.Style.STROKE);
        linea.setStrokeWidth(4 * d);
        linea.setStrokeCap(Paint.Cap.ROUND);
        linea.setStrokeJoin(Paint.Join.ROUND);
        linea.setColor(0xFFD7261E);
        borde.setStyle(Paint.Style.STROKE);
        borde.setStrokeWidth(2 * d);
        borde.setColor(0xFFFFFFFF);
        texto.setColor(0xFF5E4B40);
        texto.setTextSize(16 * d);
        texto.setTextAlign(Paint.Align.CENTER);
    }

    void setPoints(List<double[]> p, String mensajeVacio) {
        pts = p;
        vacio = mensajeVacio;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        if (pts.size() < 2) {
            c.drawText(vacio, w / 2, h / 2, texto);
            return;
        }
        double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
        for (double[] p : pts) {
            if (p[0] < minLat) minLat = p[0];
            if (p[0] > maxLat) maxLat = p[0];
            if (p[1] < minLon) minLon = p[1];
            if (p[1] > maxLon) maxLon = p[1];
        }
        double kx = Math.cos((minLat + maxLat) / 2 * Util.RAD), pad = 26 * d;
        double sx = Math.max((maxLon - minLon) * kx, 0.0004), sy = Math.max(maxLat - minLat, 0.0004);
        double sc = Math.min((w - 2 * pad) / sx, (h - 2 * pad) / sy);
        double ox = (w - (maxLon - minLon) * kx * sc) / 2, oy = (h - (maxLat - minLat) * sc) / 2;

        path.reset();
        for (int i = 0; i < pts.size(); i++) {
            double[] p = pts.get(i);
            float x = (float) (ox + (p[1] - minLon) * kx * sc);
            float y = (float) (oy + (maxLat - p[0]) * sc);
            if (i == 0 || p[3] == 1) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, linea);

        double[] f = pts.get(0), l = pts.get(pts.size() - 1);
        relleno.setColor(0xFF1E7A4C);
        c.drawCircle((float) (ox + (f[1] - minLon) * kx * sc), (float) (oy + (maxLat - f[0]) * sc), 7 * d, relleno);
        float lx = (float) (ox + (l[1] - minLon) * kx * sc), ly = (float) (oy + (maxLat - l[0]) * sc);
        relleno.setColor(0xFFF26B1D);
        c.drawCircle(lx, ly, 8 * d, relleno);
        c.drawCircle(lx, ly, 8 * d, borde);
    }
}
