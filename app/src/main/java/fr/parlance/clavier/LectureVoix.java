package fr.parlance.clavier;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Lecture à voix haute du texte dicté (ou de sa traduction) par le clavier,
 * avec la voix hors ligne Supertonic de Duo. Seul Supertonic est chargé
 * (139 Mo), puis libéré après 45 s sans lecture. La voix est celle choisie
 * dans le vocal traduit, sinon celle de « moi » dans Duo. Pendant la lecture,
 * la musique des autres applis baisse ; un appel ou une autre appli qui prend
 * le son coupe la voix.
 */
final class LectureVoix {
    /**
     * Appelé sur le fil d'interface quand la lecture demandée s'arrête d'elle-même.
     * {@code probleme} : null si tout s'est bien passé, sinon la phrase à montrer.
     */
    interface Fin { void fin(String probleme); }

    private static final long REPOS_MS = 45000L;
    static final String TAG = "Parlance-voix";
    private final Context app;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService fil = Executors.newSingleThreadExecutor(r -> new Thread(r, "clavier-voix"));
    private final Lecteur lecteur = new Lecteur();
    private final Runnable liberer = this::liberer;
    /** Touché seulement sur {@link #fil}. */
    private Interprete moteur;
    private volatile int jeton;
    private Boolean disponible;
    private final AudioManager audio;
    private AudioFocusRequest focus;
    /** Fin de la lecture en cours, rappelée aussi si le son est pris par une autre appli. */
    private Fin finCourante;
    // Enveloppe de la voix, un pic par tranche de 20 ms, pour l'onde du panneau.
    private final Object env = new Object();
    private float[] enveloppe = new float[512];
    private int taille, bloc = 882;

    LectureVoix(Context c) {
        app = c.getApplicationContext();
        audio = app.getSystemService(AudioManager.class);
    }

    /** Volume multimédia à zéro : la voix joue mais on ne l'entend pas. */
    boolean volumeNul() {
        try { return audio != null && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0; }
        catch (RuntimeException e) { return false; }
    }

    /** Sonnerie coupée (mode silencieux) : pas de lecture automatique. */
    boolean silencieux() {
        try { return audio != null && audio.getRingerMode() == AudioManager.RINGER_MODE_SILENT; }
        catch (RuntimeException e) { return false; }
    }

    private void prendreSon() {
        if (audio == null) return;
        if (focus == null) {
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(changement -> {
                        if (changement == AudioManager.AUDIOFOCUS_LOSS
                                || changement == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                            Fin f = finCourante;
                            couper();
                            if (f != null) f.fin(null);
                        }
                    }, ui)
                    .build();
        }
        try { audio.requestAudioFocus(focus); } catch (RuntimeException ignored) { /* Lecture sans focus. */ }
    }

    private void rendreSon() {
        if (audio == null || focus == null) return;
        try { audio.abandonAudioFocusRequest(focus); } catch (RuntimeException ignored) { }
    }

    /** Langues que Supertonic sait dire. */
    static boolean parle(String lang) {
        return "fr".equals(lang) || "en".equals(lang) || Duo.PAR_LE_TEXTE.contains(lang);
    }

    boolean disponible() {
        if (disponible == null) {
            try {
                String[] f = app.getAssets().list("duo/supertonic");
                disponible = f != null && f.length > 0;
            } catch (IOException e) { disponible = false; }
        }
        return disponible;
    }

    /** Coupe la lecture en cours et lit {@code texte} dans {@code lang}. */
    void lire(final String texte, final String lang, final Fin fin) { lire(texte, lang, null, fin); }

    /**
     * Comme {@link #lire(String, String, Fin)} ; {@code debut} est appelé sur le fil d'interface
     * quand le premier son part vers le haut-parleur (le premier chargement prend quelques secondes).
     */
    void lire(final String texte, final String lang, final Runnable debut, final Fin fin) {
        final int j = ++jeton;
        lecteur.couper();
        ui.removeCallbacks(liberer);
        finCourante = fin;
        if (!disponible()) {
            finCourante = null;
            if (fin != null) ui.post(() -> fin.fin("La voix hors ligne n’est pas dans cette version de l’appli."));
            return;
        }
        prendreSon();
        SharedPreferences duo = app.getSharedPreferences("duo", Context.MODE_PRIVATE);
        final int sid = voix(duo);
        final float vitesse = Math.max(.7f, Math.min(1.4f, duo.getFloat("vitesse", 1f)));
        synchronized (env) { taille = 0; }
        try {
            fil.execute(() -> {
                String probleme = null;
                final boolean[] parti = {false};
                try {
                    if (j != jeton) return;
                    try {
                        if (moteur == null) moteur = Interprete.ouvrir(app.getAssets());
                        moteur.preparerVoix();
                    } catch (RuntimeException | LinkageError | OutOfMemoryError e) {
                        Log.w(TAG, "chargement de Supertonic", e);
                        probleme = "La voix hors ligne n’a pas pu se charger (mémoire du téléphone ?).";
                        return;
                    }
                    if (j != jeton) return;
                    int rate = moteur.frequenceVoix();
                    synchronized (env) { bloc = Math.max(1, rate / 50); taille = 0; }
                    try {
                        lecteur.ouvrir(rate);
                    } catch (RuntimeException e) {
                        Log.w(TAG, "ouverture du haut-parleur à " + rate + " Hz", e);
                        probleme = "Le haut-parleur n’a pas pu s’ouvrir pour la voix.";
                        return;
                    }
                    long t0 = System.currentTimeMillis();
                    int r = moteur.dire(texte, lang, sid, vitesse, 5, m -> {
                        if (j != jeton) return false;
                        enregistrer(m);
                        if (!parti[0] && m.length > 0) {
                            parti[0] = true;
                            Log.i(TAG, "premier son après " + (System.currentTimeMillis() - t0) + " ms");
                            if (debut != null) ui.post(() -> { if (j == jeton) debut.run(); });
                        }
                        return lecteur.ecrire(m) && j == jeton;
                    });
                    if (r <= 0) {
                        Log.w(TAG, "Supertonic absent après préparation");
                        probleme = "La voix hors ligne n’a pas démarré.";
                    } else if (j != jeton) {
                        lecteur.couper();
                    } else if (!parti[0]) {
                        Log.w(TAG, "aucun échantillon pour « " + lang + " »");
                        probleme = "La voix n’a produit aucun son pour ce texte.";
                    } else {
                        lecteur.attendre();
                    }
                } catch (RuntimeException | LinkageError | OutOfMemoryError e) {
                    Log.w(TAG, "lecture", e);
                    probleme = "La voix s’est arrêtée sur une erreur.";
                } finally {
                    final String e = probleme;
                    ui.post(() -> {
                        if (j == jeton) {
                            finCourante = null;
                            rendreSon();
                            if (fin != null) fin.fin(e);
                        }
                        ui.removeCallbacks(liberer);
                        ui.postDelayed(liberer, REPOS_MS);
                    });
                }
            });
        } catch (RejectedExecutionException e) {
            finCourante = null;
            rendreSon();
            if (fin != null) fin.fin("La voix est arrêtée : rouvre le clavier.");
        }
    }

    /** Niveau de la voix en ce moment (0 à 1), d'après la position réelle de lecture. */
    float niveau() {
        long pos = lecteur.position();
        synchronized (env) {
            int i = (int) (pos / bloc);
            return i >= 0 && i < taille ? enveloppe[i] : 0f;
        }
    }

    void couper() {
        jeton++;
        finCourante = null;
        lecteur.couper();
        rendreSon();
    }

    /** Libère tout de suite la voix (Duo va charger ses modèles, mémoire basse). */
    void libererMaintenant() {
        couper();
        ui.removeCallbacks(liberer);
        liberer();
    }

    void detruire() {
        libererMaintenant();
        fil.shutdown();
    }

    private void liberer() {
        try {
            fil.execute(() -> {
                if (moteur != null) {
                    moteur = null;
                    Interprete.fermer();
                }
                lecteur.fermer();
            });
        } catch (RejectedExecutionException ignored) { /* Déjà détruit. */ }
    }

    private void enregistrer(float[] m) {
        synchronized (env) {
            for (int d = 0; d < m.length; d += bloc) {
                float pic = 0f;
                for (int k = d, n = Math.min(m.length, d + bloc); k < n; k++) pic = Math.max(pic, Math.abs(m[k]));
                if (taille == enveloppe.length) enveloppe = Arrays.copyOf(enveloppe, taille * 2);
                enveloppe[taille++] = Math.min(1f, (float) Math.sqrt(pic));
            }
        }
    }

    private static int voix(SharedPreferences duo) {
        int v = duo.getInt("voixVocal", -1);
        if (v < 0 || v > 9) v = duo.getInt("voix0", -1);
        return v >= 0 && v <= 9 ? v : Timbre.choisir(0, -1);
    }
}
