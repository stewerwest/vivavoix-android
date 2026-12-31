package fr.parlance.clavier;

import android.content.Context;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * Dictée seule : à la place des touches, le message déjà écrit, un bouton Parler, « Mot »
 * (efface le dernier mot) et Entrée. Toucher un mot du message ouvre {@link PanneauCorrection}.
 * La prise elle-même s'ouvre dans {@link PanneauDictee}, à la même place. Les mots de
 * passe et les champs de chiffres gardent le clavier ; le petit bouton clavier en haut rend les
 * touches pour un instant.
 */
final class PanneauParole extends FrameLayout {
    interface Actions {
        void parler();
        void entree();
        void effacerMot();
        void ecouter();
        void clavier();
        void reglages();
        /** Mot touché dans le message : {@code debut}, {@code fin} dans le champ ; -1 si aucun. */
        void corriger(int debut, int fin);
    }

    /** Ce que la dictée seule montre du champ : le texte autour du curseur et où il est. */
    static final class Vue {
        /** Avant le curseur, sélection, après le curseur. */
        final String texte;
        /** Position de {@code texte[0]} dans le champ, puis la sélection ; -1 si inconnues. */
        final int base, debut, fin;
        final boolean correction;

        Vue(String texte, int base, int debut, int fin, boolean correction) {
            this.texte = texte == null ? "" : texte;
            this.base = base;
            this.debut = debut;
            this.fin = fin;
            this.correction = correction;
        }
    }

    private static final int MAX = 260;
    private final Ui u;
    private final boolean vibrer;
    /** Appuis ignorés jusqu'à cet instant : voir {@link #calmer()}. */
    private long calmeJusqua;
    /** Le panneau de dictée vient de se fermer : ✕ et ✓ étaient pile au-dessus de « Mot » et Entrée. */
    static final long CALME_MS = 600;
    private final Maree maree;
    private final TextView message, sens, aide;
    private final Pilule parler;
    private final Actions actions;
    private Vue vue;
    /** Message affiché : coupé à {@code coupe} dans vue.texte, « … » devant ({@code prefixe}). */
    private int coupe, prefixe;
    private boolean vide = true;

    PanneauParole(Context c, Ui ui, boolean vibration, int hauteur, String langue, String nomEntree,
                  int iconeEntree, Actions a) {
        super(c);
        u = ui;
        actions = a;
        vibrer = vibration;
        boolean compact = hauteur < u.dp(250);
        setBackgroundColor(u.paper);
        setClipChildren(false);
        maree = new Maree(c, false);
        addView(maree, new LayoutParams(ALL, ALL));
        LinearLayout page = u.stack(true);
        page.setPadding(u.dp(12), u.dp(compact ? 2 : 6), u.dp(12), u.dp(compact ? 4 : 8));
        addView(page, new LayoutParams(ALL, ALL));

        LinearLayout tete = u.stack(false);
        sens = u.text("", 13, u.ink, true);
        sens.setGravity(Gravity.CENTER);
        sens.setPadding(u.dp(10), 0, u.dp(10), 0);
        sens.setBackground(u.bg(u.creux, 14));
        u.add(tete, sens, AUTO, u.dp(28), 0, 0);
        langue(langue);
        aide = u.text("Touche Parler", 14, u.ink, true);
        aide.setPadding(u.dp(6), 0, u.dp(6), 0);
        aide.setSingleLine(true);
        aide.setEllipsize(TextUtils.TruncateAt.END);
        u.add(tete, aide, 0, AUTO, 1, 0);
        petit(tete, R.drawable.i_corriger, "Corriger le message", () -> a.corriger(-1, -1));
        petit(tete, R.drawable.haut_parleur, "Écouter le message à voix haute", a::ecouter);
        petit(tete, R.drawable.clavier, "Afficher les touches pour l’instant", a::clavier);
        petit(tete, R.drawable.reglages, "Réglages de Vivavoix", a::reglages);
        u.add(page, tete, ALL, u.dp(compact ? 38 : 44), 0, 0);

        message = message(u, compact);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        // Toucher un mot ouvre la correction, ce mot déjà choisi.
        final float[] ou = new float[2];
        message.setOnTouchListener((x, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { ou[0] = e.getX(); ou[1] = e.getY(); }
            return false;
        });
        message.setOnClickListener(x -> toucher(ou[0], ou[1]));
        u.add(page, message, ALL, 0, 1, 2);

        LinearLayout bas = u.stack(false);
        Pilule mot = cote(u, bas, R.drawable.effacer, "Effacer le dernier mot");
        mot.setOnClickListener(x -> appui(x, a::effacerMot));
        parler = new Pilule(u, R.drawable.micro, "Parler", "Parler : commencer la dictée", u.bouton, u.boutonTexte, compact ? 16 : 17);
        parler.setOnClickListener(x -> appui(x, a::parler));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ALL, 1);
        p.setMarginStart(u.dp(8));
        p.setMarginEnd(u.dp(8));
        bas.addView(parler, p);
        Pilule entree = cote(u, bas, iconeEntree, nomEntree);
        entree.setOnClickListener(x -> appui(x, a::entree));
        u.add(page, bas, ALL, u.dp(compact ? 44 : 50), 0, compact ? 4 : 8);
    }

    /* ---------- Pièces communes avec PanneauDictee : mêmes tailles, mêmes places ---------- */

    /** Le texte du message, aux tailles d'un clavier ordinaire. */
    static TextView message(Ui u, boolean compact) {
        TextView t = u.text("", Habillage.texte(u.ctx, compact), u.ink, true);
        t.setLineSpacing(u.dp(4), 1f);
        t.setPadding(u.dp(4), 0, u.dp(4), 0);
        t.setGravity(Gravity.BOTTOM | Gravity.START);
        t.setVerticalScrollBarEnabled(false);
        return t;
    }

    static ImageView rond(Ui u, int res, String nom) {
        ImageView v = new ImageView(u.ctx);
        v.setImageResource(res);
        v.setColorFilter(u.ink);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(nom);
        v.setBackground(u.press(0, 22));
        u.pression(v, .92f);
        v.setFocusable(true);
        return v;
    }

    static Pilule cote(Ui u, LinearLayout l, int res, String nom) {
        Pilule p = new Pilule(u, res, "", nom, u.creux, u.ink, 17);
        p.setPadding(0, 0, 0, 0);
        l.addView(p, new LinearLayout.LayoutParams(u.dp(62), ALL));
        return p;
    }

    static void deborder(Maree m, int px) {
        LayoutParams p = (LayoutParams) m.getLayoutParams();
        if (p.bottomMargin == -px) return;
        p.bottomMargin = -px;
        m.setLayoutParams(p);
    }

    /** Montre la fin d'un texte plus haut que sa place. */
    static void enBas(TextView t) {
        t.post(() -> {
            android.text.Layout l = t.getLayout();
            if (l == null) return;
            int vu = t.getHeight() - t.getExtendedPaddingTop() - t.getExtendedPaddingBottom();
            t.scrollTo(0, Math.max(0, l.getHeight() - vu));
        });
    }

    private void petit(LinearLayout l, int res, String nom, Runnable action) {
        ImageView v = rond(u, res, nom);
        v.setOnClickListener(x -> appui(x, action));
        u.add(l, v, u.dp(44), ALL, 0, 0);
    }

    /** La couleur continue sous le panneau, dans la zone du geste Android. */
    void deborder(int px) { deborder(maree, px); }

    /** La prise est finie : ma couleur redescend, au lieu de disparaître d'un coup. */
    void redescendre(Maree m) {
        maree.reprendre(m);
        maree.vider(.16f);
    }

    private void appui(View v, Runnable action) {
        if (SystemClock.uptimeMillis() < calmeJusqua) return;
        if (vibrer) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        action.run();
    }

    /** À appeler quand la dictée seule réapparaît à la place du panneau de dictée : un appui
     * prévu pour ✕ (ou ✓) qui arrive juste après la fermeture (panneau refermé seul, double
     * appui) ne doit pas effacer un mot (ou envoyer le message). */
    void calmer() { calmeJusqua = SystemClock.uptimeMillis() + CALME_MS; }

    void langue(String s) {
        sens.setText(s);
        sens.setVisibility("FR".equals(s) ? GONE : VISIBLE);
        sens.setContentDescription("Langue de la dictée : " + s.replace("→", "vers"));
    }

    /** Le message tel qu'il est dans le champ, en gardant sa fin. */
    void message(Vue v) {
        vue = v;
        String t = v.texte;
        int n = t.length();
        while (n > 0 && Character.isWhitespace(t.charAt(n - 1))) n--;
        String utile = t.substring(0, n);
        vide = utile.trim().isEmpty();
        if (vide) {
            SpannableStringBuilder b = new SpannableStringBuilder("Ton message s’affichera ici.");
            b.setSpan(new ForegroundColorSpan(u.muted), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            message.setText(b);
        } else {
            coupe = Texte.coupe(utile, MAX);
            prefixe = Texte.coupe(utile, Integer.MAX_VALUE) < coupe ? 1 : 0;
            SpannableStringBuilder b = new SpannableStringBuilder(prefixe == 1 ? "…" : "");
            b.append(utile.substring(coupe));
            message.setText(b);
        }
        aide.setText(vide ? "Touche Parler" : "Relis, ou touche un mot");
        enBas(message);
    }

    /** Toucher le message : corriger le mot sous le doigt. */
    private void toucher(float x, float y) {
        if (SystemClock.uptimeMillis() < calmeJusqua || vue == null || vue.base < 0 || vide) return;
        android.text.Layout l = message.getLayout();
        if (l == null) return;
        int[] m = null;
        int yy = (int) y - message.getTotalPaddingTop() + message.getScrollY();
        if (yy >= 0 && yy <= l.getHeight()) {
            int ligne = l.getLineForVertical(yy);
            float xx = x - message.getTotalPaddingLeft() + message.getScrollX();
            if (xx >= l.getLineLeft(ligne) - u.dp(6) && xx <= l.getLineRight(ligne) + u.dp(6)) {
                int o = l.getOffsetForHorizontal(ligne, xx);
                if (o >= prefixe) m = Texte.motAutour(vue.texte, Math.min(o - prefixe + coupe, vue.texte.length()));
            }
        }
        if (m == null) return;
        if (vibrer) message.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        actions.corriger(vue.base + m[0], vue.base + m[1]);
    }
}
