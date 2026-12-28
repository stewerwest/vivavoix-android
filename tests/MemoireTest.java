package fr.parlance.clavier;

import java.util.HashMap;
import java.util.Map;

/** Une correction ponctuelle ne doit pas réécrire partout un petit mot courant. */
public final class MemoireTest {
    private static void vrai(boolean ok, String quoi) { if (!ok) throw new AssertionError(quoi); }

    public static void main(String[] a) {
        // Le défaut signalé : « en » complété en « envie » à la main devient une règle générale.
        Map<String,String> regle = new HashMap<>();
        regle.put(Corrections.key("en"), "envie");
        vrai(Corrections.apply("Je suis en train", regle).equals("Je suis envie train"), "effet de la règle");

        Suivi s = new Suivi();
        s.add(0, "J'ai en", "J'ai en");
        Suivi.Mot m = s.change(7, 7, "vie");
        vrai(m != null && m.source.equals("en") && m.current.equals("envie") && m.eligible(), "correction suivie");
        for (String mot : new String[] {"en", "En", "EN", "ou", "où", "les", "c'est", "C’est", "j'ai", "à", "été"})
            vrai(Corrections.courant(mot), "mot courant : " + mot);
        for (String mot : new String[] {"parakit", "Vivavoix", "gyroroue", "envie", "Stewe", "", null})
            vrai(!Corrections.courant(mot), "mot à apprendre : " + mot);

        // Effacer « vie » pour retrouver le mot entendu doit pouvoir supprimer une ancienne règle.
        s = new Suivi();
        s.add(0, "Je suis en", "Je suis envie");
        for (int fin = 13; fin > 10; fin--) m = s.change(fin - 1, fin, "");
        vrai(m != null && m.current.equals("en") && m.eligible(), "retour au mot entendu");

        // Un effacement abandonné reste ignoré.
        s = new Suivi();
        s.add(0, "bonjour", "bonjour");
        for (int fin = 7; fin > 3; fin--) m = s.change(fin - 1, fin, "");
        vrai(m != null && !m.eligible(), "effacement abandonné");
        System.out.println("MemoireTest : réussi");
    }
}
