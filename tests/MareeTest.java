package fr.parlance.clavier;

import java.io.File;
import java.nio.file.Files;

/** La marée : mouvement, couleurs lisibles, qui parle dans Duo, mots de l'invité, enregistrement de ma voix. */
public final class MareeTest {
    private static int tests;

    private static void verifier(boolean ok, String quoi) {
        tests++;
        if (!ok) throw new AssertionError(quoi);
    }

    private static Scene s(int mic, int attente, int parle, boolean voix, int traduit) {
        return Scene.duo(true, false, mic, attente, parle, voix, traduit);
    }

    private static void mouvement() {
        // Le même trajet en une seconde, à 60 et à 120 images par seconde.
        float a = 0, b = 0;
        for (int i = 0; i < 60; i++) a = Vague.vers(a, 1, .05f, 1f);
        for (int i = 0; i < 120; i++) b = Vague.vers(b, 1, .05f, .5f);
        verifier(Math.abs(a - b) < 1e-3 && a > .9f && a < 1f, "même vitesse à 60 et 120 Hz : " + a + " / " + b);
        verifier(Vague.vers(.3f, 1, .1f, 0) == .3f, "aucun temps écoulé, aucun mouvement");
        for (int t = 0; t < 400; t++) for (int i = 0; i <= 20; i++) {
            float e = Vague.ecart(i / 20f, t * .37, 1.1f);
            verifier(e >= -1f && e <= 1f, "houle bornée : " + e);
        }
        verifier(Math.abs(Vague.ecart(0, 5, 0)) < 1e-6 && Math.abs(Vague.ecart(1, 5, 0)) < 1e-6, "bord fixe sur les côtés");
        verifier(Vague.attenue(0) == 0 && Vague.attenue(1) == 0 && Vague.attenue(.5f) == 1, "ligne nette en haut et en bas");
        verifier(Vague.replacer(0, .53f) == 0 && Math.abs(Vague.replacer(.5f, .53f) - .53f) < 1e-6
                && Math.abs(Vague.replacer(1, .53f) - 1) < 1e-6, "le milieu tombe sur le trait");
    }

    private static double[] oklab(int c) {
        double[] v = {(c >> 16 & 0xff) / 255.0, (c >> 8 & 0xff) / 255.0, (c & 0xff) / 255.0};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= .04045 ? v[i] / 12.92 : Math.pow((v[i] + .055) / 1.055, 2.4);
        double l = Math.cbrt(.4122214708 * v[0] + .5363325363 * v[1] + .0514459929 * v[2]),
                m = Math.cbrt(.2119034982 * v[0] + .6806995451 * v[1] + .1073969566 * v[2]),
                s = Math.cbrt(.0883024619 * v[0] + .2817188376 * v[1] + .6299787005 * v[2]);
        return new double[]{.2104542553 * l + .793617785 * m - .0040720468 * s, 1.9779984951 * l - 2.428592205 * m + .4505937099 * s,
                .0259040371 * l + .7827717662 * m - .808675766 * s};
    }

    private static double ecart(int a, int b) {
        double[] x = oklab(a), y = oklab(b);
        return Math.sqrt(Math.pow(x[0] - y[0], 2) + Math.pow(x[1] - y[1], 2) + Math.pow(x[2] - y[2], 2));
    }

    private static void couleurs() throws Exception {
        verifier(Themes.CLES.length == 8 && Themes.NOMS.length == 8 && Themes.rang("inconnu") == 0 && Themes.rang(null) == 0, "huit thèmes, le corail par défaut");
        String jour = new String(Files.readAllBytes(new File("app/src/main/res/values/themes.xml").toPath()), "UTF-8"),
                sombre = new String(Files.readAllBytes(new File("app/src/main/res/values-night/themes.xml").toPath()), "UTF-8");
        for (String theme : Themes.CLES) for (boolean nuit : new boolean[]{false, true}) {
            Couleurs c = new Couleurs(theme, nuit);
            String n = " " + theme + (nuit ? " la nuit" : " le jour");
            int moi = Vague.poser(c.moi, c.moi2, .5f), lui = Vague.poser(c.lui, c.lui2, .5f);
            int[] eaux = {c.moi, moi, c.moi2, c.lui, lui, c.lui2}, dessous = {c.fond, c.carte, c.moi, moi, c.moi2, c.lui, lui, c.lui2};
            int[][] textes = {{c.encre, c.fond}, {c.encre, c.carte}, {c.gris, c.fond}, {c.gris, c.carte}, {c.accent, c.carte},
                    {c.accent, c.fond}, {c.accent, c.pastel}, {c.encre, c.pastel}, {c.boutonTexte, c.bouton}, {c.encre, c.touche}, {c.encre, c.commande},
                    {c.encre, c.barre}, {c.gris, c.barre}, {c.encre, c.pastille}, {c.alerte, c.carte}, {c.succes, c.carte}, {c.accent, c.touche}};
            for (int i = 0; i < textes.length; i++)
                verifier(Vague.contraste(textes[i][0], textes[i][1]) >= 4.5, "contraste " + i + n + " : " + Vague.contraste(textes[i][0], textes[i][1]));
            for (int e : eaux) verifier(Vague.contraste(c.encre, e) >= 4.5, "texte sur l'eau" + n + " : " + Vague.contraste(c.encre, e));
            for (int f : dessous) {
                verifier(Vague.contraste(Vague.poser(c.encre, f, c.doux), f) >= 4.5, "texte doux" + n + " : " + Vague.contraste(Vague.poser(c.encre, f, c.doux), f));
                int b = Vague.poser(c.creux | 0xff000000, f, (c.creux >>> 24) / 255f);
                verifier(Vague.contraste(c.encre, b) >= 4.5, "bouton secondaire" + n + " : " + Vague.contraste(c.encre, b));
                verifier(ecart(b, f) >= .035, "bouton secondaire visible" + n + " : " + ecart(b, f));
                // Le bouton principal se détache de l'eau et du fond (3 suffit pour une forme).
                verifier(Vague.contraste(c.bouton, f) >= 3, "bouton visible" + n);
            }
            verifier(ecart(moi, lui) >= .12, "deux personnes, deux couleurs" + n + " : " + ecart(moi, lui));
            verifier(Vague.contraste(0xffffffff, c.allume) >= 3, "interrupteur allumé" + n + " : " + Vague.contraste(0xffffffff, c.allume));
            verifier(ecart(c.allume, c.eteint) >= .1, "interrupteur allumé ou éteint" + n + " : " + ecart(c.allume, c.eteint));
            verifier(ecart(c.touche, c.plateau) >= .05 && ecart(c.commande, c.plateau) >= .05, "touches visibles" + n);
            String xml = nuit ? sombre : jour;
            Object[][] res = {{"fond", c.fond}, {"carte", c.carte}, {"encre", c.encre}, {"accent", c.accent}};
            for (Object[] r : res)
                verifier(xml.contains(String.format("<color name=\"%s_%s\">#%06X</color>", r[0], theme, (Integer) r[1] & 0xffffff)), "ressource " + r[0] + n);
        }
        verifier(Vague.contraste(0xff000000, 0xffffffff) > 20.9 && Vague.contraste(0xff123456, 0xff123456) == 1, "mesure du contraste");
    }

    private static void scenes() {
        Scene moi = s(0, -1, -1, false, -1), lui = s(1, -1, -1, false, -1);
        verifier(moi.couleur == Scene.MOI && moi.haut == .5f && moi.bas == 1f, "je parle : ma moitié, ma couleur");
        verifier(lui.couleur == Scene.INVITE && lui.haut == 0f && lui.bas == .5f, "l'invité parle : la sienne");
        verifier(moi.etat[0] == Scene.ECOUTE && moi.bouton[0] == Scene.TERMINER && moi.bouton[1] == Scene.PARLER, "bouton Terminé d'un seul côté");
        Scene tr = s(-1, -1, -1, false, 0);
        verifier(tr.couleur == Scene.MOI && tr.haut < .5f && tr.bas > .5f, "traduction : ma couleur traverse le milieu");
        verifier(tr.etat[0] == Scene.TRADUCTION && tr.etat[1] == Scene.TRADUCTION && tr.bouton[0] == Scene.PATIENTER
                && tr.bouton[1] == Scene.PARLER, "les deux savent que Duo traduit, l'autre peut demander la parole");
        Scene prepare = s(-1, -1, 0, false, -1);
        verifier(prepare.etat[1] == Scene.TRADUCTION && prepare.couleur == Scene.MOI, "voix en calcul : pas encore « Duo parle »");
        Scene voix = s(-1, -1, 0, true, -1);
        verifier(voix.couleur == Scene.MOI && voix.haut == 0f && voix.bas == .5f, "Duo parle pour moi : ma couleur chez l'invité");
        verifier(voix.etat[1] == Scene.PAROLE && voix.etat[0] == Scene.REPOS, "« Duo parle » se lit chez celui à qui il parle");
        verifier(voix.bouton[0] == Scene.COUPER && voix.bouton[1] == Scene.COUPER, "les deux boutons coupent la voix, et le disent");
        Scene retour = s(-1, -1, 1, true, -1);
        verifier(retour.couleur == Scene.INVITE && retour.haut == .5f && retour.bas == 1f && retour.etat[0] == Scene.PAROLE, "la réponse arrive chez moi, en bleu");
        Scene attend = s(-1, 1, 0, false, 0);
        verifier(attend.etat[1] == Scene.ATTENTE && attend.bouton[1] == Scene.PATIENTER, "la parole demandée pendant la traduction");
        verifier(s(0, 1, -1, false, 1).etat[1] == Scene.ATTENTE && s(0, 1, -1, false, 1).couleur == Scene.MOI, "le micro ouvert passe avant une traduction");
        Scene repos = s(-1, -1, -1, false, -1);
        verifier(repos.couleur == Scene.AUCUNE && repos.etat[0] == Scene.REPOS && repos.bouton[0] == Scene.PARLER, "au repos, pas de couleur");
        Scene charge = Scene.duo(false, false, -1, -1, -1, false, -1);
        verifier(charge.etat[0] == Scene.PREPARATION && charge.bouton[1] == Scene.PATIENTER, "voix en chargement");
        Scene libre = Scene.duo(true, true, 2, -1, -1, false, -1);
        verifier(libre.couleur == Scene.NEUTRE && libre.bas - libre.haut < .05f && libre.bouton[0] == Scene.ARRETER, "mains libres : un filet neutre");
        Scene libreVoix = Scene.duo(true, true, 2, -1, 1, true, -1);
        verifier(libreVoix.couleur == Scene.INVITE && libreVoix.etat[0] == Scene.PAROLE && libreVoix.bouton[0] == Scene.ARRETER, "mains libres : la couleur de qui a parlé");
        // Toutes les combinaisons : bords dans l'écran, dans l'ordre, un bouton utile de chaque côté.
        for (int bits = 0; bits < 4; bits++) for (int mic = -1; mic <= 2; mic++) for (int at = -1; at <= 1; at++)
            for (int pa = -1; pa <= 1; pa++) for (int tr2 = -1; tr2 <= 1; tr2++) {
                Scene x = Scene.duo(true, (bits & 1) != 0, mic, at, pa, (bits & 2) != 0, tr2);
                verifier(x.haut >= 0 && x.bas <= 1 && x.haut <= x.bas && x.vitesse > 0 && x.vitesse < 1, "bords valides");
                for (int c = 0; c < 2; c++) verifier(x.etat[c] >= 0 && x.etat[c] <= 6 && x.bouton[c] >= 0 && x.bouton[c] <= 4, "état valide");
            }
    }

    private static void mots() {
        String[] langues = {"fr", "en", "bg", "cs", "da", "de", "el", "es", "et", "fi", "hr", "hu", "it", "lt", "lv", "nl", "pl",
                "pt", "ro", "ru", "sk", "sl", "sv", "uk"};
        for (String l : langues) {
            String[] m = Mots.de(l);
            verifier(m.length == Mots.NOMBRE, "sept mots en " + l);
            for (String x : m) verifier(!x.trim().isEmpty() && x.length() <= 17 && Character.isLetter(x.charAt(0)), l + " : « " + x + " »");
        }
        verifier(Mots.de("xx").length == Mots.NOMBRE && Mots.de(null).length == Mots.NOMBRE, "langue inconnue : des symboles");
    }

    private static void maVoix() throws Exception {
        float[] x = TimbreTest.voix(130, 6, 16000), y = MaVoix.decoder(MaVoix.coder(x));
        float ecart = 0;
        for (int i = 0; i < x.length; i++) ecart = Math.max(ecart, Math.abs(Math.max(-1, Math.min(1, x[i])) - y[i]));
        verifier(y.length == x.length && ecart < 1e-4, "aller et retour sans perte audible : " + ecart);
        verifier(Math.abs(MaVoix.decoder(MaVoix.coder(new float[]{3f, -3f}))[0] - 1f) < 1e-3, "son saturé borné");
        File d = Files.createTempDirectory("mavoix").toFile();
        verifier(!MaVoix.existe(d) && MaVoix.lire(d) == null && MaVoix.date(d) == 0, "pas encore d'enregistrement");
        MaVoix.ecrire(d, x);
        verifier(MaVoix.existe(d) && MaVoix.lire(d).length == x.length && MaVoix.date(d) > 0, "enregistrement gardé");
        MaVoix.ecrire(d, TimbreTest.voix(200, 5, 16000));
        verifier(MaVoix.lire(d).length == 80000 && Math.abs(Timbre.hauteur(MaVoix.lire(d), 16000) - 200) < 12, "refait : le nouveau remplace l'ancien");
        verifier(d.list().length == 1, "aucun fichier provisoire laissé");
        MaVoix.ecrire(d, new float[1000]);
        verifier(!MaVoix.existe(d) && MaVoix.lire(d) == null, "trop court : ignoré");
        verifier(MaVoix.effacer(d) && MaVoix.effacer(d) && d.list().length == 0, "effacé");
        d.delete();
    }

    private static void composer(String avant, String ok, String attente, String apres, int max, String attendu, String pale) {
        int[] z = new int[2];
        String r = Texte.composer(avant, ok, attente, apres, max, z);
        verifier(r.equals(attendu), "« " + r + " » au lieu de « " + attendu + " »");
        verifier(r.substring(z[0], z[1]).equals(pale), "mots pâles : « " + r.substring(z[0], z[1]) + " »");
    }

    public static void main(String[] a) throws Exception {
        mouvement();
        couleurs();
        scenes();
        mots();
        maVoix();
        composer("", "Je passe", " te prendre", "", 400, "Je passe te prendre", "te prendre");
        composer("Super.", " Je passe", "", "", 400, "Super. Je passe", "");
        composer("Super.", "Je passe", " demain", "", 400, "Super. Je passe demain", "demain");
        composer("vers ", "", "dix", "heures", 400, "vers dix heures", "dix");
        composer("vers ", "", "", "heures", 400, "vers heures", "");
        composer("un deux trois quatre", " cinq", " six", "", 17, "…quatre cinq six", "six");
        composer("", "", "", "", 400, "", "");
        System.out.println("MareeTest : " + tests + " vérifications.");
    }
}
