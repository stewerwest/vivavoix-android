package fr.parlance.clavier;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Relie deux segments sans modifier le texte déjà inséré dans l’éditeur. */
final class Reprise {
    private Reprise() {}

    private static Set<String> mots(String s) {
        return new HashSet<>(Arrays.asList(s.split(" ")));
    }

    private static final Set<String> OUVERT = mots(
            "le la les un une des du ce cet cette ces mon ton son ma ta sa mes tes ses notre votre leur nos vos leurs " +
            "au aux à de en dans sur sous pour avec sans par chez vers entre contre malgré pendant durant jusqu’au " +
            "et ou mais car ni que qui dont quand si lorsque puisque dès parce afin tandis " +
            "je tu il elle on nous vous ils elles me te se ne c’est qu’est-ce " +
            "suis es est sommes êtes sont étais était étaient serai sera serons seront " +
            "ai as a avons avez ont avais avait avaient j’ai j’avais j’aurai j’aimerais " +
            "vais va allons allez vont veux veut voudrais voudrait dois doit peux peut faut " +
            "euh heu hum");
    private static final Set<String> LIEN = mots(
            "et ou ni que qui qu’ dont auquel laquelle lequel quand pour car parce puisque puisqu’ " +
            "lorsque lorsqu’ si s’ afin comme dès où pendant jusqu’ jusqu’au tandis " +
            "au aux à de du des d’ dans en sur sous avec sans par chez vers entre contre malgré " +
            "puis ainsi aussi notamment voire même plutôt surtout juste encore");
    private static final Set<String> CONTRASTE = mots(
            "mais donc or sinon pourtant cependant toutefois sauf bref finalement");
    private static final Set<String> HESITATION = mots("euh heu hum bah ben enfin");
    private static final Set<String> REPONSE = mots(
            "oui non d’accord bonjour bonsoir salut merci ok bon bien sûr voilà effectivement exactement");
    private static final Set<String> DEPART = mots(
            "je j’ tu il elle on nous vous ils elles ça c’ ce c’était voilà bonjour bonsoir salut " +
            "merci oui non bon alors d’accord maintenant ensuite sinon comment pourquoi quel quelle quels quelles " +
            "est-ce peux-tu pouvez-vous veux-tu voulez-vous as-tu avez-vous");
    // Ne pas généraliser à tout mot capitalisé, notamment un lieu ou un prénom.
    private static final Set<String> MINUSCULE = mots(
            "le la les l’ un une ce cet cette ces mon ton son ma ta sa mes tes ses notre votre leur nos vos leurs " +
            "me te se ne m’ t’ n’ y lui moi toi bien très vraiment tout tous toute toutes plus moins pas rien " +
            "ici là là-bas soir demain aujourd’hui hier bientôt tard tôt après avant depuis maintenant " +
            "lundi mardi mercredi jeudi vendredi samedi dimanche déjà toujours jamais " +
            "être avoir faire aller dire venir pouvoir devoir savoir voir prendre passer donner appeler " +
            "envoyer partir arriver rentrer chercher trouver manger parler écrire comprendre continuer reprendre " +
            "mettre demander essayer tester travailler expliquer penser attendre acheter récupérer " +
            "suis es est sommes êtes sont étais était étaient sera ai as a avons avez ont vais va allons allez " +
            "vont veux veut faut arrive arrives appelle rappelle viens vient pense sais sait peux peut " +
            "passe passes fasse fasses soit sois part pars prends prend prendras rentre rentres " +
            "envoie envoies dis dit parle parles reste restes regarde regardes trouve trouves " +
            "voudrais doit fait marche fonctionne maison train voiture message minutes heures " +
            "deux trois quatre cinq six sept huit neuf dix onze douze quinze vingt trente");

    private static boolean espace(char c) {
        return c!='\n' && c!='\r' && (Character.isWhitespace(c) || Character.isSpaceChar(c));
    }

    private static String cle(String s) {
        return s.toLowerCase(Locale.FRENCH).replace('\'','’');
    }

    private static String dernier(String s) {
        int i=s.length();
        while(i>0 && lettre(s.charAt(i-1))) i--;
        return s.substring(i);
    }

    private static boolean lettre(char c) {
        return Character.isLetter(c) || c=='’' || c=='\'' || c=='-';
    }

    static boolean inacheve(String texte) {
        if(texte==null) return false;
        int fin=texte.length();
        while(fin>0 && espace(texte.charAt(fin-1))) fin--;
        if(fin==0) return false;
        char c=texte.charAt(fin-1);
        if(",:;’'-(«".indexOf(c)>=0) return true;
        if(!Character.isLetter(c)) return false;
        // Borné même si l'appelant fournit une transcription longue.
        String s=texte.substring(Math.max(0,fin-64),fin);
        String brut=dernier(s);
        if(brut.length()>1 && brut.equals(brut.toUpperCase(Locale.FRENCH))) return false;
        String mot=cle(brut);
        String finPhrase=cle(s);
        if(finPhrase.endsWith("on y va") || finPhrase.endsWith("ça va") ||
                finPhrase.endsWith("je m’en vais") || finPhrase.endsWith("si tu veux") ||
                finPhrase.endsWith("si vous voulez") || finPhrase.endsWith("quand tu veux") ||
                finPhrase.endsWith("si tu peux") || finPhrase.endsWith("quand tu peux") ||
                finPhrase.endsWith("si je peux") || finPhrase.endsWith("quand je peux") ||
                finPhrase.endsWith("si on peut") || finPhrase.endsWith("quand on peut")) return false;
        int apostrophe=mot.indexOf('’');
        return OUVERT.contains(mot) || (apostrophe>=0 && OUVERT.contains(mot.substring(apostrophe+1))) ||
                finPhrase.endsWith("en train");
    }

    private static boolean subordonnee(String texte) {
        String p=cle(texte.substring(Math.max(0,texte.length()-200))).trim();
        int sep=Math.max(p.lastIndexOf('.'),Math.max(p.lastIndexOf('\n'),
                Math.max(p.lastIndexOf('?'),p.lastIndexOf('!'))));
        if(sep>=0) p=p.substring(sep+1).trim();
        if(p.indexOf(',')>=0) return false;
        return p.startsWith("si ") || p.startsWith("s’il ") || p.startsWith("quand ") ||
                p.startsWith("lorsque ") || p.startsWith("lorsqu’") || p.startsWith("dès que ") ||
                p.startsWith("dès qu’") || p.startsWith("comme ") || p.startsWith("tant que ") ||
                p.startsWith("une fois que ");
    }

    static String lier(String precedent,String suite,int pauseMs,boolean pointAuto) {
        if(suite==null || suite.isEmpty()) return "";
        if(precedent==null || precedent.isEmpty()) return suite;
        int i=0;
        while(i<suite.length() && espace(suite.charAt(i))) i++;
        if(i==suite.length()) return "";
        String texte=suite.substring(i);
        int fin=precedent.length();
        while(fin>0 && espace(precedent.charAt(fin-1))) fin--;
        if(fin==0) return texte;
        String p=precedent.substring(0,fin);
        char avant=p.charAt(fin-1), apres=texte.charAt(0);
        boolean espacePresent=fin<precedent.length();
        String blanc=espacePresent ? "" : " ";
        if("\n\r.,…".indexOf(apres)>=0) return texte;
        if("?!:;".indexOf(apres)>=0) return blanc+texte;
        boolean retour=avant=='\n' || avant=='\r';
        if(retour || ".?!…".indexOf(avant)>=0) {
            return (retour ? "" : blanc)+majuscule(texte);
        }

        int n=0;
        while(n<texte.length() && lettre(texte.charAt(n))) n++;
        String mot=cle(texte.substring(0,n));
        int elision=mot.indexOf('’');
        String tete=elision>=0 ? mot.substring(0,elision+1) : mot;
        boolean lien=LIEN.contains(tete) || LIEN.contains(mot);
        boolean contraste=CONTRASTE.contains(tete);
        boolean sujet=DEPART.contains(tete) || DEPART.contains(mot);
        boolean hesitation=HESITATION.contains(tete);
        boolean joint="’'(-".indexOf(avant)>=0;
        boolean ouvert=inacheve(p);
        boolean condition=!ouvert && subordonnee(p);
        boolean reponse=p.length()<20 && (REPONSE.contains(cle(p)) || cle(p).equals("bien sûr"));

        // Une pause ne termine pas à elle seule une proposition. Il faut
        // également une reprise autonome et une phrase précédente complète.
        if(pointAuto && !ouvert && !condition && !lien && !contraste && !hesitation &&
                sujet && pauseMs>=1700 && !espacePresent) return ". "+majuscule(texte);

        String sep=joint ? "" : blanc;
        if(!ouvert && !espacePresent && (contraste || (reponse && !lien) || (sujet &&
                (condition || pauseMs>=850)))) sep=", ";
        if((sujet || lien || contraste || hesitation || MINUSCULE.contains(tete) || MINUSCULE.contains(mot)) &&
                Character.isUpperCase(apres) && (apres=='À' ||
                (n>1 && (Character.isLowerCase(texte.charAt(1)) || elision==1)))) {
            texte=Character.toLowerCase(apres)+texte.substring(1);
        }
        return sep+texte;
    }

    private static String majuscule(String s) {
        return Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
}
