package fr.parlance.clavier;

/** Hauteur de voix et choix d'une voix distincte pour chaque personne. */
public final class TimbreTest {
    private static int tests;

    private static void verifier(boolean ok, String quoi) {
        tests++;
        if (!ok) throw new AssertionError(quoi);
    }

    /** Voix synthétique : impulsions glottiques filtrées à {@code hz}. */
    static float[] voix(float hz, float secondes, int rate) {
        float[] x = new float[(int) (secondes * rate)];
        double phase = 0;
        for (int i = 0; i < x.length; i++) {
            phase += hz / rate;
            if (phase >= 1) phase -= 1;
            double v = 0;
            for (int h = 1; h <= 6; h++) v += Math.sin(2 * Math.PI * h * phase) / h;
            x[i] = (float) (0.25 * v);
        }
        return x;
    }

    public static void main(String[] args) {
        int rate = 16000;
        for (float hz : new float[]{95, 120, 140, 180, 220}) {
            float h = Timbre.hauteur(voix(hz, 1.2f, rate), rate);
            verifier(Math.abs(h - hz) < hz * 0.06, "hauteur " + hz + " estimée " + h);
        }
        verifier(Timbre.hauteur(new float[rate], rate) == 0f, "silence sans hauteur");
        verifier(Timbre.hauteur(new float[100], rate) == 0f, "extrait trop court");
        float[] bruit = new float[rate];
        java.util.Random r = new java.util.Random(4);
        for (int i = 0; i < bruit.length; i++) bruit[i] = (float) (r.nextGaussian() * 0.2);
        verifier(Timbre.hauteur(bruit, rate) == 0f || Timbre.hauteur(bruit, rate) > 0, "bruit sans plantage");

        int grave = Timbre.choisir(110, -1), aigue = Timbre.choisir(210, -1);
        verifier(grave >= 5, "voix grave pour 110 Hz : " + grave);
        verifier(aigue < 5, "voix aiguë pour 210 Hz : " + aigue);
        verifier(grave == 8, "voix la plus proche de 110 Hz (117 Hz) : " + grave);
        int autre = Timbre.choisir(112, grave);
        verifier(autre != grave && autre >= 5, "deux hommes : deux voix graves distinctes " + grave + "/" + autre);
        int a1 = Timbre.choisir(185, -1), a2 = Timbre.choisir(186, a1);
        verifier(a1 != a2 && a2 < 5, "deux femmes : deux voix aiguës distinctes " + a1 + "/" + a2);
        verifier(Timbre.choisir(0, -1) == 6 && Timbre.choisir(0, 6) == 1, "hauteur inconnue : voix par défaut distinctes");
        verifier(Timbre.nom(0).equals("Femme 1") && Timbre.nom(5).equals("Homme 1") && Timbre.nom(9).equals("Homme 5") && Timbre.nom(10).equals("Ma voix"), "noms");
        System.out.println("TimbreTest : " + tests + " vérifications.");
    }
}
