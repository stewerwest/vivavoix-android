package fr.parlance.clavier;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Corrections explicites du vocabulaire. Aucune inférence ni mémorisation. */
final class Corrections {
    private Corrections() {}

    private static final Pattern CHUNK = Pattern.compile("[^\\s\\p{Z}]+");
    // Garder les formes composées et numériques entières, même si elles sont invalides.
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}'’ʼ\\-‐‑]+");
    private static final Pattern PROTECTED = Pattern.compile(
            "[@#_/\\\\=+%$&~|\\x60<>\\p{N}]|[\\p{L}\\p{M}][.。．][\\p{L}\\p{M}]");

    private static String normalize(String word) {
        return Normalizer.normalize(word, Normalizer.Form.NFC)
                .replace('\'', '’').replace('ʼ', '’').replace('‐', '-').replace('‑', '-');
    }

    static String key(String word) {
        return word == null ? "" : normalize(word.toLowerCase(Locale.FRENCH));
    }

    static boolean valid(String word) {
        if (word == null || word.isEmpty()) return false;
        String s = normalize(word);
        int letters = 0;
        boolean afterLetter = false;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '’' || cp == '-') {
                if (!afterLetter) return false;
                afterLetter = false;
            } else {
                if (!Character.isLetter(cp) || Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN)
                    return false;
                if (++letters > 40) return false;
                afterLetter = true;
            }
        }
        return letters >= 2 && afterLetter;
    }

    private static boolean sentenceStart(String text, int at) {
        for (int i = at - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if ("\r\n.!?…\u2028\u2029".indexOf(c) >= 0) return true;
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)
                    && "«»“”\"()[]—–".indexOf(c) < 0) return false;
        }
        return true;
    }

    /** Les clés de active sont préparées avec key(). Ne parcourir que le texte original. */
    static String apply(String text, Map<String,String> active) {
        if (text == null || text.isEmpty() || active == null || active.isEmpty()) return text;
        Matcher chunks = CHUNK.matcher(text);
        Matcher words = WORD.matcher(text);
        Matcher protectedText = PROTECTED.matcher(text);
        StringBuilder out = new StringBuilder(text.length());
        int copied = 0;
        while (chunks.find()) {
            int start = chunks.start(), end = chunks.end();
            if (protectedText.region(start, end).find()) continue;
            words.region(start, end);
            while (words.find()) {
                String original = words.group();
                String replacement = active.get(key(original));
                if (replacement == null || !valid(original) || !valid(replacement)) continue;
                replacement = Normalizer.normalize(replacement, Normalizer.Form.NFC);
                if (sentenceStart(text, words.start()) && Character.isLowerCase(replacement.charAt(0))) {
                    replacement = Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
                }
                out.append(text, copied, words.start()).append(replacement);
                copied = words.end();
            }
        }
        return copied == 0 ? text : out.append(text, copied, text.length()).toString();
    }
}
