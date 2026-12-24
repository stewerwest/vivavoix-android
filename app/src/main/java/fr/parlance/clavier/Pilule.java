package fr.parlance.clavier;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bouton arrondi : une icône collée à son mot, au centre. L'un ou l'autre peut manquer. */
final class Pilule extends LinearLayout {
    private final Ui u;
    private final ImageView image;
    private final TextView mot;
    /** -1 : rien n'est encore posé, pour que « pas d'icône » (0) cache bien l'image dès le départ. */
    private int icone = -1;
    private int fond, encre;

    Pilule(Ui ui, int icone, String texte, String description, int fond, int encre, float taille) {
        super(ui.ctx);
        u = ui;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setFocusable(true);
        setClickable(true);
        setPadding(u.dp(10), 0, u.dp(10), 0);
        image = new ImageView(ui.ctx);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(image, new LayoutParams(u.dp(taille >= 16 ? 21 : 19), u.dp(taille >= 16 ? 21 : 19)));
        mot = u.text("", taille, encre, true);
        mot.setSingleLine(true);
        mot.setEllipsize(TextUtils.TruncateAt.END);
        mot.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Police agrandie dans Android : le mot reste dans sa pilule.
        mot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, taille);
        addView(mot, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        couleurs(fond, encre);
        dire(icone, texte, description);
        u.pression(this, .965f);
    }

    void dire(int res, String texte, String description) {
        if (res != icone) {
            icone = res;
            if (res != 0) image.setImageResource(res);
            image.setVisibility(res == 0 ? GONE : VISIBLE);
            image.setColorFilter(encre);
        }
        String t = texte == null ? "" : texte;
        if (!t.contentEquals(mot.getText())) mot.setText(t);
        mot.setVisibility(t.isEmpty() ? GONE : VISIBLE);
        mot.setPadding(res == 0 || t.isEmpty() ? 0 : u.dp(8), 0, 0, 0);
        setContentDescription(description == null ? t : description);
    }

    void couleurs(int fond, int encre) {
        if (getBackground() != null && this.fond == fond && this.encre == encre) return;
        this.fond = fond;
        this.encre = encre;
        setBackground(u.press(fond, 40));
        mot.setTextColor(encre);
        image.setColorFilter(encre);
    }

    /** Éteint : le bouton reste à sa place, on voit qu'il attend. */
    void attente(boolean oui) { setAlpha(oui ? .5f : 1f); }

    @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
}
