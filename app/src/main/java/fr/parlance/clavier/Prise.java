package fr.parlance.clavier;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;

/** Une phrase de calibration. Seul le fil qui exécute lire() manipule le micro. */
final class Prise {
    interface Etat {
        void pret();
        void niveau(float rms);
    }

    static final class Probleme extends Exception {
        private static final long serialVersionUID = 1L;
        private Probleme(String message) { super(message); }
    }

    private static final int HZ = 16000;
    private static final int LIMITE = 14 * HZ;
    private static final int TRAME = HZ / 25; // 40 ms
    private static final String MICRO = "Micro indisponible. Vérifie son accès et les appels en cours.";
    private static final String VIDE = "Aucun son détecté. Vérifie le micro et relis la phrase.";
    private static final String DELAI = "Les 14 secondes sont écoulées. Recommence et touche « J’ai terminé » dès la fin de la phrase.";
    private volatile boolean fin, annulee;

    void terminer() { fin = true; }
    void annuler() { annulee = true; }

    private void verifier() {
        if (annulee || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    /** Renvoie les échantillons bruts normalisés, pauses comprises. Le niveau est un RMS de 0 à 1. */
    float[] lire(Etat e) throws Exception {
        verifier();
        if (fin) throw new Probleme(VIDE);
        float[] son = new float[LIMITE];
        short[] bloc = new short[TRAME];
        float[] resultat;
        try {
            int minimum = AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0) throw new Probleme(MICRO);
            verifier();
            AudioRecord micro = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minimum * 2, HZ)); // au moins 500 ms en PCM 16 bits
            int taille;
            try {
                verifier();
                if (fin) throw new Probleme(VIDE);
                if (micro.getState() != AudioRecord.STATE_INITIALIZED) throw new Probleme(MICRO);
                micro.startRecording();
                verifier();
                if (micro.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new Probleme(MICRO);
                taille = capter(micro, e, son, bloc);
            } finally {
                try {
                    if (micro.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) micro.stop();
                } finally {
                    micro.release();
                }
            }
            verifier();
            resultat = Arrays.copyOf(son, taille);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (CancellationException ex) {
            throw ex;
        } catch (SecurityException ex) {
            verifier();
            throw new Probleme("Autorise Vivavoix à utiliser le micro dans les paramètres du téléphone.");
        } catch (Probleme ex) {
            verifier();
            throw ex;
        } catch (RuntimeException ex) {
            verifier();
            throw new Probleme(MICRO);
        } finally {
            Arrays.fill(bloc, (short) 0);
            Arrays.fill(son, 0f);
        }
        verifier();
        return resultat;
    }

    private int capter(AudioRecord micro, Etat e, float[] son, short[] bloc)
            throws Probleme, InterruptedException {
        long debut = System.nanoTime(), dernier = debut;
        int taille = 0, remplis = 0, audibles = 0;
        float maximum = 0;
        verifier();
        if (fin) throw new Probleme(VIDE);
        e.pret();
        while (true) {
            verifier();
            boolean derniereLecture = fin;
            // Une lecture non bloquante permet d’annuler même si le micro ne livre plus de données.
            int n = micro.read(bloc, remplis, TRAME - remplis, AudioRecord.READ_NON_BLOCKING);
            long maintenant = System.nanoTime();
            verifier();
            if (n < 0) throw new Probleme(MICRO);
            if (maintenant - debut >= TimeUnit.SECONDS.toNanos(14)) throw new Probleme(DELAI);
            if (n == 0) {
                if (fin) break;
                if (maintenant - dernier >= TimeUnit.SECONDS.toNanos(2)) throw new Probleme(MICRO);
                Thread.sleep(8);
                continue;
            }
            dernier = maintenant;
            remplis += n;
            if (taille + remplis >= LIMITE) throw new Probleme(DELAI);
            if (remplis < TRAME && !derniereLecture) continue;
            float energie = 0;
            for (int i = 0; i < remplis; i++) {
                float v = bloc[i] / 32768f;
                son[taille++] = v;
                energie += v * v;
            }
            float rms = (float) Math.sqrt(energie / remplis);
            maximum = Math.max(maximum, rms);
            if (rms >= 0.0015f) audibles += remplis;
            remplis = 0;
            if (derniereLecture) break;
            e.niveau(rms);
        }
        // Conserver aussi la dernière trame incomplète lors de l’arrêt manuel.
        for (int i = 0; i < remplis; i++) son[taille++] = bloc[i] / 32768f;
        if (maximum < 0.00015f) throw new Probleme(VIDE);
        if (audibles < HZ / 10) throw new Probleme("Son trop faible ou trop bref. Rapproche le téléphone et relis la phrase.");
        return taille;
    }
}
