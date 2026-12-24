package fr.parlance.clavier;

import android.content.Context;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * La prise de parole : ma couleur monte et remplit le panneau dès que le micro écoute vraiment,
 * sa surface suit ma voix, et les mots s'ajoutent au message (les derniers, encore provisoires,
 * plus pâles). Même disposition que {@link PanneauParole} : « Terminé » est à la place de
 * « Parler », « Mot » et Entrée ne bougent pas ; ✕ et le haut-parleur sont en haut, loin d'eux.
 */
final class PanneauDictee extends FrameLayout {
    static final int PREPARATION = 1, ECOUTE = 2, FINALISATION = 3, LECTURE = 4;
    /** Caractères gardés au plus ; le texte défile ensuite pour montrer sa fin. */
    private static final int MAX_TEXTE = 420, MAX_SOURCE = 220;

    interface Actions {
        /** ✕ : abandonner la prise et retirer son texte, ou couper la lecture. */
        void annuler();
        /** Terminé : finir la prise, ou couper la lecture. */
        void valider();
        /** Haut-parleur : lecture automatique oui/non, ou relire pendant la lecture. */
        void voix();
        /** Mot : finir la prise, puis effacer son dernier mot. */
        void effacerMot();
        /** Entrée ou Envoyer : finir la prise, puis valider le message. */
        void entree();
    }

    /** Niveau d'une voix en cours de lecture, de 0 à 1. */
    interface Niveau { float niveau(); }

    private final Ui u;
    private final Actions actions;
    private final boolean vibrer;
    final Maree maree;
    private final TextView langue, etat, source, texte, minuteur;
    private final ImageView annuler, voix;
    private final Pilule mot, valider, entree;
    private int stade;
    private boolean traduction, lectureAuto, voixPossible, direct, correction;
    private long debut;
    /** Appuis ignorés jusqu'à cet instant : « Terminé » apparaît sous un doigt qui vient de toucher « Parler ». */
    private long calmeJusqua;
    private String avant = "", apres = "", confirme = "", provisoire = "", traduit = "";
    private Niveau suivi;
    private final Runnable horloge = this::tic, ecoute = this::suivre;

    /** {@code hauteur} : celle de la barre et des touches qu'il remplace. */
    PanneauDictee(Context c, Ui ui, boolean vibration, int hauteur, String nomEntree, int iconeEntree, Actions a) {
        super(c);
        u = ui;
        actions = a;
        vibrer = vibration;
        // Paysage ou petit écran : tout se resserre pour laisser au moins trois lignes au texte.
        boolean compact = hauteur < u.dp(250);
        setBackgroundColor(u.paper);
        setClipChildren(false);
        maree = new Maree(c, false);
        addView(maree, new LayoutParams(ALL, ALL));
        LinearLayout page = u.stack(true);
        page.setPadding(u.dp(12), u.dp(compact ? 2 : 6), u.dp(12), u.dp(compact ? 4 : 8));
        addView(page, new LayoutParams(ALL, ALL));

        LinearLayout tete = u.stack(false);
        langue = u.text("FR", 13, u.ink, true);
        langue.setGravity(Gravity.CENTER);
        langue.setPadding(u.dp(10), 0, u.dp(10), 0);
        langue.setBackground(u.bg(u.creux, 14));
        u.add(tete, langue, AUTO, u.dp(28), 0, 0);
        etat = u.text("", 14, u.ink, true);
        etat.setPadding(u.dp(6), 0, u.dp(6), 0);
        etat.setSingleLine(true);
        etat.setEllipsize(TextUtils.TruncateAt.END);
        etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(tete, etat, 0, AUTO, 1, 0);
        minuteur = u.text("0:00", 14, u.ink, true);
        minuteur.setFontFeatureSettings("tnum");
        minuteur.setPadding(u.dp(6), 0, u.dp(6), 0);
        u.add(tete, minuteur, AUTO, AUTO, 0, 0);
        voix = rond(tete, R.drawable.haut_parleur, "", () -> actions.voix());
        annuler = rond(tete, R.drawable.fermer, "Annuler la dictée et retirer son texte", () -> actions.annuler());
        u.add(page, tete, ALL, u.dp(compact ? 38 : 44), 0, 0);

        source = u.text("", 13, u.doux, false);
        source.setPadding(u.dp(4), 0, u.dp(4), 0);
        source.setMaxLines(compact ? 1 : 2);
        source.setGravity(Gravity.BOTTOM | Gravity.START);
        source.setVisibility(GONE);
        u.add(page, source, ALL, AUTO, 0, 2);

        texte = PanneauParole.message(u, compact);
        u.add(page, texte, ALL, 0, 1, 2);

        LinearLayout bas = u.stack(false);
        mot = PanneauParole.cote(u, bas, R.drawable.effacer, "Terminer et effacer le dernier mot");
        valider = new Pilule(u, R.drawable.valider, "Terminé", null, u.bouton, u.boutonTexte, compact ? 16 : 17);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ALL, 1);
        p.setMarginStart(u.dp(8));
        p.setMarginEnd(u.dp(8));
        bas.addView(valider, p);
        entree = PanneauParole.cote(u, bas, iconeEntree, "Terminer la dictée, puis : " + nomEntree);
        mot.setOnClickListener(v -> appui(v, () -> actions.effacerMot()));
        valider.setOnClickListener(v -> appui(v, () -> actions.valider()));
        entree.setOnClickListener(v -> appui(v, () -> actions.entree()));
        u.add(page, bas, ALL, u.dp(compact ? 44 : 50), 0, compact ? 4 : 8);
    }

    private ImageView rond(LinearLayout l, int res, String nom, Runnable action) {
        ImageView v = PanneauParole.rond(u, res, nom);
        v.setOnClickListener(x -> {
            if (vibrer) x.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        u.add(l, v, u.dp(44), ALL, 0, 0);
        return v;
    }

    private void appui(View v, Runnable action) {
        if (stade == PREPARATION || stade == FINALISATION || SystemClock.uptimeMillis() < calmeJusqua) return;
        if (vibrer) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        action.run();
    }

    /** La couleur continue sous le panneau, dans la zone du geste Android. */
    void deborder(int px) { PanneauParole.deborder(maree, px); }

    /**
     * Nouvelle prise : sens affiché (« FR », « FR → EN »), traduction ou non. {@code avant} et
     * {@code apres} : le message autour du curseur ; {@code redire} : la prise remplace un mot.
     */
    void ouvrir(String sens, boolean traduite, boolean progressive, boolean lecture, boolean voixDispo,
                String avant, String apres, boolean redire) {
        traduction = traduite;
        direct = progressive;
        lectureAuto = lecture;
        voixPossible = voixDispo;
        correction = redire;
        this.avant = traduite || avant == null ? "" : avant;
        this.apres = traduite || apres == null ? "" : apres;
        langue.setText(sens);
        langue.setVisibility("FR".equals(sens) ? GONE : VISIBLE);
        langue.setContentDescription("Langue de la dictée : " + sens.replace("→", "vers"));
        confirme = provisoire = traduit = "";
        debut = 0;
        minuteur.setText("0:00");
        calmeJusqua = SystemClock.uptimeMillis() + PanneauParole.CALME_MS;
        stade = 0;
        stade(PREPARATION);
    }

    void stade(int s) {
        stade = s;
        removeCallbacks(horloge);
        minuteur.setVisibility(s == ECOUTE || s == FINALISATION ? VISIBLE : GONE);
        switch (s) {
            case PREPARATION: etat.setText("Un instant, le micro s’ouvre"); break;
            case ECOUTE:
                etat.setText(correction ? "Redis le mot" : "Je t’écoute");
                if (debut == 0) debut = SystemClock.uptimeMillis();
                tic();
                // La couleur ne monte qu'ici : elle dit « parle », pas « bientôt ».
                maree.aller(u.moi, u.moi2, .05f, 1f, 2f, .13f);
                break;
            case FINALISATION:
                etat.setText(traduction ? "Traduction…" : "Dernière relecture…");
                maree.aller(u.moi, u.moi2, .38f, 1f, 5f, .06f);
                break;
            case LECTURE:
                etat.setText("Lecture à voix haute");
                // Au-dessus de trois lignes de texte : plus bas, la vague touchait la première.
                maree.aller(u.moi, u.moi2, .38f, 1f, 1.5f, .09f);
                break;
            default: break;
        }
        if (s != LECTURE) suivi = null;
        annuler.setVisibility(s == LECTURE ? GONE : VISIBLE);
        // Pendant la lecture, un seul geste arrête la voix et rend le clavier.
        valider.dire(s == LECTURE ? R.drawable.stop : R.drawable.valider, s == LECTURE ? "Couper" : "Terminé",
                s == LECTURE ? "Couper la voix et revenir au clavier" : "Terminé : écrire le texte");
        boolean attend = s == PREPARATION || s == FINALISATION;
        valider.attente(attend);
        mot.attente(attend);
        entree.attente(attend);
        majVoix();
        afficher();
    }

    void transcription(String ok, String attente) {
        confirme = ok == null ? "" : ok;
        provisoire = attente == null ? "" : attente;
        afficher();
    }

    void traduction(String t) {
        traduit = t == null ? "" : t;
        afficher();
    }

    void niveau(float n) { if (stade == ECOUTE) maree.niveau(n); }

    /** Lecture à voix haute de {@code lu} : le panneau reste ouvert et la surface suit la voix. */
    void lecture(String lu, Niveau n) {
        avant = apres = "";
        if (traduction) traduit = lu;
        else { confirme = lu; provisoire = ""; }
        stade(LECTURE);
        suivi = n;
        removeCallbacks(ecoute);
        postDelayed(ecoute, 20);
    }

    private void suivre() {
        if (suivi == null || !isAttachedToWindow()) return;
        maree.niveau(suivi.niveau());
        postDelayed(ecoute, 32);
    }

    void lectureAuto(boolean oui) {
        lectureAuto = oui;
        majVoix();
    }

    private void majVoix() {
        voix.setVisibility(voixPossible ? VISIBLE : GONE);
        boolean active = stade == LECTURE || lectureAuto;
        voix.setImageResource(active ? R.drawable.haut_parleur : R.drawable.haut_parleur_coupe);
        voix.setAlpha(active ? 1f : .62f);
        voix.setContentDescription(stade == LECTURE ? "Relire depuis le début" : lectureAuto
                ? "Lecture à voix haute activée. Touche pour la couper."
                : "Lecture à voix haute coupée. Touche pour l’activer.");
    }

    private void afficher() {
        if (traduction) {
            source.setVisibility(confirme.isEmpty() && provisoire.isEmpty() ? GONE : VISIBLE);
            source.setText(colorier("", confirme, provisoire, "", MAX_SOURCE));
            if (!traduit.trim().isEmpty()) texte.setText(Texte.fin(traduit, MAX_TEXTE));
            else texte.setText(attente(stade != ECOUTE ? "" : direct ? "Parle, la traduction s’affiche ici."
                    : "Parle, la traduction s’affichera à la fin."));
        } else {
            source.setVisibility(GONE);
            CharSequence t = colorier(avant, confirme, provisoire, apres, MAX_TEXTE);
            texte.setText(t.length() > 0 ? t : attente(stade == ECOUTE ? "Parle, je t’écoute." : ""));
        }
        // Hauteur fixe : Android ne réapplique pas la gravité basse quand le texte
        // déborde. On fait défiler pour que les derniers mots dits restent visibles.
        PanneauParole.enBas(source);
        PanneauParole.enBas(texte);
    }

    private CharSequence attente(String s) {
        SpannableStringBuilder b = new SpannableStringBuilder(s);
        b.setSpan(new ForegroundColorSpan(u.doux), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    /** Le message déjà écrit et les mots confirmés à l'encre, les mots provisoires plus pâles. */
    private CharSequence colorier(String debutMessage, String ok, String enAttente, String suite, int max) {
        int[] zone = new int[2];
        String vu = Texte.composer(debutMessage, ok, enAttente, suite, max, zone);
        SpannableStringBuilder b = new SpannableStringBuilder(vu);
        if (zone[0] < zone[1])
            b.setSpan(new ForegroundColorSpan(u.doux), zone[0], zone[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    private void tic() {
        if (stade != ECOUTE || debut == 0) return;
        long ms = SystemClock.uptimeMillis() - debut, s = ms / 1000;
        minuteur.setText(String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60));
        postDelayed(horloge, 1000 - ms % 1000);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(horloge);
        removeCallbacks(ecoute);
        suivi = null;
        super.onDetachedFromWindow();
    }
}
