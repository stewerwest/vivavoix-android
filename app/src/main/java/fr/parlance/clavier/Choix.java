package fr.parlance.clavier;

import java.util.Locale;

/**
 * La correction, sans Android : quels mots sont choisis, quel texte a été tapé à leur place et
 * faut-il en faire une règle. Les positions sont celles du texte montré, {début, fin}.
 */
final class Choix {
    private Choix() {}

    private static boolean blanc(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }

    /** Le mot sous le doigt, ou le plus proche à trois caractères près : une espace se touche mal. */
    static int[] mot(String s, int i) {
        if (s == null) return null;
        i = Math.max(0, Math.min(i, s.length()));
        for (int d = 0; d <= 3; d++) {
            int[] m = i - d >= 0 ? Texte.motAutour(s, i - d) : null;
            if (m == null && i + d <= s.length()) m = Texte.motAutour(s, i + d);
            if (m != null) return m;
        }
        return null;
    }

    /** Du mot où le doigt s'est posé à celui où il est rendu, dans un sens ou dans l'autre. */
    static int[] entre(int[] a, int[] b) {
        if (a == null) return b;
        if (b == null) return a;
        return new int[]{Math.min(a[0], b[0]), Math.max(a[1], b[1])};
    }

    /** Un mot de plus à gauche ({@code sens} négatif) ou à droite ; inchangé au bord du texte. */
    static int[] elargir(String s, int a, int z, int sens) {
        if (sens < 0) {
            for (int i = a - 1; i >= 0; i--) if (Character.isLetterOrDigit(s.charAt(i))) return new int[]{Texte.motAutour(s, i)[0], z};
        } else {
            for (int i = z; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) return new int[]{a, Texte.motAutour(s, i)[1]};
        }
        return new int[]{a, z};
    }

    private static boolean finPhrase(String s, int i) {
        char c = s.charAt(i);
        if (c == '\n' || c == '\r') return true;
        if (".!?…".indexOf(c) < 0) return false;
        // « 3.5 », « vivavoix.fr » : un point suivi d'une lettre ou d'un chiffre ne finit rien.
        return i + 1 >= s.length() || !Character.isLetterOrDigit(s.charAt(i + 1));
    }

    /**
     * La ou les phrases qui contiennent {@code a}..{@code z}, sans leur ponctuation finale : elle
     * reste en place, la phrase redite vient devant. Sans choix (a == z en fin de texte), la dernière.
     */
    static int[] phrase(String s, int a, int z) {
        if (s == null) return null;
        int n = s.length();
        a = Math.max(0, Math.min(a, n));
        z = Math.max(a, Math.min(z, n));
        if (a == z) {
            while (a > 0 && !Character.isLetterOrDigit(s.charAt(a - 1))) a--;
            if (a == 0) return null;
            a--;
            z = a + 1;
        }
        while (a > 0 && !finPhrase(s, a - 1)) a--;
        while (z < n && !finPhrase(s, z)) z++;
        return serrer(s, a, z);
    }

    static int[] tout(String s) { return s == null ? null : serrer(s, 0, s.length()); }

    /** Retire espaces et ponctuation aux deux bouts ; null s'il ne reste aucun mot. */
    private static int[] serrer(String s, int a, int z) {
        while (a < z && !Character.isLetterOrDigit(s.charAt(a))) a++;
        while (z > a && !Character.isLetterOrDigit(s.charAt(z - 1))) z--;
        return a < z ? new int[]{a, z} : null;
    }

    /** Sans les espaces du bord : ce que la correction a vraiment écrit. */
    static int[] sansBlancs(String s, int a, int z) {
        while (a < z && blanc(s.charAt(a))) a++;
        while (z > a && blanc(s.charAt(z - 1))) z--;
        return new int[]{a, z};
    }

    /**
     * Ce qui a été tapé à la place du choix : de {@code debut} jusqu'à {@code suite}, le texte qui
     * suivait le choix. null si le champ a changé ailleurs : ne rien deviner.
     */
    static String tape(String fenetre, int debut, String suite) {
        if (fenetre == null || debut < 0 || debut > fenetre.length()) return null;
        int fin = suite == null || suite.isEmpty() ? fenetre.length() : fenetre.indexOf(suite, debut);
        return fin < debut ? null : fenetre.substring(debut, fin);
    }

    /** Le texte sans sa ponctuation de fin, pour comparer un mot dicté à celui qu'il remplace. */
    static String nu(String s) {
        int[] b = s == null ? null : serrer(s, 0, s.length());
        return b == null ? "" : s.substring(b[0], b[1]);
    }

    static final int RIEN = 0, RETENIR = 1, OUBLIER = 2;

    /** Que faire de la mémoire une fois la correction confirmée. */
    static final class Regle {
        final int action;
        /** Position de départ de l'interrupteur « Toujours écrire ainsi ». */
        final boolean defaut;
        final String source, cible;
        Regle(int action, boolean defaut, String source, String cible) {
            this.action = action;
            this.defaut = defaut;
            this.source = source;
            this.cible = cible;
        }
    }

    private static final Regle AUCUNE = new Regle(RIEN, false, "", "");

    /**
     * @param ancien   le texte remplacé, tel qu'il était dans le message
     * @param entendu  ce que la reconnaissance avait rendu avant une règle active, ou null
     * @param connus   les deux textes ne contiennent que des mots du dictionnaire : la
     *                 reconnaissance les connaît, une règle générale ferait surtout des dégâts
     * @param tape     le nouveau texte vient du clavier, il est donc écrit comme on le veut
     */
    static Regle regle(String ancien, String entendu, String nouveau, boolean connus, boolean tape) {
        String cible = nu(nouveau), avant = nu(ancien);
        if (cible.isEmpty() || avant.isEmpty() || cible.equals(avant)) return AUCUNE;
        if (entendu != null) {
            // Une règle avait produit l'erreur : revenir au mot entendu la supprime.
            if (Corrections.key(entendu).equals(Corrections.key(cible)) || Corrections.courant(entendu))
                return new Regle(OUBLIER, true, entendu, avant);
            avant = entendu;
        }
        if (Corrections.courant(avant) || !Corrections.expression(avant) || !Corrections.expression(cible)) return AUCUNE;
        boolean casse = Corrections.key(avant).equals(Corrections.key(cible));
        // « Lundi » au milieu d'une phrase redevient « lundi » : rien à apprendre d'une minuscule.
        if (casse && cible.equals(cible.toLowerCase(Locale.FRENCH))) return AUCUNE;
        return new Regle(RETENIR, casse ? tape : !connus || entendu != null, avant, cible);
    }

    private static final String[] HOMOPHONES = {
        "a à as", "et est ai", "ou où", "on ont", "son sont", "ce se", "ces ses c’est s’est", "ça sa", "la là l’a",
        "du dû", "sur sûr", "peu peut peux", "quand qu’en quant", "mes mais m’est", "leur leurs", "ni n’y",
        "si s’y", "dans d’en", "sans s’en", "quel quelle qu’elle", "quels quelles qu’elles", "plutôt plus tôt",
        "près prêt", "voix voie voit", "vers vert verre", "fait fais", "cet cette", "tout tous", "sait c’est",
        "mon m’ont", "ton t’ont", "ma m’a", "ta t’a", "différent différend", "bientôt bien tôt", "davantage d’avantage"
    };

    /** Les mots qui se prononcent pareil : l'erreur la plus courante d'une dictée en français. */
    static java.util.List<String> homophones(String mot) {
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        String cle = Corrections.key(mot);
        for (String ligne : HOMOPHONES) {
            String[] mots = ligne.split(" ");
            // Les groupes à deux mots (« plus tôt », « bien tôt ») forment une seule proposition.
            if (ligne.startsWith("plutôt") || ligne.startsWith("bientôt")) mots = new String[]{mots[0], mots[1] + " " + mots[2]};
            boolean dedans = false;
            for (String m : mots) dedans |= m.equals(cle);
            if (dedans) for (String m : mots) if (!m.equals(cle) && !r.contains(m)) r.add(m);
        }
        if (!mot.isEmpty() && Character.isUpperCase(mot.charAt(0)))
            for (int i = 0; i < r.size(); i++) r.set(i, Character.toUpperCase(r.get(i).charAt(0)) + r.get(i).substring(1));
        return r;
    }
}
