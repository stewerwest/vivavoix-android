package fr.parlance.clavier;

/**
 * Les huit thèmes de Vivavoix, les mêmes que sur Windows (Parlance-Windows/themes.py). Un thème,
 * c'est une eau : les deux couleurs du dégradé qui monte quand le micro écoute, de jour et de nuit.
 * Le reste est calculé dans {@link Couleurs} à partir de sa teinte, toujours aux mêmes clartés.
 */
final class Themes {
    private Themes() {}

    static final String DEFAUT = "corail";
    static final String[] CLES = {"corail", "soleil", "algue", "lagon", "ocean", "crepuscule", "bruyere", "galet"};
    static final String[] NOMS = {"Corail", "Soleil", "Algue", "Lagon", "Océan", "Crépuscule", "Bruyère", "Galet"};
    /** Teinte des gris, en degrés OKLCH. */
    private static final int[] TEINTES = {25, 75, 155, 200, 255, 300, 350, 260};
    private static final int[][] JOUR = {{0xffff9a6b, 0xffff6f7d}, {0xffffd65c, 0xffffa94a}, {0xffa5df77, 0xff4fc894},
            {0xff6fe3cf, 0xff3fbbdc}, {0xff8cc4ff, 0xff7f9dff}, {0xffc3a6ff, 0xffff9fc4}, {0xffffa6cf, 0xffe592f2},
            {0xffcfd8e3, 0xffa9b8ca}};
    private static final int[][] NUIT = {{0xffae3541, 0xff7a295e}, {0xff856000, 0xff8f4308}, {0xff3c7431, 0xff0f6153},
            {0xff0f7272, 0xff17527f}, {0xff2563b8, 0xff3b3f9f}, {0xff6742b8, 0xff93316f}, {0xffa82f6d, 0xff6b2f91},
            {0xff4b5a6d, 0xff343f50}};
    /** Dans Duo, la couleur de l'autre personne : bleue, sauf quand la mienne est déjà froide. */
    private static final int[] AUTRE = {4, 4, 4, 0, 0, 2, 4, 0};

    /** Rang d'un thème ; le premier si {@code cle} n'est pas connue. */
    static int rang(String cle) {
        for (int i = 0; i < CLES.length; i++) if (CLES[i].equals(cle)) return i;
        return 0;
    }

    static int teinte(int rang) { return TEINTES[rang]; }
    static int[] eau(int rang, boolean nuit) { return (nuit ? NUIT : JOUR)[rang]; }
    static int autre(int rang) { return AUTRE[rang]; }

    private static double cube(double x) { return x * x * x; }

    /** Couleur opaque de clarté {@code l} (0 à 1), de vivacité {@code c} et de teinte {@code h} en degrés. */
    static int oklch(double l, double c, double h) {
        double a = c * Math.cos(Math.toRadians(h)), b = c * Math.sin(Math.toRadians(h));
        double x = cube(l + 0.3963377774 * a + 0.2158037573 * b), y = cube(l - 0.1055613458 * a - 0.0638541728 * b),
                z = cube(l - 0.0894841775 * a - 1.2914855480 * b);
        double[] rvb = {4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z,
                -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z,
                -0.0041960863 * x - 0.7034186147 * y + 1.7076147010 * z};
        int sortie = 0xff;
        for (double v : rvb) {
            v = Math.max(0, Math.min(1, v));
            v = v <= 0.0031308 ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055;
            sortie = sortie << 8 | (int) Math.round(v * 255);
        }
        return sortie;
    }
}
