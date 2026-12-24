package fr.parlance.clavier;

/** Texte en direct : la ponctuation et les traits d'union de la relecture ne bloquent plus l'affichage. */
public final class FilDirectTest {
    private static int n;
    private static void egal(String attendu, String r) {
        n++;
        if (!attendu.equals(r)) throw new AssertionError("« " + r + " », attendu « " + attendu + " »");
    }
    public static void main(String[] a) {
        egal("Coucou, je pars", new Fil().confirmer("Coucou, je pars maintenant, on se", "COUCOU JE PARS MAINTENANT ON"));
        egal("Salut ! Tu viens", new Fil().confirmer("Salut ! Tu viens samedi matin", "SALUT TU VIENS SAMEDI MATIN"));
        egal("Rendez-vous à dix-huit heures", new Fil().confirmer("Rendez-vous à dix-huit heures devant la gare", "RENDEZ VOUS À DIX HUIT HEURES DEVANT LA"));
        egal("", new Fil().confirmer("Coucou, je pars maintenant", ""));
        egal("", new Fil().confirmer("Merci pour votre réponse", "COUCOU JE PARS"));
        egal("", new Fil().confirmer("Coucou, tu pars demain", "COUCOU JE PARS DEMAIN"));
        // Un mot du témoin encore incomplet ne confirme rien de plus.
        egal("Je suis bien", new Fil().confirmer("Je suis bien arrivé chez moi", "JE SUIS BIEN ARRIVÉ CH"));
        Fil f = new Fil();
        egal("Coucou, je pars", f.confirmer("Coucou, je pars maintenant on", "COUCOU JE PARS MAINTENANT ON"));
        // La ponctuation du début change : le passage affiché ne bouge pas, la suite s'ajoute.
        egal("Coucou, je pars maintenant", f.confirmer("Coucou. Je pars maintenant. On se retrouve samedi matin", "COUCOU JE PARS MAINTENANT ON SE RETROUVE SAMEDI MATIN"));
        // Un mot du début change : rien de plus avant la fin du passage.
        egal("", f.confirmer("Coucou, tu pars maintenant, on se retrouve samedi matin au marché", "COUCOU TU PARS MAINTENANT ON SE RETROUVE SAMEDI MATIN AU MARCHÉ"));
        System.out.println("FilDirectTest : " + n + " vérifications.");
    }
}
