package fr.parlance.clavier;

/**
 * Remonte le niveau d'une prise faible avant Parakeet, dont l'entrée très faible
 * dégrade la reconnaissance (k2-fsa/sherpa-onnx#4024). Banc PC sur 2 × 40 extraits :
 * 5,5 % → 4,8 % d'erreurs en débit normal ; prises atténuées ÷8 : 6,9 % → 4,8 % en
 * débit rapide ; coût mesuré : 4,8 % → 5,2 % en débit rapide à niveau normal.
 */
final class Gain {
    static final float CIBLE = 0.5f, SEUIL = 0.25f, MAXI = 8f;
    private Gain() {}

    static float[] normaliser(float[] x) {
        if (x == null) return null;
        float pic = 0f;
        for (float v : x) pic = Math.max(pic, Math.abs(v));
        if (pic <= 1e-4f || pic >= SEUIL) return x;
        float g = Math.min(MAXI, CIBLE / pic);
        float[] y = new float[x.length];
        for (int i = 0; i < x.length; i++) y[i] = x[i] * g;
        return y;
    }
}
