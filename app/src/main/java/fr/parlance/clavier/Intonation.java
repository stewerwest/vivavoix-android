package fr.parlance.clavier;

/** Indice de mélodie en fin de parole, sur signal mono à 16 kHz. */
final class Intonation {
    private static final int FIN = 25600;    // 1,6 s au maximum
    private static final int PAS = 256;      // 16 ms
    private static final int TRAME = 160;    // 40 ms après réduction à 4 kHz
    private static final int RETARD = 61;    // environ 66 Hz
    private static final double DEMI_TONS = 12.0 / Math.log(2.0);

    private Intonation() {}

    /** +1 pour une montée nette, -1 pour une descente nette, sinon 0. */
    static int nuance(float[] pcm, int size) {
        if (pcm == null || size > pcm.length || size < TRAME*4 + 5*PAS) return 0;
        int debut = Math.max(0, size - FIN);
        float pic = 0;
        for (int i = debut; i < size; i++) {
            float v = pcm[i];
            if (!Float.isFinite(v) || Math.abs(v) > 1.01f) return 0;
            pic = Math.max(pic, Math.abs(v));
        }
        if (pic < 0.003f) return 0;
        float seuil = Math.max(0.002f, pic * 0.015f);
        float[] x = new float[TRAME];
        float[] corr = new float[RETARD+2];
        double[] notes = new double[12];
        int n = 0, trous = 0;
        // En remontant depuis la pause, s'arrêter au dernier groupe voisé.
        for (int fin = size; fin - TRAME*4 >= debut && n < notes.length; fin -= PAS) {
            float periode = periode(pcm, fin - TRAME*4, seuil, x, corr);
            if (periode > 0) {
                double note = -DEMI_TONS * Math.log(periode);
                if (n > 0) {
                    // Si l’harmonique dominante change, ramener la note à l’octave voisine.
                    double ecart = note - notes[n-1];
                    if (ecart > 9) note -= 12;
                    else if (ecart < -9) note += 12;
                }
                if (n == 0 || Math.abs(note - notes[n-1]) <= 2.4) {
                    notes[n++] = note;
                    trous = 0;
                    continue;
                }
            }
            if (n > 0 && ++trous > 2) break;
        }
        if (n < 6) return 0;
        double fin = mediane(notes, 0), depart = mediane(notes, n-3);
        double variation = fin - depart;
        if (Math.abs(variation) < 1.5) return 0;
        int sens = variation > 0 ? 1 : -1;
        // Un mouvement plus ancien, suivi d’un plateau, ne suffit pas.
        if (sens * (fin - mediane(notes, (n-3)/2)) < 0.5) return 0;
        double retour = 0;
        for (int i = 1; i < n; i++)
            retour += Math.max(0, sens * (notes[i] - notes[i-1]) - 0.15);
        return retour <= Math.abs(variation)*0.45 ? sens : 0;
    }

    private static double mediane(double[] a, int i) {
        double x = a[i], y = a[i+1], z = a[i+2];
        return Math.max(Math.min(x,y), Math.min(Math.max(x,y),z));
    }

    /** Premier maximum fiable de l’autocorrélation normalisée, affiné par interpolation. */
    private static float periode(float[] pcm, int pos, float seuil, float[] x, float[] corr) {
        float moyenne = 0;
        for (int i = 0; i < TRAME; i++, pos += 4) {
            x[i] = (pcm[pos] + pcm[pos+1] + pcm[pos+2] + pcm[pos+3]) * 0.25f;
            moyenne += x[i];
        }
        moyenne /= TRAME;
        float energie = 0;
        for (int i = 0; i < TRAME; i++) {
            x[i] -= moyenne;
            energie += x[i]*x[i];
        }
        if (energie < TRAME * seuil * seuil) return 0;
        float gauche = energie, droite = energie;
        for (int d = 1; d <= RETARD+1; d++) {
            gauche -= x[TRAME-d]*x[TRAME-d];
            droite -= x[d-1]*x[d-1];
            float somme = 0;
            for (int i = d; i < TRAME; i++) somme += x[i]*x[i-d];
            corr[d] = gauche > energie*0.2f && droite > energie*0.2f
                    ? (float) (somme / Math.sqrt(gauche*droite)) : 0;
        }
        float meilleur = 0;
        for (int d = 2; d <= RETARD; d++)
            if (corr[d] > corr[d-1] && corr[d] >= corr[d+1]) meilleur = Math.max(meilleur,corr[d]);
        float minimum = Math.max(0.74f, meilleur-0.065f);
        for (int d = 2; d <= RETARD; d++) {
            float a = corr[d-1], b = corr[d], c = corr[d+1];
            if (b < minimum || b <= a || b < c) continue;
            if (d < 10) return 0; // au-dessus de la plage de parole retenue
            return d + 0.5f * (a-c) / (a - 2*b + c);
        }
        return 0;
    }
}
