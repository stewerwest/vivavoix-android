package fr.parlance.clavier;

import java.util.regex.Pattern;

/** Mise en forme d'un fragment déjà traduit, sans traduction ni réécriture lexicale. */
final class Anglais {
    private Anglais() {}

    private static final Pattern BLANKS = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern CONTRACTION = Pattern.compile(
            "(?i)([a-z]) *(['’]) *(s|d|m|re|ve|ll|t)\\b");
    private static final Pattern SUFFIX = Pattern.compile("(?i)^['’](s|d|m|re|ve|ll|t)\\b");
    // Un fragment de reprise est souvent capitalisé comme une nouvelle phrase.
    // Limiter la minuscule aux mots grammaticaux, sans rabattre les noms ou les sigles.
    private static final Pattern LINK = Pattern.compile(
            "^(?:A|An|The|At|By|For|From|In|Into|Of|On|To|With|Without|About|After|Before|During|Until"
            + "|And|Or|But|So|Because|If|When|Where|While|As|That|Which|Who|Although|Than|Unless"
            + "|It|We|You|They|He|She|My|Your|His|Her|Their|Our|Its|Me|Us|Them|This|These|Those|Not)\\b(?![-.])");

    private static boolean blank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean sentenceStart(String before) {
        for (int i = before.length()-1; i >= 0; i--) {
            char c = before.charAt(i);
            if (".!?\n\r…\u2028\u2029".indexOf(c) >= 0) return true;
            if (!blank(c) && "\"”’')]}".indexOf(c) < 0) return false;
        }
        return true;
    }

    static String format(String raw, String before, boolean continuation) {
        if (raw == null) return "";
        if (before == null) before = "";
        String s = BLANKS.matcher(raw).replaceAll(" ").trim();
        s = CONTRACTION.matcher(s).replaceAll("$1$2$3")
                .replaceAll(" +([.,;:!?%…\\)\\]])", "$1")
                .replaceAll("([,;])(?=\\p{L})", "$1 ");
        if (s.endsWith(".") && !s.endsWith("..")) s = s.substring(0,s.length()-1);
        if (s.isEmpty()) return "";

        int i = 0;
        while (i < s.length() && "\"“‘'([{ ".indexOf(s.charAt(i)) >= 0) i++;
        if (i < s.length()) {
            char c = s.charAt(i);
            boolean pronoun = c == 'i' && (i+1 == s.length() || !Character.isLetterOrDigit(s.charAt(i+1)));
            boolean mixed = i+1 < s.length() && Character.isUpperCase(s.charAt(i+1));
            if (pronoun || (sentenceStart(before) && !mixed)) {
                s = s.substring(0,i) + Character.toUpperCase(c) + s.substring(i+1);
            } else if (continuation && LINK.matcher(s).lookingAt()) {
                s = Character.toLowerCase(s.charAt(0)) + s.substring(1);
            }
        }
        if (before.isEmpty()) return s;
        char last = before.charAt(before.length()-1);
        if (blank(last) || "([{“‘$£€-".indexOf(last) >= 0 || ",.;:?!%…)]}".indexOf(s.charAt(0)) >= 0
                || SUFFIX.matcher(s).lookingAt()) return s;
        return " " + s;
    }
}
