package fr.parlance.clavier;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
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
        if (word == null) return "";
        String s = normalize(word.toLowerCase(Locale.FRENCH));
        return s.indexOf(' ') < 0 && s.indexOf('\u00a0') < 0 ? s : s.trim().replaceAll("[\\s\\p{Z}]+", " ");
    }

    // Petits mots présents dans presque toutes les phrases : une règle générale y ferait plus d'erreurs
    // qu'elle n'en corrige (« en » complété une fois en « envie » réécrivait ensuite chaque « en »).
    private static final HashSet<String> COURANTS = new HashSet<>(Arrays.asList((
            "le la les un une des du de au aux à ce cet cette ces ça cela ceci "
            + "je tu il elle on nous vous ils elles me te se moi toi lui eux leur leurs y en "
            + "mon ma mes ton ta tes son sa ses notre nos votre vos qui que quoi dont où quel quelle quels quelles "
            + "et ou mais donc or ni car si comme quand dans par pour sur sous avec sans chez vers entre "
            + "ne pas plus moins très trop bien tout tous toute toutes là ici oui non "
            + "ai as a avons avez ont avait été être suis es est sommes êtes sont était avoir "
            + "fait faire va vais vas vont peut peux dit "
            + "j’ai j’en j’y c’est c’était n’est n’a n’ai s’est d’un d’une l’on l’a qu’il qu’elle qu’on qu’un qu’une "
            + "m’a t’as t’es s’il d’en n’en m’en t’en s’en l’en qu’en").split(" ")));

    static boolean courant(String word) { return COURANTS.contains(key(word)); }

    static boolean valid(String word) { return valid(word, 2); }

    /** Nombre de mots d'une règle, au plus : « vive voix » → « Vivavoix », pas une phrase entière. */
    static final int MOTS = 4;

    /** Un mot, ou quelques mots qui se suivent, séparés par une seule espace. */
    static boolean expression(String s) {
        if (s == null || s.isEmpty()) return false;
        String[] mots = s.split("[ \\u00a0]", -1);
        if (mots.length == 1) return valid(s);
        if (mots.length > MOTS) return false;
        for (String m : mots) if (!valid(m, 1)) return false;
        return true;
    }

    private static boolean valid(String word, int minimum) {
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
        return letters >= minimum && afterLetter;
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
        java.util.ArrayList<int[]> suite = new java.util.ArrayList<>();
        int plusLongue = 1;
        for (String cle : active.keySet()) {
            int n = 1;
            for (int i = 0; i < cle.length(); i++) if (cle.charAt(i) == ' ') n++;
            plusLongue = Math.max(plusLongue, Math.min(n, MOTS));
        }
        while (chunks.find()) {
            int start = chunks.start(), end = chunks.end();
            if (protectedText.region(start, end).find()) continue;
            words.region(start, end);
            while (words.find()) suite.add(new int[]{words.start(), words.end()});
        }
        StringBuilder out = new StringBuilder(text.length());
        int copied = 0;
        for (int i = 0; i < suite.size(); i++) {
            int debut = suite.get(i)[0];
            // L'expression la plus longue d'abord : « vive voix » passe avant une règle sur « voix ».
            for (int n = Math.min(plusLongue, suite.size() - i); n >= 1; n--) {
                int fin = suite.get(i + n - 1)[1];
                boolean voisins = true;
                for (int k = i; k < i + n - 1 && voisins; k++) {
                    int entre = suite.get(k)[1];
                    voisins = suite.get(k + 1)[0] == entre + 1 && (text.charAt(entre) == ' ' || text.charAt(entre) == '\u00a0');
                }
                if (!voisins) continue;
                String original = text.substring(debut, fin);
                String replacement = active.get(key(original));
                if (replacement == null || !expression(original) || !expression(replacement)) continue;
                replacement = Normalizer.normalize(replacement, Normalizer.Form.NFC);
                if (sentenceStart(text, debut) && Character.isLowerCase(replacement.charAt(0))) {
                    replacement = Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
                }
                out.append(text, copied, debut).append(replacement);
                copied = fin;
                i += n - 1;
                break;
            }
        }
        return copied == 0 ? text : out.append(text, copied, text.length()).toString();
    }
}
