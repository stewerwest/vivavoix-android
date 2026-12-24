package fr.parlance.clavier;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/** Choix des langues et gestion manuelle des packs hors ligne. */
public final class GestionLangues extends Ecran {
    private static final int LISTE = Pont.LISTE, INSTALLER = Pont.INSTALLER, SUPPRIMER = Pont.SUPPRIMER;
    private final List<String> proposees = new ArrayList<>();
    private TextView entree, sortie, conseil, voix, etatVoix, francais, lecture, ajouter, retirer,
            inventaire, etatTexte, reessayer;
    private ProgressBar barreVoix, barreTexte;
    private Bundle tailles=new Bundle();
    private boolean chargement, enCours, listePrete;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        navigation("Langues");
        u.add(page, u.text("Sur le clavier, touche la langue cible pour traduire. Touche-la à nouveau pour revenir à la transcription.", 15, u.muted, false), 6);

        LinearLayout choix = carte();
        entree = choix(choix, "Je parle", v -> choisirEntree());
        sortie = choix(choix, "Écrire en", v -> choisirSortie());
        conseil = u.text("", 14, u.muted, false);
        u.add(choix, conseil, 10);

        LinearLayout traduction = carte();
        u.add(traduction, u.text("Traduction de texte", 18, u.ink, true), 0);
        u.add(traduction, u.text("Chaque pack traduit dans les deux sens avec l’anglais. Entre deux autres langues, la traduction passe par l’anglais.", 14, u.muted, false), 6);
        lecture = u.text("Pour traduire les textes en anglais et en français, installe ce pack une seule fois.", 14, u.ink, false);
        u.add(traduction, lecture, 12);
        francais = u.button("Télécharger le français · 74 Mo", u.bouton, u.boutonTexte, v -> appeler(INSTALLER, "fr"));
        u.pictogramme(francais,R.drawable.i_telecharger,u.boutonTexte);
        u.add(traduction, francais, 10);
        inventaire = u.text("", 14, u.success, true);
        u.add(traduction, inventaire, 12);
        ajouter = u.button("Télécharger une langue", u.tint, u.accent, v -> ajouter());
        u.pictogramme(ajouter,R.drawable.i_monde,u.accent);
        u.add(traduction, ajouter, 10);
        retirer = u.button("Supprimer une langue", 0, u.live, v -> retirer());
        u.add(traduction, retirer, 4);
        barreTexte = progression(traduction, true);
        etatTexte = statut(traduction);
        reessayer = u.button("Réessayer", u.tint, u.accent, v -> appeler(LISTE, ""));
        u.add(traduction, reessayer, 8);

        LinearLayout micro = carte();
        u.add(micro, u.text("Reconnaissance vocale", 18, u.ink, true), 0);
        u.add(micro, u.text("Le français, l’anglais, l’espagnol et l’allemand sont intégrés. Un seul pack Whisper permet de parler dans les autres langues.", 14, u.muted, false), 6);
        voix = u.button("", u.tint, u.accent, v -> gererVoix());
        u.add(micro, voix, 12);
        barreVoix = progression(micro, false);
        etatVoix = statut(micro);
        u.add(page, u.text("Le téléchargement utilise ta connexion. Ensuite, tes textes et ta voix sont traités hors ligne sur cet appareil.", 13, u.muted, false), 18);
    }

    private LinearLayout carte() { return carte(16, 16); }

    private TextView choix(LinearLayout carte, String titre, View.OnClickListener action) {
        LinearLayout ligne = u.stack(false);
        u.add(ligne, u.text(titre, 15, u.ink, true), 0, AUTO, 1, 0);
        TextView bouton = u.button("", u.tint, u.accent, action);
        u.add(ligne, bouton, 0, AUTO, 1.6f, 0);
        u.add(carte, ligne, carte.getChildCount() == 0 ? 0 : 10);
        return bouton;
    }

    private TextView statut(LinearLayout carte) {
        TextView texte = u.text("", 14, u.muted, false);
        texte.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        texte.setVisibility(View.GONE);
        u.add(carte, texte, 10);
        return texte;
    }

    private ProgressBar progression(LinearLayout carte, boolean indeterminee) {
        ProgressBar barre = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barre.setMax(100);
        barre.setIndeterminate(indeterminee);
        barre.setVisibility(View.GONE);
        u.add(carte, barre, ALL, u.dp(10), 0, 8);
        return barre;
    }

    private void afficher(TextView texte, String message, int couleur) {
        texte.setText(message);
        texte.setTextColor(couleur);
        texte.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void activer(TextView bouton, boolean actif) {
        if(bouton.isEnabled()==actif) return;
        bouton.setEnabled(actif);
        bouton.setAlpha(actif ? 1f : .55f);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!enCours) appeler(LISTE, "");
        else actualiser();
    }

    private void actualiser() {
        String source = Langues.parole(this), cible = Langues.sortie(this);
        entree.setText(Langues.nom(source) + "  ›");
        sortie.setText(Langues.nom(cible) + "  ›");
        entree.setContentDescription("Je parle " + Langues.nom(source));
        sortie.setContentDescription("Écrire en " + Langues.nom(cible));
        List<String> packs = Langues.installees(this);
        boolean direct = "fr".equals(source);
        if (!source.equals(cible)) {
            conseil.setText(direct && "en".equals(cible) ? "Traduction vocale directe en anglais, sans pack à ajouter."
                    : "La traduction se fera sur cet appareil.");
        } else if (listePrete && !packs.contains(source)) {
            conseil.setText(!proposees.contains(source) ? "Cette langue est disponible en transcription uniquement."
                    : direct ? "Tu peux aussi écrire en anglais directement. Pour les autres traductions, ajoute d’abord le français."
                    : "Pour traduire ta voix, ajoute aussi la langue de départ aux packs de traduction.");
        } else {
            conseil.setText("Le clavier écrit dans la langue que tu parles.");
        }
        boolean pret = GestionVocale.installe(this);
        long mo = Math.round(GestionVocale.octets() / 1000000.0);
        voix.setText(chargement ? "Téléchargement en cours…" : pret ? "Supprimer le pack vocal"
                : "Télécharger le pack vocal · " + mo + " Mo");
        voix.setTextColor(pret ? u.live : u.accent);
        activer(voix, !chargement);
        barreVoix.setVisibility(chargement ? View.VISIBLE : View.GONE);
        boolean fr = listePrete && !packs.contains("fr") && proposees.contains("fr");
        francais.setVisibility(fr ? View.VISIBLE : View.GONE);
        lecture.setVisibility(fr ? View.VISIBLE : View.GONE);
        packs.remove("en");
        List<String> noms = new ArrayList<>();
        for (String code : packs) noms.add(Langues.nom(code));
        noms.sort(java.text.Collator.getInstance(Locale.FRENCH));
        afficher(inventaire, listePrete && !noms.isEmpty() ? "Sur ce téléphone · " + String.join(", ", noms) : "", u.success);
        ajouter.setVisibility(listePrete && !disponibles().isEmpty() ? View.VISIBLE : View.GONE);
        retirer.setVisibility(listePrete && !packs.isEmpty() ? View.VISIBLE : View.GONE);
        activer(ajouter, !enCours);
        activer(retirer, !enCours);
        activer(francais, !enCours);
        if(fr) francais.setText("Télécharger le français · "+tailles.getInt("fr",74)+" Mo");
        barreTexte.setVisibility(enCours ? View.VISIBLE : View.GONE);
        reessayer.setVisibility(!enCours && !listePrete ? View.VISIBLE : View.GONE);
    }

    private void choisirEntree() {
        Langues.choisir(this, "Je parle", Langues.voix(this), Langues.parole(this), code -> {
            if (!code.equals(Langues.parole(this))) Langues.memoriser(this, code, code);
            actualiser();
        });
    }

    private void choisirSortie() {
        String source = Langues.parole(this);
        List<String> cibles = Langues.sorties(this, source);
        Langues.choisir(this, "Écrire en", cibles, Langues.sortie(this), code -> {
            if (source.equals(Langues.parole(this)) && Langues.sorties(this, source).contains(code))
                Langues.memoriser(this, source, code);
            actualiser();
        });
    }

    private List<String> disponibles() {
        List<String> choix = new ArrayList<>(proposees);
        choix.removeAll(Langues.installees(this));
        return choix;
    }

    private void ajouter() {
        Langues.choisir(this, "Ajouter une langue", disponibles(), null, code ->
                new AlertDialog.Builder(this).setTitle(Langues.nom(code)+" · "+tailles.getInt(code)+" Mo")
                    .setMessage("Télécharger ce pack pour traduire hors ligne dans les deux sens ?")
                    .setPositiveButton("Télécharger",(d,i)->appeler(INSTALLER,code))
                    .setNegativeButton("Annuler",null).show());
    }

    private void retirer() {
        List<String> choix = Langues.installees(this);
        choix.remove("en");
        Langues.choisir(this, "Supprimer une langue", choix, null, code ->
            new AlertDialog.Builder(this).setTitle("Supprimer le pack de traduction ?")
                .setMessage("Le pack « " + Langues.nom(code) + " » sera supprimé de ce téléphone. Les langues du micro resteront disponibles.")
                .setPositiveButton("Supprimer", (d, i) -> appeler(SUPPRIMER, code))
                .setNegativeButton("Annuler", null).show());
    }

    private void appeler(int action, String code) {
        if (enCours) return;
        enCours = true;
        afficher(etatTexte, action == INSTALLER ? "Téléchargement · " + Langues.nom(code)
                : action == SUPPRIMER ? "Suppression en cours…" : "Vérification des langues installées…", u.muted);
        actualiser();
        barreTexte.setIndeterminate(action != INSTALLER);
        barreTexte.setProgress(0);
        Pont.appeler(getApplicationContext(), action, "", code, "", p -> {
            if(isDestroyed() || isFinishing()) return;
            barreTexte.setProgress(p);
            if(p%5==0) etatTexte.setText(Langues.nom(code)+" · "+p+" %");
        }, donnees -> {
            enCours = false;
            String erreur = donnees == null ? "La liste des packs est indisponible." : donnees.getString("error");
            if (erreur == null) {
                ArrayList<String> installees = donnees.getStringArrayList("installed");
                ArrayList<String> prisesEnCharge = donnees.getStringArrayList("supported");
                if (installees == null || prisesEnCharge == null || prisesEnCharge.isEmpty()) {
                    erreur = "Impossible de vérifier les langues disponibles.";
                    listePrete = false;
                } else {
                    tailles=donnees;
                    proposees.clear();
                    proposees.addAll(prisesEnCharge);
                    Langues.actualiser(this, installees);
                    listePrete = true;
                    if (action == INSTALLER && !installees.contains(code)) {
                        erreur = "Ce pack n’est pas encore installé. Vérifie ta connexion et réessaie.";
                    } else if (action == SUPPRIMER && installees.contains(code)) {
                        erreur = "Ce pack est toujours installé. Réessaie de le supprimer.";
                    }
                }
            }
            if (isFinishing() || isDestroyed()) return;
            if (erreur != null) {
                if (action == LISTE) listePrete = false;
                afficher(etatTexte, erreur, u.live);
            } else {
                afficher(etatTexte, action == LISTE ? "" : Langues.nom(code)
                        + (action == INSTALLER ? " · pack installé" : " · pack supprimé"), u.success);
            }
            actualiser();
        });
    }

    private void gererVoix() {
        if (GestionVocale.installe(this)) {
            new AlertDialog.Builder(this).setTitle("Supprimer le pack vocal ?")
                .setMessage("Seuls le français, l’anglais, l’espagnol et l’allemand resteront disponibles au micro. Les packs de traduction seront conservés.")
                .setNegativeButton("Annuler", null).setPositiveButton("Supprimer", (d, i) -> {
                    GestionVocale.supprimer(this);
                    boolean reste = GestionVocale.installe(this);
                    afficher(etatVoix, reste ? "Suppression impossible." : "Pack vocal supprimé.", reste ? u.live : u.success);
                    actualiser();
                }).show();
            return;
        }
        chargement = true;
        barreVoix.setProgress(0);
        afficher(etatVoix, "Préparation du pack vocal…", u.muted);
        actualiser();
        GestionVocale.installer(this, new GestionVocale.Callback() {
            @Override public void avancement(int p) {
                if (isFinishing() || isDestroyed()) return;
                barreVoix.setProgress(p);
                if (p % 10 == 0) etatVoix.setText(String.format(Locale.FRANCE, "Téléchargement · %d %%", p));
            }
            @Override public void fini(String erreur) {
                if (isFinishing() || isDestroyed()) return;
                chargement = false;
                afficher(etatVoix, erreur == null ? "Pack installé. Choisis ta langue dans « Je parle »." : erreur,
                        erreur == null ? u.success : u.live);
                actualiser();
            }
        });
    }
}
