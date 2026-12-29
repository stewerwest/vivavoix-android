package fr.parlance.clavier;

/** Parakeet qui passe à l'anglais ou perd la phrase : phrases FLEURS publiques, avec des voix autour. */
public final class DecrocheTest {
    private static void vrai(boolean ok, String quoi) { if (!ok) throw new AssertionError(quoi); }

    public static void main(String[] a) {
        String temoin = "SELON LA POLICE IL EST PEU PROBABLE QUE LE CONDUCTEUR DU VÉHICULE FASSE L'OBJET DE POURSUITES";
        String bon = "Selon la police, il est peu probable que le conducteur du véhicule fasse l'objet de poursuites.";
        vrai(Accord.decroche("Certain festivals.", temoin), "phrase perdue");
        vrai(Accord.decroche("The police said that the driver will not be charged.", temoin), "anglais");
        vrai(!Accord.decroche(bon, temoin), "bonne relecture");
        vrai(!Accord.decroche("Selon la police, il est probable que ce conducteur fasse l'objet de poursuites.", temoin), "petites différences");
        // Témoin en retard : une relecture plus complète reste acceptée.
        vrai(!Accord.decroche(bon, "SELON LA POLICE IL EST"), "témoin en retard");
        vrai(!Accord.decroche("Yeah.", "OUI D'ACCORD"), "trop court pour juger");
        vrai(!Accord.decroche("Bonjour.", ""), "sans témoin");
        vrai(Accord.plusProche("Certain festivals.", bon, temoin).equals(bon), "la seconde lecture sauve la phrase");
        vrai(Accord.plusProche(bon, "Certain festivals.", temoin).equals(bon), "ne jamais empirer");
        vrai(Accord.plusProche(bon, "", temoin).equals(bon) && Accord.plusProche(bon, null, temoin).equals(bon), "pas de seconde lecture");
        System.out.println("DecrocheTest : réussi");
    }
}
