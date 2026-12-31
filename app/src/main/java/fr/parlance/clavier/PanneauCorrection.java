package fr.parlance.clavier;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/**
 * Corriger sans quitter le clavier : le message prend la place des touches. Toucher un mot,
 * glisser sur plusieurs ou appuyer longtemps pour la phrase ; puis redire, taper, prendre un mot
 * proche ou supprimer. Le nouveau texte est toujours montré avec « C’est bien écrit ? » avant que
 * la dictée reprenne à la fin du message.
 */
final class PanneauCorrection extends FrameLayout {
    interface Actions {
        /** Choix fait dans le texte montré, {debut, fin}. */
        void choisir(int debut, int fin);
        void redire();
        void taper();
        void supprimer();
        /** Un mot proche, pris dans la liste. */
        void prendre(String mot);
        /** C'est bien écrit : {@code retenir} suit l'interrupteur, {@code suite} rouvre le micro. */
        void bon(boolean retenir, boolean suite);
        /** Remettre le texte d'avant la correction. */
        void remettre();
        void fermer();
    }

    private final Ui u;
    private final Actions actions;
    private final boolean vibrer, compact;
    private final TextView titre;
    private final Message message;
    private final LinearLayout portee, proches, choix, verdict, fin;
    private final TextView memoire;
    private final View redire, taper, supprimer;
    private PanneauParole.Vue vue = new PanneauParole.Vue("", -1, -1, -1, false);
    private Choix.Regle regle;
    private boolean confirmer, retenir;

    PanneauCorrection(Context c, Ui ui, boolean vibration, int hauteur, Actions a) {
        super(c);
        u = ui;
        actions = a;
        vibrer = vibration;
        compact = hauteur < u.dp(250);
        setBackgroundColor(u.paper);
        LinearLayout page = u.stack(true);
        page.setPadding(u.dp(12), u.dp(compact ? 0 : 4), u.dp(12), u.dp(compact ? 4 : 8));
        addView(page, new LayoutParams(ALL, ALL));

        LinearLayout tete = u.stack(false);
        titre = u.text("", compact ? 14 : 16, u.ink, true);
        titre.setPadding(u.dp(4), 0, u.dp(6), 0);
        titre.setMaxLines(1);
        titre.setAutoSizeTextTypeUniformWithConfiguration(11, compact ? 14 : 16, 1, TypedValue.COMPLEX_UNIT_DIP);
        titre.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        titre.setGravity(Gravity.CENTER_VERTICAL);
        u.add(tete, titre, 0, ALL, 1, 0);
        ImageView quitter = PanneauParole.rond(u, R.drawable.fermer, "Fermer la correction");
        quitter.setOnClickListener(v -> appui(v, a::fermer));
        u.add(tete, quitter, u.dp(44), ALL, 0, 0);
        u.add(page, tete, ALL, u.dp(compact ? 36 : 44), 0, 0);

        message = new Message(c);
        u.add(page, message, ALL, 0, 1, 0);

        portee = u.stack(false);
        petit(portee, "◂ un mot", "Ajouter le mot d’avant", () -> elargir(-1));
        petit(portee, "un mot ▸", "Ajouter le mot d’après", () -> elargir(1));
        petit(portee, "La phrase", "Choisir toute la phrase", this::phrase);
        petit(portee, "Tout", "Choisir tout le message", () -> choisir(Choix.tout(vue.texte)));
        u.add(page, portee, ALL, u.dp(compact ? 32 : 40), 0, compact ? 2 : 4);

        proches = u.stack(false);
        u.add(page, proches, ALL, u.dp(40), 0, 4);

        int haut = u.dp(compact ? 42 : 50);
        choix = u.stack(false);
        redire = pilule(choix, R.drawable.micro, "Redire", "Redire ce qui est choisi", true, a::redire, 1.2f);
        taper = pilule(choix, R.drawable.clavier, "Taper", "Taper à la place de ce qui est choisi", false, a::taper, 1);
        supprimer = pilule(choix, R.drawable.effacer, "", "Supprimer ce qui est choisi", false, a::supprimer, .55f);
        u.add(page, choix, ALL, haut, 0, compact ? 4 : 8);

        memoire = u.text("", compact ? 13 : 14, u.ink, true);
        memoire.setGravity(Gravity.CENTER_VERTICAL);
        memoire.setPadding(u.dp(14), 0, u.dp(14), 0);
        memoire.setMaxLines(2);
        memoire.setEllipsize(TextUtils.TruncateAt.END);
        memoire.setFocusable(true);
        memoire.setOnClickListener(v -> appui(v, () -> { retenir = !retenir; montrerMemoire(); }));
        u.add(page, memoire, ALL, u.dp(compact ? 34 : 46), 0, 4);

        verdict = u.stack(false);
        petit(verdict, "Redire", "Redire encore", a::redire);
        petit(verdict, "Taper", "Taper le bon texte", a::taper);
        petit(verdict, "Remettre", "Remettre le texte d’avant", a::remettre);
        u.add(page, verdict, ALL, u.dp(compact ? 32 : 42), 0, compact ? 2 : 6);

        fin = u.stack(false);
        pilule(fin, 0, "C’est bon", "C’est bien écrit, revenir au clavier", false, () -> a.bon(retenir, false), 1);
        pilule(fin, R.drawable.micro, "Oui, la suite", "C’est bien écrit, continuer à dicter à la fin du message", true,
                () -> a.bon(retenir, true), 1.35f);
        u.add(page, fin, ALL, haut, 0, compact ? 4 : 8);
        choisirEtat();
    }

    private void petit(LinearLayout l, String mot, String nom, Runnable action) {
        TextView t = u.text(mot, 14, u.ink, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_DIP);
        t.setBackground(u.press(u.creux, 20));
        t.setFocusable(true);
        t.setContentDescription(nom);
        t.setOnClickListener(v -> appui(v, action));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ALL, 1);
        if (l.getChildCount() > 0) p.setMarginStart(u.dp(6));
        l.addView(t, p);
    }

    private Pilule pilule(LinearLayout l, int icone, String mot, String nom, boolean fort, Runnable action, float poids) {
        Pilule b = new Pilule(u, icone, mot, nom, fort ? u.bouton : u.creux, fort ? u.boutonTexte : u.ink, compact ? 15 : 16);
        b.setOnClickListener(v -> appui(v, action));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ALL, poids);
        if (l.getChildCount() > 0) p.setMarginStart(u.dp(8));
        l.addView(b, p);
        return b;
    }

    private void appui(View v, Runnable action) {
        if (vibrer) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        action.run();
    }

    /** Le choix en cours, {debut, fin} dans le texte montré, ou null. */
    private int[] choisi() {
        int a = vue.debut - vue.base, z = vue.fin - vue.base;
        return vue.base >= 0 && a >= 0 && a < z && z <= vue.texte.length() ? new int[]{a, z} : null;
    }

    void message(PanneauParole.Vue v) {
        boolean pareil = v.texte.equals(vue.texte) && v.debut == vue.debut && v.fin == vue.fin && v.base == vue.base;
        vue = v;
        if (pareil && message.length() > 0) return;
        message.montrer(v.texte, choisi());
        choisirEtat();
    }

    /** Une correction vient d'être écrite ; {@code r} dit ce que la mémoire peut en faire. */
    void verifier(Choix.Regle r) {
        confirmer = true;
        regle = r;
        retenir = r.defaut;
        montrerMemoire();
        choisirEtat();
    }

    /** Retour au choix d'un passage. */
    void choix() {
        confirmer = false;
        regle = null;
        choisirEtat();
    }

    private void montrerMemoire() {
        if (regle == null || regle.action == Choix.RIEN) return;
        String quoi = regle.action == Choix.OUBLIER
                ? "Ne plus remplacer « " + regle.source + " » par « " + regle.cible + " »"
                : "Toujours écrire « " + regle.cible + " » pour « " + regle.source + " »";
        memoire.setText((retenir ? "✓  " : "○  ") + quoi);
        memoire.setBackground(u.press(retenir ? u.tint : u.creux, 20));
        memoire.setTextColor(retenir ? u.accent : u.ink);
        memoire.setContentDescription(quoi + (retenir ? ". Activé." : ". Désactivé."));
    }

    private void choisirEtat() {
        int[] c = choisi();
        boolean vide = vue.texte.trim().isEmpty();
        titre.setText(confirmer ? "C’est bien écrit ?" : vide ? "Aucun texte à corriger"
                : vue.base < 0 ? "Cette application ne permet pas la correction ici"
                : c == null ? "Touche un mot ou glisse sur plusieurs" : "Redis-le ou tape-le");
        portee.setVisibility(confirmer ? GONE : VISIBLE);
        choix.setVisibility(confirmer ? GONE : VISIBLE);
        verdict.setVisibility(confirmer ? VISIBLE : GONE);
        fin.setVisibility(confirmer ? VISIBLE : GONE);
        memoire.setVisibility(confirmer && regle != null && regle.action != Choix.RIEN ? VISIBLE : GONE);
        proches.setVisibility(GONE);
        for (View v : new View[]{redire, taper, supprimer}) {
            v.setAlpha(c == null ? .45f : 1f);
            v.setEnabled(c != null);
        }
        message.vif = !confirmer && vue.base >= 0;
    }

    /** Mots proches du mot choisi : homophones, accents, fautes de frappe. */
    void proches(List<String> mots) {
        if (confirmer || compact || mots.isEmpty() || choisi() == null) return;
        proches.removeAllViews();
        for (String m : mots) petit(proches, m, "Remplacer par " + m, () -> actions.prendre(m));
        proches.setVisibility(VISIBLE);
    }

    private void choisir(int[] m) {
        if (m == null || vue.base < 0) return;
        // Affiché tout de suite : l'application confirme la sélection un instant plus tard.
        message.surligner(m);
        actions.choisir(m[0], m[1]);
    }

    private void elargir(int sens) {
        int[] c = choisi();
        if (c == null) choisir(Choix.mot(vue.texte, vue.texte.length()));
        else choisir(Choix.elargir(vue.texte, c[0], c[1], sens));
    }

    private void phrase() {
        int[] c = choisi();
        int n = vue.texte.length();
        choisir(Choix.phrase(vue.texte, c == null ? n : c[0], c == null ? n : c[1]));
    }

    /** Le message, à toucher et à parcourir du doigt. Un glissement vertical le fait défiler. */
    private final class Message extends TextView {
        private final Paint fond = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path trace = new Path();
        private final int seuil = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private int[] marque, depart;
        private float x0, y0, y1;
        private boolean glisse, defile, longue;
        boolean vif = true;
        private final Runnable appuiLong = this::appuiLong;

        Message(Context c) {
            super(c);
            setTextColor(u.ink);
            setTextSize(Habillage.texte(u.ctx, compact) + 1);
            setLineSpacing(u.dp(compact ? 4 : 9), 1f);
            setPadding(u.dp(6), u.dp(7), u.dp(6), u.dp(6));
            setGravity(Gravity.TOP | Gravity.START);
            setIncludeFontPadding(false);
            setFocusable(true);
        }

        void montrer(String texte, int[] choisi) {
            setText(texte);
            surligner(choisi);
            post(() -> voir(marque == null ? length() : marque[1]));
        }

        void surligner(int[] m) {
            marque = m == null || m[1] > length() ? null : m;
            if (marque != null) setContentDescription(getText() + ". Choisi : " + getText().subSequence(marque[0], marque[1]));
            else setContentDescription(null);
            invalidate();
        }

        private int plusBas() {
            Layout l = getLayout();
            return l == null ? 0 : Math.max(0, l.getHeight() + getPaddingTop() + getPaddingBottom() - getHeight());
        }

        private void voir(int position) {
            Layout l = getLayout();
            if (l == null) return;
            int ligne = l.getLineForOffset(Math.min(position, length()));
            int bas = l.getLineBottom(ligne) + getPaddingTop() + getPaddingBottom();
            scrollTo(0, Math.max(0, Math.min(plusBas(), bas - getHeight())));
        }

        private int[] motSous(float x, float y) {
            Layout l = getLayout();
            if (l == null) return null;
            int ligne = l.getLineForVertical(Math.max(0, (int) y - getTotalPaddingTop() + getScrollY()));
            return Choix.mot(getText().toString(), l.getOffsetForHorizontal(ligne, x - getTotalPaddingLeft()));
        }

        private void appuiLong() {
            if (glisse || defile || depart == null) return;
            longue = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            choisir(Choix.phrase(getText().toString(), depart[0], depart[1]));
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!vif || length() == 0) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getX(); y0 = y1 = e.getY();
                    glisse = defile = longue = false;
                    depart = motSous(x0, y0);
                    postDelayed(appuiLong, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (longue) return true;
                    float dx = Math.abs(e.getX() - x0), dy = Math.abs(e.getY() - y0);
                    if (!glisse && !defile && Math.max(dx, dy) > seuil) {
                        removeCallbacks(appuiLong);
                        // Rien à faire défiler : glisser vers la ligne du dessous choisit aussi.
                        if (depart != null && (dx >= dy || plusBas() == 0)) glisse = true;
                        else defile = true;
                    }
                    if (glisse) {
                        int[] avant = marque, m = Choix.entre(depart, motSous(e.getX(), e.getY()));
                        surligner(m);
                        if (vibrer && avant != null && m != null && (avant[0] != m[0] || avant[1] != m[1]))
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (defile) {
                        scrollTo(0, Math.max(0, Math.min(plusBas(), getScrollY() + Math.round(y1 - e.getY()))));
                        y1 = e.getY();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    removeCallbacks(appuiLong);
                    if (glisse) choisir(marque);
                    else if (!defile && !longue && depart != null) {
                        if (vibrer) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        performClick();
                        choisir(depart);
                    }
                    return true;
                default:
                    removeCallbacks(appuiLong);
                    if (glisse) surligner(choisi());
                    return true;
            }
        }

        @Override public boolean performClick() { return super.performClick(); }

        @Override protected void onDraw(Canvas c) {
            Layout l = getLayout();
            if (marque != null && l != null && marque[1] <= length()) {
                fond.setColor(u.teintes.pastille);
                c.save();
                c.translate(getTotalPaddingLeft(), getTotalPaddingTop());
                float r = u.dp(7), marge = u.dp(3);
                int premiere = l.getLineForOffset(marque[0]), derniere = l.getLineForOffset(marque[1]);
                for (int i = premiere; i <= derniere; i++) {
                    float g = i == premiere ? l.getPrimaryHorizontal(marque[0]) : l.getLineLeft(i);
                    float d = i == derniere ? l.getPrimaryHorizontal(marque[1]) : l.getLineRight(i);
                    if (d <= g) continue;
                    trace.reset();
                    trace.addRoundRect(g - marge, l.getLineBaseline(i) + getPaint().ascent() - marge, d + marge,
                            l.getLineBaseline(i) + getPaint().descent() + marge, r, r, Path.Direction.CW);
                    c.drawPath(trace, fond);
                    fond.setStyle(Paint.Style.STROKE);
                    fond.setStrokeWidth(u.dp(1.5f));
                    fond.setColor(u.accent);
                    c.drawPath(trace, fond);
                    fond.setStyle(Paint.Style.FILL);
                    fond.setColor(u.teintes.pastille);
                }
                c.restore();
            }
            super.onDraw(c);
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(appuiLong);
            super.onDetachedFromWindow();
        }
    }
}
