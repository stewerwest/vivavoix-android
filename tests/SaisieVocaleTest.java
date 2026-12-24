package fr.parlance.clavier;

import android.view.inputmethod.InputConnection;
import java.lang.reflect.Proxy;

/**
 * Bouton ✕ du panneau de dictée : SaisieVocale.annuler() retire seulement le
 * texte écrit par la prise, et rien si le message a changé. Le champ est un
 * faux éditeur (texte, curseur, zone de composition) derrière InputConnection.
 */
public final class SaisieVocaleTest {
    private static int tests;

    private static final class Champ {
        final StringBuilder texte = new StringBuilder();
        int curseur, debutCompo = -1, finCompo = -1;
        /** Éditeur plein (longueur maximale) : il accepte le texte sans l'écrire. */
        boolean filtre;

        Champ(String initial) { texte.append(initial); curseur = initial.length(); }

        void composer(String t) {
            if (debutCompo >= 0) { texte.replace(debutCompo, finCompo, ""); curseur = debutCompo; }
            texte.insert(curseur, t);
            debutCompo = curseur;
            curseur += t.length();
            finCompo = curseur;
            if (t.isEmpty()) debutCompo = finCompo = -1;
        }

        void valider(String t) {
            if (debutCompo >= 0) { texte.replace(debutCompo, finCompo, ""); curseur = debutCompo; debutCompo = finCompo = -1; }
            texte.insert(curseur, t);
            curseur += t.length();
        }

        InputConnection connexion() {
            return (InputConnection) Proxy.newProxyInstance(InputConnection.class.getClassLoader(),
                    new Class<?>[]{InputConnection.class}, (o, m, a) -> {
                        switch (m.getName()) {
                            case "getTextBeforeCursor":
                                int n = (Integer) a[0];
                                return texte.substring(Math.max(0, curseur - n), curseur);
                            case "setComposingText": composer(a[0].toString()); return true;
                            case "commitText": if (!filtre) valider(a[0].toString()); return true;
                            case "finishComposingText": debutCompo = finCompo = -1; return true;
                            case "deleteSurroundingText":
                                int av = (Integer) a[0];
                                texte.delete(curseur - av, curseur);
                                curseur -= av;
                                return true;
                            case "beginBatchEdit": case "endBatchEdit": return true;
                            default: throw new AssertionError("Appel inattendu : " + m.getName());
                        }
                    });
        }
    }

    private static void egal(Object a, Object b) {
        tests++;
        if (!a.equals(b)) throw new AssertionError("[" + a + "] au lieu de [" + b + "]");
    }

    public static void main(String[] args) {
        // Texte validé puis aperçu en composition : tout est retiré, le début reste.
        Champ c = new Champ("Salut ");
        SaisieVocale s = new SaisieVocale(c.connexion(), 6, 6, true);
        s.avant();
        egal(s.ecrire("je pense passer", true, false), true);
        egal(s.ecrire("je pense passer vers six", false, false), true);
        egal(c.texte.toString(), "Salut je pense passer vers six");
        egal(s.annuler(), true);
        egal(c.texte.toString(), "Salut ");
        egal(c.curseur, 6);

        // Rien encore écrit : annuler ne touche à rien.
        Champ vide = new Champ("Bonjour");
        SaisieVocale rien = new SaisieVocale(vide.connexion(), 7, 7, true);
        egal(rien.annuler(), true);
        egal(vide.texte.toString(), "Bonjour");

        // Le message a changé derrière la prise : rien n'est effacé.
        Champ autre = new Champ("");
        SaisieVocale p = new SaisieVocale(autre.connexion(), 0, 0, true);
        p.avant();
        egal(p.ecrire("On se voit demain", true, false), true);
        autre.valider(" !");
        egal(p.annuler(), false);
        egal(autre.texte.toString(), "On se voit demain !");

        // L'éditeur a filtré la dictée, et le message finit par hasard comme elle :
        // le texte de l'utilisateur n'est pas effacé.
        Champ plein = new Champ("Je dis oui");
        plein.filtre = true;
        SaisieVocale f = new SaisieVocale(plein.connexion(), 10, 10, true);
        f.avant();
        egal(f.ecrire(" oui", true, false), true);
        egal(f.annuler(), false);
        egal(plein.texte.toString(), "Je dis oui");

        System.out.println("SaisieVocaleTest : " + tests + " vérifications.");
    }
}
