package fr.parlance.clavier;

import java.io.FileInputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Choisir vite un mot ou une phrase, retrouver ce qui a été tapé, décider de ce qui s'apprend. */
public final class ChoixTest {
    private static void egal(Object vu, Object voulu, String quoi) {
        if (!String.valueOf(voulu).equals(String.valueOf(vu))) throw new AssertionError(quoi + " : « " + vu + " » au lieu de « " + voulu + " »");
    }
    private static String t(String s, int[] m) { return m == null ? null : s.substring(m[0], m[1]); }

    public static void main(String[] a) throws Exception {
        String s = "Bonjour Marie. Je suis envie train d'arriver à 18.30 devant la gare ! À tout de suite";
        egal(t(s, Choix.mot(s, s.indexOf("vie"))), "envie", "mot touché");
        egal(t(s, Choix.mot(s, s.indexOf(" train"))), "envie", "espace touchée : le mot voisin");
        egal(t(s, Choix.mot(s, s.length())), "suite", "fin du message");
        egal(t("", Choix.mot("", 0)), null, "message vide");
        int[] suis = Choix.mot(s, s.indexOf("suis")), arriver = Choix.mot(s, s.indexOf("arriver"));
        egal(t(s, Choix.entre(suis, arriver)), "suis envie train d'arriver", "glisser vers la droite");
        egal(t(s, Choix.entre(arriver, suis)), "suis envie train d'arriver", "glisser vers la gauche");
        egal(t(s, Choix.elargir(s, suis[0], suis[1], 1)), "suis envie", "un mot après");
        egal(t(s, Choix.elargir(s, suis[0], suis[1], -1)), "Je suis", "un mot avant");
        egal(t(s, Choix.elargir(s, 0, 7, -1)), "Bonjour", "bord gauche");
        egal(t(s, Choix.elargir(s, s.length() - 5, s.length(), 1)), "suite", "bord droit");
        String phrase = "Je suis envie train d'arriver à 18.30 devant la gare";
        egal(t(s, Choix.phrase(s, suis[0], suis[1])), phrase, "phrase entière, sans sa ponctuation");
        egal(t(s, Choix.phrase(s, s.length(), s.length())), "À tout de suite", "dernière phrase sans rien choisir");
        egal(t("Oui. Merci.", Choix.phrase("Oui. Merci.", 11, 11)), "Merci", "dernière phrase finie");
        egal(t("  ", Choix.phrase("  ", 1, 1)), null, "aucune phrase");
        egal(t(s, Choix.phrase(s, 3, suis[1])), "Bonjour Marie. " + phrase, "choix à cheval sur deux phrases");
        egal(t("« Salut ! »", Choix.tout("« Salut ! »")), "Salut", "tout le message");

        egal(Choix.tape("Je vois Stewe demain", 8, " demain"), "Stewe", "tapé au milieu");
        egal(Choix.tape("Je vois Stewe ", 8, ""), "Stewe ", "tapé à la fin");
        egal(Choix.tape("Je vois demain", 7, " demain"), "", "rien tapé");
        egal(Choix.tape("autre texte", 8, " demain"), null, "champ changé");

        // Règles : « en » ne devient jamais « envie » partout ; un nom inconnu s'apprend.
        egal(Choix.regle("en", null, "envie", true, true).action, Choix.RIEN, "petit mot courant");
        Choix.Regle r = Choix.regle("envie", "en", "en", true, false);
        egal(r.action + " " + r.source, Choix.OUBLIER + " en", "la règle fautive disparaît");
        r = Choix.regle("vive voix", null, "Vivavoix", false, true);
        egal(r.action + " " + r.defaut, Choix.RETENIR + " true", "nom propre appris");
        r = Choix.regle("lundi", null, "mardi", true, false);
        egal(r.action + " " + r.defaut, Choix.RETENIR + " false", "deux mots connus : seulement si demandé");
        egal(Choix.regle("Lundi", null, "lundi", true, false).action, Choix.RIEN, "majuscule de début de phrase");
        egal(Choix.regle("paris", null, "Paris", true, true).defaut, true, "majuscule tapée exprès");
        r = Choix.regle("Vivavox", "vivavois", "Vivavoix.", false, false);
        egal(r.source + ">" + r.cible, "vivavois>Vivavoix", "la règle repart du mot entendu");
        egal(Choix.regle("je suis bien arrivé ce matin", null, "je suis bien rentré ce matin", true, false).action, Choix.RIEN, "une phrase ne s'apprend pas");
        egal(Choix.regle("gyroroue", null, "18", false, true).action, Choix.RIEN, "un nombre ne s'apprend pas");

        Map<String, String> regles = new HashMap<>();
        regles.put(Corrections.key("vive voix"), "Vivavoix");
        regles.put(Corrections.key("voix"), "voie");
        regles.put(Corrections.key("parakit"), "Para Kit");
        egal(Corrections.apply("J'ouvre Vive voix. Ma voix, parakit !", regles), "J'ouvre Vivavoix. Ma voie, Para Kit !", "règle à plusieurs mots");
        egal(Corrections.apply("vive, voix", regles), "vive, voie", "séparés par une virgule : ce n'est pas l'expression");
        egal(Corrections.apply("vive voix@site.fr", regles), "vive voix@site.fr", "adresse protégée");
        egal(Corrections.expression("un deux trois quatre cinq"), false, "quatre mots au plus");
        egal(Corrections.expression("mise à jour"), true, "mot d'une lettre dans une expression");
        egal(Corrections.valid("à"), false, "mot seul : deux lettres au moins");

        egal(Choix.homophones("Et"), Arrays.asList("Est", "Ai"), "homophones avec majuscule");
        egal(Choix.homophones("plutôt"), Arrays.asList("plus tôt"), "homophone en deux mots");
        Suggestions d = new Suggestions(new FileInputStream("outils/mots.txt"));
        egal(d.connait("l’avion mangeaient"), true, "mots connus");
        egal(d.connait("vive Vivavoix"), false, "mot inconnu");
        egal(Arrays.asList(Suite.apres("")), "[Je, Bonjour, Merci]", "début de message");
        egal(Arrays.asList(Suite.apres("Demain je ")), "[suis, vais, peux]", "mot suivant");
        egal(Suite.apres("Demain je").length, 0, "mot en cours");
        egal(Suite.apres("Oui, je crois, ").length, 0, "après une virgule");
        egal(Arrays.asList(Suite.apres("C'est ")), "[pas, bon, un]", "apostrophe droite");
        System.out.println("ChoixTest : réussi");
    }
}
