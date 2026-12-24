package fr.parlance.clavier;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Accords entre lectures. Un brouillon isolé ne peut jamais fournir les mots affichés. */
final class Fil {
    private static final Pattern TOKEN = Pattern.compile("[^\\s\\p{Z}]+");
    private static final String LIENS = "'’ʼ-\u2010\u2011";
    // Mots exigés quand une seule relecture, corroborée par le brouillon, les fournit.
    static final int MIN_SEUL = 3;
    private List<String> precedent = Collections.emptyList();
    private List<String> affiche = Collections.emptyList();

    void reset() {
        precedent = Collections.emptyList();
        affiche = Collections.emptyList();
        dernier="";
        motsSource=0;
    }

    String avancer(String draft) {
        List<String> actuel = complets(draft);
        int commun = 0, limite = Math.min(actuel.size(), precedent.size());
        while (commun < limite && actuel.get(commun).equals(precedent.get(commun))) commun++;
        precedent = actuel;
        if (commun <= affiche.size()) return "";
        // Comparer les mots et non les caractères : « jour » n'est pas « journal ».
        for (int i = 0; i < affiche.size(); i++) {
            if (!affiche.get(i).equals(actuel.get(i))) return "";
        }
        affiche = new ArrayList<>(actuel.subList(0, commun));
        return String.join(" ", affiche);
    }

    // Le candidat provient du modèle de relecture. Le premier moteur français
    // peut seulement le corroborer, jamais ajouter son propre vocabulaire.
    private String dernier="";

    // Au début d'une traduction, le modèle peut compléter une phrase qui
    // n'a pas encore été prononcée. Une lecture très longue face aux mots
    // entendus n'est pas une preuve suffisante pour l'aperçu suivant.
    private int motsSource;
    String confirmerAnglais(String relu,String source) {
        int avant=motsSource;
        motsSource=Comparaison.mots(source);
        // Évaluer le seul passage commun, sans pénaliser une fin encore
        // hésitante. Tolérer les différences de découpage entre les langues.
        return confirmer(relu,null,avant+Math.max(1,avant/4));
    }

    String confirmer(String relu,String temoin) {
        return confirmer(relu,temoin,Integer.MAX_VALUE);
    }

    private String confirmer(String relu,String temoin,int limite) {
        List<String> mots=complets(relu);
        int recoupe=accord(mots,precedent);
        precedent=mots;
        if(recoupe>limite) return "";
        if(temoin!=null && !temoin.isEmpty()) {
            List<String> preuve=complets(temoin);
            int commun=accordTemoin(mots,preuve);
            // Si le début reste contesté, accumuler du contexte en silence.
            // Une seule relecture peut anticiper quelques mots, avec un mot
            // témoin supplémentaire entièrement reconnu des deux côtés.
            if(commun==0 || (commun<2 && preuve.size()>1)) return "";
            int concordants=recoupe;
            recoupe=Math.max(recoupe,Math.min(commun-1,Math.max(4,recoupe+1)));
            // Sans deuxième relecture concordante, jamais une paire isolée :
            // « Il n'a », « Ainsi le » étaient ensuite réécrits (banc d'essai).
            if(concordants<MIN_SEUL && Math.min(recoupe,mots.size()-1)<MIN_SEUL) return "";
        } else if(recoupe<3) return "";
        // complets laisse déjà de côté le mot qui peut être en cours de
        // prononciation. Conserver un mot de contexte de plus pour la syntaxe.
        int n=Math.min(recoupe,mots.size()-1);
        if(n<2) return "";
        String texte=suite(mots.subList(0,n));
        if(texte.length()<=dernier.length() || !texte.startsWith(dernier)) return "";
        if(!dernier.isEmpty() && " ,;:.!?…".indexOf(texte.charAt(dernier.length()))<0) return "";
        if(texte.matches("(?isu).*\\b(?:point|point d|points de|à la|nouvelle|deux|rendez)\\s*$")) return "";
        int fin=texte.length();
        while(fin>0 && ",;:.!?…".indexOf(texte.charAt(fin-1))>=0) fin--;
        if(fin==0) return "";
        texte=texte.substring(0,fin).trim();
        if(texte.isEmpty() || texte.equals(dernier)) return "";
        dernier=texte;
        return texte;
    }

    /** Le passage déjà affiché ne bouge pas : si seule sa ponctuation a changé, on ajoute la suite. */
    private String suite(List<String> mots) {
        String texte=String.join(" ",mots);
        if(dernier.isEmpty() || texte.startsWith(dernier)) return texte;
        StringBuilder vu=new StringBuilder(),x=new StringBuilder();
        lettres(dernier,vu);
        for(int i=0;i<mots.size() && x.length()<vu.length();i++) {
            lettres(mots.get(i),x);
            if(x.length()==vu.length() && x.toString().contentEquals(vu))
                return i+1<mots.size() ? dernier+" "+String.join(" ",mots.subList(i+1,mots.size())) : dernier;
        }
        return texte;
    }

    private static int accord(List<String> a,List<String> b) {
        int i=0;
        while(i<a.size() && i<b.size() && a.get(i).equals(b.get(i))) i++;
        return i;
    }

    /**
     * Mots de {@code a} que le témoin a aussi entendus depuis le début. Le premier moteur n'écrit ni
     * ponctuation ni la plupart des traits d'union : « Coucou, » et « dix-huit » valent « COUCOU » et
     * « DIX HUIT ». Sans cela, un message commençant par « Salut, » ne montrait rien avant sa fin.
     */
    private static int accordTemoin(List<String> a,List<String> b) {
        StringBuilder x=new StringBuilder(),y=new StringBuilder();
        int j=0,communs=0;
        for(int i=0;i<a.size();i++) {
            lettres(a.get(i),x);
            while(y.length()<x.length() && j<b.size()) lettres(b.get(j++),y);
            int n=Math.min(x.length(),y.length());
            if(!x.substring(0,n).contentEquals(y.substring(0,n))) break;
            if(x.length()==y.length()) communs=i+1;
        }
        return communs;
    }

    private static void lettres(String mot,StringBuilder dans) {
        String s=mot.toLowerCase(java.util.Locale.FRENCH);
        for(int i=0;i<s.length();) {
            int cp=s.codePointAt(i);
            if(Character.isLetterOrDigit(cp)) dans.appendCodePoint(cp);
            i+=Character.charCount(cp);
        }
    }

    private static List<String> complets(String draft) {
        if (draft == null || draft.isEmpty()) return Collections.emptyList();
        List<String> mots = new ArrayList<>();
        Matcher m = TOKEN.matcher(Normalizer.normalize(draft, Normalizer.Form.NFC));
        StringBuilder groupe = new StringBuilder();
        boolean contientMot = false, lie = false;
        while (m.find()) {
            String s = m.group();
            boolean mot = false;
            for (int i = 0; i < s.length();) {
                int cp = s.codePointAt(i);
                if (LIENS.indexOf(cp) < 0 && Character.isLetterOrDigit(cp)) { mot = true; break; }
                i += Character.charCount(cp);
            }
            // Un signe seul ne confirme pas le mot précédent. Garder ensemble « j' ai »
            // et « rendez - vous » même si le décodeur espace les éléments.
            if (mot && contientMot && !lie && LIENS.indexOf(s.charAt(0)) < 0) {
                mots.add(groupe.toString());
                groupe.setLength(0);
            }
            if (groupe.length() > 0) groupe.append(' ');
            groupe.append(s);
            contientMot |= mot;
            lie = LIENS.indexOf(s.charAt(s.length() - 1)) >= 0 || (lie && !mot);
        }
        // Le dernier groupe est toujours provisoire, même s'il est suivi d'un espace.
        return mots;
    }
}
