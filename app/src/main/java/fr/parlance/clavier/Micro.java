package fr.parlance.clavier;

import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;
import java.util.ArrayList;

/**
 * Capture du micro découpée par Silero VAD. Chaque phrase terminée par une pause
 * est livrée tout de suite, pour être traduite pendant que la personne continue.
 */
final class Micro implements Runnable {
    interface Ecoute {
        void niveau(float n);
        /** {@code fin} : extrait livré après l'arrêt, à traiter en priorité. */
        void phrase(float[] audio, boolean fin);
        void termine(float[] tout, boolean parole);
        void erreur(String message);
    }

    static final int RATE = Interprete.RATE, TRAME = 512;
    private final AssetManager assets;
    private final Ecoute ecoute;
    private final int finAuto;
    private final boolean garderTout;
    private volatile boolean actif = true, muet;
    private Thread fil;

    /**
     * @param finAutoMs arrêt automatique après ce silence suivant la parole (0 : jamais)
     * @param garderTout conserve tout l'enregistrement (vocal), sinon les phrases seulement
     */
    Micro(AssetManager a, Ecoute e, int finAutoMs, boolean garderTout) {
        assets = a;
        ecoute = e;
        finAuto = finAutoMs * RATE / 1000;
        this.garderTout = garderTout;
    }

    void demarrer() {
        fil = new Thread(this, "duo-micro");
        fil.setPriority(Thread.MAX_PRIORITY);
        fil.start();
    }

    void arreter() { actif = false; }
    boolean actif() { return actif; }
    /** Pendant que l'app parle : le micro n'écoute pas sa propre voix. */
    void muet(boolean m) { muet = m; }

    @Override public void run() {
        Vad vad = null;
        AudioRecord micro = null;
        ArrayList<float[]> phrases = new ArrayList<>();
        java.io.ByteArrayOutputStream brut = new java.io.ByteArrayOutputStream();
        boolean parole = false;
        try {
            VadModelConfig c = new VadModelConfig();
            c.setSampleRate(RATE);
            c.setNumThreads(1);
            c.setSileroVadModelConfig(new SileroVadModelConfig("silero_vad.onnx", 0.42f, 0.6f, 0.15f, TRAME, 14f));
            vad = new Vad(assets, c);
            int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            micro = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 4, RATE * 2));
            if (micro.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("micro");
            micro.startRecording();
            if (micro.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("micro");
            short[] bloc = new short[TRAME];
            float[] trame = new float[TRAME];
            int silence = 0;
            boolean etaitMuet = false;
            while (actif) {
                int n = micro.read(bloc, 0, TRAME);
                if (n <= 0) { if (n < 0) throw new IllegalStateException("micro"); continue; }
                if (muet) {
                    if (!etaitMuet) { vad.reset(); etaitMuet = true; }
                    ecoute.niveau(0f);
                    continue;
                }
                etaitMuet = false;
                double e = 0;
                for (int i = 0; i < n; i++) { trame[i] = bloc[i] / 32768f; e += trame[i] * trame[i]; }
                for (int i = n; i < TRAME; i++) trame[i] = 0f;
                ecoute.niveau((float) Math.min(1, Math.sqrt(e / n) * 9));
                if (garderTout) for (int i = 0; i < n; i++) { brut.write(bloc[i] & 0xff); brut.write((bloc[i] >> 8) & 0xff); }
                vad.acceptWaveform(n == TRAME ? trame : java.util.Arrays.copyOf(trame, n));
                while (!vad.empty()) {
                    float[] s = vad.front().getSamples();
                    vad.pop();
                    phrases.add(s);
                    ecoute.phrase(s, false);
                }
                if (vad.isSpeechDetected()) { parole = true; silence = 0; }
                else if (parole) silence += n;
                if (finAuto > 0 && parole && silence >= finAuto) actif = false;
            }
            vad.flush();
            while (!vad.empty()) {
                float[] s = vad.front().getSamples();
                vad.pop();
                phrases.add(s);
                ecoute.phrase(s, true);
            }
        } catch (RuntimeException e) {
            ecoute.erreur("Micro indisponible. Vérifie l'autorisation et qu'aucune autre app ne l'utilise.");
        } finally {
            actif = false;
            if (micro != null) {
                try { if (micro.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) micro.stop(); }
                catch (IllegalStateException ignored) { }
                micro.release();
            }
            if (vad != null) vad.release();
        }
        float[] tout;
        if (garderTout) {
            byte[] b = brut.toByteArray();
            tout = new float[b.length / 2];
            for (int i = 0; i < tout.length; i++) tout[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768f;
        } else tout = Texte.joindre(phrases, RATE / 5);
        ecoute.termine(tout, !phrases.isEmpty());
    }
}
