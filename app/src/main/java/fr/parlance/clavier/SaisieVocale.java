package fr.parlance.clavier;

import android.view.inputmethod.InputConnection;
import java.util.ArrayDeque;

/**
 * Une prise, un seul éditeur. Les segments terminés restent en place. Seule
 * la partie encore en composition peut être précisée à la fin du segment.
 * Aucun effacement de texte voisin ni déplacement forcé du curseur.
 */
final class SaisieVocale {
    private static final int CONTEXTE=64;
    private final InputConnection champ;
    final int debut;
    private final boolean direct;
    private final ArrayDeque<Integer> attentes=new ArrayDeque<>();
    private String initial,visible="";
    private int fixe;
    private boolean composition,confirmee,compatible=true;

    SaisieVocale(InputConnection champ,int debut,int fin,boolean direct) {
        this.champ=champ;
        this.debut=debut;
        this.direct=direct && debut>=0 && debut==fin;
    }

    boolean direct() {return direct && compatible;}

    String avant() {
        if(initial==null) {
            CharSequence texte=champ.getTextBeforeCursor(CONTEXTE,0);
            if(texte==null) compatible=false;
            initial=texte==null?"":texte.toString();
        }
        return initial;
    }

    int position() {return debut<0 ? -1 : debut+visible.length();}

    // Un éditeur peut regrouper plusieurs mises à jour de la sélection.
    boolean selection(int ancien,int ancienneFin,int nouveau,int fin,int a,int b) {
        if(nouveau==ancien && fin==ancienneFin && nouveau!=position()) return true;
        if(nouveau!=fin) return false;
        if(debut<0) return nouveau==ancien;
        if(nouveau!=position() && !attentes.contains(nouveau)) return false;
        if(attentes.contains(nouveau)) {
            while(!attentes.isEmpty() && attentes.removeFirst()!=nouveau) { /* regroupement */ }
        }
        if(nouveau==position()) {
            confirmee=composition && a==debut+fixe && b==nouveau;
            if(composition && a<0 && b<0) compatible=false;
        }
        return true;
    }

    private boolean intact() {
        if(initial==null) {avant();return true;}
        if(!compatible && visible.isEmpty()) return true;
        String attendu=visible.length()>=CONTEXTE ? visible.substring(visible.length()-CONTEXTE) : initial+visible;
        if(attendu.length()>CONTEXTE) attendu=attendu.substring(attendu.length()-CONTEXTE);
        CharSequence actuel=champ.getTextBeforeCursor(CONTEXTE,0);
        return actuel!=null && attendu.contentEquals(actuel);
    }

    // Renvoyer false si la conversation a changé ou si un autre texte a
    // remplacé le nôtre. L'appelant interrompt alors toute la prise.
    boolean ecrire(String texte,boolean valide,boolean fin) {
        if(!fin && !direct()) return true;
        if(!valide && (!texte.startsWith(visible) || texte.length()==visible.length())) return true;
        if(!intact() || !texte.regionMatches(0,visible,0,fixe)) return false;
        if(composition && !confirmee) {
            // Si le champ n'annonce pas les bornes, ne jamais présumer qu'un
            // nouveau commit remplacera le précédent. Compléter uniquement.
            if(!valide) return true;
            if(!texte.startsWith(visible)) return false;
            if(!champ.finishComposingText()) return false;
            composition=false;
            fixe=visible.length();
        }
        if(!composition && texte.equals(visible)) return true;
        String suite=texte.substring(fixe);
        boolean ok=valide ? champ.commitText(suite,1) : champ.setComposingText(suite,1);
        if(!ok) {
            if(!valide && !composition) {compatible=false;return true;}
            return false;
        }
        visible=texte;
        composition=!valide;
        confirmee=false;
        if(valide) fixe=texte.length();
        if(debut>=0) {
            if(attentes.size()>=8) attentes.removeFirst();
            attentes.addLast(position());
        }
        return true;
    }

    /**
     * Bouton ✕ du panneau de dictée : retire ce que cette prise a écrit, et
     * seulement si ce texte est encore intact juste avant le curseur. Rend
     * false si le champ a changé : rien n'est alors effacé.
     */
    boolean annuler() {
        if(visible.isEmpty() && !composition) return true;
        champ.beginBatchEdit();
        try {
            if(composition) {
                if(!champ.setComposingText("",1)) return false;
                champ.finishComposingText();
                composition=false;
                confirmee=false;
            }
            // Contrôle avec le texte qui précédait la prise : si l'éditeur a filtré
            // ce qu'on a écrit, une fin identique par hasard ne suffit pas.
            visible=visible.substring(0,fixe);
            String ecrit=visible;
            if(!ecrit.isEmpty()) {
                CharSequence avant=champ.getTextBeforeCursor(ecrit.length(),0);
                if(avant==null || !ecrit.contentEquals(avant) || !intact()) return false;
                if(!champ.deleteSurroundingText(ecrit.length(),0)) return false;
            }
            visible="";
            fixe=0;
            attentes.clear();
            return true;
        } finally {
            champ.endBatchEdit();
        }
    }

    void fermer() {
        if(composition) champ.finishComposingText();
        composition=false;
        confirmee=false;
        attentes.clear();
    }
}
