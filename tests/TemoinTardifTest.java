package fr.parlance.clavier;

/**
 * Non-régression du correctif « témoin tardif ».
 *
 * Direct.avancer() relève désormais le brouillon Zipformer au retour de la
 * relecture Canary, et non plus à son envoi. Le brouillon témoin couvre donc
 * tout le passage relu. Ce test fixe ce que Fil doit garantir dans ce cas :
 *  1. un témoin à jour permet d'afficher plus tôt un groupe de trois mots ;
 *  2. une seule relecture ne fait jamais apparaître une paire isolée,
 *     même corroborée (cas « Il n'a », « Ainsi le » réécrits sur le banc) ;
 *  3. le témoin ne peut ni ajouter ses propres mots, ni valider un mot
 *     contesté, ni dépasser la relecture ;
 *  4. la voie sans témoin (anglais, autres langues) reste inchangée.
 * Les phrases viennent des extraits FLEURS publics de out/qa153 et du banc.
 */
public final class TemoinTardifTest {
    private static int tests;

    private static void verifier(String sortie, String attendu, String cas) {
        tests++;
        if (!sortie.equals(attendu))
            throw new AssertionError(cas + " : [" + sortie + "] au lieu de [" + attendu + "]");
    }

    public static void main(String[] args) {
        String relu = "Cela semble raisonnable car la terre";

        // 1. Même relecture, témoin relevé à l'envoi (1.5.3) puis au retour (correctif).
        Fil envoi = new Fil();
        verifier(envoi.confirmer(relu, "CELA SEMBLE RAIS"), "", "témoin en retard");
        Fil retour = new Fil();
        verifier(retour.confirmer(relu, "CELA SEMBLE RAISONNABLE CAR LA"), "Cela semble raisonnable",
                "témoin à jour : trois mots dès la première relecture");
        // La relecture suivante prolonge sans rien réécrire.
        verifier(retour.confirmer("Cela semble raisonnable car la terre n'a pas l'impression de bouger",
                "CELA SEMBLE RAISONNABLE CAR LA TERRE N'A PAS L'IMPRESSION DE B"),
                "Cela semble raisonnable car la terre", "prolongement borné, sans réécriture");

        // 2. Une seule relecture, deux mots corroborés : rien. La 1.5.3 affichait
        //    ces paires, puis la fin du segment les réécrivait (banc, extraits 27 et 28).
        verifier(new Fil().confirmer("Il n'a qualifié de rumeurs", "IL N'A QUALIFIÉ DE"), "", "paire « Il n'a »");
        verifier(new Fil().confirmer("Ainsi le cynique crayon était", "AINSI LE CYNIQUE CRAYON"), "",
                "paire « Ainsi le »");
        verifier(new Fil().confirmer("Il aime le jour et le soir", "IL AIME LE JOURNAL LE MATIN"), "",
                "paire avant un mot contesté");

        // 3a. Le témoin ne valide pas un mot contesté : « car » contre « par ».
        verifier(new Fil().confirmer(relu, "CELA SEMBLE RAISONNABLE PAR LA"), "", "mot contesté");
        // 3b. Le témoin peut être plus long que la relecture, sans y ajouter de mots.
        String s = new Fil().confirmer("Je te confirme que demain je",
                "JE TE CONFIRME QUE DEMAIN JE PASSE TE PRENDRE");
        verifier(s, "Je te confirme que", "témoin plus long que la relecture");
        // 3c. Un témoin sans aucun accord n'ouvre rien.
        verifier(new Fil().confirmer(relu, "C'EST UNE BONNE OCCASION"), "", "témoin étranger");
        // 3d. Le mot peut-être encore en cours reste caché, même si les deux moteurs l'ont.
        verifier(new Fil().confirmer("Bonjour à tous les amis", "BONJOUR À TOUS LES AMIS"), "Bonjour à tous",
                "dernier mot commun réservé");

        // 4. Voie sans témoin inchangée : deux relectures concordantes, trois mots au moins.
        Fil anglais = new Fil();
        verifier(anglais.confirmer("I will meet you at the", ""), "", "anglais, première lecture");
        verifier(anglais.confirmer("I will meet you at the station tomorrow.", ""), "I will meet you at",
                "anglais, deuxième lecture");

        // Deux relectures concordantes sur trois mots suffisent toujours, témoin ou non.
        Fil deux = new Fil();
        verifier(deux.confirmer("Demain je passe te", "DEMAIN JE"), "", "première relecture, témoin court");
        verifier(deux.confirmer("Demain je passe te prendre", "DEMAIN JE PASSE TE"), "Demain je passe",
                "deuxième relecture concordante");

        System.out.println(tests + " vérifications du témoin tardif réussies.");
    }
}
