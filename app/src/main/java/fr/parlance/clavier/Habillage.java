package fr.parlance.clavier;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** L'habillage choisi dans « Apparence » : couleur, clarté, texte de la dictée, vagues. */
final class Habillage {
    private Habillage() {}

    static final int AUTO = 0, CLAIR = 1, SOMBRE = 2;
    /** Taille du texte dicté, en sp : petite, normale, grande. */
    private static final int[] TEXTE = {18, 21, 26}, TEXTE_SERRE = {15, 17, 20};
    private static final int[] STYLES = {R.style.Parlance, R.style.Parlance_soleil, R.style.Parlance_algue, R.style.Parlance_lagon,
            R.style.Parlance_ocean, R.style.Parlance_crepuscule, R.style.Parlance_bruyere, R.style.Parlance_galet};

    static SharedPreferences options(Context c) { return c.getSharedPreferences("options", Context.MODE_PRIVATE); }

    static String theme(Context c) { return Themes.CLES[Themes.rang(options(c).getString("theme", Themes.DEFAUT))]; }
    static int style(Context c) { return STYLES[Themes.rang(theme(c))]; }
    static int clarte(Context c) { return borner(options(c).getInt("clarte", AUTO)); }
    static int taille(Context c) { return borner(options(c).getInt("texte_dictee", 1)); }
    static int texte(Context c, boolean serre) { return (serre ? TEXTE_SERRE : TEXTE)[taille(c)]; }
    static boolean vagues(Context c) { return options(c).getBoolean("vagues", true); }

    private static int borner(int v) { return Math.max(0, Math.min(2, v)); }

    /** Tout ce qui se voit dans l'appli : si cela change, un écran déjà ouvert se redessine. */
    static String signature(Context c) { return theme(c) + clarte(c) + vagues(c); }
    /** Le même, pour le clavier, qui a sa propre clarté. */
    static String clavier(Context c) { return theme(c) + options(c).getBoolean("noir", true) + taille(c) + vagues(c); }

    /** Le jour ou la nuit choisis pour l'appli passent avant ceux du téléphone, menus compris. */
    static void eclairer(android.app.Activity c) {
        int clarte = clarte(c.getBaseContext());
        if (clarte == AUTO) return;
        Configuration conf = new Configuration();
        conf.fontScale = 0;
        conf.uiMode = Configuration.UI_MODE_TYPE_UNDEFINED | (clarte == SOMBRE ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        c.applyOverrideConfiguration(conf);
    }
}
