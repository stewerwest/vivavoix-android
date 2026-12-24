package fr.parlance.clavier;

/**
 * Les couleurs d'un thème de Vivavoix, jour ou nuit, les mêmes que sur Windows. L'eau du thème :
 * ma voix. Une autre eau, bien différente : l'autre personne dans Duo, et rien d'autre. Le reste est
 * une encre et des fonds qui prennent une pointe de la teinte du thème.
 */
final class Couleurs {
    final int fond, carte, encre, gris, accent, pastel, trait;
    /** Les deux couleurs du dégradé : la mienne, celle de l'autre personne. */
    final int moi, moi2, lui, lui2;
    /** Bouton principal : l'encre, avec son texte. */
    final int bouton, boutonTexte;
    /** Clavier : derrière les touches, touche de lettre, touche spéciale, barre du haut, bouton de la barre. */
    final int plateau, touche, commande, barre, pastille;
    /** Interrupteur allumé, éteint. */
    final int allume, eteint;
    final int alerte, succes;
    /** Fond d'un bouton secondaire, transparent : visible sur une carte comme sur la marée. */
    final int creux;
    /** Part de l'encre pour un texte secondaire, lisible aussi sur la marée. */
    final float doux;

    Couleurs(String theme, boolean nuit) {
        int rang = Themes.rang(theme), h = Themes.teinte(rang);
        // Galet est un gris : ses mots colorés restent sobres.
        double vif = "galet".equals(Themes.CLES[rang]) ? .35 : 1;
        int[] eau = Themes.eau(rang, nuit), autre = Themes.eau(Themes.autre(rang), nuit);
        moi = eau[0];
        moi2 = eau[1];
        lui = autre[0];
        lui2 = autre[1];
        if (nuit) {
            fond = Themes.oklch(.185, .014, h);
            carte = Themes.oklch(.225, .018, h);
            encre = Themes.oklch(.965, .008, h);
            gris = Themes.oklch(.76, .022, h);
            accent = Themes.oklch(.81, .11 * vif, h);
            pastel = Themes.oklch(.31, .05 * vif, h);
            trait = Themes.oklch(.335, .022, h);
            bouton = encre;
            boutonTexte = Themes.oklch(.2, .03, h);
            plateau = Themes.oklch(.145, .012, h);
            touche = Themes.oklch(.315, .022, h);
            commande = Themes.oklch(.215, .018, h);
            barre = fond;
            pastille = Themes.oklch(.27, .02, h);
            allume = Themes.oklch(.6, .13 * vif, h);
            eteint = Themes.oklch(.42, .02, h);
            alerte = 0xffffb4ab;
            succes = 0xff8fdcb4;
            doux = .92f;
            // Plus clair que la carte, plus sombre que l'eau : il se voit sur les deux.
            creux = 0xb8 << 24 | Themes.oklch(.29, .02, h) & 0x00ffffff;
        } else {
            fond = Themes.oklch(.962, .010, h);
            carte = Themes.oklch(.992, .004, h);
            encre = Themes.oklch(.225, .035, h);
            gris = Themes.oklch(.48, .03, h);
            accent = Themes.oklch(.47, .13 * vif, h);
            pastel = Themes.oklch(.935, .035 * vif, h);
            trait = Themes.oklch(.905, .014, h);
            bouton = encre;
            boutonTexte = 0xffffffff;
            plateau = Themes.oklch(.915, .012, h);
            touche = 0xffffffff;
            commande = Themes.oklch(.845, .018, h);
            barre = Themes.oklch(.9, .014, h);
            pastille = fond;
            allume = accent;
            eteint = Themes.oklch(.8, .02, h);
            alerte = 0xffb3261e;
            succes = 0xff1c6b45;
            doux = .83f;
            creux = 0x1c << 24 | encre & 0x00ffffff;
        }
    }

    /** Encre adoucie, transparente : la couleur de dessous (carte ou marée) passe à travers. */
    int encreDouce() { return Math.round(doux * 255) << 24 | encre & 0x00ffffff; }
}
