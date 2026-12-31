package fr.parlance.clavier;

import java.util.HashMap;
import java.util.Map;

/**
 * Le mot suivant, avant toute frappe : des enchaînements courants du français, écrits à la main.
 * Rien n'est appris de ce que la personne écrit.
 */
final class Suite {
    private Suite() {}

    private static final String[] AUCUN = new String[0];
    private static final Map<String, String[]> APRES = new HashMap<>();
    private static void m(String mots, String... suite) { for (String x : mots.split(" ")) APRES.put(Corrections.key(x), suite); }

    static {
        m("je", "suis", "vais", "peux");       m("j'ai", "pas", "un", "été");
        m("tu", "peux", "es", "vas");          m("t'as", "vu", "pas", "un");
        m("il elle", "est", "a", "faut");      m("on", "se", "peut", "va");
        m("nous", "avons", "sommes", "allons"); m("vous", "avez", "êtes", "pouvez");
        m("ils elles", "sont", "ont", "vont"); m("ne n'est", "pas", "plus", "jamais");
        m("c'est", "pas", "bon", "un");        m("est", "pas", "un", "en");
        m("suis", "pas", "en", "à");           m("es", "là", "où", "pas");
        m("vais", "à", "voir", "faire");       m("vas", "à", "bien", "faire");
        m("peux", "pas", "me", "venir");       m("veux", "pas", "un", "que");
        m("a", "été", "un", "pas");            m("ai", "pas", "un", "été");
        m("de", "la", "mon", "faire");            m("à", "la", "tout", "demain");
        m("la", "semaine", "maison", "prochaine"); m("le", "temps", "plus", "monde");
        m("les", "enfants", "deux", "autres"); m("un", "peu", "bon", "message");
        m("une", "fois", "bonne", "heure");    m("des", "nouvelles", "fois", "choses");
        m("et", "je", "tu", "on");             m("mais", "je", "pas", "on");
        m("que", "tu", "je", "vous");          m("qui", "est", "a", "sont");
        m("si", "tu", "vous", "je");           m("pour", "le", "la", "que");
        m("dans", "la", "le", "les");          m("avec", "toi", "le", "les");
        m("sur", "la", "le", "mon");           m("en", "train", "fait", "tout");
        m("bonjour", "à", "tout", "je");       m("merci", "beaucoup", "pour", "de");
        m("bonne", "journée", "soirée", "nuit"); m("bon", "courage", "week-end", "appétit");
        m("tout", "à", "de", "le");
        m("pas", "de", "encore", "le");        m("plus", "de", "tard", "que");
        m("quand", "tu", "je", "on");
        m("comment", "tu", "ça", "vas");       m("ça", "va", "marche", "fait");
        m("ce", "soir", "matin", "que");       m("mon", "mari", "ami", "téléphone");
        m("ma", "femme", "fille", "mère");     m("prochaine", "fois", "semaine", "réunion");
    }

    /** Trois mots au plus après {@code gauche} ; rien au milieu d'un mot ni collé à une ponctuation. */
    static String[] apres(String gauche) {
        String g = gauche == null ? "" : gauche;
        if (!g.isEmpty() && !Character.isWhitespace(g.charAt(g.length() - 1))) return AUCUN;
        if (Francais.sentence(g)) return new String[]{"Je", "Bonjour", "Merci"};
        String t = g.trim();
        String mot = Francais.prefix(t);
        // Après une virgule ou un chiffre, le mot d'avant ne dit plus rien.
        if (mot.isEmpty()) return AUCUN;
        String[] r = APRES.get(Corrections.key(mot));
        return r == null ? AUCUN : r.clone();
    }
}
