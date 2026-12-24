package fr.parlance.clavier;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Comparaison des courtes phrases de calibrage, sans modifier le texte affiché. */
final class Comparaison {
    private Comparaison() {}

    // Borner la normalisation et le coût quadratique de la distance, même en cas
    // d'hypothèse anormalement longue produite par le moteur.
    private static final int MAX_TEXTE = 8192, MAX_MOTS = 256;
    private static final Pattern UNITE = Pattern.compile("[\\p{L}\\p{Nd}]+");
    private static final Pattern ELISION = Pattern.compile("[\\p{Zs}\\t]*'[\\p{Zs}\\t]*");

    static List<String> decouper(String s) {
        List<String> resultat = new ArrayList<>();
        if (s == null || s.isEmpty()) return resultat;
        String t = Normalizer.normalize(s.substring(0, Math.min(MAX_TEXTE, s.length()))
                .toLowerCase(Locale.FRENCH), Normalizer.Form.NFC)
                .replace('’', '\'').replace('‘', '\'').replace('ʼ', '\'')
                .replace('＇', '\'').replace('\u0060', '\'').replace('´', '\'');
        Matcher unites = UNITE.matcher(t), elision = ELISION.matcher(t);
        StringBuilder mot = new StringBuilder();
        int fin = 0;
        while (unites.find()) {
            if (mot.length() != 0) {
                // « j' arrive » compte comme « j'arrive ». Un trait d'union,
                // comme tout autre séparateur, commence un nouveau mot.
                if (elision.region(fin, unites.start()).matches()) {
                    mot.append('\'');
                } else {
                    resultat.add(mot.toString());
                    if (resultat.size() == MAX_MOTS) return resultat;
                    mot.setLength(0);
                }
            }
            fin = unites.end();
            mot.append(t, unites.start(), fin);
        }
        if (mot.length() != 0) resultat.add(mot.toString());
        return resultat;
    }

    static int mots(String s) { return decouper(s).size(); }

    static int lettres(String s) {
        int n = 0;
        for (String mot : decouper(s)) {
            for (int i = 0; i < mot.length();) {
                int cp = mot.codePointAt(i);
                if (Character.isLetter(cp)) n++;
                i += Character.charCount(cp);
            }
        }
        return n;
    }

    /** Nombre minimal d'insertions, suppressions et substitutions de mots. */
    static int erreurs(String reference, String texte) {
        if (reference == texte) return 0;
        List<String> a = decouper(reference), b = decouper(texte);
        int[] ligne = new int[b.size() + 1];
        for (int j = 0; j < ligne.length; j++) ligne[j] = j;
        for (int i = 1; i <= a.size(); i++) {
            int diagonale = ligne[0];
            ligne[0] = i;
            String mot = a.get(i - 1);
            for (int j = 1; j < ligne.length; j++) {
                int dessus = ligne[j];
                int substitution = diagonale + (mot.equals(b.get(j - 1)) ? 0 : 1);
                ligne[j] = Math.min(substitution, 1 + Math.min(dessus, ligne[j - 1]));
                diagonale = dessus;
            }
        }
        return ligne[b.size()];
    }
}
