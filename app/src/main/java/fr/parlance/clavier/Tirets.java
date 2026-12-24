package fr.parlance.clavier;

import java.util.regex.Pattern;

/**
 * Remet les traits d'union que Canary et le premier moteur oublient : « est ce que », « dix huit ».
 * Seulement là où le français n'hésite pas : « c'est ce que je veux », « il est ce qu'il est »
 * et « peut être » restent tels quels.
 */
final class Tirets {
    /** Android refuse UNICODE_CHARACTER_CLASS (l'appli s'arrête) : l'essai vérifie que rien d'autre n'est ajouté. */
    static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String UNITES = "deux|trois|quatre|cinq|six|sept|huit|neuf";
    private static final String[][] REGLES = {
            {"\\b(qu['’]est) ce (?=(?:que|qui)\\b|qu['’])", "$1-ce "},
            {"((?:^|[.!?…,;:] ?|\\b(?:quand|où|comment|pourquoi|combien|qui|quoi|et|mais|alors|donc|ou) )est) ce (?=(?:que|qui)\\b|qu['’])", "$1-ce "},
            {"\\b(c['’]est) à dire\\b", "$1-à-dire"},
            {"\\b(quatre) (vingts?)\\b", "$1-$2"},
            {"\\b(dix) (sept|huit|neuf)\\b", "$1-$2"},
            {"\\b((?<!quatre-)vingt|trente|quarante|cinquante|soixante|quatre-vingt) (" + UNITES + ")\\b", "$1-$2"},
            {"\\b(soixante|quatre-vingt) (dix(?:-(?:sept|huit|neuf))?|onze|douze|treize|quatorze|quinze|seize)\\b", "$1-$2"},
            {"\\b(quatre-vingt) (un|une)\\b", "$1-$2"},
            {"((?:\\b(?:cet|cette|un|une|les|des) |\\b[ld]['’])après) (midi)\\b", "$1-$2"},
            {"\\b(week) (ends?)\\b", "$1-$2"},
            {"\\b(là) (bas|dedans|dessus|dessous|haut)\\b", "$1-$2"},
            {"\\b(grand) (mère|père)\\b", "$1-$2"},
            {"(\\b(?:un|le|ce|mon|ton|son|notre|votre|au|du|de|des|les|mes|tes|ses|prochain) rendez) (vous)\\b", "$1-$2"},
    };
    private static final Pattern[] MOTIFS = new Pattern[REGLES.length];
    static {
        for (int i = 0; i < REGLES.length; i++) MOTIFS[i] = Pattern.compile(REGLES[i][0], F);
    }

    private Tirets() {}

    /** Pour une phrase montrée telle quelle (Duo, vocal) : traits d'union, et espace insécable avant « ? ! ; : ». */
    static String phrase(String s) {
        if (s == null) return "";
        return remettre(s).replaceAll("(?<=[\\p{L}\\d»)])([?!;])", "\u00a0$1").replaceAll("(?<=\\p{L}):(?= |$)", "\u00a0:");
    }

    static String remettre(String s) {
        if (s == null || s.indexOf(' ') < 0) return s;
        for (int i = 0; i < MOTIFS.length; i++) s = MOTIFS[i].matcher(s).replaceAll(REGLES[i][1]);
        return s;
    }
}
