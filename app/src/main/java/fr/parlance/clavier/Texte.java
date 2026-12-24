package fr.parlance.clavier;

/** Petites opérations sur le texte reconnu et sur le son, testées hors Android. */
final class Texte {
    private Texte() {}

    /** Retire les jetons techniques et les espaces en trop du texte Canary. */
    static String nettoyer(String s) {
        if (s == null) return "";
        String t = s.replaceAll("<[^>]{1,24}>", " ")
                .replaceAll("\\s+([,.!?;:])", "$1")
                .replaceAll("\\s{2,}", " ")
                .trim();
        // Réponse vide ou réduite à une ponctuation : rien à dire.
        return t.replaceAll("[\\p{Punct}\\s]", "").isEmpty() ? "" : majuscule(t);
    }

    /** Majuscule au début d'une phrase : le petit moteur l'oublie parfois. « iPhone » reste tel quel. */
    static String majuscule(String s) {
        if (s.isEmpty() || !Character.isLowerCase(s.charAt(0)) || (s.length() > 1 && Character.isUpperCase(s.charAt(1)))) return s;
        return Character.toTitleCase(s.charAt(0)) + s.substring(1);
    }

    /** Coupe le silence au début et à la fin (seuil d'énergie, marges de 60 ms et 180 ms). */
    static float[] rogner(float[] x, int rate) {
        if (x == null || x.length == 0) return new float[0];
        int fenetre = Math.max(1, rate / 50);
        int debut = -1, fin = -1;
        for (int i = 0; i + fenetre <= x.length; i += fenetre) {
            double e = 0;
            for (int j = 0; j < fenetre; j++) e += x[i + j] * x[i + j];
            if (Math.sqrt(e / fenetre) > 0.008) {
                if (debut < 0) debut = i;
                fin = i + fenetre;
            }
        }
        if (debut < 0) return new float[0];
        debut = Math.max(0, debut - rate * 6 / 100);
        fin = Math.min(x.length, fin + rate * 18 / 100);
        return java.util.Arrays.copyOfRange(x, debut, fin);
    }

    /** Garde au plus {@code max} échantillons, pris dans la partie la plus forte. */
    static float[] extrait(float[] x, int max) {
        if (x == null) return new float[0];
        if (x.length <= max) return x;
        int pas = Math.max(1, max / 8), meilleur = 0;
        double energieMax = -1;
        for (int i = 0; i + max <= x.length; i += pas) {
            double e = 0;
            for (int j = i; j < i + max; j += 4) e += x[j] * x[j];
            if (e > energieMax) { energieMax = e; meilleur = i; }
        }
        return java.util.Arrays.copyOfRange(x, meilleur, meilleur + max);
    }

    /** Assemble des extraits avec un court silence entre eux. */
    static float[] joindre(java.util.List<float[]> parts, int silence) {
        int n = 0;
        for (float[] p : parts) n += p.length + silence;
        float[] r = new float[Math.max(0, n - silence)];
        int k = 0;
        for (float[] p : parts) {
            if (k > 0) k += silence;
            if (k + p.length > r.length) break;
            System.arraycopy(p, 0, r, k, p.length);
            k += p.length;
        }
        return r;
    }

    /**
     * Prépare un texte pour la voix. Supertonic lit « 18 h 30 » « dix-huit, trente » et « à 7 h »
     * « à cet âge » (essai PC du 19/12) : heures, euros et pourcentages sont écrits en mots.
     */
    static String pourVoix(String t, String lang) {
        if (t == null) return "";
        String s = t;
        if ("fr".equals(lang)) {
            s = s.replaceAll("\\b(\\d{1,2})\\s*[hH]\\s*(\\d{2})\\b", "$1 heures $2")
                    .replaceAll("\\b(\\d{1,2})\\s*[hH]\\b", "$1 heures")
                    .replaceAll("\\b(\\d{1,2}):(\\d{2})\\b", "$1 heures $2")
                    .replaceAll("\\b1 heures\\b", "1 heure")
                    .replaceAll("(\\d)\\s*€", "$1 euros").replaceAll("€\\s*(\\d+(?:[.,]\\d+)?)", "$1 euros")
                    .replaceAll("(\\d)\\s*%", "$1 pour cent");
        } else if ("en".equals(lang)) {
            s = s.replaceAll("(\\d)\\s*%", "$1 percent")
                    .replaceAll("€\\s*(\\d+(?:[.,]\\d+)?)", "$1 euros").replaceAll("(\\d)\\s*€", "$1 euros")
                    .replaceAll("\\$\\s*(\\d+(?:[.,]\\d+)?)", "$1 dollars");
        }
        return s;
    }

    /**
     * Fin d'un texte qui ne tient plus dans le panneau de dictée : les derniers
     * mots, coupés sur une espace, précédés de « … ». Les espaces de tête sont
     * retirées : le texte dicté peut commencer par l'espace qui le relie au message.
     */
    static String fin(String s, int max) {
        if (s == null) return "";
        int c = coupe(s, max);
        return (coupe(s, Integer.MAX_VALUE) < c ? "…" : "") + s.substring(c);
    }

    /**
     * Le message pendant une prise : ce qui était écrit avant le curseur, les mots dits (confirmés
     * puis provisoires) et ce qui suit le curseur, limité à {@code max} caractères en gardant la
     * fin. {@code zone} reçoit la place des mots provisoires, {début, fin} dans le résultat.
     */
    static String composer(String avant, String ok, String attente, String apres, int max, int[] zone) {
        String dit = ok + attente, a = avant;
        if (!a.isEmpty() && !dit.trim().isEmpty() && !espace(a.charAt(a.length() - 1)) && !espace(dit.charAt(0))
                && ".,".indexOf(dit.charAt(0)) < 0) a += " ";
        String suite = apres;
        if (!dit.trim().isEmpty() && !suite.isEmpty() && lettre(suite.charAt(0)) && !espace(dit.charAt(dit.length() - 1))) suite = " " + suite;
        String tout = a + dit + suite;
        int coupe = coupe(tout, max), prefixe = coupe(tout, Integer.MAX_VALUE) < coupe ? 1 : 0;
        int debut = a.length() + ok.length(), fin = a.length() + dit.length();
        while (debut < fin && espace(tout.charAt(debut))) debut++;
        zone[0] = Math.max(debut - coupe, 0) + prefixe;
        zone[1] = Math.max(fin - coupe, 0) + prefixe;
        return (prefixe == 1 ? "…" : "") + tout.substring(coupe);
    }

    /** Où {@link #fin} commence dans {@code s} (sans les espaces de tête), pour retrouver le
     * caractère touché dans le message affiché. */
    static int coupe(String s, int max) {
        if (s == null) return 0;
        int t = 0;
        while (t < s.length() && Character.isWhitespace(s.charAt(t))) t++;
        if (s.length() - t <= max || max < 2) return t;
        int debut = s.length() - (max - 1);
        int espace = s.indexOf(' ', debut);
        if (espace >= 0 && espace < s.length() - 1 && espace - debut < 24) debut = espace + 1;
        return debut;
    }

    /**
     * Le mot touché dans le message : {début, fin} dans {@code s} du mot (lettres, chiffres,
     * apostrophes et traits d'union entre lettres) qui contient la position {@code i}, ou qui
     * finit juste avant. {@code null} sur une espace, une ponctuation ou hors du texte.
     */
    static int[] motAutour(String s, int i) {
        if (s == null || i < 0 || i > s.length()) return null;
        int j = i;
        if (j == s.length() || !lettre(s.charAt(j))) {
            if (j > 0 && lettre(s.charAt(j - 1))) j--;
            else if (j < s.length() && liaison(s.charAt(j)) && j > 0 && lettre(s.charAt(j - 1))) j--;
            else return null;
        }
        int a = j, b = j + 1;
        while (a > 0 && (lettre(s.charAt(a - 1)) || (liaison(s.charAt(a - 1)) && a > 1 && lettre(s.charAt(a - 2))))) a--;
        while (b < s.length() && (lettre(s.charAt(b)) || (liaison(s.charAt(b)) && b + 1 < s.length() && lettre(s.charAt(b + 1))))) b++;
        return new int[]{a, b};
    }

    private static boolean liaison(char c) { return "'’-".indexOf(c) >= 0; }

    /**
     * Mot redit à la place d'un mot du message : la dictée le rend comme une phrase
     * (« Lundi. »). Au milieu d'une phrase, il prend la casse du mot remplacé (majuscule
     * gardée en début de phrase, pour un sigle ou un nom en plusieurs mots) ni de ponctuation de fin, et une espace avant la suite.
     * {@code avant} et {@code apres} : le texte autour de l'endroit corrigé.
     */
    static String raccord(String dit, String avant, String apres, boolean majuscule) {
        if (dit == null) return "";
        String t = dit;
        String suite = apres == null ? "" : apres;
        boolean milieu = suite.trim().length() > 0;
        if (milieu) t = t.replaceFirst("[.!?…]+\\s*$", "");
        int k = 0;
        while (k < t.length() && Character.isWhitespace(t.charAt(k))) k++;
        boolean debutPhrase = Francais.sentence(avant == null ? "" : avant);
        // La dictée met une majuscule à tout ce qu'elle entend seul ; un sigle ou un nom en
        // plusieurs mots (« Marie Dupont ») garde les siennes.
        String reste = k + 1 < t.length() ? t.substring(k + 1) : "";
        if (k < t.length() && !majuscule && !debutPhrase && Character.isUpperCase(t.charAt(k))
                && reste.equals(reste.toLowerCase(java.util.Locale.FRENCH))) {
            t = t.substring(0, k) + Character.toLowerCase(t.charAt(k)) + t.substring(k + 1);
        }
        if (milieu && t.length() > 0 && !Character.isWhitespace(t.charAt(t.length() - 1))
                && Character.isLetterOrDigit(suite.charAt(0))) t = t + " ";
        return t;
    }

    /**
     * Texte à lire à voix haute : au plus {@code max} caractères, en gardant la fin
     * (le message qu'on vient d'écrire), coupé à un espace pour ne pas lire un demi-mot.
     */
    static String aLire(String s, int max) {
        String t = s == null ? "" : s.trim();
        if (t.length() <= max) return t;
        boolean coupeMot = !Character.isWhitespace(t.charAt(t.length() - max - 1));
        t = t.substring(t.length() - max);
        int espace = t.indexOf(' ');
        return coupeMot && espace >= 0 && espace < 40 ? t.substring(espace + 1).trim() : t;
    }

    /**
     * Caractères à effacer pour retirer le dernier mot avant le curseur (bouton « Mot » de la
     * dictée seule) : les espaces qui le suivent, la ponctuation collée (« demain. », « Marie ? »
     * avec son espace fine) et le mot lui-même. Un émoji isolé part seul.
     */
    static int dernierMot(String avant) {
        if (avant == null) return 0;
        int i = avant.length();
        while (i > 0 && espace(avant.charAt(i - 1))) i--;
        int finMot = i;
        while (i > 0 && !lettre(avant.charAt(i - 1)) && !espace(avant.charAt(i - 1))) i--;
        if (i < finMot) {
            // Après la ponctuation : seule une espace insécable (typographie française) la relie au mot.
            int j = i;
            while (j > 0 && (avant.charAt(j - 1) == '\u00a0' || avant.charAt(j - 1) == '\u202f')) j--;
            if (j == 0 || !lettre(avant.charAt(j - 1))) return avant.length() - i;
            i = j;
        }
        while (i > 0 && (lettre(avant.charAt(i - 1)) || "'’-".indexOf(avant.charAt(i - 1)) >= 0)) i--;
        return avant.length() - i;
    }

    /**
     * Découpe un texte à dire en phrases, pour que la voix démarre dès la première au lieu
     * d'attendre tout le passage (12 s d'attente sur un long tour en anglais, 22/12).
     * Coupe après . ! ? … suivis d'un espace (ou après 。！？), et après , ; : au-delà de
     * 160 caractères. Un morceau de moins de {@code min} caractères reste collé au suivant
     * (« M. Dupont », « Bonjour. ») ; un dernier morceau trop court rejoint le précédent.
     */
    static java.util.List<String> phrases(String s, int min) {
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        if (s == null) return r;
        StringBuilder b = new StringBuilder();
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            b.append(c);
            boolean suiteVide = i + 1 == n || espace(s.charAt(i + 1));
            boolean fin = ("。！？".indexOf(c) >= 0) || (".!?…".indexOf(c) >= 0 && suiteVide)
                    || (",;:".indexOf(c) >= 0 && suiteVide && b.length() >= 160);
            if (fin && b.toString().trim().length() >= min) {
                r.add(b.toString().trim());
                b.setLength(0);
            }
        }
        String reste = b.toString().trim();
        if (!reste.isEmpty()) {
            if (reste.length() < min && !r.isEmpty()) r.set(r.size() - 1, r.get(r.size() - 1) + " " + reste);
            else r.add(reste);
        }
        return r;
    }

    private static boolean espace(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }
    private static boolean lettre(char c) { return Character.isLetterOrDigit(c); }

    /** Ajoute un morceau à une phrase en cours, sans doubler les espaces. */
    static String suite(String avant, String ajout) {
        if (ajout == null || ajout.isEmpty()) return avant == null ? "" : avant;
        if (avant == null || avant.isEmpty()) return ajout;
        return avant + " " + ajout;
    }
}
