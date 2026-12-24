package fr.parlance.clavier;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/**
 * Signaux sonores doux de la dictée, les mêmes notes que Vivavoix pour Windows
 * (son.py), synthétisés : aucun fichier. Seulement quand le micro est fermé (texte
 * écrit, dictée annulée) : le micro ne les capte jamais. Le début de la dictée est
 * signalé par une vibration. Rien en mode silencieux ou vibreur.
 */
final class Signaux {
    static final int TAUX = 44100;
    static final float VOLUME = .22f;
    /** {fréquence, début (s), durée (s), gain} */
    static final double[][] ECRIT = {{987.77, 0, .15, .7}, {783.99, .07, .26, .9}};
    static final double[][] ANNULE = {{440.00, 0, .13, .9}, {329.63, .06, .22, .8}};

    private final Context ctx;
    private AudioTrack piste;

    Signaux(Context c) { ctx = c.getApplicationContext(); }

    /** Notes douces (cloche), crête à {@link #VOLUME}, fondu de 15 ms à la fin de chaque note. */
    static float[] accord(double[][] notes, int taux) {
        double total = 0;
        for (double[] n : notes) total = Math.max(total, n[1] + n[2]);
        float[] y = new float[(int) (total * taux) + 1];
        for (double[] n : notes) {
            int debut = (int) (n[1] * taux), duree = (int) (n[2] * taux), fin = Math.min(duree, (int) (.015 * taux));
            for (int i = 0; i < duree && debut + i < y.length; i++) {
                double t = i / (double) taux, w = 2 * Math.PI * n[0] * t;
                double env = Math.min(1, t / .004) * Math.exp(-14 * t);
                if (i >= duree - fin) env *= (duree - 1 - i) / (double) Math.max(1, fin - 1);
                y[debut + i] += (float) (n[3] * env * (Math.sin(w) + .16 * Math.sin(2 * w) + .04 * Math.sin(3 * w)));
            }
        }
        float crete = 1e-6f;
        for (float v : y) crete = Math.max(crete, Math.abs(v));
        for (int i = 0; i < y.length; i++) y[i] *= VOLUME / crete;
        return y;
    }

    void jouer(double[][] notes) {
        AudioManager am = ctx.getSystemService(AudioManager.class);
        if (am == null || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        float[] y = accord(notes, TAUX);
        short[] pcm = new short[y.length];
        for (int i = 0; i < y.length; i++) pcm[i] = (short) Math.round(y[i] * 32767);
        try {
            relacher();
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(TAUX).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length * 2).build();
            t.write(pcm, 0, pcm.length);
            t.play();
            piste = t;
            // Libérer la piste une fois jouée (si aucun autre signal ne l'a remplacée).
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (piste == t) relacher();
            }, pcm.length * 1000L / TAUX + 250);
        } catch (RuntimeException ignored) {
            // Pas de sortie audio disponible : la dictée reste silencieuse.
        }
    }

    void relacher() {
        if (piste == null) return;
        try { piste.release(); } catch (RuntimeException ignored) { /* déjà libérée */ }
        piste = null;
    }
}
