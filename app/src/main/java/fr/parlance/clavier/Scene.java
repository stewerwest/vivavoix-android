package fr.parlance.clavier;

/**
 * Duo, à un instant donné : ce que dit chaque moitié de l'écran, ce que fait son bouton et où
 * se trouve la marée. Calcul pur, testé hors Android. L'écran se lit de 0 (haut, l'invité) à
 * 1 (bas, moi) ; la couleur est toujours celle de la personne dont on entend ou traduit la voix.
 */
final class Scene {
    static final int MOI = 0, INVITE = 1, NEUTRE = 2, AUCUNE = -1;
    /** Ce que lit une moitié. PAROLE : Duo parle à cette personne. */
    static final int REPOS = 0, ECOUTE = 1, TRADUCTION = 2, PAROLE = 3, PREPARATION = 4, LIBRE = 5, ATTENTE = 6;
    /** Ce que fait son bouton. */
    static final int PARLER = 0, TERMINER = 1, COUPER = 2, ARRETER = 3, PATIENTER = 4;

    final int couleur;
    final float haut, bas, houle, vitesse;
    final int[] etat = {REPOS, REPOS}, bouton = {PARLER, PARLER};

    private Scene(int couleur, float haut, float bas, float houle, float vitesse) {
        this.couleur = couleur;
        this.haut = haut;
        this.bas = bas;
        this.houle = houle;
        this.vitesse = vitesse;
    }

    private static Scene vide() { return new Scene(AUCUNE, 0, 0, 0, .1f); }

    /**
     * @param mic        côté dont le micro est ouvert (0 ou 1), 2 en mains libres, -1 aucun
     * @param attente    côté qui a demandé la parole pendant la traduction, -1 aucun
     * @param parle      auteur du tour que Duo dit ou s'apprête à dire, -1 aucun
     * @param voixPartie la voix sort vraiment du haut-parleur
     * @param traduit    auteur d'un tour encore en traduction, -1 aucun
     */
    static Scene duo(boolean pret, boolean libre, int mic, int attente, int parle, boolean voixPartie, int traduit) {
        Scene s;
        if (!pret) {
            s = vide();
            for (int c = 0; c < 2; c++) { s.etat[c] = PREPARATION; s.bouton[c] = PATIENTER; }
            return s;
        }
        if (mic == MOI || mic == INVITE) {
            // La moitié de celui qui parle se remplit ; sa houle suit le micro (Maree.niveau).
            s = new Scene(mic, mic == MOI ? .5f : 0f, mic == MOI ? 1f : .5f, 2.5f, .13f);
            s.etat[mic] = ECOUTE;
            s.bouton[mic] = TERMINER;
            if (attente == 1 - mic) s.etat[1 - mic] = ATTENTE;
            return s;
        }
        if (parle >= 0 && voixPartie) {
            // Duo parle pour l'auteur : sa couleur est passée du côté de l'autre personne.
            s = new Scene(parle, parle == MOI ? 0f : .5f, parle == MOI ? .5f : 1f, 9f, .09f);
            s.etat[1 - parle] = PAROLE;
            s.bouton[0] = s.bouton[1] = COUPER;
        } else if (parle >= 0 || traduit >= 0) {
            // En route vers l'autre : la couleur traverse le milieu de l'écran.
            s = new Scene(parle >= 0 ? parle : traduit, .2f, .8f, 7f, .045f);
            s.etat[0] = s.etat[1] = TRADUCTION;
            s.bouton[s.couleur] = PATIENTER;
        } else if (libre) {
            // Personne n'est encore reconnu : un mince filet au milieu, qui suit le micro.
            s = new Scene(NEUTRE, .485f, .515f, 1.5f, .13f);
            s.etat[0] = s.etat[1] = LIBRE;
        } else s = vide();
        if (libre) s.bouton[0] = s.bouton[1] = ARRETER;
        else if (attente >= 0) { s.etat[attente] = ATTENTE; s.bouton[attente] = PATIENTER; }
        return s;
    }
}
