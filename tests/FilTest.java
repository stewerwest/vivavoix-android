package fr.parlance.clavier;

public final class FilTest {
    private static int tests;

    private static void step(Fil fil, String draft, String expected) {
        String actual = fil.avancer(draft);
        if (!expected.equals(actual))
            throw new AssertionError("Étape " + (tests+1) + " : [" + actual + "] au lieu de [" + expected + "]");
        tests++;
    }

    private static void verifier(String sortie,String attendu) {
        tests++;
        if(!sortie.equals(attendu)) throw new AssertionError("[" + sortie + "] au lieu de [" + attendu + "]");
    }

    public static void main(String[] args) {
        Fil f = new Fil();
        verifier(f.confirmer("Les enfants, quoi, ok.","C'EST UNE B"),"");
        verifier(f.confirmer("C'est une bonne occasion de venir.","C'EST UNE BONNE OCCASION D'ADMIRER"),"C'est une bonne");
        verifier(f.confirmer("Ce soir nous sommes en route","CE SOIR NOUS SOMMES EN ROUTE"),"");
        f.reset();
        verifier(f.confirmer("I will meet you at the",""),"");
        verifier(f.confirmer("I will meet you at the station tomorrow.",""),"I will meet you at");
        verifier(f.confirmer("We will meet you tomorrow at the park",""),"");
        f.reset();
        // Correctif témoin tardif : une seule relecture ne livre plus une paire isolée.
        verifier(f.confirmer("Il aime le jour et le soir","IL AIME LE JOURNAL LE MATIN"),"");
        f.reset();
        verifier(f.confirmer("Un rendez- vous à la gare","UN RENDEZ- VOUS À LA GARE"),"Un rendez- vous à");
        f.reset();
        verifier(f.confirmer("Un curé d'appel à la maison","UN CURÉ D'APPE"),"");
        f.reset();
        verifier(f.confirmer("Un hiver très froid à Paris","HIVER TRÈS FROID À PARIS"),"");
        verifier(f.confirmer("Un hiver très froid à Paris demain","HIVER TRÈS FROID À PARIS DEMAIN"),"");
        f.reset();
        verifier(f.confirmer("Bonjour à","BONJOUR À"),"");
        verifier(f.confirmer("Bonjour à tous","BONJOUR À TOUS"),"");
        f.reset();
        verifier(f.confirmer("Je viens point d’interrogation maintenant","JE VIENS POINT D'INTERROGATION MAINTENANT"),"");
        f.reset();
        verifier(f.confirmerAnglais("I can see the house across the street.","JE VOIS LA"),"");
        verifier(f.confirmerAnglais("I can see the house across the street today","JE VOIS LA MAISON DE L'AUTRE CÔTÉ DE LA RUE"),"");
        verifier(f.confirmerAnglais("I can see the house across the street today too","JE VOIS LA MAISON DE L'AUTRE CÔTÉ DE LA RUE AUSSI"),"I can see the house across the street");
        f.reset();
        verifier(f.confirmerAnglais("How are you today",""),"");
        verifier(f.confirmerAnglais("How are you today my friend","COMMENT VAS TU MON AMI"),"");
        f.reset();
        step(f,null,"");
        step(f," \t  ","");
        step(f,"SALUT","");
        step(f,"SALUT ","");
        step(f,"SALUT !","");
        step(f,"SALUT !","");
        step(f,"SALUT ÇA","");
        step(f,"SALUT ÇA","SALUT");
        step(f,"SALUT ÇA","");
        step(f,"SALUT ÇA VA","");
        step(f,"SALUT ÇA VA","SALUT ÇA");
        step(f,"SALUT ÇA VA","");

        f.reset();
        step(f,"JE SU","");
        step(f,"JE SUIS","JE");
        step(f,"JE SUIS TRÈS FATIGUÉ","");
        step(f,"JE SUIS TRÈS CONTENT","JE SUIS TRÈS");
        step(f,"JE SUIS TRÈS HEUREUX DE VOUS VOIR","");
        step(f,"JE SUIS TRÈS HEUREUX DE TE VOIR","JE SUIS TRÈS HEUREUX DE");

        f.reset();
        step(f,"LE JOUR ARRIVE","");
        step(f,"LE JOUR ARRIVE","LE JOUR");
        step(f,"LE JOURNAL PARAÎT DEMAIN","");
        step(f,"LE JOURNAL PARAÎT DEMAIN","");
        step(f,"LE JOUR","");
        step(f,"LE JOUR SE LÈVE","");
        step(f,"LE JOUR SE LÈVE","LE JOUR SE");
        step(f,"","");
        step(f,"LE JOUR SE LÈVE DÉJÀ","");
        step(f,"LE JOUR SE LÈVE DÉJÀ","LE JOUR SE LÈVE");

        f.reset();
        step(f,"  Un\tcafe\u0301\u202fpour\nmoi   ","");
        step(f,"Un\u00a0café pour toi","Un café pour");
        step(f,"UN café pour toi demain","");
        step(f,"UN café pour toi demain","");
        f.reset();
        step(f,"UN café pour toi demain","");
        step(f,"UN café pour toi demain","UN café pour toi");

        f.reset();
        step(f,"VOICI L’","");
        step(f,"VOICI L’","VOICI");
        step(f,"VOICI L’ ÉCOLE","");
        step(f,"VOICI L’ ÉCOLE DE","");
        step(f,"VOICI L’ ÉCOLE DE","VOICI L’ ÉCOLE");
        f.reset();
        step(f,"J ' AI","");
        step(f,"J ' AI","");
        step(f,"J ' AI 12 MINUTES","");
        step(f,"J ' AI 12 MINUTES","J ' AI 12");
        f.reset();
        step(f,"C’EST L’HEURE DU RENDEZ-","");
        step(f,"C’EST L’HEURE DU RENDEZ-","C’EST L’HEURE DU");
        step(f,"C’EST L’HEURE DU RENDEZ- VOUS","");
        step(f,"C’EST L’HEURE DU RENDEZ- VOUS","");
        step(f,"C’EST L’HEURE DU RENDEZ-VOUS DE","");
        step(f,"C’EST L’HEURE DU RENDEZ-VOUS DE","C’EST L’HEURE DU RENDEZ-VOUS");
        f.reset();
        step(f,"ARC - EN - CIEL","");
        step(f,"ARC - EN - CIEL","");
        step(f,"ARC - EN - CIEL BLEU","");
        step(f,"ARC - EN - CIEL BLEU","ARC - EN - CIEL");
        f.reset();
        step(f,"très bien, merci.","");
        step(f,"très bien, merci.","très bien,");
        step(f,"très bien, merci.","");
        System.out.println(tests + " vérifications de stabilité réussies.");
    }
}
