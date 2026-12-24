package fr.parlance.clavier;

public final class GainTest {
    private static int tests;
    private static void verifier(boolean ok, String quoi) { tests++; if (!ok) throw new AssertionError(quoi); }

    public static void main(String[] args) {
        float[] fort = {0.1f, -0.6f, 0.3f};
        verifier(Gain.normaliser(fort) == fort, "prise déjà forte : inchangée");
        float[] faible = {0.01f, -0.05f, 0.02f};
        float[] y = Gain.normaliser(faible);
        verifier(Math.abs(y[1] + 0.4f) < 1e-6, "gain plafonné à ×8 : " + y[1]);
        verifier(faible[1] == -0.05f, "l'original n'est pas modifié");
        float[] moyen = {0.2f, -0.1f};
        verifier(Math.abs(Gain.normaliser(moyen)[0] - 0.5f) < 1e-6, "pic ramené à 0,5");
        float[] silence = new float[100];
        verifier(Gain.normaliser(silence) == silence, "silence inchangé");
        verifier(Gain.normaliser(null) == null, "absence de son");
        System.out.println("GainTest : " + tests + " vérifications.");
    }
}
