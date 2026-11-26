package ar.com.alerolon.caminata;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Registro de diagnóstico: queda guardado en el celular y se puede copiar o compartir. */
final class Diag {
    private static final String ARCHIVO = "diagnostico.txt";
    private static final int MAX = 60000;

    private Diag() {}

    static synchronized void log(Context c, String msg) {
        try {
            File f = new File(c.getFilesDir(), ARCHIVO);
            if (f.length() > MAX) {
                String t = leerTodo(f);
                int corte = t.indexOf('\n', t.length() / 2);
                t = corte >= 0 ? t.substring(corte + 1) : "";
                try (FileOutputStream o = new FileOutputStream(f, false)) {
                    o.write(t.getBytes("UTF-8"));
                }
            }
            String linea = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date()) + "  " + msg + "\n";
            try (FileOutputStream o = new FileOutputStream(f, true)) {
                o.write(linea.getBytes("UTF-8"));
            }
        } catch (Exception ignorar) {
            // el diagnóstico nunca debe romper la app
        }
    }

    static synchronized String leer(Context c, int maxChars) {
        File f = new File(c.getFilesDir(), ARCHIVO);
        if (!f.exists()) return "(todavía no hay registros)";
        try {
            String t = leerTodo(f);
            if (t.length() > maxChars) t = "…\n" + t.substring(t.length() - maxChars);
            return t.isEmpty() ? "(todavía no hay registros)" : t;
        } catch (Exception e) {
            return "(no pude leer el registro)";
        }
    }

    static synchronized void borrar(Context c) {
        new File(c.getFilesDir(), ARCHIVO).delete();
    }

    private static String leerTodo(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return new String(b, 0, n, "UTF-8");
        }
    }
}
