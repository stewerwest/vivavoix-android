package fr.parlance.clavier;

/** Une relecture sans témoin ne garde que les réponses courtes, jamais une phrase inventée sur un bruit. */
public final class PreuveTest {
    private static int n;
    private static void egal(String attendu, String relu) {
        n++;
        String r = Preuve.sansTemoin(relu);
        if (!attendu.equals(r)) throw new AssertionError("« " + relu + " » → « " + r + " », attendu « " + attendu + " »");
    }
    private static void reponse(String attendu, String relu, String temoin) {
        n++;
        String r = Preuve.reponse(relu, temoin);
        if (!attendu.equals(r)) throw new AssertionError("« " + relu + " », témoin « " + temoin + " » → « " + r + " »");
    }
    public static void main(String[] a) {
        for (String bruit : new String[]{"d'accord", "d'accord.", "Merci pour votre", "Merci pour votre réponse.", "Tu as raison.", "À partir de",
                "À l'écart.", "À l'école.....", "à cause de la sécurité.", "d'accord, d'accord, d'accord", "Yeah.", "", " ", "...", null}) egal("", bruit);
        for (String vrai : new String[]{"Oui.", "oui", "Non.", "Quoi?", "Quoi ?", "Ok.", "Okay.", "Stop.", "Allô ?"}) egal(vrai, vrai);
        egal("Oui", "We");
        egal("Oui.", "Ui.");
        egal("Oui.", "Fui.");
        reponse("Non.", "Não.", "NON");
        reponse("Non.", "No.", "NON");
        reponse("Non.", "Non.", "NON");
        reponse("Salut.", "Salute.", "SALUT");
        reponse("Oui", "We", "OUI");
        reponse("Nous.", "Nous.", "NON");
        reponse("No.", "No.", "NOTE");
        reponse("Okay.", "Okay.", "AUCUN");
        reponse("Bon.", "Bon.", "NON");
        reponse("Je dis non.", "Je dis non.", "NON");
        reponse("D'accord.", "D'accord.", "DEMAIN");
        reponse("Attends.", "Attends.", "NON");
        System.out.println("PreuveTest : " + n + " vérifications.");
    }
}
