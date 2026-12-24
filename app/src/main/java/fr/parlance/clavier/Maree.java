package fr.parlance.clavier;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * La marée : une couleur qui remplit l'écran entre deux bords, 0 en haut et 1 en bas, avec une
 * surface qui ondule au son du micro ou de la voix. Rien ne bouge au repos. Sans animations
 * Android, ou vagues coupées dans « Apparence », elle passe d'un coup à sa place.
 */
final class Maree extends View {
    private static final int POINTS = 56;
    /** La vague de derrière : plus haute de 7 dp, à 42 %. */
    private static final float DERRIERE = 7f, PART = .42f;
    private final Paint encre = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trace = new Path();
    private final float dp;
    private final boolean vagues;
    /** Les deux couleurs de l'eau, et la taille pour laquelle leur dégradé est calculé. */
    private int c1, c2, largeur, hauteur;
    /** Deux bords mobiles (Duo) ou une surface sur un fond plein (dictée, voix). */
    private final boolean deuxBords;
    /** Débordement sous la vue, pour couvrir la zone du geste Android. */
    private float haut = 1, bas = 1, butHaut = 1, butBas = 1, houle, butHoule, son, vitesse = .13f, milieu = .5f;
    private double temps;
    private long avant;

    Maree(Context c, boolean deuxBords) {
        super(c);
        this.deuxBords = deuxBords;
        dp = c.getResources().getDisplayMetrics().density;
        vagues = Habillage.vagues(c);
        encre.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Position réelle du trait entre les deux moitiés, de 0 à 1. */
    void milieu(float m) {
        if (m <= 0 || m >= 1 || Math.abs(m - milieu) < .001f) return;
        milieu = m;
        postInvalidateOnAnimation();
    }

    /**
     * Amène l'eau, de {@code couleur} à {@code couleur2}, entre {@code h} et {@code b}. {@code vague} : houle minimale en dp ;
     * {@code v} : part du chemin parcourue par image.
     */
    void aller(int couleur, int couleur2, float h, float b, float vague, float v) {
        if (c1 != couleur || c2 != couleur2) {
            teindre(couleur, couleur2);
            // Une autre personne : sa couleur part de son propre bord, elle ne reprend pas
            // la place laissée par la précédente.
            haut = bas = h + b >= 1 ? 1 : 0;
        }
        butHaut = h;
        butBas = b;
        butHoule = vague;
        vitesse = v;
        lancer();
    }

    /** La couleur se retire vers le bord le plus proche. */
    void vider(float v) {
        float fin = !deuxBords || butHaut + butBas > 1 ? 1 : 0;
        if (deuxBords && butHaut + butBas == 1) fin = .5f;
        if (haut == bas) return;
        butHaut = butBas = fin;
        butHoule = son = 0;
        vitesse = v;
        lancer();
    }

    /** Niveau du micro ou de la voix, de 0 à 1 : la surface ondule avec un vrai son. */
    void niveau(float n) {
        if (Float.isNaN(n)) return;
        son = Math.max(son, Math.max(0, Math.min(1, n)));
        lancer();
    }

    /** Reprend la place d'une autre marée, pour qu'un panneau en remplace un autre sans saut. */
    void reprendre(Maree m) {
        teindre(m.c1, m.c2);
        haut = butHaut = m.haut;
        bas = butBas = m.bas;
        houle = m.houle;
        temps = m.temps;
        invalidate();
    }

    private void teindre(int a, int b) {
        c1 = a;
        c2 = b;
        largeur = hauteur = 0;
        encre.setColor(a);
    }

    private boolean anime() { return vagues && ValueAnimator.areAnimatorsEnabled(); }

    private void lancer() {
        if (!anime()) {
            haut = butHaut;
            bas = butBas;
            houle = son = 0;
        }
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas c) {
        long maintenant = SystemClock.uptimeMillis();
        // Après une pause (vue cachée), on reprend sans rattraper le temps perdu.
        float ecoule = avant == 0 || maintenant - avant > 250 ? Vague.IMAGE_MS : maintenant - avant;
        avant = maintenant;
        float images = ecoule / Vague.IMAGE_MS;
        temps += ecoule / 1000.0;
        haut = Vague.vers(haut, butHaut, vitesse, images);
        bas = Vague.vers(bas, butBas, vitesse, images);
        houle = Vague.vers(houle, butHoule + son * 17f, son * 17f > houle ? .35f : .12f, images);
        son *= (float) Math.pow(.86, images);
        boolean mouvement = Math.abs(butHaut - haut) + Math.abs(butBas - bas) > .0015f || houle > .25f || butHoule > 0;
        if (!mouvement) {
            haut = butHaut;
            bas = butBas;
            houle = 0;
        }
        dessiner(c);
        if (mouvement && anime() && isAttachedToWindow()) postInvalidateOnAnimation();
        else avant = 0;
    }

    private void dessiner(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || bas - haut < .004f) return;
        if (w != largeur || h != hauteur) {
            largeur = w;
            hauteur = h;
            encre.setShader(c1 == c2 ? null : new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
        }
        if (!deuxBords && haut > .002f) {
            // Une deuxième vague, plus pâle, passe derrière la première. Elle se couche avec elle.
            float leve = DERRIERE * dp * Math.min(1f, (1f - haut) * 12f);
            trace.rewind();
            for (int i = 0; i <= POINTS; i++) {
                float x = i / (float) POINTS;
                float y = haut * h - leve + houle * dp * Vague.ecart(1 - x, temps * .8 + 2.1, 0);
                if (i == 0) trace.moveTo(0, y);
                else trace.lineTo(x * w, y);
            }
            trace.lineTo(w, h);
            trace.lineTo(0, h);
            trace.close();
            encre.setAlpha(Math.round(255 * PART));
            c.drawPath(trace, encre);
            encre.setAlpha(255);
        }
        trace.rewind();
        for (int i = 0; i <= POINTS; i++) {
            float x = i / (float) POINTS, y = bord(haut, x, h, 0);
            if (i == 0) trace.moveTo(0, y);
            else trace.lineTo(x * w, y);
        }
        if (deuxBords) for (int i = POINTS; i >= 0; i--) {
            float x = i / (float) POINTS;
            trace.lineTo(x * w, bord(bas, x, h, 2.1f));
        } else {
            trace.lineTo(w, h);
            trace.lineTo(0, h);
        }
        trace.close();
        c.drawPath(trace, encre);
    }

    private float bord(float y, float x, int h, float decalage) {
        float force = houle * dp * (deuxBords ? Vague.attenue(y) : 1f);
        return Vague.replacer(y, deuxBords ? milieu : .5f) * h + force * Vague.ecart(x, temps, decalage);
    }
}
