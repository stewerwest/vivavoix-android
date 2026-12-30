package fr.parlance.clavier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Une correction orthographique seulement si les deux transcriptions la corroborent. */
final class Accord {
    // Garder les formes composées et numériques entières, sans corriger leurs fragments.
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{M}\\p{N}\\p{Pd}'’ʼ_]+");
    private final HashSet<String> known = new HashSet<>();

    Accord(InputStream mots) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(mots, StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                String word = line.trim();
                if (lower(word)) known.add(word);
            }
        }
    }

    private static boolean lower(String word) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (!Character.isLetter(c) || !Character.isLowerCase(c)) return false;
        }
        return !word.isEmpty();
    }

    private static final class Word {
        final int start, end, sentence;
        final String original, key;
        Word(Matcher m, int sentence) {
            this.start = m.start();
            this.end = m.end();
            this.sentence = sentence;
            original = m.group();
            key = Normalizer.normalize(original, Normalizer.Form.NFC)
                    .replace('’', '\'').replace('ʼ', '\'').toLowerCase(Locale.FRENCH);
        }

        boolean anchor() {
            return Character.isLetter(key.charAt(0)) && Character.isLetter(key.charAt(key.length() - 1));
        }
    }

    private static final class Text {
        final ArrayList<Word> words = new ArrayList<>();
        final HashMap<String,Integer> centers = new HashMap<>();
        Text(String input) {
            Matcher m = TOKEN.matcher(input);
            int sentence = 0, end = 0;
            while (m.find()) {
                for (int j = end; j < m.start(); j++) {
                    char c = input.charAt(j);
                    if (c != ',' && c != '\t' && Character.getType(c) != Character.SPACE_SEPARATOR) {
                        sentence++;
                        break;
                    }
                }
                words.add(new Word(m, sentence));
                end = m.end();
            }
            for (int i = 1; i + 1 < words.size(); i++) {
                Word l = words.get(i - 1), r = words.get(i + 1);
                if (l.sentence != r.sentence || !l.anchor() || !r.anchor()) continue;
                String pair = l.key + " " + r.key;
                // Deux occurrences, même si les mots centraux diffèrent, rendent l'alignement ambigu.
                centers.put(pair, centers.containsKey(pair) ? -1 : i);
            }
        }

        String anchor(int center, int step) {
            int i = center + step;
            if (i < 0 || i >= words.size()) return "";
            Word w = words.get(i);
            return w.sentence == words.get(center).sentence && w.anchor() ? w.key : "";
        }
    }

    private static boolean thirdAnchor(Text a, int i, Text b, int j, int step) {
        String anchor = a.anchor(i, step);
        return !anchor.isEmpty() && anchor.equals(b.anchor(j, step));
    }

    // Levenshtein borné à deux éditions. Au plus deux niveaux de récursion.
    private static boolean close(String a, int i, String b, int j, int budget) {
        if (Math.abs((a.length() - i) - (b.length() - j)) > budget) return false;
        while (i < a.length() && j < b.length() && a.charAt(i) == b.charAt(j)) { i++; j++; }
        if (i == a.length() || j == b.length()) return true;
        return budget > 0 && (close(a, i + 1, b, j + 1, budget - 1)
                || close(a, i + 1, b, j, budget - 1) || close(a, i, b, j + 1, budget - 1));
    }

    // Une attaque de phrase peut être mal découpée à débit rapide. Si les
    // deux moteurs divergent nettement au départ mais convergent ensuite,
    // une dernière lecture avec une marge de silence peut lever le doute.
    static boolean revoirDebut(String texte,String temoin) {
        java.util.List<String> a=Comparaison.decouper(texte), b=Comparaison.decouper(temoin);
        if(a.size()<6 || a.size()!=b.size() || a.size()>35) return false;
        int n=0;
        while(n<a.size() && !a.get(n).equals(b.get(n))) n++;
        if(n<2 || n>4 || a.size()-n<4) return false;
        for(int i=0;i<n;i++) if(!lower(a.get(i)) || !lower(b.get(i))) return false;
        return a.subList(n,a.size()).equals(b.subList(n,b.size()));
    }

    static String arbitrer(String texte,String temoin,String verification) {
        if(verification==null || verification.isEmpty() || !revoirDebut(texte,temoin)) return texte;
        return Comparaison.decouper(temoin).equals(Comparaison.decouper(verification)) ? verification : texte;
    }

    /**
     * Pour cent de mots du témoin absents de la relecture. Une relecture plus complète que le
     * témoin n'est pas pénalisée : le premier moteur peut avoir pris du retard.
     */
    static int manque(String texte,String temoin) {
        int n=Comparaison.mots(temoin);
        if(n==0) return 0;
        int ajouts=Math.max(0,Comparaison.mots(texte)-n);
        return 100*(Comparaison.erreurs(temoin,texte)-ajouts)/n;
    }

    /**
     * Quand d'autres voix parlent autour, Parakeet passe parfois à l'anglais ou perd presque toute la
     * phrase, alors que le premier moteur, français, l'a entendue. Une seconde lecture vaut alors la peine.
     */
    static boolean decroche(String texte,String temoin) {
        return Comparaison.mots(temoin)>=4 && manque(texte,temoin)>=60;
    }

    /** De deux relectures, celle qui garde le plus de mots du témoin ; la première à égalité. */
    static String plusProche(String texte,String seconde,String temoin) {
        if(seconde==null || seconde.isEmpty()) return texte;
        return manque(seconde,temoin)<manque(texte,temoin) ? seconde : texte;
    }

    String corrige(String finalText, String draft) {
        if (finalText == null || draft == null || finalText.isEmpty() || draft.isEmpty()) return finalText;
        Text a = new Text(finalText), b = new Text(draft);
        boolean capitals = draft.equals(draft.toUpperCase(Locale.FRENCH));
        Word bad = null;
        String replacement = null;
        for (String pair : a.centers.keySet()) {
            int i = a.centers.get(pair);
            Integer j = b.centers.get(pair);
            if (i < 0 || j == null || j < 0) continue;
            Word x = a.words.get(i), y = b.words.get(j);
            if (x.key.length() < 6 || !lower(x.original) || known.contains(x.key)) continue;
            if ((!capitals && !lower(y.original)) || !known.contains(y.key)) continue;
            if (x.key.charAt(0) != y.key.charAt(0) ||
                    x.key.charAt(x.key.length()-1) != y.key.charAt(y.key.length()-1)) continue;
            if (!thirdAnchor(a, i, b, j, -2) && !thirdAnchor(a, i, b, j, 2)) continue;
            if (!close(x.key, 0, y.key, 0, 2)) continue;
            if (bad != null) return finalText; // Aucun choix arbitraire entre deux candidats.
            bad = x;
            replacement = y.key;
        }
        return bad == null ? finalText : finalText.substring(0, bad.start) + replacement + finalText.substring(bad.end);
    }
}
