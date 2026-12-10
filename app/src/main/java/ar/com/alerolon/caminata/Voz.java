package ar.com.alerolon.caminata;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;

/** Dice los avisos en voz alta y le baja el volumen a la música mientras habla. */
final class Voz implements TextToSpeech.OnInitListener {
    private static Voz inst;

    private final Context ctx;
    private final AudioManager am;
    private final AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();
    private TextToSpeech tts;
    private boolean listo, fallo;
    private String pendiente, ultimoId;
    private int contador;
    private AudioFocusRequest foco;

    static synchronized void decir(Context c, String texto) {
        if (inst == null) inst = new Voz(c.getApplicationContext());
        inst.hablar(texto);
    }

    private Voz(Context c) {
        ctx = c;
        am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        tts = new TextToSpeech(c, this);
    }

    @Override
    public void onInit(int estado) {
        synchronized (this) {
            if (estado != TextToSpeech.SUCCESS) {
                fallo = true;
                Diag.log(ctx, "La voz no se pudo iniciar (¿hay un motor de voz instalado?)");
                return;
            }
            int r = tts.setLanguage(Util.AR);
            if (r < 0) r = tts.setLanguage(new Locale("es", "ES"));
            if (r < 0) r = tts.setLanguage(new Locale("es"));
            if (r < 0) Diag.log(ctx, "La voz en español no está disponible; uso la del sistema");
            tts.setAudioAttributes(attrs);
            tts.setSpeechRate(0.95f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { terminoDeHablar(id); }
                @Override public void onError(String id) { terminoDeHablar(id); }
            });
            listo = true;
            if (pendiente != null) {
                String t = pendiente;
                pendiente = null;
                hablar(t);
            }
        }
    }

    private synchronized void hablar(String texto) {
        if (fallo || tts == null) return;
        if (!listo) { pendiente = texto; return; }
        try {
            foco = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs).build();
            am.requestAudioFocus(foco);
            ultimoId = "aviso" + (++contador);
            tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, ultimoId);
        } catch (Exception e) {
            Diag.log(ctx, "Error al hablar: " + e);
        }
    }

    /** Al terminar el último aviso se libera el motor de voz, que consume bastante memoria. */
    private void terminoDeHablar(String id) {
        soltarFoco();
        synchronized (this) {
            if (id == null || !id.equals(ultimoId)) return;
        }
        synchronized (Voz.class) {
            if (inst == this) inst = null;
        }
        synchronized (this) {
            try {
                if (tts != null) tts.shutdown();
            } catch (Exception ignorar) { }
            tts = null;
            listo = false;
        }
    }

    private synchronized void soltarFoco() {
        try {
            if (foco != null) am.abandonAudioFocusRequest(foco);
        } catch (Exception ignorar) { }
    }
}
