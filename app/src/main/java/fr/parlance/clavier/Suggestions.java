package fr.parlance.clavier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

/** Dictionnaire en lecture seule. La fréquence décroît dans le fichier d'entrée. */
public final class Suggestions {
    private static final String[] NONE = new String[0];
    private final ArrayList<ArrayList<Word>> initials = new ArrayList<>(26);

    private static final class Word {
        final String text, key;
        Word(String text) {
            this.text = text;
            key = fold(text);
        }
    }

    public Suggestions(InputStream mots) throws IOException {
        for (int i = 0; i < 26; i++) initials.add(new ArrayList<>());
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(mots, StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                Word word = new Word(line.trim().replace('’', '\'').toLowerCase(Locale.FRENCH));
                if (!word.key.isEmpty()) initials.get(word.key.charAt(0) - 'a').add(word);
            }
        }
    }

    /** Tous les mots du texte sont-ils dans le dictionnaire ? L'élision est comparée sans son article. */
    boolean connait(String texte) {
        if (texte == null || texte.trim().isEmpty()) return false;
        for (String brut : texte.trim().split("[\\s\\p{Z}]+")) {
            String t = Normalizer.normalize(brut, Normalizer.Form.NFC).toLowerCase(Locale.FRENCH).replace('’', '\'');
            if (!dedans(t) && !dedans(t.replaceFirst("^(?:[ldjmtsnc]|qu)'", ""))) return false;
        }
        return true;
    }

    private boolean dedans(String t) {
        String key = fold(t);
        if (key.isEmpty()) return false;
        for (Word w : initials.get(key.charAt(0) - 'a')) if (w.text.equals(t)) return true;
        return false;
    }

    /** Renvoie des mots entiers, à substituer au préfixe seulement si l'utilisateur le demande. */
    public String[] propose(String prefix) {
        if (prefix == null || prefix.isEmpty() || prefix.length() > 32) return NONE;
        String text = Normalizer.normalize(prefix, Normalizer.Form.NFC)
                .toLowerCase(Locale.FRENCH).replace('’', '\'');
        String key = fold(text);
        if (!Character.isLetter(text.charAt(0)) || key.isEmpty()) return NONE;

        ArrayList<String> same = new ArrayList<>(3);
        ArrayList<String> longer = new ArrayList<>(3);
        ArrayList<String> fixes = new ArrayList<>(3);
        boolean known = false;
        for (Word word : initials.get(key.charAt(0) - 'a')) {
            if (word.text.equals(text)) {
                known = true;
                continue;
            }
            if (!key.equals(text) && !respectsSpelling(text, word.text)) continue;
            if (word.key.startsWith(key)) {
                add(word.key.length() == key.length() ? same : longer, word.text);
            } else if (!known && key.length() >= 4 && fixes.size() < 3 && oneEdit(key, word.key)) {
                add(fixes, word.text);
            }
        }
        boolean nearMatch = !same.isEmpty();
        for (String word : longer) add(same, word);
        if (!known && !nearMatch) for (String word : fixes) add(same, word);

        boolean caps = prefix.length() > 1 && prefix.equals(prefix.toUpperCase(Locale.FRENCH))
                && Character.isLetter(prefix.charAt(prefix.length() - 1));
        boolean capital = Character.isUpperCase(prefix.charAt(0));
        String[] result = same.toArray(NONE);
        for (int i = 0; i < result.length; i++) {
            String s = result[i];
            if (caps) s = s.toUpperCase(Locale.FRENCH);
            else if (capital) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
            result[i] = prefix.indexOf('’') >= 0 ? s.replace('\'', '’') : s;
        }
        return result;
    }

    // Un accent ou une apostrophe déjà saisis sont prioritaires.
    private static boolean respectsSpelling(String prefix, String candidate) {
        for (int i = 0; i < prefix.length(); i++) {
            char c = prefix.charAt(i);
            if ((c < 'a' || c > 'z') && (i >= candidate.length() || candidate.charAt(i) != c))
                return false;
        }
        return true;
    }

    private static void add(ArrayList<String> list, String word) {
        if (list.size() < 3 && !list.contains(word)) list.add(word);
    }

    // Une lettre en trop, manquante, remplacée ou deux lettres contiguës inversées.
    private static boolean oneEdit(String x, String y) {
        if (Math.abs(x.length() - y.length()) > 1) return false;
        if (x.length() > y.length()) return oneEdit(y, x);
        int i = 0, n = x.length();
        while (i < n && x.charAt(i) == y.charAt(i)) i++;
        if (i == n) return true;
        if (n < y.length()) return x.regionMatches(i, y, i + 1, n - i);
        return x.regionMatches(i + 1, y, i + 1, n - i - 1)
                || (i + 1 < n && x.charAt(i) == y.charAt(i + 1)
                    && x.charAt(i + 1) == y.charAt(i)
                    && x.regionMatches(i + 2, y, i + 2, n - i - 2));
    }

    private static String fold(String input) {
        StringBuilder key = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case 'à': case 'â': case 'ä': key.append('a'); break;
                case 'ç': key.append('c'); break;
                case 'é': case 'è': case 'ê': case 'ë': key.append('e'); break;
                case 'î': case 'ï': key.append('i'); break;
                case 'ô': case 'ö': key.append('o'); break;
                case 'ù': case 'û': case 'ü': key.append('u'); break;
                case 'ÿ': key.append('y'); break;
                case 'œ': key.append("oe"); break;
                case 'æ': key.append("ae"); break;
                case '\'': case '-': break;
                default:
                    if (c < 'a' || c > 'z') return "";
                    key.append(c);
            }
        }
        return key.toString();
    }
}
