package fr.parlance.clavier;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Options regroupées par usage pour alléger la page d’accueil. */
public final class Preferences extends Ecran {
    static final int VOIX=1, MOTS=2, TOUCHES=3, PRIVE=4, APPARENCE=5, LICENCES=6;
    private android.content.SharedPreferences prefs;
    private Switch debit,precis;
    private TextView rythme;
    private ReglagesMemoire memoire;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("options",MODE_PRIVATE);
        switch(getIntent().getIntExtra("section",VOIX)) {
            case MOTS:
                navigation("Mes corrections");
                memoire=new ReglagesMemoire(u,carte(18,16));
                note("Après la transcription, corrige un mot avec le clavier Vivavoix. Une fois la correction retenue, tu as dix secondes pour annuler son apprentissage.");
                break;
            case TOUCHES:
                navigation("Clavier AZERTY");
                LinearLayout clavier=carte(18,14);
                option(clavier,"Rangée de chiffres","digits",true);
                option(clavier,"Grandes touches","big",false);
                option(clavier,"Prédictions de mots","suggest",true);
                option(clavier,"Prédictions sur leur propre ligne","ligne_mots",true);
                option(clavier,"Vibration des touches","vibrate",true);
                LinearLayout seule=carte(12,14);
                option(seule,"Me proposer de parler","dictee_seule",false);
                u.add(seule,u.text("Dès que tu arrives dans un texte, à la place des touches : ton message bien lisible, un bouton Parler, une touche pour effacer le dernier mot, et Entrée. Touche un mot pour le redire, le taper ou le supprimer. Pour dicter sans les petites touches. Les mots de passe et les chiffres gardent le clavier ; le petit bouton clavier rend les touches pour un instant.",13,u.muted,false),0);
                note("Les changements s’appliquent à la prochaine ouverture du clavier. Glisse sur la barre d’espace pour déplacer le curseur. Maintiens-la pour changer de clavier.");
                break;
            case APPARENCE:
                navigation("Apparence");
                apparence();
                break;
            case PRIVE:
                navigation("Confidentialité");
                texte("Voix et clavier","Le micro démarre quand tu le touches. Le son reste en mémoire pendant le traitement. Vivavoix ne conserve ni tes dictées ni historique de frappe. Deux exceptions, gardées sur ce téléphone et seulement si tu les enregistres : l’extrait « Ma voix », à effacer dans « La voix de Duo », et les vocaux traduits, supprimés à la première ouverture de leur écran après 24 h.");
                texte("Personnalisation","Les corrections et les réglages de débit restent sur ce téléphone. Tu peux les effacer dans Mes corrections ou dans le calibrage de la voix.");
                texte("Langues et réseau","Les modèles vocaux de base sont intégrés. Seuls les téléchargements de packs utilisent Internet. La détection et la traduction fonctionnent sur cet appareil.");
                texte(Reponses.TITRE,Reponses.CONFIDENTIALITE);
                texte("Composants libres","Les voix, l’écoute et la traduction sont des modèles ouverts. Leurs auteurs, leurs licences et les règles d’utilisation de la voix sont dans Licences.");
                ligne(carte(14,0),R.drawable.i_prive,"Licences","Modèles, logiciels et règles de la voix",true,
                        ()->startActivity(new android.content.Intent(this,Preferences.class).putExtra("section",LICENCES)));
                break;
            case LICENCES:
                licences(getIntent().getStringExtra("fichier"));
                break;
            default:
                navigation("Voix et ponctuation");
                rythme=ligne(carte(18,0),R.drawable.i_voix,"Calibrer ma voix","",true,()->ouvrir(Calibrage.class));
                rubrique("Pendant la dictée");
                LinearLayout panneau=carte(8,14);
                option(panneau,"Grand panneau de dictée","panneau_dictee",true);
                u.add(panneau,u.text("Le clavier laisse la place au texte en direct, à une grande onde et aux boutons Annuler, Voix et Valider. Les mots en gris peuvent encore changer.",13,u.muted,false),0);
                option(panneau,"Signaux sonores","signaux",true);
                u.add(panneau,u.text("Une note douce quand le texte est écrit, une plus grave si tu annules. Le début de la dictée est signalé par une vibration. Rien en mode silencieux.",13,u.muted,false),0);
                option(panneau,"Lire à voix haute en validant","lire_voix",true);
                u.add(panneau,u.text("La voix hors ligne de Duo relit le texte dicté, ou sa traduction dans l’autre langue. Le bouton haut-parleur du panneau l’active ou la coupe. La voix se choisit dans le vocal traduit.",13,u.muted,false),0);
                rubrique("Transcription française");
                LinearLayout voix=carte(8,14);
                option(voix,"Afficher les passages validés","direct_valide",true);
                u.add(voix,u.text("Les mots confirmés apparaissent dans le message pendant que tu parles. Désactive cette option pour attendre l’arrêt du micro.",13,u.muted,false),0);
                precis=option(voix,"Transcription précise","precis",true);
                u.add(voix,u.text("Une deuxième écoute locale vérifie les mots. Désactive-la pour utiliser uniquement le moteur léger.",13,u.muted,false),0);
                debit=option(voix,"Adapter au débit rapide","debit",true);
                u.add(voix,u.text("Applique ton profil de débit pendant la relecture. Sans calibrage, le réglage standard est utilisé.",13,u.muted,false),0);
                LinearLayout ponctuation=carte(12,14);
                option(ponctuation,"Point à l’arrêt du micro","period",true);
                u.add(ponctuation,u.text("Une pause laisse la phrase ouverte. Une virgule peut relier la suite. Dis « point final » pour terminer une phrase en cours de prise.",13,u.muted,false),0);
                note("Les mots encore incertains restent en attente. Touche Arrêter pour terminer la relecture. Le clavier n’envoie pas le message.");
        }
    }

    private Switch option(LinearLayout c,String nom,String cle,boolean initial) {
        Switch s=interrupteur(c,nom);
        s.setChecked(prefs.getBoolean(cle,initial));
        s.setOnCheckedChangeListener((v,actif)->{
            prefs.edit().putBoolean(cle,actif).apply();
            if(s==precis) actualiserDebit();
            if(s.isPressed()) s.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        });
        return s;
    }

    /** Couleur, clarté, texte de la dictée, vagues. La page se redessine à chaque choix. */
    private void apparence() {
        LinearLayout apercu=carte(18,17);
        Onde onde=new Onde(u);
        apercu.setBackground(onde);
        apercu.setPadding(u.dp(17),u.dp(30),u.dp(17),u.dp(20));
        u.add(apercu,u.text("Je t’écoute",14,u.ink,true),0);
        u.add(apercu,u.text("Ton texte s’affiche ici pendant que tu parles.",Habillage.texte(this,false),u.ink,true),8);

        rubrique("Couleur");
        LinearLayout grille=carte(8,8);
        String choisi=Habillage.theme(this);
        for(int r=0;r<2;r++) {
            LinearLayout rangee=u.stack(false);
            for(int i=r*4;i<r*4+4;i++) {
                final int rang=i;
                boolean ici=Themes.CLES[i].equals(choisi);
                LinearLayout c=u.stack(true);
                c.setGravity(android.view.Gravity.CENTER);
                c.setPadding(0,u.dp(9),0,u.dp(9));
                c.setBackground(u.press(ici?u.tint:0,16));
                android.graphics.drawable.GradientDrawable eau=new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,Themes.eau(i,u.dark));
                eau.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                if(ici) eau.setStroke(u.dp(3),u.ink);
                android.view.View rond=new android.view.View(this);
                rond.setBackground(eau);
                u.add(c,rond,u.dp(42),u.dp(42),0,0);
                TextView nom=u.text(Themes.NOMS[i],12,u.ink,ici);
                nom.setGravity(android.view.Gravity.CENTER);
                nom.setSingleLine(true);
                u.add(c,nom,Ui.ALL,Ui.AUTO,0,7);
                c.setFocusable(true);
                c.setSelected(ici);
                c.setContentDescription(Themes.NOMS[i]+(ici?", couleur choisie":""));
                c.setOnClickListener(v->choisir("theme",Themes.CLES[rang]));
                u.pression(c,.95f);
                u.add(rangee,c,0,Ui.AUTO,1,0);
            }
            u.add(grille,rangee,r==0?0:4);
        }
        rubrique("Clarté");
        LinearLayout clarte=carte(8,14);
        u.add(clarte,u.text("L’appli",15,u.ink,false),0);
        trois(clarte,"clarte",Habillage.clarte(this),"Comme Android","Claire","Sombre");
        option(clarte,"Clavier sombre","noir",true);
        rubrique("Pendant la dictée");
        LinearLayout dictee=carte(8,14);
        u.add(dictee,u.text("Taille du texte",15,u.ink,false),0);
        trois(dictee,"texte_dictee",Habillage.taille(this),"Petite","Normale","Grande");
        option(dictee,"Vagues animées","vagues",true);
        u.add(dictee,u.text("L’eau suit ta voix. Coupées, elle monte d’un coup et ne bouge plus.",13,u.muted,false),0);
        note("Ta couleur est aussi celle de ta voix dans Duo. L’autre personne en a toujours une bien différente. Le clavier change à sa prochaine ouverture.");
    }

    private void trois(LinearLayout c,String cle,int choisi,String... noms) {
        LinearLayout l=u.stack(false);
        l.setBackground(u.bg(u.creux,22));
        l.setPadding(u.dp(3),u.dp(3),u.dp(3),u.dp(3));
        for(int i=0;i<noms.length;i++) {
            final int valeur=i;
            boolean ici=i==choisi;
            TextView t=u.text(noms[i],14,ici?u.boutonTexte:u.ink,true);
            t.setGravity(android.view.Gravity.CENTER);
            t.setSingleLine(true);
            t.setBackground(u.press(ici?u.bouton:0,20));
            t.setFocusable(true);
            t.setSelected(ici);
            t.setContentDescription(noms[i]+(ici?", choisi":""));
            t.setOnClickListener(v->choisir(cle,valeur));
            u.add(l,t,0,u.dp(44),noms[i].length()>9?1.35f:1,0);
        }
        u.add(c,l,8);
    }

    private void choisir(String cle,Object valeur) {
        if(valeur instanceof String) prefs.edit().putString(cle,(String)valeur).apply();
        else prefs.edit().putInt(cle,(Integer)valeur).apply();
        recreate();
    }
    @Override protected void onSaveInstanceState(Bundle b) {super.onSaveInstanceState(b);b.putInt("defilement",scroll.getScrollY());}
    @Override protected void onRestoreInstanceState(Bundle b) {
        super.onRestoreInstanceState(b);
        scroll.post(()->scroll.scrollTo(0,b.getInt("defilement")));
    }

    private void note(String texte) {u.add(page,u.text(texte,14,u.muted,false),16);}
    static final String[][] LICENCES_COMPLETES={{"Voix Supertonic : Open RAIL-M","licences-duo/OpenRAIL-M-Supertonic-3.txt"},
            {"Apache 2.0","licences/Apache-2.0.txt"},{"GPL 3.0","licences/GPL-3.0.txt"},{"GPL 2.0","licences/GPL-2.0.txt"},
            {"MPL 2.0","licences/MPL-2.0.txt"},{"ONNX Runtime : MIT","licences/ONNX-Runtime.txt"},{"Silero : MIT","licences/Silero.txt"},
            {"Whisper : MIT","licences/whisper.txt"},{"cpuinfo : BSD","licences/BSD-2-Clause-cpuinfo.txt"},{"Lexique : CC BY-SA 4.0","licences/lexique.txt"}};

    /** Le résumé et la liste, ou le texte complet d'une licence. */
    private void licences(String fichier) {
        navigation(fichier==null?"Licences":"Texte de la licence");
        String contenu;
        try(java.io.InputStream s=getAssets().open(fichier==null?"licences-duo/Vivavoix-Android.txt":fichier)) {
            java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();
            byte[] b=new byte[8192];
            for(int n;(n=s.read(b))>0;) o.write(b,0,n);
            contenu=o.toString("UTF-8");
        } catch(java.io.IOException e) {contenu="Ce texte est introuvable dans cette version.";}
        TextView t=u.text(contenu,13,u.ink,false);
        t.setTextIsSelectable(true);
        u.add(carte(18,16),t,0);
        if(fichier!=null) return;
        rubrique("Textes complets");
        LinearLayout l=carte(9,0);
        for(int i=0;i<LICENCES_COMPLETES.length;i++) {
            final String chemin=LICENCES_COMPLETES[i][1];
            ligne(l,R.drawable.i_prive,LICENCES_COMPLETES[i][0],"",i==LICENCES_COMPLETES.length-1,
                    ()->startActivity(new android.content.Intent(this,Preferences.class).putExtra("section",LICENCES).putExtra("fichier",chemin)));
        }
    }

    private void texte(String titre,String contenu) {
        LinearLayout l=carte(14,16);
        u.add(l,u.text(titre,17,u.ink,true),0);
        u.add(l,u.text(contenu,15,u.muted,false),8);
    }

    private void actualiserDebit() {
        debit.setEnabled(precis.isChecked());
        debit.setAlpha(precis.isChecked()?1f:.5f);
    }

    @Override protected void onResume() {
        super.onResume();
        if(memoire!=null) memoire.actualiser();
        if(precis!=null) {
            precis.setChecked(prefs.getBoolean("precis",true));
            debit.setChecked(prefs.getBoolean("debit",true));
            actualiserDebit();
            Profil p=ConfigurationVoix.lire(this);
            rythme.setText(p.valide()?p.habituel+" à "+p.rapide+" mots/min • Modifier":"Six phrases à lire à ton rythme");
        }
    }
}
