package fr.parlance.clavier;

/** Calculs de la marée, sans Android : lissage dans le temps, forme du bord, contraste. */
final class Vague {
    private Vague() {}

    /** Durée d'une image de référence : les vitesses sont données pour 60 images par seconde. */
    static final float IMAGE_MS = 1000f / 60f;

    /**
     * Rapproche {@code actuel} de {@code cible}. {@code v} est la part parcourue en une image à
     * 60 Hz ; {@code images} le nombre d'images écoulées (0,5 à 120 Hz). Le mouvement dure donc
     * autant de temps sur tous les écrans.
     */
    static float vers(float actuel, float cible, float v, float images) {
        if (images <= 0) return actuel;
        return actuel + (cible - actuel) * (1f - (float) Math.pow(1f - v, images));
    }

    /** Hauteur du bord à l'abscisse {@code x} (0 à 1), entre -1 et 1, nulle sur les côtés. */
    static float ecart(float x, double t, float decalage) {
        double s = Math.sin(x * 9 + t * 3 + decalage) + .6 * Math.sin(x * 19 - t * 4.4) + .25 * Math.sin(x * 37 + t * 7);
        return (float) (Math.sin(Math.PI * x) * s / 1.85);
    }

    /** Une houle qui s'aplatit près des bords de l'écran, pour finir sur une ligne nette. */
    static float attenue(float y) { return Math.max(0f, Math.min(1f, 4f * y * (1f - y))); }

    /** Place 0,5 sur le milieu réel de l'écran (le trait entre les deux moitiés). */
    static float replacer(float y, float milieu) {
        return y <= .5f ? y * 2f * milieu : milieu + (y - .5f) * 2f * (1f - milieu);
    }

    /** Couleur {@code dessus} posée à {@code part} (0 à 1) sur {@code fond}. */
    static int poser(int dessus, int fond, float part) {
        int r = 0xff;
        for (int d = 16; d >= 0; d -= 8) {
            int a = (dessus >> d) & 0xff, b = (fond >> d) & 0xff;
            r = (r << 8) | Math.round(a * part + b * (1 - part));
        }
        return r;
    }

    private static double lumiere(int c) {
        double[] v = {(c >> 16 & 0xff) / 255.0, (c >> 8 & 0xff) / 255.0, (c & 0xff) / 255.0};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= .03928 ? v[i] / 12.92 : Math.pow((v[i] + .055) / 1.055, 2.4);
        return .2126 * v[0] + .7152 * v[1] + .0722 * v[2];
    }

    /** Contraste entre deux couleurs opaques, de 1 à 21 (4,5 au moins pour lire un texte). */
    static double contraste(int a, int b) {
        double x = lumiere(a), y = lumiere(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }
}
