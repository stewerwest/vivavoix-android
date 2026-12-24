package fr.parlance.clavier;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import java.io.File;
import java.util.ArrayList;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * Vocal traduit : j'enregistre en français, Duo écrit, traduit et redit le message
 * en anglais (voix de synthèse ou ma propre voix clonée), puis je l'envoie comme un
 * fichier audio dans l'app de mon choix. Tout est calculé sur le téléphone.
 */
public final class Vocal extends Ecran {
    private static final int FR_EN = 0, EN_FR = 1, FR_AUTRE = 2, SANS = 3;
    private static final String[] SENS = {"FR → EN", "EN → FR", "FR → …", "Sans traduction"};

    private SharedPreferences prefs;
    private Interprete moteur;
    private final Lecteur lecteur = new Lecteur();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread fil, filLecture;
    private Handler travail, lecture;
    private volatile Micro micro;
    private int sens, voixChoisie;
    /** Langue d'arrivée du sens « FR → … » : traduite par le texte (packs Bergamot). */
    private String autre;
    private volatile boolean erreurPont;
    private boolean enregistre;
    private long debut;
    private final ArrayList<float[]> phrases = new ArrayList<>();
    private float[] brut;
    private String original = "", traduit = "";
    private GeneratedAudio voix;
    private String cleVoix = "";
    private volatile int generation, jeton;
    /** Langue dans laquelle {@code traduit} a été produit : la voix suit le texte, pas le bouton. */
    private String langueTraduit = "";
    private int attente;

    private Pilule bouton;
    private TextView minuteur, texteOriginal, etat, choixVoix;
    private TextView[] puces = new TextView[4];
    private EditText traduction;
    private LinearLayout carteTraduction, actions;
    private View jauge;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("duo", MODE_PRIVATE);
        sens = prefs.getInt("sensVocal", FR_EN);
        autre = prefs.getString("autreVocal", "");
        if (sens < 0 || sens > SANS || (sens == FR_AUTRE && !Duo.PAR_LE_TEXTE.contains(autre))) sens = FR_EN;
        voixChoisie = prefs.getInt("voixVocal", -1);
        moteur = Interprete.ouvrir(getAssets());
        fil = new HandlerThread("vocal");
        fil.start();
        travail = new Handler(fil.getLooper());
        filLecture = new HandlerThread("vocal-lecture");
        filLecture.start();
        lecture = new Handler(filLecture.getLooper());
        travail.post(() -> {
            try {
                moteur.preparer();
                if (sens == FR_AUTRE) moteur.preparerParakeet();
            } catch (Throwable e) { ui.post(() -> etat("Les voix hors ligne n’ont pas pu se charger.")); }
            ui.post(this::majBouton);
        });
        Partage.menage(this);

        navigation("Vocal traduit");
        LinearLayout c = carte(14, 14);
        u.add(c, u.text("Enregistre un message : Duo le traduit et le redit dans l’autre langue. "
                + "Tu l’envoies ensuite comme un vocal, dans l’app de ton choix.", 14, u.muted, false), 0);
        LinearLayout ligne = u.stack(false);
        for (int i = 0; i < 4; i++) {
            final int s = i;
            TextView t = u.text(SENS[i], 13, u.ink, true);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(u.dp(42));
            t.setPadding(u.dp(4), 0, u.dp(4), 0);
            t.setOnClickListener(v -> {
                if (enregistre) return;
                if (s == FR_AUTRE) { choisirAutre(); return; }
                choisirSens(s);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, u.dp(42), s == SANS ? 1.4f : 1);
            p.setMarginEnd(u.dp(i < 3 ? 6 : 0));
            ligne.addView(t, p);
            puces[i] = t;
        }
        u.add(c, ligne, 12);

        bouton = new Pilule(u, R.drawable.micro, "", null, u.bouton, u.boutonTexte, 18);
        bouton.setOnClickListener(v -> basculer());
        u.add(c, bouton, ALL, u.dp(64), 0, 14);
        jauge = new View(this);
        jauge.setBackground(u.bg(u.moi, 2));
        jauge.setPivotX(0);
        jauge.setScaleX(0);
        u.add(c, jauge, ALL, u.dp(3), 0, 6);
        minuteur = u.text("", 13, u.muted, true);
        minuteur.setGravity(Gravity.CENTER);
        u.add(c, minuteur, 4);

        rubrique("Ce que tu as dit");
        LinearLayout o = carte(8, 14);
        texteOriginal = u.text("Rien pour l’instant.", 16, u.ink, false);
        texteOriginal.setTextIsSelectable(true);
        u.add(o, texteOriginal, 0);

        rubrique("Message envoyé");
        carteTraduction = carte(8, 14);
        traduction = new EditText(this);
        traduction.setTextColor(u.ink);
        traduction.setHintTextColor(u.muted);
        traduction.setHint("La traduction apparaîtra ici.");
        traduction.setTextSize(18);
        traduction.setBackground(null);
        traduction.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        traduction.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        u.add(carteTraduction, traduction, 0);
        u.add(carteTraduction, u.text("Tu peux corriger le texte : la voix est recréée à partir de ce qui est écrit.", 12, u.muted, false), 4);
        choixVoix = u.button("", 0, u.accent, v -> choisirVoix());
        u.add(carteTraduction, choixVoix, ALL, AUTO, 0, 8);

        actions = u.stack(true);
        TextView ecouter = u.button("Écouter le vocal", u.creux, u.ink, v -> preparerVoix(false));
        u.pictogramme(ecouter, R.drawable.i_voix, u.ink);
        u.add(actions, ecouter, ALL, AUTO, 0, 0);
        TextView envoyer = u.button("Envoyer le vocal", u.bouton, u.boutonTexte, v -> preparerVoix(true));
        u.pictogramme(envoyer, R.drawable.i_bulle, u.boutonTexte);
        u.add(actions, envoyer, ALL, AUTO, 0, 8);
        TextView brutBouton = u.button("Envoyer mon enregistrement d’origine", 0, u.muted, v -> envoyerOriginal());
        u.add(actions, brutBouton, ALL, AUTO, 0, 4);
        u.add(page, actions, 14);
        etat = u.text("", 13, u.muted, false);
        etat.setGravity(Gravity.CENTER);
        u.add(page, etat, 8);
        TextView note = u.text("Aucun envoi automatique. Le fichier est créé sur le téléphone, puis effacé du cache après 24 h.",
                12, u.muted, false);
        note.setGravity(Gravity.CENTER);
        u.add(page, note, 10);
        majSens();
        majBouton();
        majVoix();
        actions.setVisibility(View.GONE);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 5);
    }

    @Override protected void onPause() {
        super.onPause();
        if (micro != null) micro.arreter();
        couperLecture();
    }

    private void couperLecture() {
        jeton++;
        lecteur.couper();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        generation++;
        if (micro != null) micro.arreter();
        couperLecture();
        fil.quitSafely();
        lecture.post(lecteur::fermer);
        filLecture.quitSafely();
        Interprete.fermer();
    }

    private String source() { return sens == EN_FR ? "en" : "fr"; }
    private String cible() {
        return sens == FR_EN ? "en" : sens == EN_FR ? "fr" : sens == FR_AUTRE ? autre : source();
    }

    private void choisirSens(int s) {
        sens = s;
        prefs.edit().putInt("sensVocal", s).apply();
        majSens();
        retraduire();
    }

    /** « FR → … » : les langues dont les packs de traduction sont installés. */
    private void choisirAutre() {
        if (!Pont.compatible()) {
            Toast.makeText(this, "Cette traduction demande la traduction de texte de Vivavoix (Android 10 ou plus).",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Pont.liste(this, d -> {
            if (isFinishing() || isDestroyed() || enregistre) return;
            java.util.ArrayList<String> installees = d.getStringArrayList("installed");
            final java.util.ArrayList<String> codes = new java.util.ArrayList<>();
            if (installees != null && installees.contains("fr"))
                for (String c : Duo.PAR_LE_TEXTE) if (installees.contains(c)) codes.add(c);
            String[] noms = new String[codes.size() + 1];
            for (int i = 0; i < codes.size(); i++) noms[i] = Langues.nom(codes.get(i));
            noms[codes.size()] = "Ajouter une langue…";
            new android.app.AlertDialog.Builder(this).setTitle("Traduire le vocal en")
                    .setItems(noms, (dlg, i) -> {
                        if (enregistre) return;
                        if (i == codes.size()) {
                            Toast.makeText(this, "Installe le français et la langue voulue, puis reviens ici.",
                                    Toast.LENGTH_LONG).show();
                            startActivity(new android.content.Intent(this, GestionLangues.class));
                            return;
                        }
                        autre = codes.get(i);
                        erreurPont = false;
                        prefs.edit().putString("autreVocal", autre).apply();
                        if (moteur.parakeetDisponible()) travail.post(() -> {
                            try { moteur.preparerParakeet(); } catch (Throwable ignored) { /* Canary prend le relais. */ }
                        });
                        choisirSens(FR_AUTRE);
                    }).show();
        });
    }

    /** Fil de travail : texte d'origine et traduction d'une phrase. */
    private String[] traiter(float[] audio, String de, String vers) {
        boolean direct = ("fr".equals(de) && "en".equals(vers)) || ("en".equals(de) && "fr".equals(vers));
        if (!direct && !de.equals(vers)) {
            String o = moteur.transcrire(audio, de);
            String t = Interprete.traduireTexte(this, o, de, vers, e -> {
                if (!erreurPont) Toast.makeText(this, e, Toast.LENGTH_LONG).show();
                erreurPont = true;
            });
            return new String[]{o, t};
        }
        String o = moteur.ecouter(audio, de, de);
        return new String[]{o, de.equals(vers) ? o : moteur.ecouter(audio, de, vers)};
    }

    private void majSens() {
        puces[FR_AUTRE].setText(sens == FR_AUTRE || !autre.isEmpty()
                ? "FR → " + (autre.isEmpty() ? "…" : autre.toUpperCase(java.util.Locale.ROOT)) : SENS[FR_AUTRE]);
        for (int i = 0; i < 4; i++) {
            boolean actif = i == sens;
            puces[i].setBackground(u.press(actif ? u.tint : u.paper, 14));
            puces[i].setTextColor(actif ? u.accent : u.muted);
        }
        carteTraduction.setVisibility(sens == SANS ? View.GONE : View.VISIBLE);
        majVoix();
    }

    private void majBouton() {
        bouton.couleurs(enregistre ? u.moi : u.bouton, enregistre ? u.ink : u.boutonTexte);
        bouton.dire(enregistre ? R.drawable.stop : R.drawable.micro, enregistre ? "Arrêter l’enregistrement"
                : !moteur.pret() ? "Préparation des voix…"
                : brut == null ? "Enregistrer un message" : "Recommencer l’enregistrement", null);
    }

    private boolean cloneUtilisable() { return "en".equals(cible()) && moteur.cloneDisponible(); }

    private void majVoix() {
        if (choixVoix == null) return;
        String nom = voixChoisie == Duo.CLONE && cloneUtilisable() ? "Ma propre voix (clonée)"
                : voixChoisie >= 0 && voixChoisie < 10 ? Timbre.nom(voixChoisie)
                : "Automatique (" + Timbre.nom(voixAuto()) + ")";
        choixVoix.setText("Voix : " + nom + "  ›");
    }

    private int voixAuto() {
        float h = brut == null ? 0 : Timbre.hauteur(Texte.joindre(phrases, 0), Interprete.RATE);
        return Timbre.choisir(h, -1);
    }

    private int voixEffective() {
        if (voixChoisie == Duo.CLONE) return cloneUtilisable() ? Duo.CLONE : voixAuto();
        return voixChoisie >= 0 && voixChoisie < 10 ? voixChoisie : voixAuto();
    }

    private void choisirVoix() {
        boolean clone = cloneUtilisable();
        String[] noms = new String[11 + (clone ? 1 : 0)];
        noms[0] = "Automatique : homme ou femme d’après ma voix";
        for (int i = 0; i < 10; i++) noms[i + 1] = Timbre.nom(i);
        if (clone) noms[11] = "Ma propre voix, clonée (anglais, plus lent)";
        int actuel = voixChoisie < 0 ? 0 : voixChoisie == Duo.CLONE ? (clone ? 11 : 0) : voixChoisie + 1;
        new android.app.AlertDialog.Builder(this).setTitle("Voix du vocal")
                .setSingleChoiceItems(noms, actuel, (d, i) -> {
                    voixChoisie = i == 0 ? -1 : i == 11 ? Duo.CLONE : i - 1;
                    prefs.edit().putInt("voixVocal", voixChoisie).apply();
                    majVoix();
                    d.dismiss();
                }).show();
    }

    private void etat(String s) { etat.setText(s); }

    /* ---------- Enregistrement ---------- */

    private void basculer() {
        if (enregistre) { if (micro != null) micro.arreter(); return; }
        if (!moteur.pret()) { Toast.makeText(this, "Préparation des voix…", Toast.LENGTH_SHORT).show(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 5);
            return;
        }
        couperLecture();
        generation++;
        final int g = generation;
        phrases.clear();
        brut = null;
        original = "";
        traduit = "";
        voix = null;
        cleVoix = "";
        attente = 0;
        texteOriginal.setText("…");
        traduction.setText("");
        actions.setVisibility(View.GONE);
        enregistre = true;
        debut = System.currentTimeMillis();
        majBouton();
        tic();
        final String de = source(), vers = cible();
        langueTraduit = vers;
        micro = new Micro(getAssets(), new Micro.Ecoute() {
            @Override public void niveau(float n) { ui.post(() -> jauge.setScaleX(Math.min(1, n))); }
            @Override public void phrase(float[] audio, boolean fin) {
                ui.post(() -> { phrases.add(audio); attente++; });
                travail.post(() -> {
                    String[] r = traiter(audio, de, vers);
                    String o = r[0], t = r[1];
                    ui.post(() -> {
                        if (g != generation) return;
                        original = Texte.suite(original, o);
                        traduit = Texte.suite(traduit, t);
                        texteOriginal.setText(original.isEmpty() ? "…" : original);
                        traduction.setText(traduit);
                        attente--;
                        if (!enregistre && attente == 0) conclure();
                    });
                });
            }
            @Override public void termine(float[] tout, boolean entendu) {
                ui.post(() -> {
                    if (g != generation) return;
                    enregistre = false;
                    brut = Texte.rogner(tout, Interprete.RATE);
                    jauge.setScaleX(0);
                    majBouton();
                    if (!entendu) { texteOriginal.setText("Rien entendu. Rapproche le téléphone et recommence."); return; }
                    if (attente == 0) conclure(); else etat("Traduction…");
                });
            }
            @Override public void erreur(String m) { ui.post(() -> Toast.makeText(Vocal.this, m, Toast.LENGTH_LONG).show()); }
        }, 0, true);
        micro.demarrer();
    }

    private void tic() {
        if (!enregistre) { minuteur.setText(brut == null ? "" : duree(brut.length / (float) Interprete.RATE)); return; }
        minuteur.setText("● " + duree((System.currentTimeMillis() - debut) / 1000f));
        ui.postDelayed(this::tic, 250);
    }

    private static String duree(float s) {
        int t = Math.round(s);
        return String.format(java.util.Locale.FRANCE, "%d:%02d", t / 60, t % 60);
    }

    private void conclure() {
        etat(original.isEmpty() ? "Rien de compréhensible : recommence plus près du micro." : "");
        actions.setVisibility(View.VISIBLE);
        majVoix();
        minuteur.setText(brut == null ? "" : duree(brut.length / (float) Interprete.RATE));
    }

    /** Change de sens après coup : recalcule la traduction à partir des mêmes phrases. */
    private void retraduire() {
        if (phrases.isEmpty() || enregistre) return;
        generation++;
        final int g = generation;
        final ArrayList<float[]> liste = new ArrayList<>(phrases);
        final String de = source(), vers = cible();
        voix = null;
        cleVoix = "";
        etat("Traduction…");
        travail.post(() -> {
            String o = "", t = "";
            for (float[] a : liste) {
                String[] r = traiter(a, de, vers);
                o = Texte.suite(o, r[0]);
                t = Texte.suite(t, r[1]);
            }
            final String fo = o, ft = t;
            ui.post(() -> {
                if (g != generation) return;
                original = fo;
                traduit = ft;
                langueTraduit = vers;
                texteOriginal.setText(fo.isEmpty() ? "…" : fo);
                traduction.setText(ft);
                conclure();
            });
        });
    }

    /* ---------- Voix et envoi ---------- */

    private void preparerVoix(boolean envoyer) {
        if (sens == SANS) { if (envoyer) envoyerOriginal(); else ecouterAudio(brut, Interprete.RATE); return; }
        String texte = traduction.getText().toString().trim();
        if (texte.isEmpty()) { Toast.makeText(this, "Aucun texte à dire.", Toast.LENGTH_SHORT).show(); return; }
        if (!cible().equals(langueTraduit)) {
            Toast.makeText(this, "Traduction en cours… réessaie dans un instant.", Toast.LENGTH_SHORT).show();
            return;
        }
        final int sid = voixEffective();
        final String lang = langueTraduit;
        final String cle = sid + "|" + lang + "|" + texte;
        if (voix != null && cle.equals(cleVoix)) { suite(envoyer); return; }
        etat(sid == Duo.CLONE ? "Création de la voix clonée… (quelques secondes par phrase)" : "Création de la voix…");
        final int g = generation;
        final float[] ref = Texte.joindre(phrases, 0);
        travail.post(() -> {
            GeneratedAudio a;
            try {
                a = sid == Duo.CLONE ? clone(texte, ref) : moteur.synthese(texte, lang, sid, 1f);
            } catch (RuntimeException e) {
                a = null;
            }
            final GeneratedAudio fa = a;
            ui.post(() -> {
                if (g != generation) return;
                if (fa == null || fa.getSamples().length == 0) { etat("La voix n’a pas pu être créée."); return; }
                voix = fa;
                cleVoix = cle;
                etat("");
                suite(envoyer);
            });
        });
    }

    /** Pocket phrase par phrase : son plafond de durée reste juste même pour un long message. */
    private GeneratedAudio clone(String texte, float[] ref) {
        ArrayList<float[]> parts = new ArrayList<>();
        int rate = 24000;
        for (String p : texte.split("(?<=[.!?])\\s+")) {
            if (p.trim().isEmpty()) continue;
            GeneratedAudio a = moteur.cloner(p.trim(), ref, 1f);
            rate = a.getSampleRate();
            parts.add(a.getSamples());
        }
        return new GeneratedAudio(Texte.joindre(parts, rate / 4), rate);
    }

    private void suite(boolean envoyer) {
        if (envoyer) envoyer(voix.getSamples(), voix.getSampleRate(), "vocal-traduit");
        else ecouterAudio(voix.getSamples(), voix.getSampleRate());
    }

    private void ecouterAudio(float[] s, int rate) {
        if (s == null || s.length == 0) return;
        lecteur.couper();
        final int g = ++jeton;
        lecture.post(() -> {
            if (g != jeton) return;
            try {
                lecteur.ouvrir(rate);
                for (int i = 0; i < s.length && g == jeton; i += rate / 2) {
                    if (!lecteur.ecrire(java.util.Arrays.copyOfRange(s, i, Math.min(s.length, i + rate / 2)))) break;
                }
                if (g == jeton) lecteur.attendre();
            } catch (RuntimeException e) {
                ui.post(() -> { if (!isDestroyed()) etat("Le son n’a pas pu être lu."); });
            }
        });
    }

    private void envoyerOriginal() {
        if (brut == null || brut.length == 0) { Toast.makeText(this, "Rien à envoyer.", Toast.LENGTH_SHORT).show(); return; }
        envoyer(brut, Interprete.RATE, "vocal");
    }

    private void envoyer(float[] s, int rate, String nom) {
        etat("Préparation du fichier…");
        travail.post(() -> {
            File f = new File(Partage.dossier(this), nom + "-" +
                    new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.FRANCE).format(new java.util.Date()) + ".m4a");
            try {
                Aac.ecrire(s, rate, f);
            } catch (Exception e) {
                f.delete();
                ui.post(() -> etat("Le fichier audio n’a pas pu être créé sur cet appareil."));
                return;
            }
            ui.post(() -> {
                etat("");
                android.net.Uri adresse = Partage.adresse(this, f);
                Intent i = new Intent(Intent.ACTION_SEND).setType("audio/mp4")
                        .putExtra(Intent.EXTRA_STREAM, adresse)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(ClipData.newRawUri(nom, adresse));
                try {
                    startActivity(Intent.createChooser(i, "Envoyer le vocal"));
                } catch (RuntimeException e) {
                    Toast.makeText(this, "Aucune app ne peut recevoir ce fichier.", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    static Intent intention(android.content.Context c) {
        return new Intent(c, Vocal.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
}
