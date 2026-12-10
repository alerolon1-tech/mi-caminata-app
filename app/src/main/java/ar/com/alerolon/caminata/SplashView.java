package ar.com.alerolon.caminata;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Pantalla de bienvenida: un mapa de manzanas de colores con el marcador. Se dibuja a mano, sin imágenes. */
final class SplashView extends View {
    private static final int R = 0xFFC84B0B, R2 = 0xFFA63A08, Y = 0xFFFFC107, O = 0xFFF26B1D, BR = 0xFF2A1710,
            CR = 0xFFFFF4D6, G = 0xFF2E9E4F, B = 0xFF29A3D9;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();

    SplashView(Context c) {
        super(c);
        setClickable(true);
    }

    private void rect(Canvas c, float x0, float y0, float x1, float y1, float rx, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        rf.set(x0, y0, x1, y1);
        c.drawRoundRect(rf, rx, rx, p);
    }

    private void circ(Canvas c, float x, float y, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    private void oval(Canvas c, float cx, float cy, float rx, float ry, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        rf.set(cx - rx, cy - ry, cx + rx, cy + ry);
        c.drawOval(rf, p);
    }

    private void marcador(Canvas c, float x, float y, float s) {
        path.reset();
        path.moveTo(0, 40);
        path.cubicTo(-34, 4, -30, -38, 0, -38);
        path.cubicTo(30, -38, 34, 4, 0, 40);
        path.close();
        oval(c, x, y + 43 * s, 16 * s, 4.2f * s, 0x4D2A1710);
        p.setStyle(Paint.Style.FILL);
        c.save();
        c.translate(x, y);
        c.scale(s * 1.14f, s * 1.14f);
        p.setColor(CR);
        c.drawPath(path, p);
        c.restore();
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        p.setColor(R);
        c.drawPath(path, p);
        c.restore();
        circ(c, x, y - 10 * s, 19 * s, Y);
        c.save();
        c.translate(x, y - 17 * s);
        c.scale(0.56f * s, 0.56f * s);
        oval(c, 0, 6, 8.5f, 13, R);
        oval(c, 0, 25, 6, 6.5f, R);
        circ(c, -6.5f, -12, 2.8f, R);
        circ(c, -2, -15.5f, 2.8f, R);
        circ(c, 3, -15.5f, 2.8f, R);
        circ(c, 7.5f, -12, 2.8f, R);
        c.restore();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float s = w / 390f;
        float oy = (h / s - 844f) / 2f;
        float ext = Math.max(0f, oy) + 2f;
        c.drawColor(CR);
        c.save();
        c.scale(s, s);
        c.translate(0, oy);

        int[][] col = {{Y, R, O}, {G, Y, R}, {R, O, Y}};
        float[] xs = {0, 100, 116, 290, 306, 390};
        float[] ys = {186, 430, 446, 700, 716, 844};
        for (int r = 0; r < 3; r++) {
            for (int k = 0; k < 3; k++) {
                float y1 = ys[r * 2 + 1] + (r == 2 ? ext : 0f);
                rect(c, xs[k * 2], ys[r * 2], xs[k * 2 + 1], y1, 14, col[r][k]);
            }
        }
        circ(c, 50, 573, 30, B);
        rect(c, 0, -ext, 390, 170, 0, BR);

        path.reset();
        path.moveTo(70, 815);
        path.cubicTo(70, 720, 260, 720, 250, 660);
        path.cubicTo(242, 620, 195, 640, 195, 598);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(24);
        p.setColor(BR);
        c.drawPath(path, p);
        p.setStrokeWidth(12);
        p.setColor(CR);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        circ(c, 70, 815, 19, BR);
        circ(c, 70, 815, 11, CR);

        marcador(c, 195, 430, 4.2f);

        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(44);
        p.setColor(CR);
        c.drawText("Mi Caminata", 36, 122, p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(18);
        p.setColor(Y);
        c.drawText("Tu recorrido, bien registrado.", 36, 156, p);
        c.restore();
    }
}
