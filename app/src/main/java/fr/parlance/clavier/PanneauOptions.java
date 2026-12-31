package fr.parlance.clavier;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import static fr.parlance.clavier.Ui.ALL;

/** Les options du clavier, avec leur nom, derrière un seul bouton : elles ne prennent plus la place des mots. */
final class PanneauOptions extends LinearLayout {
    static final class Option {
        final int icone;
        final String nom;
        final Runnable action;
        Option(int icone, String nom, Runnable action) { this.icone = icone; this.nom = nom; this.action = action; }
    }

    PanneauOptions(Context c, Ui u, boolean vibrer, int hauteur, Runnable fermer, Option... options) {
        super(c);
        boolean compact = hauteur < u.dp(250);
        setOrientation(VERTICAL);
        setBackgroundColor(u.surface);
        setPadding(u.dp(10), 0, u.dp(10), u.dp(8));
        LinearLayout haut = u.stack(false);
        TextView titre = u.text("Options", 17, u.ink, true);
        titre.setPadding(u.dp(8), 0, 0, 0);
        u.add(haut, titre, 0, Ui.AUTO, 1, 0);
        ImageView quitter = PanneauParole.rond(u, R.drawable.fermer, "Fermer les options");
        quitter.setOnClickListener(v -> fermer.run());
        u.add(haut, quitter, u.dp(46), ALL, 0, 0);
        u.add(this, haut, ALL, u.dp(compact ? 38 : 46), 0, 0);
        int colonnes = compact ? 4 : 2;
        LinearLayout ligne = null;
        for (int i = 0; i < options.length; i++) {
            if (i % colonnes == 0) {
                ligne = u.stack(false);
                u.add(this, ligne, ALL, 0, 1, i == 0 ? 0 : 6);
            }
            Option o = options[i];
            LinearLayout b = u.stack(false);
            b.setPadding(u.dp(14), 0, u.dp(8), 0);
            b.setBackground(u.press(u.paper, 16));
            b.setFocusable(true);
            b.setContentDescription(o.nom);
            ImageView image = new ImageView(c);
            image.setImageResource(o.icone);
            image.setColorFilter(u.accent);
            image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            u.add(b, image, u.dp(24), u.dp(24), 0, 0);
            TextView nom = u.text(o.nom, 15, u.ink, true);
            nom.setPadding(u.dp(10), 0, 0, 0);
            nom.setGravity(Gravity.CENTER_VERTICAL);
            nom.setMaxLines(2);
            nom.setEllipsize(TextUtils.TruncateAt.END);
            nom.setTextSize(TypedValue.COMPLEX_UNIT_DIP, compact ? 13 : 15);
            nom.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            u.add(b, nom, 0, ALL, 1, 0);
            b.setOnClickListener(v -> {
                if (vibrer) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                fermer.run();
                o.action.run();
            });
            LayoutParams p = new LayoutParams(0, ALL, 1);
            if (i % colonnes > 0) p.setMarginStart(u.dp(6));
            ligne.addView(b, p);
        }
    }
}
