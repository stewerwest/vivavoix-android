package fr.parlance.clavier;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * La voix de Duo pour mes phrases : la mienne, enregistrée en dix secondes, une voix choisie
 * d'après la mienne, ou l'une des dix voix, femme ou homme. Toucher une voix la fait entendre.
 * L'enregistrement reste dans le dossier privé de l'application.
 */
public final class VoixDuo extends Ecran {
    private static final int SECONDES = 10;
    private static final String A_LIRE = "« Ce matin, j’ai pris le train de sept heures, il faisait encore nuit "
            + "et le quai était presque vide. J’ai pensé à toi en voyant la mer. »";

    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread fil;
    private Handler travail;
    private Interprete moteur;
    private final Lecteur lecteur = new Lecteur();
    private volatile int essai;
    private volatile Prise prise;
    private long debut;
    private int choix;
    private String invite;
    private Maree maree;
    private TextView etat, note, effacer;
    private Pilule enregistrer, mienne, auto;
    private final Pilule[] voix = new Pilule[10];

    /** Une ligne pour l'accueil. */
    static String resume(Context c) {
        int v = c.getSharedPreferences("duo", MODE_PRIVATE).getInt("voix0", -1);
        return v < 0 ? "Automatique, d’après la tienne" : v == Duo.CLONE ? "Ma voix" : Timbre.nom(v);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("duo", MODE_PRIVATE);
        choix = prefs.getInt("voix0", -1);
        invite = prefs.getString("invite", "en");
        moteur = Interprete.ouvrir(getAssets());
        fil = new HandlerThread("voix-duo");
        fil.start();
        travail = new Handler(fil.getLooper());
        travail.post(() -> {
            try { moteur.preparerVoix(); }
            catch (Throwable e) { Log.w(LectureVoix.TAG, "Voix de Duo : chargement", e); }
        });

        // La marée passe derrière la page, qui devient transparente.
        FrameLayout fond = new FrameLayout(this);
        fond.setBackgroundColor(u.surface);
        maree = new Maree(this, false);
        ((android.view.ViewGroup) cadre.getParent()).removeView(cadre);
        cadre.setBackground(null);
        scroll.setBackground(null);
        fond.addView(maree, ALL, ALL);
        fond.addView(cadre, ALL, ALL);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setStatusBarColor(0);
            getWindow().setNavigationBarColor(0);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        setContentView(fond);

        navigation("La voix de Duo");
        etat = u.text("", 15, u.ink, false);
        etat.setLineSpacing(u.dp(3), 1f);
        etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(page, etat, 18);
        TextView phrase = u.text(A_LIRE, 21, u.ink, true);
        phrase.setLineSpacing(u.dp(4), 1f);
        u.add(page, phrase, 12);
        enregistrer = new Pilule(u, R.drawable.micro, "", null, u.creux, u.ink, 16);
        enregistrer.setOnClickListener(v -> basculer());
        u.add(page, enregistrer, ALL, u.dp(52), 0, 22);
        effacer = u.text("Effacer mon enregistrement", 14, u.doux, true);
        effacer.setGravity(Gravity.CENTER);
        effacer.setMinHeight(u.dp(44));
        effacer.setBackground(u.press(0, 22));
        effacer.setOnClickListener(v -> confirmerEffacement());
        u.add(page, effacer, ALL, u.dp(44), 0, 2);

        LinearLayout deux = u.stack(false);
        mienne = choix(deux, "Ma voix", Duo.CLONE, false);
        auto = choix(deux, "Automatique", -1, true);
        u.add(page, deux, ALL, u.dp(50), 0, 16);
        for (int g = 0; g < 2; g++) {
            LinearLayout l = u.stack(false);
            u.add(l, u.text(g == 0 ? "Femme" : "Homme", 15, u.ink, true), u.dp(66), AUTO, 0, 0);
            for (int i = 0; i < 5; i++) {
                int sid = g * 5 + i;
                voix[sid] = choix(l, String.valueOf(i + 1), sid, i > 0);
                voix[sid].setPadding(0, 0, 0, 0);
            }
            u.add(page, l, ALL, u.dp(46), 0, g == 0 ? 14 : 8);
        }
        note = u.text("", 14, u.doux, false);
        note.setLineSpacing(u.dp(3), 1f);
        u.add(page, note, 16);
        afficher();
    }

    private Pilule choix(LinearLayout l, String texte, int valeur, boolean espace) {
        Pilule p = new Pilule(u, 0, texte, valeur >= 0 && valeur < 10 ? Timbre.nom(valeur) : texte, u.creux, u.ink, 15);
        p.setOnClickListener(v -> prendre(valeur));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ALL, 1);
        lp.setMarginStart(espace ? u.dp(6) : 0);
        l.addView(p, lp);
        return p;
    }

    private void marquer(Pilule p, boolean oui) {
        p.couleurs(oui ? u.bouton : u.creux, oui ? u.boutonTexte : u.ink);
        p.setSelected(oui);
    }

    private boolean enregistree() { return MaVoix.existe(getFilesDir()); }

    private void afficher() {
        boolean la = enregistree();
        marquer(mienne, choix == Duo.CLONE);
        marquer(auto, choix < 0);
        for (int i = 0; i < 10; i++) marquer(voix[i], choix == i);
        if (prise == null) {
            etat.setText(la ? "Ta voix est enregistrée. Pour la refaire, lis ces phrases pendant dix secondes."
                    : "Pour que Duo prenne ta voix, lis ces phrases pendant dix secondes, au calme.");
            enregistrer.dire(R.drawable.micro, la ? "Refaire l’enregistrement" : "Enregistrer ma voix", null);
        }
        effacer.setVisibility(la && prise == null ? View.VISIBLE : View.GONE);
        String langue = Langues.nom(invite).toLowerCase(java.util.Locale.FRENCH);
        note.setText(choix < 0 ? "Automatique : homme ou femme, selon la voix entendue."
                : choix != Duo.CLONE ? "Duo dira tes phrases avec cette voix."
                : "en".equals(invite) ? (la ? "Duo imite ta voix en anglais. C’est un peu plus lent que les autres voix."
                        : "Sans enregistrement, Duo apprend ta voix pendant la conversation.")
                : "L’imitation ne parle qu’anglais pour l’instant. En " + langue + ", Duo prend la voix la plus proche de la tienne.");
    }

    private void prendre(int v) {
        if (prise != null) return;
        choix = v;
        prefs.edit().putInt("voix0", v).apply();
        afficher();
        if (v >= 0) faireEntendre(v);
        else taire();
    }

    /* ---------- Entendre une voix ---------- */

    private void taire() {
        essai++;
        lecteur.couper();
    }

    private void faireEntendre(int v) {
        taire();
        final int g = essai;
        final boolean la = enregistree();
        if (v == Duo.CLONE && !la) return;
        travail.post(() -> {
            if (g != essai) return;
            try {
                float[] ref = v == Duo.CLONE ? MaVoix.lire(getFilesDir()) : null;
                String phrase = "en".equals(invite) ? "Hello, this is how I will sound." : Duo.essai(invite);
                if (ref != null && "en".equals(invite) && moteur.cloneDisponible()) {
                    GeneratedAudio a = moteur.cloner(phrase, ref, 1f);
                    if (g != essai) return;
                    lecteur.ouvrir(a.getSampleRate());
                    lecteur.ecrire(a.getSamples());
                } else {
                    int sid = v == Duo.CLONE ? Timbre.choisir(ref == null ? 0 : Timbre.hauteur(ref, Interprete.RATE), -1) : v;
                    moteur.preparerVoix();
                    lecteur.ouvrir(moteur.frequenceVoix());
                    if (moteur.dire(phrase, invite, sid, 1f, Duo.ETAPES_VOIX, m -> g == essai && lecteur.ecrire(m)) <= 0)
                        throw new IllegalStateException("Supertonic absent");
                }
                if (g == essai) lecteur.attendre();
            } catch (RuntimeException e) {
                Log.w(LectureVoix.TAG, "Voix de Duo : essai", e);
                ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, "Cette voix n’a pas pu être lue.", Toast.LENGTH_LONG).show(); });
            }
        });
    }

    /* ---------- Enregistrer la mienne ---------- */

    private void basculer() {
        if (prise != null) {
            prise.annuler();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 6);
            return;
        }
        taire();
        final Prise p = new Prise();
        prise = p;
        debut = 0;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        enregistrer.dire(R.drawable.stop, "Arrêter", "Arrêter l’enregistrement");
        effacer.setVisibility(View.GONE);
        etat.setText("Un instant, le micro s’ouvre.");
        new Thread(() -> {
            String erreur = null;
            boolean arrete = false;
            try {
                float[] x = p.lire(new Prise.Etat() {
                    @Override public void pret() { ui.post(() -> { debut = SystemClock.uptimeMillis(); avancer(p); }); }
                    @Override public void niveau(float rms) { ui.post(() -> maree.niveau(Math.min(1f, rms * 9))); }
                });
                float[] net = Texte.rogner(x, Interprete.RATE);
                if (net.length < MaVoix.MINIMUM || Timbre.hauteur(net, Interprete.RATE) <= 0)
                    erreur = "Je t’ai mal entendu. Rapproche le téléphone et lis tout haut, sans t’arrêter.";
                else MaVoix.ecrire(getFilesDir(), net);
            } catch (CancellationException e) {
                arrete = true;
            } catch (Prise.Probleme e) {
                erreur = e.getMessage();
            } catch (IOException e) {
                erreur = "L’enregistrement n’a pas pu être gardé. Libère un peu de place et recommence.";
            } catch (Exception e) {
                erreur = "L’enregistrement a échoué. Recommence.";
            }
            final String e = erreur;
            final boolean a = arrete;
            ui.post(() -> finir(p, e, a));
        }, "ma-voix").start();
    }

    /** Compte à rebours : la couleur monte avec les secondes, l'écran est plein à la fin. */
    private void avancer(Prise p) {
        if (prise != p || isDestroyed()) return;
        long ms = SystemClock.uptimeMillis() - debut;
        int reste = (int) Math.ceil(SECONDES - ms / 1000f);
        if (reste <= 0) {
            etat.setText("Vérification…");
            maree.aller(u.moi, u.moi2, 0f, 1f, 1.5f, .08f);
            p.terminer();
            return;
        }
        etat.setText("Continue à lire, encore " + reste + " s.");
        maree.aller(u.moi, u.moi2, 1f - Math.min(1f, (ms + 700) / (SECONDES * 1000f)), 1f, 2f, .05f);
        ui.postDelayed(() -> avancer(p), 200);
    }

    private void finir(Prise p, String erreur, boolean arrete) {
        if (prise != p) return;
        prise = null;
        if (isDestroyed()) return;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        maree.vider(.07f);
        if (erreur == null && !arrete) {
            choix = Duo.CLONE;
            prefs.edit().putInt("voix0", choix).apply();
        }
        afficher();
        if (erreur != null) etat.setText(erreur);
        else if (arrete) etat.setText(enregistree() ? "Enregistrement arrêté. Ta voix précédente est gardée." : "Enregistrement arrêté.");
        else {
            etat.setText("Ta voix est prête. Écoute-la.");
            faireEntendre(Duo.CLONE);
        }
    }

    private void confirmerEffacement() {
        new AlertDialog.Builder(this).setTitle("Effacer ta voix enregistrée ?")
                .setMessage("Duo choisira une voix d’après la tienne. Tu pourras enregistrer de nouveau quand tu veux.")
                .setPositiveButton("Effacer", (d, i) -> {
                    taire();
                    if (!MaVoix.effacer(getFilesDir())) {
                        Toast.makeText(this, "L’enregistrement n’a pas pu être effacé.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (choix == Duo.CLONE) {
                        choix = -1;
                        prefs.edit().putInt("voix0", -1).apply();
                    }
                    afficher();
                }).setNegativeButton("Garder", null).show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) basculer();
        else etat.setText("Autorise le micro pour enregistrer ta voix.");
    }

    @Override protected void onPause() {
        super.onPause();
        if (prise != null) prise.annuler();
        taire();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (prise != null) prise.annuler();
        taire();
        travail.post(lecteur::fermer);
        fil.quitSafely();
        Interprete.fermer();
    }
}
