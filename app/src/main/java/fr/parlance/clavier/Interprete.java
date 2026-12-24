package fr.parlance.clavier;

import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig;
import com.k2fsa.sherpa.onnx.SpokenLanguageIdentification;
import com.k2fsa.sherpa.onnx.SpokenLanguageIdentificationConfig;
import com.k2fsa.sherpa.onnx.SpokenLanguageIdentificationWhisperConfig;
import java.util.HashMap;
import java.util.Map;

/**
 * Moteurs hors ligne de l'interprète. Un seul Canary sert à écouter et à traduire
 * dans les deux sens (changement de langue à chaud vérifié sur PC) ; Whisper tiny
 * reconnaît la langue en mode mains libres ; Supertonic 3 parle avec dix voix ; Pocket reprend
 * le timbre de l'utilisateur, en anglais seulement. Pour un invité qui ne parle pas anglais,
 * Parakeet transcrit et la traduction passe par le texte (Pont, packs Bergamot).
 */
final class Interprete {
    static final int RATE = 16000;
    /** Reçoit la voix par morceaux ; rendre false arrête la synthèse. */
    interface Flux { boolean recevoir(float[] morceau); }

    /**
     * Rappel passé au code natif. sherpa-onnx cherche exactement la méthode
     * invoke([F)Ljava/lang/Integer; : une lambda Java ne l'a pas (seulement
     * invoke(Object)), d'où cette classe nommée, gardée par proguard-rules.pro.
     */
    static final class Rappel implements kotlin.jvm.functions.Function1<float[], Integer> {
        private final Flux flux;
        Rappel(Flux f) { flux = f; }
        @Override public Integer invoke(float[] morceau) { return flux.recevoir(morceau) ? 1 : 0; }
    }

    private static Interprete instance;
    private static int utilisateurs;

    static synchronized Interprete ouvrir(AssetManager a) {
        if (instance == null) instance = new Interprete(a);
        utilisateurs++;
        return instance;
    }

    static synchronized void fermer() {
        if (--utilisateurs > 0 || instance == null) return;
        Interprete i = instance;
        instance = null;
        i.ferme = true;
        new Thread(i::liberer, "duo-liberation").start();
    }

    private final AssetManager assets;
    private final Object ecoute = new Object(), voix = new Object(), clone = new Object(), langue = new Object(),
            releve = new Object();
    private OfflineRecognizer canary, parakeet;
    private OfflineRecognizerConfig reglage;
    private String de = "", vers = "";
    private SpokenLanguageIdentification lid;
    private OfflineTts supertonic, pocket;
    private volatile boolean pret;
    /** Posé avant la libération : un chargement encore en file ne recrée rien. */
    private volatile boolean ferme;

    private Interprete(AssetManager a) { assets = a; }

    boolean pret() { return pret; }

    /** Charge Canary, Supertonic et Whisper tiny. Bloquant : à appeler hors du fil d'interface. */
    void preparer() {
        synchronized (ecoute) {
            if (ferme) return;
            if (canary == null) {
                OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
                cfg.setFeatConfig(new FeatureConfig(RATE, 80, 0f));
                OfflineModelConfig m = cfg.getModelConfig();
                m.setCanary(new OfflineCanaryModelConfig("canary/encoder.int8.onnx",
                        "canary/decoder.int8.onnx", "fr", "fr", true));
                m.setTokens("canary/tokens.txt");
                m.setNumThreads(4);
                m.setProvider("cpu");
                cfg.setDecodingMethod("greedy_search");
                canary = new OfflineRecognizer(assets, cfg);
                reglage = cfg;
                de = "fr";
                vers = "fr";
            }
        }
        preparerVoix();
        if (ferme) return;
        synchronized (langue) {
            if (ferme) return;
            if (lid == null) {
                SpokenLanguageIdentificationConfig c = new SpokenLanguageIdentificationConfig();
                c.setWhisper(new SpokenLanguageIdentificationWhisperConfig(
                        "duo/whisper/tiny-encoder.int8.onnx", "duo/whisper/tiny-decoder.int8.onnx", -1));
                c.setNumThreads(2);
                c.setProvider("cpu");
                lid = new SpokenLanguageIdentification(assets, c);
            }
        }
        pret = true;
    }

    /** Charge seulement Supertonic (lecture à voix haute du clavier). Bloquant. */
    void preparerVoix() {
        synchronized (voix) {
            if (ferme) return;
            if (supertonic == null) {
                OfflineTtsModelConfig m = new OfflineTtsModelConfig();
                m.setSupertonic(new OfflineTtsSupertonicModelConfig(
                        "duo/supertonic/duration_predictor.int8.onnx",
                        "duo/supertonic/text_encoder.int8.onnx",
                        "duo/supertonic/vector_estimator.int8.onnx",
                        "duo/supertonic/vocoder.int8.onnx",
                        "duo/supertonic/tts.json",
                        "duo/supertonic/unicode_indexer.bin",
                        "duo/supertonic/voice.bin"));
                m.setNumThreads(4);
                m.setProvider("cpu");
                OfflineTtsConfig c = new OfflineTtsConfig();
                c.setModel(m);
                c.setMaxNumSentences(1);
                supertonic = new OfflineTts(assets, c);
            }
        }
    }

    /** Écoute {@code audio} dans la langue {@code source} et rend le texte dans {@code cible}. */
    String ecouter(float[] audio, String source, String cible) {
        if (audio == null || audio.length < RATE / 5) return "";
        synchronized (ecoute) {
            if (canary == null) return "";
            if (!source.equals(de) || !cible.equals(vers)) {
                OfflineCanaryModelConfig c = reglage.getModelConfig().getCanary();
                c.setSrcLang(source);
                c.setTgtLang(cible);
                canary.setConfig(reglage);
                de = source;
                vers = cible;
            }
            OfflineStream s = canary.createStream();
            try {
                s.acceptWaveform(audio, RATE);
                canary.decode(s);
                String t = Texte.nettoyer(canary.getResult(s).getText());
                return "fr".equals(cible) ? Tirets.phrase(t) : t;
            } finally {
                s.release();
            }
        }
    }

    /** Parakeet est livré dans l'APK Duo : il transcrit les 25 langues de l'invité hors anglais direct. */
    boolean parakeetDisponible() { return Direct.parakeetLivre(assets); }

    /** Charge Parakeet (environ 640 Mo). Bloquant : à appeler hors du fil d'interface. */
    void preparerParakeet() {
        synchronized (releve) {
            if (ferme || parakeet != null || !parakeetDisponible()) return;
            OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
            cfg.setFeatConfig(new FeatureConfig(RATE, 80, 0f));
            OfflineModelConfig m = cfg.getModelConfig();
            OfflineTransducerModelConfig t = new OfflineTransducerModelConfig();
            t.setEncoder("parakeet/encoder.int8.onnx");
            t.setDecoder("parakeet/decoder.int8.onnx");
            t.setJoiner("parakeet/joiner.int8.onnx");
            m.setTransducer(t);
            m.setModelType("nemo_transducer");
            m.setTokens("parakeet/tokens.txt");
            m.setNumThreads(4);
            m.setProvider("cpu");
            cfg.setDecodingMethod("greedy_search");
            parakeet = new OfflineRecognizer(assets, cfg);
        }
    }

    /**
     * Texte d'origine, dans la langue parlée. Parakeet s'il est chargé (il reconnaît seul la
     * langue), sinon Canary pour le français, l'anglais, l'espagnol et l'allemand.
     */
    String transcrire(float[] audio, String lang) {
        if (audio == null || audio.length < RATE / 5) return "";
        synchronized (releve) {
            if (parakeet != null) {
                OfflineStream s = parakeet.createStream();
                try {
                    s.acceptWaveform(Gain.normaliser(audio), RATE);
                    parakeet.decode(s);
                    String t = Texte.nettoyer(parakeet.getResult(s).getText());
                    return "fr".equals(lang) ? Tirets.phrase(t) : t;
                } finally {
                    s.release();
                }
            }
        }
        if ("fr".equals(lang) || "en".equals(lang) || "es".equals(lang) || "de".equals(lang))
            return ecouter(audio, lang, lang);
        return "";
    }

    /**
     * Traduction par le texte (Pont, packs Bergamot, via l'anglais), en attendant le résultat
     * 20 s au plus. À appeler hors du fil d'interface : la réponse de Pont y arrive.
     * {@code erreur} reçoit le message, sur le fil d'interface.
     */
    static String traduireTexte(android.content.Context c, String texte, String de, String vers,
            java.util.function.Consumer<String> erreur) {
        if (texte == null || texte.isEmpty()) return "";
        if (de.equals(vers)) return texte;
        final String[] r = {""};
        final java.util.concurrent.CountDownLatch fin = new java.util.concurrent.CountDownLatch(1);
        Pont.appeler(c, Pont.TRADUIRE, de, vers, texte, d -> {
            String e = d.getString("error");
            if (e != null) erreur.accept(e);
            else {
                String t = Texte.nettoyer(d.getString("text", ""));
                r[0] = "fr".equals(vers) ? Tirets.phrase(t) : t;
            }
            fin.countDown();
        });
        try {
            if (!fin.await(20, java.util.concurrent.TimeUnit.SECONDS)) {
                // Sans ce message, la phrase disparaissait sans un mot (Duo restait muet).
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        erreur.accept("Traduction trop lente (plus de 20 s) : cette phrase n'est pas dite."));
                return "";
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return "";
        }
        return r[0];
    }

    /** Langue parlée (code Whisper : fr, en…), ou "" si l'extrait est trop court pour être fiable. */
    String langue(float[] audio) {
        // Sur PC : 40/40 en français et 8/8 en anglais pour des phrases entières,
        // mais seulement 7/20 avec une seconde de parole. En dessous, l'alternance décide.
        if (audio == null || audio.length < RATE * 8 / 5) return "";
        synchronized (langue) {
            if (lid == null) return "";
            OfflineStream s = lid.createStream();
            try {
                s.acceptWaveform(audio, RATE);
                return lid.compute(s);
            } finally {
                s.release();
            }
        }
    }

    int frequenceVoix() {
        synchronized (voix) { return supertonic == null ? 44100 : supertonic.sampleRate(); }
    }

    /** Synthèse Supertonic en continu. Rend la fréquence d'échantillonnage. */
    int dire(String texte, String lang, int sid, float vitesse, int pas, Flux sortie) {
        synchronized (voix) {
            if (supertonic == null) return 0;
            GenerationConfig g = new GenerationConfig();
            g.setSid(Math.max(0, Math.min(sid, supertonic.numSpeakers() - 1)));
            g.setSpeed(vitesse);
            g.setNumSteps(pas);
            Map<String, String> extra = new HashMap<>();
            extra.put("lang", lang);
            g.setExtra(extra);
            supertonic.generateWithConfigAndCallback(Texte.pourVoix(texte, lang), g, new Rappel(sortie));
            return supertonic.sampleRate();
        }
    }

    boolean cloneDisponible() {
        try {
            String[] f = assets.list("duo/pocket");
            return f != null && f.length >= 7;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /**
     * Anglais avec le timbre de {@code reference} (16 kHz). Pocket s'emballe parfois
     * (43 s pour une phrase de 3 s sur PC) : la durée est plafonnée puis le silence final coupé.
     */
    GeneratedAudio cloner(String texte, float[] reference, float vitesse) {
        synchronized (clone) {
            if (ferme) throw new IllegalStateException("Interprète fermé");
            if (pocket == null) {
                OfflineTtsModelConfig m = new OfflineTtsModelConfig();
                m.setPocket(new OfflineTtsPocketModelConfig(
                        "duo/pocket/lm_flow.int8.onnx", "duo/pocket/lm_main.int8.onnx",
                        "duo/pocket/encoder.onnx", "duo/pocket/decoder.int8.onnx",
                        "duo/pocket/text_conditioner.onnx", "duo/pocket/vocab.json",
                        "duo/pocket/token_scores.json", 8));
                m.setNumThreads(4);
                m.setProvider("cpu");
                OfflineTtsConfig c = new OfflineTtsConfig();
                c.setModel(m);
                pocket = new OfflineTts(assets, c);
            }
            final int rate = pocket.sampleRate();
            final int plafond = (int) (rate * (1.5f + texte.length() * 0.11f) / Math.max(.5f, vitesse));
            GenerationConfig g = new GenerationConfig();
            g.setReferenceAudio(Texte.extrait(reference, RATE * 9));
            g.setReferenceSampleRate(RATE);
            g.setNumSteps(2);
            g.setSpeed(vitesse);
            final int[] produit = {0};
            GeneratedAudio a = pocket.generateWithConfigAndCallback(Texte.pourVoix(texte, "en"), g, new Rappel(morceau -> {
                produit[0] += morceau.length;
                return produit[0] < plafond;
            }));
            float[] s = a.getSamples();
            if (s.length > plafond) s = java.util.Arrays.copyOf(s, plafond);
            return new GeneratedAudio(Texte.rogner(s, rate), rate);
        }
    }

    /** Synthèse complète (pour un vocal à partager). */
    GeneratedAudio synthese(String texte, String lang, int sid, float vitesse) {
        final java.util.ArrayList<float[]> morceaux = new java.util.ArrayList<>();
        int rate = dire(texte, lang, sid, vitesse, 6, m -> { morceaux.add(m.clone()); return true; });
        int n = 0;
        for (float[] m : morceaux) n += m.length;
        float[] tout = new float[n];
        int p = 0;
        for (float[] m : morceaux) { System.arraycopy(m, 0, tout, p, m.length); p += m.length; }
        return new GeneratedAudio(Texte.rogner(tout, Math.max(rate, 1)), Math.max(rate, 1));
    }

    private void liberer() {
        ferme = true;
        synchronized (ecoute) { if (canary != null) canary.release(); canary = null; }
        synchronized (voix) { if (supertonic != null) supertonic.release(); supertonic = null; }
        synchronized (clone) { if (pocket != null) pocket.release(); pocket = null; }
        synchronized (langue) { if (lid != null) lid.release(); lid = null; }
        synchronized (releve) { if (parakeet != null) parakeet.release(); parakeet = null; }
    }
}
