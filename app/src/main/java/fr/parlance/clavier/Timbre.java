package fr.parlance.clavier;

import java.util.Arrays;

/**
 * Hauteur de la voix et choix d'une voix de synthèse proche, sans réseau.
 * Les hauteurs des dix voix Supertonic 3 ont été mesurées sur PC avec la même
 * estimation (essais-pc/essai_chaine.py) : 0 à 4 aiguës, 5 à 9 graves.
 */
final class Timbre {
    static final float[] VOIX_HZ = {178, 185, 160, 200, 157, 138, 95, 101, 117, 83};
    static final float SEUIL_AIGU = 150f;

    private Timbre() {}

    /** Hauteur médiane en Hz des trames voisées, 0 si la parole est trop faible. */
    static float hauteur(float[] x, int rate) {
        if (x == null) return 0f;
        int n = rate / 25, pas = n / 2;
        int bas = rate / 400, haut = rate / 70;
        if (x.length < n || haut >= n) return 0f;
        float[] res = new float[x.length / pas + 1];
        int k = 0;
        float[] t = new float[n];
        for (int i = 0; i + n <= x.length; i += pas) {
            double moyenne = 0;
            for (int j = 0; j < n; j++) moyenne += x[i + j];
            moyenne /= n;
            double energie = 0;
            for (int j = 0; j < n; j++) {
                t[j] = (float) (x[i + j] - moyenne);
                energie += t[j] * t[j];
            }
            if (Math.sqrt(energie / n) < 0.02) continue;
            double meilleur = -1;
            int retard = -1;
            for (int d = bas; d < haut; d++) {
                double c = 0;
                for (int j = 0; j + d < n; j++) c += t[j] * t[j + d];
                if (c > meilleur) { meilleur = c; retard = d; }
            }
            if (retard > 0 && meilleur > 0.45 * energie) res[k++] = rate / (float) retard;
        }
        if (k == 0) return 0f;
        float[] v = Arrays.copyOf(res, k);
        Arrays.sort(v);
        return v[k / 2];
    }

    /** Voix la plus proche de la hauteur donnée dans le même registre, différente de {@code exclue}. */
    static int choisir(float hz, int exclue) {
        if (hz <= 0) return exclue == 6 ? 1 : 6;
        boolean aigu = hz >= SEUIL_AIGU;
        int meilleur = -1;
        float ecart = Float.MAX_VALUE;
        for (int passe = 0; passe < 2 && meilleur < 0; passe++) {
            for (int i = 0; i < VOIX_HZ.length; i++) {
                if (i == exclue) continue;
                if (passe == 0 && (i < 5) != aigu) continue;
                float e = Math.abs(VOIX_HZ[i] - hz);
                if (e < ecart) { ecart = e; meilleur = i; }
            }
        }
        return meilleur;
    }

    static String nom(int sid) {
        if (sid < 0 || sid >= VOIX_HZ.length) return "Ma voix";
        // Supertonic : voix 0 à 4 de femme (157 à 200 Hz), 5 à 9 d'homme (83 à 138 Hz).
        return (sid < 5 ? "Femme " + (sid + 1) : "Homme " + (sid - 4));
    }
}
