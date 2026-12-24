package fr.parlance.clavier;

/** Traits d'union remis seulement quand le français n'hésite pas. */
public final class TiretsTest {
    private static int n;
    private static void egal(String attendu, String brut) {
        n++;
        String r = Tirets.remettre(brut);
        if (attendu == null ? r != null : !attendu.equals(r)) throw new AssertionError("« " + brut + " » → « " + r + " », attendu « " + attendu + " »");
    }
    private static void pareil(String s) { egal(s, s); }
    public static void main(String[] a) {
        if ((Tirets.F & ~(java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE)) != 0) throw new AssertionError("option refusée par Android");
        n++;
        egal("Bonjour, est-ce que le train part d'ici ?", "Bonjour, est ce que le train part d'ici ?");
        egal("Est-ce qu’il vient ?", "Est ce qu’il vient ?");
        egal("Quand est-ce que tu viens ?", "Quand est ce que tu viens ?");
        egal("Qu’est-ce que tu fais ?", "Qu’est ce que tu fais ?");
        egal("qu'est-ce qui se passe", "qu'est ce qui se passe");
        egal("C’est-à-dire demain.", "C’est à dire demain.");
        egal("On se retrouve à dix-huit heures", "On se retrouve à dix huit heures");
        egal("vingt-deux, trente-quatre et quarante-six", "vingt deux, trente quatre et quarante six");
        egal("soixante-dix-huit", "soixante dix huit");
        egal("soixante-douze", "soixante douze");
        egal("quatre-vingt-dix-neuf", "quatre vingt dix neuf");
        egal("quatre-vingt-quatre", "quatre vingt quatre");
        egal("quatre-vingts euros", "quatre vingts euros");
        egal("cet après-midi", "cet après midi");
        egal("Bon week-end !", "Bon week end !");
        egal("Je suis là-bas.", "Je suis là bas.");
        egal("Ma grand-mère arrive.", "Ma grand mère arrive.");
        egal("J’ai un rendez-vous.", "J’ai un rendez vous.");
        for (String s : new String[]{"C’est ce que je veux.", "c'est ce qu'il dit", "Il est ce qu’il est.", "Il peut être là.", "et est ce quatre", "J’arrive après midi.",
                "Rendez vous à la gare.", "vingt minutes", "dix heures", "vingt et un", "trente personnes", "les dix sites", "deux trois", "dix-huit", "est-ce que", "", "Oui.", null}) pareil(s);
        for (String[] p : new String[][]{{"Bonjour, où est la gare, s'il vous plaît?", "Bonjour, où est la gare, s'il vous plaît\u00a0?"}, {"Est ce que tu viens ?", "Est-ce que tu viens ?"},
                {"Quoi?!", "Quoi\u00a0?!"}, {"À 18:30: départ.", "À 18:30: départ."}, {"Voici: rien", "Voici\u00a0: rien"}, {"Oui.", "Oui."}, {"", ""}}) {
            n++;
            if (!p[1].equals(Tirets.phrase(p[0]))) throw new AssertionError("« " + p[0] + " » → « " + Tirets.phrase(p[0]) + " »");
        }
        System.out.println("TiretsTest : " + n + " vérifications.");
    }
}
