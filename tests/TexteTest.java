package fr.parlance.clavier;

import java.util.Arrays;

public final class TexteTest {
    private static int tests;

    private static String mot(String s, int i) {
        int[] r = Texte.motAutour(s, i);
        return r == null ? null : s.substring(r[0], r[1]);
    }

    private static void egal(Object a, Object b) {
        tests++;
        if (!java.util.Objects.equals(a, b)) throw new AssertionError("[" + a + "] au lieu de [" + b + "]");
    }

    public static void main(String[] args) {
        egal(Texte.nettoyer(" I'll pick you up at six p.m . "), "I'll pick you up at six p.m.");
        egal(Texte.nettoyer("<unk> Bonjour  , à demain"), "Bonjour, à demain");
        egal(Texte.nettoyer(" . "), "");
        egal(Texte.nettoyer(null), "");
        egal(Texte.nettoyer("go straight ahead."), "Go straight ahead.");
        egal(Texte.nettoyer("où es-tu ?"), "Où es-tu?");
        egal(Texte.nettoyer("iPhone en charge."), "iPhone en charge.");
        egal(Texte.nettoyer("¿dónde estás?"), "¿dónde estás?");
        egal(Texte.suite("", "Hello."), "Hello.");
        egal(Texte.suite("Hello.", ""), "Hello.");
        egal(Texte.suite("Hello.", "How are you?"), "Hello. How are you?");

        // Bouton « Mot » de la dictée seule : ce qui reste après l'effacement.
        String[][] mots = {
            {"Bonjour Marie\u202f?", "Bonjour "},
            {"à demain. ", "à "},
            {"l'équipe", ""},
            {"Super 👍", "Super "},
            {"On se voit à 15\u00a0h", "On se voit à 15\u00a0"},
            {"rendez-vous", ""},
            {"", ""},
            {"   ", ""},
        };
        for (String[] m : mots) egal(m[0].substring(0, m[0].length() - Texte.dernierMot(m[0])), m[1]);
        egal(Texte.dernierMot(null), 0);

        // Signaux de la dictée : courts, doux, sans clic au début ni à la fin.
        float[] note = Signaux.accord(Signaux.ECRIT, Signaux.TAUX);
        float crete = 0;
        for (float v : note) crete = Math.max(crete, Math.abs(v));
        egal(Math.abs(crete - Signaux.VOLUME) < 1e-3, true);
        egal(Math.abs(note[0]) < .01f && Math.abs(note[note.length - 2]) < .002f, true);
        egal(note.length < Signaux.TAUX * .4, true);

        int rate = 1000;
        float[] x = new float[3000];
        for (int i = 1000; i < 2000; i++) x[i] = (i % 2 == 0) ? .3f : -.3f;
        float[] r = Texte.rogner(x, rate);
        egal(r.length, 1000 + 60 + 180);
        egal(Texte.rogner(new float[500], rate).length, 0);

        float[] y = new float[10000];
        for (int i = 6000; i < 7000; i++) y[i] = .5f;
        float[] e = Texte.extrait(y, 2000);
        egal(e.length, 2000);
        double s = 0;
        for (float v : e) s += v;
        egal(s >= 999 * .5, true);
        egal(Texte.extrait(new float[10], 2000).length, 10);

        float[] j = Texte.joindre(Arrays.asList(new float[]{1, 1}, new float[]{2}), 3);
        egal(Arrays.toString(j), Arrays.toString(new float[]{1, 1, 0, 0, 0, 2}));
        egal(Texte.joindre(java.util.Collections.<float[]>emptyList(), 3).length, 0);
        egal(Texte.pourVoix("Rendez-vous à 18 h 30 devant la gare.", "fr"), "Rendez-vous à 18 heures 30 devant la gare.");
        egal(Texte.pourVoix("Je pars le 3 mai à 7 h.", "fr"), "Je pars le 3 mai à 7 heures.");
        egal(Texte.pourVoix("Il est 18:30, à 1h on part.", "fr"), "Il est 18 heures 30, à 1 heure on part.");
        egal(Texte.pourVoix("Ça coûte 25 € ou 30%.", "fr"), "Ça coûte 25 euros ou 30 pour cent.");
        egal(Texte.pourVoix("It costs $25 or €30, 10% off.", "en"), "It costs 25 dollars or 30 euros, 10 percent off.");
        egal(Texte.pourVoix("Le hibou chante. H2O.", "fr"), "Le hibou chante. H2O.");
        egal(Texte.pourVoix(null, "fr"), "");
        egal(Texte.fin("  Salut", 40), "Salut");
        egal(Texte.fin(null, 40), "");
        egal(Texte.fin("un deux trois quatre cinq", 13), "…quatre cinq");
        egal(Texte.fin("abcdefghijklmnopqrstuvwxyz", 6), "…vwxyz");
        egal(Texte.fin("un deux trois quatre cinq", 13).length() <= 13, true);

        // Dictée seule : retrouver le caractère touché dans le message coupé.
        String longue = "  un deux trois quatre cinq";
        egal(Texte.coupe(longue, 40), 2);
        egal(longue.substring(Texte.coupe(longue, 13)), Texte.fin(longue, 13).substring(1));

        // Mot touché : le mot entier, apostrophes et traits d'union compris, rien sur une espace.
        String m = "Bonjour Marie, j’arrive après-demain à 10 h.";
        egal(mot(m, m.indexOf("Marie") + 2), "Marie");
        egal(mot(m, m.indexOf("Marie")), "Marie");
        egal(mot(m, m.indexOf(",")), "Marie");                 // juste après le mot
        egal(mot(m, m.indexOf("j’") + 1), "j’arrive");
        egal(mot(m, m.indexOf("demain")), "après-demain");
        egal(mot(m, m.indexOf("10")), "10");
        egal(mot(m, m.length()), null);                          // après le point final
        egal(mot(m, m.indexOf(", ") + 1), null);                 // sur l'espace
        egal(Texte.motAutour("", 0) == null, true);
        egal(Texte.motAutour(null, 0) == null, true);

        // Mot redit au milieu d'une phrase : sans majuscule ni point, espace avant la suite.
        egal(Texte.raccord(" Lundi.", "je passe", " matin", false), " lundi");
        egal(Texte.raccord("Lundi.", "je passe ", "matin", false), "lundi ");
        egal(Texte.raccord(" Julie.", "Bonjour", ", je passe", true), " Julie");
        egal(Texte.raccord("Salut.", "", "Marie", false), "Salut ");          // début du message
        egal(Texte.raccord(" Demain.", "Merci.", " On se voit", false), " Demain");  // début de phrase
        egal(Texte.raccord(" lundi.", "je passe", "", false), " lundi.");     // à la fin : inchangé
        egal(Texte.raccord(" SNCF.", "avec la", " demain", false), " SNCF");  // sigle gardé
        egal(Texte.raccord(" Marie Dupont.", "j’ai vu", " hier", false), " Marie Dupont");
        egal(Texte.raccord(" Mardi matin.", "je passe", " vers 10 h", false), " mardi matin");
        egal(Texte.aLire("  Bonjour à tous.  ", 1500), "Bonjour à tous.");
        egal(Texte.aLire(null, 1500), "");
        egal(Texte.aLire("un deux trois quatre", 12), "trois quatre");
        egal(Texte.aLire("abcdefghijklmnopqrstuvwxyz", 5), "vwxyz");
        egal(Texte.aLire("un deux trois quatre", 10), "quatre");

        // Phrases à dire : la voix démarre dès la première.
        egal(Texte.phrases("Bonjour, je voudrais une table pour deux. Est-ce possible vers vingt heures ?", 20),
                java.util.Arrays.asList("Bonjour, je voudrais une table pour deux.", "Est-ce possible vers vingt heures ?"));
        egal(Texte.phrases("Bonjour. Je voudrais une table pour deux personnes.", 20),
                java.util.Arrays.asList("Bonjour. Je voudrais une table pour deux personnes."));   // trop court : collé
        egal(Texte.phrases("M. Dupont arrive demain matin. Il coûte 3.5 euros, ça va.", 20),
                java.util.Arrays.asList("M. Dupont arrive demain matin.", "Il coûte 3.5 euros, ça va."));
        egal(Texte.phrases("Une très longue phrase pour commencer ici. Merci !", 20),
                java.util.Arrays.asList("Une très longue phrase pour commencer ici. Merci !"));  // fin trop courte : rejoint
        egal(Texte.phrases("Wait... what? Really, are you sure about that one?", 20),
                java.util.Arrays.asList("Wait... what? Really, are you sure about that one?"));
        egal(Texte.phrases("今天天气很好。我们去公园吧！", 4), java.util.Arrays.asList("今天天气很好。", "我们去公园吧！"));
        egal(Texte.phrases("  ", 20), java.util.Arrays.asList());
        egal(Texte.phrases(null, 20), java.util.Arrays.asList());
        StringBuilder enumeration = new StringBuilder();
        for (int i = 0; i < 12; i++) enumeration.append("et puis encore un morceau, ");
        java.util.List<String> morceaux = Texte.phrases(enumeration.toString().trim(), 20);
        egal(morceaux.size() >= 2, true);
        egal(String.join(" ", morceaux), enumeration.toString().trim());            // rien de perdu
        for (String m2 : morceaux) egal(m2.length() <= 190, true);
        System.out.println("TexteTest : " + tests + " vérifications.");
    }
}
