package fr.parlance.clavier;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Recoupe une relecture avec ce que le premier moteur, français, a entendu.
 *
 * Sur un souffle ou un clic, Canary invente toujours une phrase (« d'accord », « Merci pour votre
 * réponse », « À l'école ») et Parakeet parfois « Yeah ». Le premier moteur reste alors muet : 9 bruits
 * sur 9. Mais il manque aussi des mots très brefs, surtout « oui » (6 sur 40). Seules ces réponses
 * courtes sont donc acceptées sans lui (mesures sur PC du 24/12/2026).
 */
final class Preuve {
    private static final Set<String> COURTS = new HashSet<>(Arrays.asList("oui", "non", "quoi", "qui", "si", "ok", "okay",
            "ouais", "hein", "stop", "chut", "allô", "allo", "bof", "zut", "bon", "ben", "bah", "ah", "oh", "eh", "là", "six", "dix"));

    /** Parakeet reconnaît seul la langue : un mot isolé lui paraît parfois anglais, portugais ou italien. */
    private static final Map<String, String> ETRANGERS = new HashMap<>();
    static {
        for (String s : new String[]{"we", "wee", "ui", "wui", "fui"}) ETRANGERS.put(s, "oui");
        for (String s : new String[]{"não", "nao", "no", "nein"}) ETRANGERS.put(s, "non");
        for (String s : new String[]{"salute", "salud"}) ETRANGERS.put(s, "salut");
    }

    private Preuve() {}

    private static String mot(String relu) { return relu.trim().replaceAll("[\\s\\p{Punct}…]+$", ""); }

    /** Le premier moteur n'a rien entendu : seule une réponse courte est gardée. */
    static String sansTemoin(String relu) {
        if (relu == null) return "";
        String mot = mot(relu), cle = mot.toLowerCase(Locale.FRENCH);
        if ("oui".equals(ETRANGERS.get(cle))) return "Oui" + relu.trim().substring(mot.length());
        return COURTS.contains(cle) ? relu.trim() : "";
    }

    /** « Não » ou « No » seul, quand le premier moteur a entendu « NON » : c'est « Non ». */
    static String reponse(String relu, String temoin) {
        if (relu == null || temoin == null) return relu;
        String mot = mot(relu), vrai = ETRANGERS.get(mot.toLowerCase(Locale.FRENCH));
        if (vrai == null || !vrai.equals(temoin.trim().toLowerCase(Locale.FRENCH))) return relu;
        return vrai.substring(0, 1).toUpperCase(Locale.FRENCH) + vrai.substring(1) + relu.trim().substring(mot.length());
    }
}
