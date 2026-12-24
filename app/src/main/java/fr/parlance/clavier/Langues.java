package fr.parlance.clavier;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Les choix de transcription et de traduction sont indépendants des langues du téléphone. */
final class Langues {
    private static final List<String> INTEGREES = Arrays.asList("fr", "en", "es", "de");
    private static final String MODELES = "langues_integrees_15";

    private Langues() {}

    static String nom(String code) {
        if (code == null || code.isEmpty()) return "";
        // Whisper utilise encore l'ancien code du javanais.
        String tag = "jw".equals(code) ? "jv" : code.replace('_', '-');
        String s = Locale.forLanguageTag(tag).getDisplayName(Locale.FRENCH);
        if (s.isEmpty() || s.equalsIgnoreCase(code)) return code.toUpperCase(Locale.ROOT);
        return s.substring(0, 1).toUpperCase(Locale.FRENCH) + s.substring(1);
    }

    static void choisir(Activity a, String titre, List<String> codes, String choisi,
                        Consumer<String> action) {
        if (a.isFinishing() || a.isDestroyed() || codes.isEmpty()) return;
        HashMap<String, String> libelles = new HashMap<>();
        for (String code : codes) {
            if (code != null && !code.isEmpty()) libelles.put(code, nom(code));
        }
        if (libelles.isEmpty()) return;
        List<String> ordre = new ArrayList<>(libelles.keySet());
        Collator tri = Collator.getInstance(Locale.FRENCH);
        ordre.sort((x, y) -> tri.compare(libelles.get(x), libelles.get(y)));
        String[] noms = new String[ordre.size()];
        for (int i = 0; i < noms.length; i++) noms[i] = libelles.get(ordre.get(i));
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(titre)
                .setNegativeButton("Annuler", null);
        if (choisi == null) b.setItems(noms, (d, i) -> action.accept(ordre.get(i)));
        else b.setSingleChoiceItems(noms, ordre.indexOf(choisi), (d, i) -> {
            d.dismiss();
            action.accept(ordre.get(i));
        });
        AlertDialog dialogue = b.show();
        if (noms.length > 12) dialogue.getListView().setFastScrollEnabled(true);
    }

    private static SharedPreferences options(Context c) {
        return c.getSharedPreferences("options", Context.MODE_PRIVATE);
    }

    static List<String> voix(Context c) {
        if (GestionVocale.installe(c)) return Arrays.asList(PackVocal.LANGUES);
        // Duo : Parakeet, livré dans l'APK, transcrit 25 langues sans pack à télécharger.
        if (!Direct.parakeetLivre(c.getAssets())) return INTEGREES;
        List<String> langues = new ArrayList<>(INTEGREES);
        for (String code : Direct.PARAKEET) if (!langues.contains(code)) langues.add(code);
        return langues;
    }

    static String parole(Context c) {
        SharedPreferences p = options(c);
        String entree = p.getString("parole", "fr");
        if (INTEGREES.contains(entree) || voix(c).contains(entree)) return entree;
        p.edit().putString("parole", "fr").remove("sortie").apply();
        return "fr";
    }

    static List<String> installees(Context c) {
        Set<String> langues = new HashSet<>(options(c).getStringSet(MODELES, Collections.emptySet()));
        langues.add("en");
        return new ArrayList<>(langues);
    }

    static List<String> sorties(Context c, String entree) {
        List<String> disponibles = installees(c);
        if (disponibles.contains(entree)) return disponibles;
        List<String> direct = new ArrayList<>();
        direct.add(entree);
        if ("fr".equals(entree)) direct.add("en");
        return direct;
    }

    static String sortie(Context c) {
        String entree = parole(c);
        SharedPreferences p = options(c);
        String cible = p.getString("sortie", entree);
        if (entree.equals(cible) || ("fr".equals(entree) && "en".equals(cible))) return cible;
        if (sorties(c, entree).contains(cible)) return cible;
        p.edit().remove("sortie").apply();
        return entree;
    }

    // La dernière destination reste disponible après « Sans traduction ».
    // Ne jamais réactiver une langue dont le pack a été supprimé.
    static String raccourci(Context c,String entree,String sortie) {
        if(!entree.equals(sortie)) return sortie;
        List<String> choix=sorties(c,entree);
        String dernier=options(c).getString("derniere_cible."+entree,null);
        if(dernier!=null && !entree.equals(dernier) && choix.contains(dernier)) return dernier;
        if(!"fr".equals(entree) && choix.contains("fr")) return "fr";
        if(!"en".equals(entree) && choix.contains("en")) return "en";
        for(String code:choix) if(!entree.equals(code)) return code;
        return null;
    }

    static void memoriser(Context c, String entree, String cible) {
        SharedPreferences.Editor e = options(c).edit().putString("parole", entree);
        if (entree.equals(cible)) {
            SharedPreferences p=options(c);
            // Conserve aussi un choix actif enregistré par une version antérieure.
            String ancien=p.getString("sortie",entree);
            if(entree.equals(p.getString("parole","fr")) && !entree.equals(ancien))
                e.putString("derniere_cible."+entree,ancien);
            e.remove("sortie");
        } else e.putString("sortie", cible).putString("derniere_cible."+entree,cible);
        e.apply();
    }

    // Un échec de lecture de la liste des packs ne constitue pas une preuve de suppression.
    static void actualiser(Context c, List<String> installees) {
        Set<String> modeles = new HashSet<>(installees);
        modeles.add("en");
        options(c).edit().putStringSet(MODELES, modeles).apply();
        sortie(c);
    }
}
