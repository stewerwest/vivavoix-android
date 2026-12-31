package fr.parlance.clavier;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * Interprète face à face, hors ligne. Le téléphone posé entre deux personnes :
 * la moitié du haut, retournée, est pour l'invité, celle du bas pour moi (français).
 * Chacun touche son bouton et parle ; Duo traduit et le dit à voix haute dans l'autre
 * langue, avec une voix choisie d'après la hauteur de la sienne.
 * Invité anglais : Canary traduit directement la voix. Autre langue : Parakeet transcrit,
 * la traduction passe par le texte (packs Bergamot de Vivavoix), Supertonic la dit.
 */
public final class Duo extends Activity {
    @Override protected void attachBaseContext(android.content.Context c) { super.attachBaseContext(c); Habillage.eclairer(this); }

    static final int MOI = 0, INVITE = 1, CLONE = 10;
    /** Langues de l'invité hors anglais : Parakeet les transcrit, Supertonic les parle, Bergamot les traduit. */
    static final List<String> PAR_LE_TEXTE = Arrays.asList("bg", "cs", "da", "de", "el", "es", "et", "fi", "hr",
            "hu", "it", "lt", "lv", "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sv", "uk");
    private final String[] langue = {"fr", "en"};
    /** Étapes de calcul de la voix : 10 au lieu de 4, choisi à l'écoute le 21/12 (moins robotique). */
    static final int ETAPES_VOIX = 10;
    private volatile boolean erreurPont;
    /** La voix du tour en cours est vraiment partie vers le haut-parleur (pas seulement en calcul). */
    private volatile boolean voixPartie;
    /** Duo avait encore quelque chose à dire quand l'appli est passée en arrière-plan. */
    private boolean coupeEnPause;
    private volatile long derniereErreur;
    /** Chargements de Parakeet en file sur le fil d'écoute. */
    private final AtomicInteger chargements = new AtomicInteger();
    /** Ma couleur ou celle de l'invité, derrière les deux moitiés : voir {@link Scene}. */
    private Maree maree;
    private Scene scene;
    private View separation;
    /** Voix enregistrée dans l'écran « La voix de Duo », ou null ; sa hauteur, ou 0. */
    private volatile float[] maVoix;
    private volatile float maHauteur;
    private long dateVoix = -1;

    private Ui u;
    private SharedPreferences prefs;
    private Interprete moteur;
    private final Lecteur lecteur = new Lecteur();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread filTravail, filParole;
    /** Calcule la voix des phrases déjà traduites pendant que la personne parle encore. */
    private ExecutorService prepa;
    private Handler travail, parole;
    private volatile Micro micro;
    private int micCote = -1, enAttente = -1;
    private volatile int parleCote = -1, generation, dernier = -1;
    private final AtomicIntegerArray enCours = new AtomicIntegerArray(2);
    /** Dernier tour de chaque côté (fil d'interface) et paroles en file sur le fil de voix. */
    private final Tour[] tours = new Tour[2];
    private final AtomicInteger aParler = new AtomicInteger();
    /** Voix encore à dire, par côté (en file ou en calcul). */
    private final AtomicIntegerArray voixEnFile = new AtomicIntegerArray(2);
    private final Runnable reprise = this::reprendreAttente;
    private long attenteDepuis;
    /** Fin de la dernière parole de Duo : 300 ms de garde avant d'ouvrir un micro, contre l'écho. */
    private volatile long finParole;
    private boolean mainsLibres, faceAFace, echec;
    private float vitesse;
    private final int[] voix = {-1, -1}, voixChoisie = {-1, -1};
    @SuppressWarnings("unchecked")
    private final ArrayList<Float>[] hauteurs = new ArrayList[]{new ArrayList<Float>(), new ArrayList<Float>()};
    private final ArrayList<float[]> referenceMoi = new ArrayList<>();
    private int dureeReference;
    private final Moitie[] moitie = new Moitie[2];

    @Override public void onCreate(Bundle b) {
        setTheme(Habillage.style(this));
        super.onCreate(b);
        u = new Ui(this);
        prefs = getSharedPreferences("duo", MODE_PRIVATE);
        mainsLibres = false;
        faceAFace = prefs.getBoolean("face", true);
        vitesse = prefs.getFloat("vitesse", 1f);
        voixChoisie[MOI] = prefs.getInt("voix0", -1);
        voixChoisie[INVITE] = prefs.getInt("voix1", -1);
        String invite = prefs.getString("invite", "en");
        if (PAR_LE_TEXTE.contains(invite)) langue[INVITE] = invite;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(u.dark ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().setStatusBarColor(Build.VERSION.SDK_INT >= 30 ? 0 : u.surface);
        getWindow().setNavigationBarColor(Build.VERSION.SDK_INT >= 30 ? 0 : u.surface);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);

        FrameLayout fond = new FrameLayout(this);
        fond.setBackgroundColor(u.surface);
        maree = new Maree(this, true);
        fond.addView(maree, ALL, ALL);
        LinearLayout racine = u.stack(true);
        racine.setGravity(Gravity.TOP);
        fond.addView(racine, ALL, ALL);
        moitie[INVITE] = new Moitie(INVITE);
        moitie[MOI] = new Moitie(MOI);
        u.add(racine, moitie[INVITE].racine, ALL, 0, 1, 0);
        separation = new View(this);
        separation.setBackgroundColor(u.creux);
        LinearLayout.LayoutParams trait = new LinearLayout.LayoutParams(ALL, Math.max(1, u.dp(1.5f)));
        trait.setMarginStart(u.dp(18));
        trait.setMarginEnd(u.dp(18));
        racine.addView(separation, trait);
        u.add(racine, moitie[MOI].racine, ALL, 0, 1, 0);
        // La couleur s'arrête pile sur le trait, quelles que soient les barres d'Android.
        fond.addOnLayoutChangeListener((v, g, h, d, b2, og, oh, od, ob) -> {
            if (v.getHeight() > 0) maree.milieu((racine.getTop() + separation.getTop() + separation.getHeight() / 2f) / v.getHeight());
        });
        orienter();
        if (Build.VERSION.SDK_INT >= 30) {
            // Android 15 dessine l'appli sous les barres. Le geste « Accueil » part du bas de
            // l'écran, juste sous le grand bouton : un appui un peu glissé y ramenait l'accueil
            // au milieu d'un tour (essai du 21/12, 20 h 09). Le bouton reste au-dessus, avec une marge.
            getWindow().setDecorFitsSystemWindows(false);
            racine.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets a = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets g = in.getInsets(WindowInsets.Type.mandatorySystemGestures());
                v.setPadding(a.left, a.top, a.right, Math.max(a.bottom, g.bottom) + u.dp(4));
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(fond);

        filTravail = new HandlerThread("duo-ecoute");
        filTravail.start();
        travail = new Handler(filTravail.getLooper());
        filParole = new HandlerThread("duo-voix", android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
        filParole.start();
        parole = new Handler(filParole.getLooper());
        prepa = Executors.newSingleThreadExecutor(r -> new Thread(r, "duo-prepa"));
        moteur = Interprete.ouvrir(getAssets());
        travail.post(() -> {
            try {
                moteur.preparer();
            } catch (Throwable e) {
                Log.w(LectureVoix.TAG, "Duo : chargement des modèles", e);
                echec = true;
            }
            ui.post(this::rafraichir);
        });
        if (parLeTexte()) {
            chargerParakeet();
            verifierPacks();
        }
        rafraichir();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 4);
    }

    @Override protected void onResume() {
        super.onResume();
        relireVoix();
        if (coupeEnPause) {
            coupeEnPause = false;
            Toast.makeText(this, "Duo s’est tu : l’appli est passée en arrière-plan pendant le tour.", Toast.LENGTH_LONG).show();
        }
        android.media.AudioManager a = getSystemService(android.media.AudioManager.class);
        if (a != null && a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0)
            Toast.makeText(this, "Volume multimédia à zéro : monte le son pour entendre les traductions.", Toast.LENGTH_LONG).show();
    }

    @Override protected void onPause() {
        super.onPause();
        if (micCote >= 0 || occupe()) {
            coupeEnPause = true;
            Log.i(LectureVoix.TAG, "Duo : tour interrompu, appli en arrière-plan");
        }
        if (micro != null) micro.arreter();
        enAttente = -1;
        ui.removeCallbacks(reprise);
        mainsLibres = false;
        couperParole();
        rafraichir();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        generation++;
        lecteur.couper();
        if (micro != null) micro.arreter();
        parole.post(lecteur::fermer);
        filTravail.quitSafely();
        filParole.quitSafely();
        prepa.shutdownNow();
        Interprete.fermer();
    }

    /* ---------- Réglages de Duo (bouton ⋯) ---------- */

    private static final float[] DEBITS = {0.9f, 1f, 1.15f, 1.3f};
    private static final String[] NOMS_DEBITS = {"Posé", "Normal", "Rapide", "Très rapide"};

    private int debit() {
        for (int i = 0; i < DEBITS.length; i++) if (Math.abs(DEBITS[i] - vitesse) < .01f) return i;
        return 1;
    }

    private void ouvrirMenu() {
        String[] choix = {"Voix de mes phrases : " + nomMaVoix(),
                "Voix de l’invité : " + nomVoix(INVITE),
                "Débit de la voix : " + NOMS_DEBITS[debit()].toLowerCase(Locale.FRENCH),
                faceAFace ? "Mettre les deux moitiés dans le même sens" : "Retourner la moitié de l’invité",
                "Effacer la conversation",
                "Fermer Duo"};
        new AlertDialog.Builder(this).setTitle("Duo").setItems(choix, (d, i) -> {
            if (i == 0) startActivity(new Intent(this, VoixDuo.class));
            else if (i == 1) choisirVoixInvite();
            else if (i == 2) choisirDebit();
            else if (i == 3) {
                faceAFace = !faceAFace;
                prefs.edit().putBoolean("face", faceAFace).apply();
                orienter();
            } else if (i == 4) effacer();
            else finish();
        }).show();
    }

    /** Vrai si Duo peut dire autre chose : aucun micro ouvert, aucun tour en route. */
    private boolean libre() {
        if (micCote < 0 && !occupe()) return true;
        Toast.makeText(this, mainsLibres ? "Arrête d’abord les mains libres." : "Attends la fin du tour en cours.", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void effacer() {
        if (!libre()) return;
        for (int c = 0; c < 2; c++) {
            tours[c] = null;
            moitie[c].liste.removeAllViews();
            moitie[c].vide();
        }
    }

    /** Une phrase touchée : la réécouter, corriger ce que Duo a compris, ou copier. */
    private void ouvrirPhrase(Tour t) {
        if (!t.fini) return;
        ArrayList<String> noms = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        if (!t.traduction.isEmpty()) { noms.add("Réécouter la traduction"); actions.add(() -> redire(t)); }
        noms.add("Corriger la phrase, puis la redire");
        actions.add(() -> corriger(t));
        noms.add("Copier les deux textes");
        actions.add(() -> {
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("Duo", t.original + "\n" + t.traduction));
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copié.", Toast.LENGTH_SHORT).show();
        });
        new AlertDialog.Builder(this).setTitle(t.original.isEmpty() ? t.traduction : t.original)
                .setItems(noms.toArray(new String[0]), (d, i) -> actions.get(i).run()).show();
    }

    private void redire(Tour t) {
        if (!libre() || t.traduction.isEmpty() || !moteur.pret()) return;
        ArrayList<String> textes = new ArrayList<>(Collections.singletonList(t.traduction));
        int g = generation;
        aParler.incrementAndGet();
        voixEnFile.incrementAndGet(t.auteur);
        if (!parole.post(() -> parler(t, textes, g))) { aParler.decrementAndGet(); voixEnFile.decrementAndGet(t.auteur); }
        rafraichir();
    }

    /** Duo a mal compris : on corrige le texte, il le traduit à nouveau et le redit. */
    private void corriger(Tour t) {
        if (!libre()) return;
        android.widget.EditText champ = new android.widget.EditText(this);
        champ.setText(t.original);
        champ.setSelection(champ.length());
        champ.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        FrameLayout cadre = new FrameLayout(this);
        cadre.setPadding(u.dp(20), u.dp(8), u.dp(20), 0);
        cadre.addView(champ, ALL, AUTO);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Phrase en " + nomMinuscule(t.de)).setView(cadre)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Traduire", (x, i) -> {
                    String texte = champ.getText().toString().trim();
                    if (texte.isEmpty() || !libre()) return;
                    enCours.incrementAndGet(t.auteur);
                    rafraichir();
                    travail.post(() -> {
                        String traduit = traduireTexte(texte, t.de, t.vers);
                        if (!traduit.isEmpty()) synchronized (t) { t.original = texte; t.traduction = traduit; }
                        if (enCours.decrementAndGet(t.auteur) < 0) enCours.set(t.auteur, 0);
                        ui.post(() -> {
                            if (isDestroyed()) return;
                            rafraichir();
                            if (traduit.isEmpty()) return;
                            afficher(t);
                            redire(t);
                        });
                    });
                }).create();
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    private void choisirDebit() {
        new AlertDialog.Builder(this).setTitle("Débit de la voix")
                .setSingleChoiceItems(NOMS_DEBITS, debit(), (d, i) -> {
                    vitesse = DEBITS[i];
                    prefs.edit().putFloat("vitesse", vitesse).apply();
                    d.dismiss();
                }).show();
    }

    /* ---------- Langue de l'invité ---------- */

    private boolean parLeTexte() { return !"en".equals(langue[INVITE]); }

    static String endonyme(String code) {
        Locale l = Locale.forLanguageTag(code);
        String n = l.getDisplayLanguage(l);
        return n.isEmpty() ? code : n.substring(0, 1).toUpperCase(l) + n.substring(1);
    }

    private String nomMinuscule(String code) { return Langues.nom(code).toLowerCase(Locale.FRENCH); }

    private void majLangue() {
        for (Moitie m : moitie) if (m != null) m.majTextes();
        if (moteur != null) rafraichir();
    }

    private void choisirLangue() {
        if (!Pont.compatible()) {
            Toast.makeText(this, "Les autres langues demandent la traduction de texte de Vivavoix (Android 10 ou plus).",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Pont.liste(this, d -> {
            if (isFinishing() || isDestroyed()) return;
            ArrayList<String> installees = d.getStringArrayList("installed");
            ArrayList<String> codes = new ArrayList<>();
            codes.add("en");
            if (installees != null && installees.contains("fr") && moteur.parakeetDisponible())
                for (String c : PAR_LE_TEXTE) if (installees.contains(c)) codes.add(c);
            String[] noms = new String[codes.size() + 1];
            for (int i = 0; i < codes.size(); i++)
                noms[i] = Langues.nom(codes.get(i)) + ("en".equals(codes.get(i)) ? " (traduction directe de la voix)" : "");
            noms[codes.size()] = "Ajouter une langue…";
            new AlertDialog.Builder(this).setTitle("Langue de l’invité")
                    .setItems(noms, (dlg, i) -> {
                        if (i == codes.size()) {
                            Toast.makeText(this, "Installe le français et la langue de l’invité, puis reviens ici.",
                                    Toast.LENGTH_LONG).show();
                            startActivity(new Intent(this, GestionLangues.class));
                        } else changerLangue(codes.get(i));
                    }).show();
        });
    }

    private void changerLangue(String code) {
        if (code.equals(langue[INVITE])) return;
        if (micro != null) micro.arreter();
        mainsLibres = false;
        couperParole();
        langue[INVITE] = code;
        erreurPont = false;
        prefs.edit().putString("invite", code).apply();
        synchronized (hauteurs) { voix[INVITE] = voixChoisie[INVITE]; hauteurs[INVITE].clear(); }
        majLangue();
        if (parLeTexte()) chargerParakeet();
    }

    /** Parakeet sur le fil d'écoute. En cas d'échec (mémoire), retour à l'anglais, qui n'en a pas besoin. */
    private void chargerParakeet() {
        chargements.incrementAndGet();
        rafraichir();
        travail.post(() -> {
            boolean ok;
            try {
                moteur.preparerParakeet();
                ok = true;
            } catch (Throwable e) {
                ok = false;
            }
            chargements.decrementAndGet();
            final boolean fait = ok;
            ui.post(() -> {
                if (isDestroyed()) return;
                if (!fait && parLeTexte()) {
                    Toast.makeText(this, "La transcription de " + nomMinuscule(langue[INVITE])
                            + " n’a pas pu se charger (mémoire ?). Retour à l’anglais.", Toast.LENGTH_LONG).show();
                    changerLangue("en");
                }
                rafraichir();
            });
        });
    }

    private boolean enChargement() { return parLeTexte() && chargements.get() > 0; }

    /** Au démarrage : la langue mémorisée a-t-elle encore ses packs ? Sinon, retour à l'anglais. */
    private void verifierPacks() {
        if (!Pont.compatible()) { changerLangue("en"); return; }
        Pont.liste(this, d -> {
            if (isDestroyed() || !parLeTexte()) return;
            // Une erreur de Pont ne dit rien des packs : on garde la langue, la traduction le signalera.
            if (d.getString("error") != null) return;
            ArrayList<String> installees = d.getStringArrayList("installed");
            if (installees == null || !installees.contains("fr") || !installees.contains(langue[INVITE])) {
                Toast.makeText(this, "Les packs de " + nomMinuscule(langue[INVITE]) + " ne sont plus installés : retour à l’anglais.",
                        Toast.LENGTH_LONG).show();
                changerLangue("en");
            }
        });
    }

    /** Fil d'écoute : traduction par le texte, via l'anglais. Une seule alerte par langue choisie. */
    private String traduireTexte(String texte, String de, String vers) {
        return Interprete.traduireTexte(this, texte, de, vers, e -> {
            // Une alerte par langue pour un pack absent, mais chaque phrase perdue se signale.
            long maintenant = System.currentTimeMillis();
            if (!erreurPont || maintenant - derniereErreur > 15000) Toast.makeText(this, e, Toast.LENGTH_LONG).show();
            erreurPont = true;
            derniereErreur = maintenant;
            Log.i(LectureVoix.TAG, "Duo : traduction par le texte impossible : " + e);
        });
    }

    private void orienter() {
        moitie[INVITE].racine.setRotation(faceAFace ? 180f : 0f);
    }

    /* ---------- Écoute ---------- */

    private boolean pretAEcouter() {
        if (echec) {
            Toast.makeText(this, "Les voix hors ligne n’ont pas pu se charger sur cet appareil.", Toast.LENGTH_LONG).show();
            return false;
        }
        if (!moteur.pret() || enChargement()) {
            Toast.makeText(this, "Préparation des voix… encore quelques secondes.", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 4);
            return false;
        }
        return true;
    }

    private void appui(int cote) {
        if (mainsLibres) { basculerMode(); return; }
        if (micCote < 0 && prepareVoix(cote)) {
            // Le même côté touche encore pendant que Duo traduit sa phrase : c'est presque toujours
            // un appui de trop pour « finir ». Il annulait la traduction (essai de 20 h 09) ; le
            // mettre en attente rouvrait ce micro après la voix (essai de 20 h 24 : 89 s de bruit
            // de la pièce traduits). On l'ignore, en le disant.
            Toast.makeText(this, cote == MOI || !"en".equals(langue[INVITE]) ? "Duo traduit, un instant…" : "Translating, one moment…", Toast.LENGTH_SHORT).show();
            return;
        }
        if (parleCote >= 0 && micCote < 0) {
            // L'autre côté prépare sa voix : ce micro s'ouvrira juste après, pour répondre.
            if (!voixPartie) { attendre(cote); return; }
            couperParole();
            Toast.makeText(this, cote == MOI || !"en".equals(langue[INVITE]) ? "Voix coupée." : "Voice stopped.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!pretAEcouter()) return;
        if (micro != null && micro.actif()) {
            int c = micCote;
            micro.arreter();
            if (c != cote) mettreEnAttente(cote);
            rafraichir();
            return;
        }
        if (micCote >= 0) { mettreEnAttente(cote == micCote ? -1 : cote); rafraichir(); return; }
        if (enAttente == cote) { mettreEnAttente(-1); rafraichir(); return; }
        // Un tour est encore en traduction (de l'un ou de l'autre) : Duo le dit d'abord, puis
        // ouvre ce micro. Rien n'est perdu, et le micro n'est ni coupé ni ouvert pendant que Duo parle.
        if (occupe()) { attendre(cote); return; }
        couperParole();
        ecouter(cote);
    }

    /** Un tour n'est pas fini, Duo a encore quelque chose à dire, ou vient de finir de parler. */
    /** Duo traduit ou prépare encore la voix de ce côté, et aucun son n'en est encore sorti. */
    private boolean prepareVoix(int cote) {
        if (parleCote == cote) return !voixPartie;
        Tour t = tours[cote];
        return (t != null && !t.fini) || enCours.get(cote) > 0 || voixEnFile.get(cote) > 0;
    }

    private boolean occupe() {
        for (Tour t : tours) if (t != null && !t.fini) return true;
        return aParler.get() > 0 || System.currentTimeMillis() - finParole < 300;
    }

    /** Seul point qui change {@code enAttente} hors remise à zéro : le délai part de là. */
    private void mettreEnAttente(int cote) {
        if (enAttente != cote) attenteDepuis = System.currentTimeMillis();
        enAttente = cote;
        if (cote < 0) ui.removeCallbacks(reprise);
    }

    private void attendre(int cote) {
        mettreEnAttente(cote);
        ui.removeCallbacks(reprise);
        ui.postDelayed(reprise, 150);
        rafraichir();
    }

    private void reprendreAttente() {
        if (mainsLibres || enAttente < 0 || micCote >= 0 || isFinishing()) return;
        int c = enAttente;
        if (occupe()) {
            if (System.currentTimeMillis() - attenteDepuis < 30000) { ui.postDelayed(reprise, 150); return; }
            // Au-delà de 30 s : Duo se tait (les tours en retard ne seront plus dits),
            // puis le micro s'ouvre après la garde contre l'écho.
            couperParole();
            enAttente = -1;
            ui.postDelayed(() -> {
                if (!mainsLibres && micCote < 0 && !isFinishing() && pretAEcouter()) ecouter(c);
                else rafraichir();
            }, 300);
            return;
        }
        enAttente = -1;
        if (pretAEcouter()) ecouter(c);
        else rafraichir();
    }

    private void ecouter(int cote) {
        final Tour t = new Tour(cote, langue[cote], langue[1 - cote], generation);
        tours[cote] = t;
        micCote = cote;
        rafraichir();
        micro = new Micro(getAssets(), new Micro.Ecoute() {
            @Override public void niveau(float n) { ui.post(() -> maree.niveau(n)); }
            @Override public void phrase(float[] audio, boolean fin) {
                enCours.incrementAndGet(cote);
                travail.post(() -> traduire(t, audio, fin, false));
            }
            @Override public void termine(float[] tout, boolean entendu) {
                travail.post(() -> finTour(t, entendu));
                ui.post(Duo.this::micFini);
            }
            @Override public void erreur(String m) { ui.post(() -> Toast.makeText(Duo.this, m, Toast.LENGTH_LONG).show()); }
        }, 1300, false);
        micro.demarrer();
    }

    /** Le micro est vraiment fermé : on peut ouvrir celui qui attendait son tour. */
    private void micFini() {
        micCote = -1;
        rafraichir();
        if (enAttente >= 0 && !mainsLibres) {
            int c = enAttente;
            if (occupe()) { attendre(c); return; }
            enAttente = -1;
            if (pretAEcouter()) ecouter(c);
        }
    }

    private void basculerMode() {
        if (!mainsLibres && !pretAEcouter()) return;
        mainsLibres = !mainsLibres;
        couperParole();
        if (micro != null) micro.arreter();
        enAttente = -1;
        if (mainsLibres) {
            Toast.makeText(this, "Mains libres : parlez chacun à votre tour, Duo reconnaît la langue.", Toast.LENGTH_LONG).show();
            ui.postDelayed(this::ecouterLibre, 250);
        }
        rafraichir();
    }

    private void ecouterLibre() {
        if (!mainsLibres || isFinishing()) return;
        if (micCote >= 0) { ui.postDelayed(this::ecouterLibre, 120); return; }
        micCote = 2;
        micro = new Micro(getAssets(), new Micro.Ecoute() {
            @Override public void niveau(float n) { ui.post(() -> maree.niveau(n)); }
            @Override public void phrase(float[] audio, boolean fin) { travail.post(() -> phraseLibre(audio)); }
            @Override public void termine(float[] tout, boolean entendu) { ui.post(Duo.this::micFini); }
            @Override public void erreur(String m) {
                ui.post(() -> {
                    Toast.makeText(Duo.this, m, Toast.LENGTH_LONG).show();
                    mainsLibres = false;
                    rafraichir();
                });
            }
        }, 0, false);
        micro.demarrer();
        rafraichir();
    }

    /** Fil d'écoute. En mains libres : le français désigne l'utilisateur, toute autre langue l'invité. */
    private void phraseLibre(float[] audio) {
        String l = moteur.langue(audio);
        // Whisper tiny reconnaît très bien le français (40/40 sur PC), mal d'autres langues
        // (9 phrases sur 22 justes : l'ukrainien pris pour du russe, etc.). À deux, tout ce qui
        // n'est pas du français vient donc de l'invité ; trop court pour décider : l'alternance.
        int cote = l.isEmpty() ? (dernier < 0 ? MOI : 1 - dernier) : langue[MOI].equals(l) ? MOI : INVITE;
        final Tour t = new Tour(cote, langue[cote], langue[1 - cote], generation);
        enCours.incrementAndGet(cote);
        traduire(t, audio, true, true);
        finTour(t, true);
    }

    /** Fil d'écoute : traduit une phrase, puis l'écrit dans sa langue d'origine. */
    private void traduire(Tour t, float[] audio, boolean fin, boolean direct) {
        int a = t.auteur;
        dernier = a;
        apprendreVoix(a, audio);
        String traduit;
        if (t.parLeTexte) {
            String o = moteur.transcrire(audio, t.de);
            synchronized (t) { t.original = Texte.suite(t.original, o); }
            ui.post(() -> afficher(t));
            traduit = traduireTexte(o, t.de, t.vers);
        } else traduit = moteur.ecouter(audio, t.de, t.vers);
        synchronized (t) {
            t.traduction = Texte.suite(t.traduction, traduit);
            if (!traduit.isEmpty()) t.aDire.add(traduit);
        }
        ui.post(() -> afficher(t));
        if (!direct && !traduit.isEmpty()) preparer(t, traduit);
        if (direct && !traduit.isEmpty()) {
            ArrayList<String> une = new ArrayList<>(Collections.singletonList(traduit));
            synchronized (t) { t.aDire.clear(); }
            aParler.incrementAndGet();
            voixEnFile.incrementAndGet(t.auteur);
            if (!parole.post(() -> parler(t, une, t.generation))) { aParler.decrementAndGet(); voixEnFile.decrementAndGet(t.auteur); }
        }
        if (t.parLeTexte) { /* le texte d'origine est déjà là */ }
        else if (fin) t.reste.add(audio);
        else transcrire(t, audio);
        if (enCours.decrementAndGet(a) < 0) enCours.set(a, 0);
        ui.post(this::rafraichir);
    }

    private void transcrire(Tour t, float[] audio) {
        String o = moteur.ecouter(audio, t.de, t.de);
        synchronized (t) { t.original = Texte.suite(t.original, o); }
        ui.post(() -> afficher(t));
    }

    private void finTour(Tour t, boolean entendu) {
        ArrayList<String> textes;
        synchronized (t) {
            textes = new ArrayList<>(t.aDire);
            t.aDire.clear();
        }
        if (!textes.isEmpty()) {
            aParler.incrementAndGet();
            voixEnFile.incrementAndGet(t.auteur);
            if (!parole.post(() -> parler(t, textes, t.generation))) { aParler.decrementAndGet(); voixEnFile.decrementAndGet(t.auteur); }
        }
        for (float[] a : t.reste) transcrire(t, a);
        t.reste.clear();
        t.fini = true;
        final boolean sansTraduction;
        synchronized (t) { sansTraduction = textes.isEmpty() && t.traduction.isEmpty() && !t.original.isEmpty(); }
        Log.i(LectureVoix.TAG, "Duo : fin du tour, " + textes.size() + " passage(s) à dire" + (sansTraduction ? ", traduction vide" : ""));
        if (sansTraduction && t.generation == generation)
            ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, "Pas de traduction pour cette phrase : Duo n’a rien à dire.", Toast.LENGTH_LONG).show(); });
        ui.post(() -> {
            if (!entendu || (t.traduction.isEmpty() && t.original.isEmpty())) {
                retirer(t);
                if (!mainsLibres && (t.auteur == MOI || "en".equals(t.de)))
                    Toast.makeText(this, t.auteur == MOI ? "Rien entendu." : "Nothing heard.", Toast.LENGTH_SHORT).show();
            } else afficher(t);
            rafraichir();
        });
    }

    /* ---------- Voix ---------- */

    private void apprendreVoix(int cote, float[] audio) {
        float h = Timbre.hauteur(audio, Interprete.RATE);
        synchronized (hauteurs) {
            if (h > 0 && hauteurs[cote].size() < 5) hauteurs[cote].add(h);
            if (cote == MOI && dureeReference < Interprete.RATE * 10) {
                referenceMoi.add(audio);
                dureeReference += audio.length;
            }
            int choix = voixChoisie[cote];
            if (choix >= 0 && (choix != CLONE || cote == MOI)) { voix[cote] = choix; return; }
            if (voix[cote] >= 0 && hauteurs[cote].size() > 3) return;
            ArrayList<Float> v = new ArrayList<>(hauteurs[cote]);
            Collections.sort(v);
            float med = v.isEmpty() ? 0 : v.get(v.size() / 2);
            int autre = voix[1 - cote] == CLONE ? -1 : voix[1 - cote];
            voix[cote] = Timbre.choisir(med, autre);
        }
    }

    /** Fil de voix : dit les traductions d'un tour, micro coupé pour ne pas s'écouter. */
    private void parler(Tour t, ArrayList<String> textes, int g) {
        try {
            parlerTour(t, textes, g);
        } finally {
            finParole = System.currentTimeMillis();
            aParler.decrementAndGet();
            if (voixEnFile.decrementAndGet(t.auteur) < 0) voixEnFile.set(t.auteur, 0);
            ui.post(this::rafraichir);
        }
    }

    private void parlerTour(Tour t, ArrayList<String> textes, int g) {
        if (g != generation) {
            Log.i(LectureVoix.TAG, "Duo : tour annulé avant la voix");
            return;
        }
        int a = t.auteur;
        String lang = t.vers;
        int sid;
        float[] ref = null;
        synchronized (hauteurs) {
            sid = voix[a] < 0 ? Timbre.choisir(0, -1) : voix[a];
            if (sid == CLONE) ref = maVoix != null ? maVoix
                    : dureeReference >= Interprete.RATE * 3 ? Texte.joindre(referenceMoi, 0) : null;
        }
        final boolean imitee = sid == CLONE && ref != null && "en".equals(lang) && moteur.cloneDisponible();
        final int voixSynthese = sid == CLONE ? voixProche(a) : sid;
        voixPartie = false;
        parleCote = a;
        if (micro != null) micro.muet(true);
        ui.post(this::rafraichir);
        final long debut = System.currentTimeMillis();
        final long[] ecrits = {0};
        final int[] phrases = {0, 0};
        Interprete.Flux sortie = m -> {
            boolean ok = g == generation && lecteur.ecrire(m);
            if (ok) {
                ecrits[0] += m.length;
                if (!voixPartie) {
                    voixPartie = true;
                    Log.i(LectureVoix.TAG, "Duo : premier son après " + (System.currentTimeMillis() - debut) + " ms");
                    ui.post(this::rafraichir);
                }
            }
            return ok;
        };
        try {
            for (String s : textes) {
                if (g != generation) break;
                if (imitee) {
                    for (String phrase : Texte.phrases(s, 20)) {
                        if (g != generation) break;
                        GeneratedAudio audio = moteur.cloner(phrase, ref, vitesse);
                        lecteur.ouvrir(audio.getSampleRate());
                        sortie.recevoir(audio.getSamples());
                    }
                } else {
                    List<Morceau> morceaux = t.prets.remove(s);
                    if (morceaux == null) {
                        morceaux = new ArrayList<>();
                        for (String phrase : Texte.phrases(s, 20)) morceaux.add(new Morceau(phrase, null));
                    }
                    for (Morceau m : morceaux) {
                        if (g != generation) break;
                        phrases[1]++;
                        Pret p = pret(m.pret);
                        if (p != null && p.sid == voixSynthese && p.vitesse == vitesse && p.son.length > 0) {
                            phrases[0]++;
                            lecteur.ouvrir(p.rate);
                            sortie.recevoir(p.son);
                        } else {
                            lecteur.ouvrir(moteur.frequenceVoix());
                            if (moteur.dire(m.phrase, lang, voixSynthese, vitesse, ETAPES_VOIX, sortie) <= 0)
                                throw new IllegalStateException("Supertonic absent");
                        }
                    }
                }
            }
            if (g == generation) lecteur.attendre();
            Log.i(LectureVoix.TAG, "Duo : voix " + lang + ", " + ecrits[0] + " échantillons, "
                    + (g == generation ? "dite" : "coupée") + " en " + (System.currentTimeMillis() - debut) + " ms, "
                    + phrases[0] + "/" + phrases[1] + " phrase(s) préparée(s)" + (imitee ? ", voix imitée" : ""));
            if (g == generation && ecrits[0] == 0)
                ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, "La voix n’a rien produit pour cette phrase.", Toast.LENGTH_LONG).show(); });
        } catch (RuntimeException e) {
            Log.w(LectureVoix.TAG, "Duo : lecture d’un tour", e);
            ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, "La voix n’a pas pu être lue.", Toast.LENGTH_SHORT).show(); });
        } finally {
            parleCote = -1;
            voixPartie = false;
            ui.postDelayed(() -> { if (micro != null && parleCote < 0) micro.muet(false); }, 260);
            ui.post(this::rafraichir);
        }
    }

    /**
     * Calcule à l'avance la voix d'une traduction, phrase par phrase, pendant que la personne
     * parle encore : à la fin du tour, la voix est prête (avant : 1,7 à 2,9 s d'attente par
     * phrase courte, 12 s pour un long passage, mesuré le 22/12). Pas pour l'imitation (Pocket).
     */
    private void preparer(Tour t, String texte) {
        int sid;
        synchronized (hauteurs) { sid = voix[t.auteur] < 0 ? Timbre.choisir(0, -1) : voix[t.auteur]; }
        if (sid == CLONE) {
            // Hors anglais, l'imitation n'existe pas encore : la voix proche se prépare comme les autres.
            if ("en".equals(t.vers) && moteur.cloneDisponible()) return;
            sid = voixProche(t.auteur);
        }
        if (prepa == null) return;
        final int s = sid;
        final float v = vitesse;
        ArrayList<Morceau> liste = new ArrayList<>();
        try {
            for (String phrase : Texte.phrases(texte, 20))
                liste.add(new Morceau(phrase, prepa.submit(() -> calculer(t, phrase, s, v))));
        } catch (RejectedExecutionException e) {
            return;
        }
        t.prets.put(texte, liste);
    }

    private Pret calculer(Tour t, String phrase, int sid, float v) {
        if (t.generation != generation) return null;
        ArrayList<float[]> morceaux = new ArrayList<>();
        int rate = moteur.dire(phrase, t.vers, sid, v, ETAPES_VOIX, m -> {
            morceaux.add(m.clone());
            return t.generation == generation;
        });
        if (rate <= 0 || t.generation != generation) return null;
        return new Pret(sid, v, rate, Texte.joindre(morceaux, 0));
    }

    private static Pret pret(Future<Pret> f) {
        if (f == null) return null;
        try { return f.get(30, TimeUnit.SECONDS); }
        catch (Exception e) { return null; }
    }

    /** La voix de synthèse la plus proche de la vraie : d'après l'enregistrement s'il existe. */
    private int voixProche(int cote) {
        return Timbre.choisir(cote == MOI && maHauteur > 0 ? maHauteur : mediane(cote), -1);
    }

    private float mediane(int cote) {
        synchronized (hauteurs) {
            ArrayList<Float> v = new ArrayList<>(hauteurs[cote]);
            Collections.sort(v);
            return v.isEmpty() ? 0 : v.get(v.size() / 2);
        }
    }

    private void couperParole() {
        generation++;
        lecteur.couper();
        parleCote = -1;
    }

    /** Au retour de l'écran Voix : le choix et l'enregistrement ont pu changer. */
    private void relireVoix() {
        int choix = prefs.getInt("voix0", -1);
        if (choix != voixChoisie[MOI]) {
            voixChoisie[MOI] = choix;
            synchronized (hauteurs) { voix[MOI] = choix; }
        }
        java.io.File dossier = getFilesDir();
        long date = MaVoix.date(dossier);
        if (date != dateVoix) {
            dateVoix = date;
            new Thread(() -> {
                float[] x = MaVoix.lire(dossier);
                maHauteur = x == null ? 0 : Timbre.hauteur(x, Interprete.RATE);
                maVoix = x;
                ui.post(this::rafraichir);
            }, "duo-ma-voix").start();
        }
        rafraichir();
    }

    private String nomVoix(int cote) {
        int v = voixChoisie[cote];
        return v < 0 ? "automatique" : Timbre.nom(v);
    }

    /** La voix qui dit mes phrases, telle qu'elle sera vraiment entendue dans la langue choisie. */
    private String nomMaVoix() {
        int v = voixChoisie[MOI];
        if (v == CLONE && !"en".equals(langue[INVITE])) return "Proche de moi";
        return v < 0 ? "Automatique" : Timbre.nom(v);
    }

    private void choisirVoixInvite() {
        String[] noms = new String[11];
        noms[0] = "Automatique : homme ou femme d’après la voix entendue";
        for (int i = 0; i < 10; i++) noms[i + 1] = Timbre.nom(i);
        new AlertDialog.Builder(this).setTitle("Voix de l’invité en français")
                .setSingleChoiceItems(noms, Math.min(10, Math.max(0, voixChoisie[INVITE] + 1)), (d, i) -> {
                    int v = i - 1;
                    voixChoisie[INVITE] = v;
                    synchronized (hauteurs) { voix[INVITE] = v; }
                    prefs.edit().putInt("voix1", v).apply();
                    if (v >= 0 && moteur.pret()) essayerVoix(INVITE, v);
                })
                .setPositiveButton("OK", null).show();
    }

    private void essayerVoix(int cote, int sid) {
        couperParole();
        int g = generation;
        String lang = langue[1 - cote];
        String phrase = "en".equals(lang) ? "Hello, this is how I will sound."
                : "fr".equals(lang) ? "Bonjour, voici ma voix en français." : essai(lang);
        parole.post(() -> {
            try {
                lecteur.ouvrir(moteur.frequenceVoix());
                if (moteur.dire(phrase, lang, sid, vitesse, ETAPES_VOIX, m -> g == generation && lecteur.ecrire(m)) <= 0)
                    throw new IllegalStateException("Supertonic absent");
                if (g == generation) lecteur.attendre();
            } catch (RuntimeException e) {
                Log.w(LectureVoix.TAG, "Duo : essai de voix", e);
                ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, "La voix n’a pas pu être lue.", Toast.LENGTH_SHORT).show(); });
            }
        });
    }

    /** Phrase d'essai de la voix dans la langue de l'invité. */
    static String essai(String lang) {
        switch (lang) {
            case "es": return "Hola, así sonará mi voz.";
            case "de": return "Hallo, so klingt meine Stimme.";
            case "it": return "Ciao, ecco come suonerà la mia voce.";
            case "pt": return "Olá, é assim que a minha voz vai soar.";
            case "nl": return "Hallo, zo klinkt mijn stem.";
            case "pl": return "Cześć, tak będzie brzmiał mój głos.";
            case "sv": return "Hej, så här kommer min röst att låta.";
            case "ru": return "Привет, вот так будет звучать мой голос.";
            case "uk": return "Привіт, ось так звучатиме мій голос.";
            default: return endonyme(lang) + ".";
        }
    }

    /* ---------- Affichage ---------- */

    private void rafraichir() {
        if (maree == null || moitie[MOI] == null || moteur == null) return;
        int traduit = -1;
        for (int c = 0; c < 2; c++) {
            Tour t = tours[c];
            if (enCours.get(c) > 0 || voixEnFile.get(c) > 0 || (t != null && !t.fini && micCote != c)) traduit = c;
        }
        Scene s = Scene.duo(!echec && moteur.pret() && !enChargement(), mainsLibres, micCote, enAttente, parleCote, voixPartie, traduit);
        scene = s;
        if (s.couleur == Scene.AUCUNE) maree.vider(s.vitesse);
        else maree.aller(s.couleur == MOI ? u.moi : s.couleur == INVITE ? u.lui : u.muted,
                s.couleur == MOI ? u.moi2 : s.couleur == INVITE ? u.lui2 : u.muted, s.haut, s.bas, s.houle, s.vitesse);
        for (int c = 0; c < 2; c++) moitie[c].etat(s.etat[c], s.bouton[c]);
    }

    private void afficher(Tour t) {
        for (int c = 0; c < 2; c++) {
            if (t.vues[c] == null) {
                t.vues[c] = moitie[c].bulle();
                t.vues[c].ligne.setOnClickListener(v -> ouvrirPhrase(t));
            }
            Bulle b = t.vues[c];
            boolean sienne = t.auteur == c;
            String principal = sienne ? t.original : t.traduction;
            String detail = sienne ? t.traduction : t.original;
            b.principal.setText(principal.isEmpty() ? "…" : principal);
            b.detail.setText(detail);
            b.detail.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
            b.ligne.setAlpha(1f);
            moitie[c].defiler();
        }
    }

    private void retirer(Tour t) {
        for (int c = 0; c < 2; c++) if (t.vues[c] != null) {
            ViewGroup p = (ViewGroup) t.vues[c].ligne.getParent();
            if (p != null) p.removeView(t.vues[c].ligne);
            moitie[c].vide();
        }
    }

    private static final class Tour {
        final int auteur;
        final String de, vers;
        final boolean parLeTexte;
        /** Génération à la création : couperParole() annule aussi les tours encore en traduction. */
        final int generation;
        String original = "", traduction = "";
        final ArrayList<String> aDire = new ArrayList<>();
        final ArrayList<float[]> reste = new ArrayList<>();
        /** Voix calculée pendant le tour, par traduction (voir preparer). */
        final ConcurrentHashMap<String, List<Morceau>> prets = new ConcurrentHashMap<>();
        final Bulle[] vues = new Bulle[2];
        volatile boolean fini;
        Tour(int a, String source, String cible, int g) {
            auteur = a;
            generation = g;
            de = source;
            vers = cible;
            parLeTexte = !("fr".equals(source) && "en".equals(cible)) && !("en".equals(source) && "fr".equals(cible));
        }
    }

    /** Une phrase à dire et sa voix calculée à l'avance (null : à calculer au moment de la dire). */
    private static final class Morceau {
        final String phrase;
        final Future<Pret> pret;
        Morceau(String p, Future<Pret> f) { phrase = p; pret = f; }
    }

    private static final class Pret {
        final int sid, rate;
        final float vitesse;
        final float[] son;
        Pret(int s, float v, int r, float[] x) { sid = s; vitesse = v; rate = r; son = x; }
    }

    private static final class Bulle {
        LinearLayout ligne;
        TextView principal, detail;
    }

    /**
     * Une moitié de l'écran : en haut la langue et l'état, au milieu ce qui se dit, en bas le
     * bouton. Le fond est transparent, la marée passe derrière.
     */
    private final class Moitie {
        final int cote;
        final LinearLayout racine, liste;
        final ScrollView defil;
        final TextView aide, titre, etat;
        final Pilule bouton, mode;
        private String[] mots;

        Moitie(int c) {
            cote = c;
            racine = u.stack(true);
            racine.setGravity(Gravity.TOP);
            racine.setPadding(u.dp(18), u.dp(8), u.dp(18), u.dp(14));
            LinearLayout tete = u.stack(false);
            titre = u.text("", 15, u.ink, true);
            titre.setGravity(Gravity.CENTER_VERTICAL);
            titre.setBackground(u.press(0, 20));
            titre.setPadding(0, 0, u.dp(10), 0);
            titre.setSingleLine(true);
            titre.setOnClickListener(v -> choisirLangue());
            u.add(tete, titre, AUTO, u.dp(44), 0, 0);
            etat = u.text("", 15, u.ink, true);
            etat.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            etat.setSingleLine(true);
            etat.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (c == MOI) etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            u.add(tete, etat, 0, u.dp(44), 1, 0);
            if (c == MOI) {
                TextView plus = u.text("⋯", 22, u.ink, true);
                plus.setGravity(Gravity.CENTER);
                plus.setBackground(u.press(0, 22));
                plus.setContentDescription("Réglages de Duo : voix, débit, sens de l’écran, effacer, fermer");
                plus.setOnClickListener(v -> ouvrirMenu());
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(44), u.dp(44));
                p.setMarginStart(u.dp(4));
                p.setMarginEnd(-u.dp(10));
                tete.addView(plus, p);
            }
            u.add(racine, tete, ALL, AUTO, 0, 0);
            defil = new ScrollView(Duo.this);
            defil.setFillViewport(true);
            defil.setVerticalScrollBarEnabled(false);
            liste = u.stack(true);
            liste.setGravity(Gravity.TOP);
            aide = u.text("", 17, u.doux, false);
            aide.setLineSpacing(u.dp(4), 1f);
            u.add(liste, aide, 0);
            defil.addView(liste, ALL, AUTO);
            u.add(racine, defil, ALL, 0, 1, 2);
            LinearLayout bas = u.stack(false);
            bouton = new Pilule(u, R.drawable.micro, "", null, u.bouton, u.boutonTexte, 17);
            bouton.setOnClickListener(v -> appui(cote));
            u.add(bas, bouton, 0, u.dp(54), 1, 0);
            if (c == MOI) {
                // Les deux façons de se parler, visibles : elles étaient cachées dans le menu.
                mode = new Pilule(u, R.drawable.i_voix, "", null, u.creux, u.ink, 14);
                mode.setOnClickListener(v -> basculerMode());
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(AUTO, u.dp(54));
                p.setMarginStart(u.dp(8));
                bas.addView(mode, p);
            } else mode = null;
            u.add(racine, bas, ALL, AUTO, 0, 8);
            majTextes();
        }

        /** Textes de la moitié, dans la langue de celui qui la lit. */
        void majTextes() {
            String inv = langue[INVITE];
            mots = Mots.de(langue[cote]);
            if (cote == MOI) {
                titre.setText("Français  ›  " + Langues.nom(inv) + "  ▾");
                titre.setContentDescription("Je parle français, l’invité parle " + nomMinuscule(inv) + ". Toucher pour changer sa langue.");
                aide.setText("Touche Parler. Duo le dira en " + nomMinuscule(inv) + ", puis te traduira la réponse. Touche une phrase pour la réécouter ou la corriger.");
            } else {
                titre.setText(endonyme(inv) + "  ▾");
                titre.setContentDescription("Langue de l’invité : " + nomMinuscule(inv) + ". Toucher pour changer.");
                aide.setText("en".equals(inv) ? "Tap Speak. Duo will say it in French."
                        : endonyme(inv) + "  ›  🔊  Français");
            }
        }

        void etat(int e, int action) {
            boolean moi = cote == MOI;
            etat.setText(e == Scene.ECOUTE ? mots[Mots.ECOUTE] : e == Scene.TRADUCTION ? mots[Mots.TRADUCTION]
                    : e == Scene.PAROLE ? mots[Mots.DUO_PARLE] : e == Scene.ATTENTE ? mots[Mots.ATTENTE]
                    : e == Scene.LIBRE ? (moi ? "Mains libres" : mots[Mots.ECOUTE])
                    : e == Scene.PREPARATION ? (moi ? echec ? "Voix indisponibles" : "Préparation…" : "…") : "");
            int icone = action == Scene.TERMINER ? R.drawable.valider
                    : action == Scene.COUPER || action == Scene.ARRETER ? R.drawable.stop : R.drawable.micro;
            String mot = action == Scene.TERMINER ? mots[Mots.TERMINER]
                    : action == Scene.COUPER ? mots[Mots.COUPER]
                    : action == Scene.ARRETER ? (moi ? "Arrêter" : mots[Mots.COUPER]) : mots[Mots.PARLER];
            bouton.dire(icone, mot, moi ? (action == Scene.TERMINER ? "Terminé : traduire ma phrase"
                    : action == Scene.COUPER ? "Couper la voix de Duo"
                    : action == Scene.ARRETER ? "Arrêter les mains libres" : "Parler en français") : mot);
            bouton.attente(action == Scene.PATIENTER);
            if (mode != null) mode.dire(mainsLibres ? R.drawable.micro : R.drawable.i_voix, mainsLibres ? "Chacun son tour" : "Mains libres",
                    mainsLibres ? "Revenir à chacun son tour" : "Mains libres : Duo reconnaît qui parle, sans toucher l’écran");
        }

        Bulle bulle() {
            if (aide.getParent() != null) liste.removeView(aide);
            // Les échanges passés s'effacent un peu : on lit d'abord ce qui vient d'être dit.
            for (int i = 0; i < liste.getChildCount(); i++) {
                View v = liste.getChildAt(i);
                v.setAlpha(.62f);
                if (v.getTag() instanceof Bulle) ((Bulle) v.getTag()).principal.setTextSize(16);
            }
            Bulle b = new Bulle();
            b.ligne = u.stack(true);
            b.ligne.setTag(b);
            b.ligne.setBackground(u.press(0, 12));
            b.ligne.setFocusable(true);
            b.principal = u.text("…", 22, u.ink, true);
            b.principal.setLineSpacing(u.dp(3), 1f);
            b.detail = u.text("", 14, u.doux, false);
            u.add(b.ligne, b.principal, ALL, AUTO, 0, 0);
            u.add(b.ligne, b.detail, ALL, AUTO, 0, 4);
            u.add(liste, b.ligne, ALL, AUTO, 0, liste.getChildCount() == 0 ? 4 : 14);
            return b;
        }

        void vide() { if (liste.getChildCount() == 0) u.add(liste, aide, 0); }

        void defiler() { defil.post(() -> defil.fullScroll(View.FOCUS_DOWN)); }
    }

    static Intent intention(android.content.Context c) {
        return new Intent(c, Duo.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
}
