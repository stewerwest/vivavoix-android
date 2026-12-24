package fr.parlance.clavier;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.app.AlertDialog;
import static fr.parlance.clavier.Ui.AUTO;

public final class Accueil extends Ecran {
    private InputMethodManager imm;
    private LinearLayout installation,essai;
    private TextView statut,repere,titre,explication,cta,langues,profil,lecture,clavier,effacer;
    private EditText demo;
    private android.widget.Switch proposer;
    private int etape;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        imm=getSystemService(InputMethodManager.class);
        LinearLayout nav=u.stack(false);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.icone);
        u.add(nav,logo,u.dp(42),u.dp(42),0,0);
        TextView nom=u.text("Vivavoix",22,u.ink,true);
        nom.setLetterSpacing(-.025f);
        nom.setPadding(u.dp(9),0,0,0);
        u.add(nav,nom,0,AUTO,1,0);
        statut=u.text("",12,u.success,true);
        statut.setPadding(u.dp(12),u.dp(7),u.dp(12),u.dp(7));
        u.add(nav,statut,AUTO,AUTO,0,0);
        u.add(page,nav,5);

        LinearLayout message=carte(17,17);
        Onde onde=new Onde(u);
        message.setBackground(onde);
        message.setPadding(u.dp(17),u.dp(30),u.dp(17),u.dp(17));
        onde.animer(message);
        repere=u.text("Voix hors ligne",13,u.ink,true);
        u.add(message,repere,0);
        LinearLayout haut=u.stack(false);
        titre=u.text("",25,u.ink,true);
        titre.setLetterSpacing(-.018f);
        u.add(haut,titre,0,AUTO,1,0);
        effacer=u.text("Effacer",13,u.ink,true);
        effacer.setGravity(Gravity.CENTER);
        effacer.setOnClickListener(v->demo.setText(""));
        effacer.setBackground(u.press(u.creux,20));
        u.add(haut,effacer,u.dp(72),u.dp(38),0,0);
        u.add(message,haut,6);
        explication=u.text("",14,u.ink,false);
        u.add(message,explication,5);

        installation=u.stack(true);
        cta=u.button("",u.bouton,u.boutonTexte,v->activer());
        u.add(installation,cta,15);
        u.add(message,installation,0);
        essai=u.stack(false);
        essai.setBackground(u.bg(u.paper,15));
        ImageView micro=icone(R.drawable.i_parole,u.accent);
        micro.setPadding(u.dp(13),0,u.dp(9),0);
        micro.setContentDescription("Ouvrir le clavier");
        micro.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        u.add(essai,micro,u.dp(45),u.dp(48),0,0);
        demo=new EditText(this);
        demo.setTextColor(u.ink);
        demo.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
        demo.setHintTextColor(u.muted);
        demo.setHint("Essayer le clavier ici");
        demo.setTextSize(16);
        demo.setSaveEnabled(false);
        demo.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        demo.setMinHeight(u.dp(52));
        demo.setMaxLines(5);
        demo.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        demo.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        demo.setBackground(null);
        demo.setPadding(0,u.dp(11),u.dp(12),u.dp(11));
        micro.setOnClickListener(v->{demo.requestFocus();imm.showSoftInput(demo,InputMethodManager.SHOW_IMPLICIT);});
        demo.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                effacer.setVisibility(s.length()==0?View.GONE:View.VISIBLE);
            }
            public void afterTextChanged(android.text.Editable editable) {}
        });
        u.add(essai,demo,0,AUTO,1,0);
        u.add(message,essai,14);

        LinearLayout propose=carte(9,14);
        proposer=interrupteur(propose,"Me proposer de parler");
        u.add(propose,u.text("Dès que tu arrives dans un texte, un grand bouton Parler s’ouvre à la place des touches. Un bouton rend les touches quand tu veux.",13,u.muted,false),0);
        proposer.setOnCheckedChangeListener((v,oui)->{
            getSharedPreferences("options",MODE_PRIVATE).edit().putBoolean("dictee_seule",oui).apply();
            if(clavier!=null) rafraichir();
        });

        rubrique("Interprète hors ligne");
        LinearLayout duo=carte(9,0);
        ligne(duo,R.drawable.i_duo,"Conversation à deux","Je parle français, Duo le dit dans l’autre langue",false,()->ouvrir(Duo.class));
        ligne(duo,R.drawable.i_vocal,"Vocal traduit","Enregistrer, traduire, envoyer comme un vocal",true,()->ouvrir(Vocal.class));

        // La voix qui parle, en un endroit évident : un essai immédiat et où l'entendre.
        rubrique("La voix qui parle");
        LinearLayout voixCarte=carte(9,0);
        essaiVoix=ligne(voixCarte,R.drawable.haut_parleur,"Écouter la voix",ESSAI_VOIX,false,this::testerVoix);
        voixDuo=ligne(voixCarte,R.drawable.i_voix,"La voix de Duo","",false,()->ouvrir(VoixDuo.class));
        ligne(voixCarte,R.drawable.i_bulle,"Où l’entendre","Clavier, dictée, Duo et vocal traduit",true,this::ouLEntendre);

        LinearLayout colonnes=u.stack(!large);
        colonnes.setGravity(Gravity.TOP);
        LinearLayout gauche=u.stack(true),droite=u.stack(true);
        if(large) {
            u.add(colonnes,gauche,0,AUTO,1,0);
            u.add(colonnes,new View(this),u.dp(18),1,0,0);
            u.add(colonnes,droite,0,AUTO,1,0);
        } else {
            u.add(colonnes,gauche,0);
            u.add(colonnes,droite,0);
        }
        u.add(page,colonnes,0);
        rubrique(gauche,"Mon clavier");
        LinearLayout groupe=carte(gauche,9,0);
        profil=ligne(groupe,R.drawable.i_voix,"Voix et ponctuation","",false,()->options(Preferences.VOIX));
        ligne(groupe,R.drawable.i_corriger,"Mes corrections","Mots appris et mémorisation",true,()->options(Preferences.MOTS));
        clavier=ligne(groupe,R.drawable.i_touches,"Clavier AZERTY","",false,()->options(Preferences.TOUCHES));
        apparence=ligne(groupe,R.drawable.reglages,"Apparence","",false,()->options(Preferences.APPARENCE));
        rubrique(droite,"Langues et traduction");
        groupe=carte(droite,9,0);
        langues=ligne(groupe,R.drawable.i_monde,"Gérer les langues","",false,()->ouvrir(GestionLangues.class));
        ligne(groupe,R.drawable.i_trad,"Traduire un texte","Coller, traduire et copier",false,()->ouvrir(Traduire.class));
        lecture=ligne(groupe,R.drawable.i_bulle,Reponses.TITRE,"",true,()->ouvrir(Reponses.class));
        TextView securite=u.button("Confidentialité et données",0,u.muted,v->options(Preferences.PRIVE));
        u.pictogramme(securite,R.drawable.i_prive,u.muted);
        LinearLayout lien=u.stack(false);
        lien.setGravity(Gravity.CENTER);
        u.add(lien,securite,AUTO,AUTO,0,0);
        u.add(page,lien,9);
        TextView pied=u.text(getString(R.string.version_affichee)+"   ·   Voix hors ligne",12,u.muted,true);
        pied.setGravity(Gravity.CENTER);
        u.add(page,pied,2);
        // Attribution demandée par les licences des modèles embarqués.
        TextView credits=u.text("Modèles hors ligne : NVIDIA Canary-180M-flash et Parakeet-TDT-0.6B v3 (CC-BY-4.0), "
                +"Kyutai Pocket TTS (CC-BY-4.0), Supertone Supertonic 3 (OpenRAIL-M), OpenAI Whisper tiny (MIT), "
                +"Silero VAD (MIT), moteur sherpa-onnx (Apache-2.0), traduction Bergamot (MPL-2.0).",10,u.muted,false);
        credits.setGravity(Gravity.CENTER);
        u.add(page,credits,4);
    }

    private static final String ESSAI_VOIX="Touche pour l’entendre sur ce téléphone";
    private TextView essaiVoix,voixDuo,apparence;
    private LectureVoix voix;
    private boolean enLecture;

    /** Essai de la voix hors ligne, avec la raison exacte si elle ne parle pas. */
    private void testerVoix() {
        if(voix==null) voix=new LectureVoix(this);
        if(enLecture) {
            voix.couper();
            enLecture=false;
            essaiVoix.setText(ESSAI_VOIX);
            return;
        }
        enLecture=true;
        essaiVoix.setText("Préparation de la voix… quelques secondes la première fois");
        if(voix.volumeNul()) Toast.makeText(this,"Volume multimédia à zéro : monte le son avec les touches de volume.",Toast.LENGTH_LONG).show();
        voix.lire("Bonjour, ici Vivavoix. Dans le clavier, touche le haut-parleur pour écouter ton message.","fr",
                ()->essaiVoix.setText("Lecture en cours · touche pour arrêter"),
                probleme->{
                    enLecture=false;
                    essaiVoix.setText(probleme==null ? "La voix fonctionne. Touche pour réécouter." : probleme);
                });
    }

    private void ouLEntendre() {
        new AlertDialog.Builder(this).setTitle("Où entendre la voix")
                .setMessage("• Clavier : le bouton haut-parleur 🔊 de la barre lit ton message, ou le texte sélectionné. "
                        +"Touche « Arrêter » pour la couper.\n\n"
                        +"• Dictée : quand tu touches « Terminé » dans le grand panneau, le texte est relu. "
                        +"Le 🔊 du panneau coupe ou remet cette relecture.\n\n"
                        +"• Duo : chaque traduction est dite à voix haute, avec une voix pour chaque personne.\n\n"
                        +"• Vocal traduit : la voix traduite est enregistrée pour l’envoyer comme un vocal.\n\n"
                        +"Le son suit le volume multimédia. En mode silencieux, la dictée n’est pas relue toute seule, "
                        +"mais le bouton 🔊 marche toujours.")
                .setPositiveButton("Écouter la voix",(d,w)->{ if(!enLecture) testerVoix(); })
                .setNegativeButton("Fermer",null).show();
    }

    @Override protected void onPause() {
        super.onPause();
        if(voix!=null && enLecture) {
            voix.couper();
            enLecture=false;
            essaiVoix.setText(ESSAI_VOIX);
        }
    }

    @Override protected void onDestroy() {
        if(voix!=null) voix.detruire();
        super.onDestroy();
    }

    private void options(int section) {
        startActivity(new Intent(this,Preferences.class).putExtra("section",section));
    }

    @Override protected void onResume() {super.onResume();rafraichir();}
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(focus && cta!=null) rafraichir();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] resultat) {
        super.onRequestPermissionsResult(code,p,resultat);
        rafraichir();
    }

    private void rafraichir() {
        boolean actif=false;
        for(InputMethodInfo i:imm.getEnabledInputMethodList())
            if(getPackageName().equals(i.getPackageName())) actif=true;
        String id=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean choisi=id!=null && new ComponentName(this,Clavier.class).equals(ComponentName.unflattenFromString(id));
        boolean audio=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        afficherEtat(!audio?0:!actif?1:!choisi?2:3);
    }

    void afficherEtat(int nouvelleEtape) {
        etape=nouvelleEtape;
        boolean pret=etape==3;
        repere.setText(pret?"Voix hors ligne":"Premiers pas");
        statut.setText(pret?"Clavier actif":"Étape "+(etape+1)+" sur 3");
        statut.setTextColor(pret?u.success:u.accent);
        statut.setBackground(u.bg(pret?(u.dark?0xff17362a:0xffdcefe4):u.tint,18));
        installation.setVisibility(pret?View.GONE:View.VISIBLE);
        essai.setVisibility(pret?View.VISIBLE:View.GONE);
        effacer.setVisibility(pret && demo.length()>0?View.VISIBLE:View.GONE);
        if(pret) {
            titre.setText("Parle pour écrire");
            explication.setText(getSharedPreferences("options",MODE_PRIVATE).getBoolean("dictee_seule",false)
                    ? "Arrive dans un texte, touche « Parler », parle, puis touche « Terminé »."
                    : "Touche « Transcrire », parle, puis touche « Terminé ». Le haut-parleur 🔊 du clavier lit ton message.");
        } else {
            titre.setText(new String[]{"Autorise le micro","Active le clavier","Choisis Vivavoix"}[etape]);
            explication.setText(new String[]{"Parle dans tes messages, mails et notes. Le micro démarre à ta demande.",
                    "Active Vivavoix dans la liste des claviers Android, puis reviens ici.",
                    "Sélectionne Vivavoix • Français dans la liste des claviers."}[etape]);
            u.pictogramme(cta,etape==0?R.drawable.i_parole:R.drawable.i_touches,u.boutonTexte);
            cta.setText(new String[]{"Autoriser le micro","Ouvrir les réglages Android","Choisir le clavier"}[etape]);
        }
        String de=Langues.parole(this),vers=Langues.sortie(this);
        langues.setText(de.equals(vers)?Langues.nom(de)+"  ·  Packs hors ligne":Langues.nom(de)+"  →  "+Langues.nom(vers));
        profil.setText(ConfigurationVoix.lire(this).valide()?"Profil personnalisé et débit rapide":"Débit, pauses et calibrage");
        voixDuo.setText(VoixDuo.resume(this));
        Reponses.decrire(this,lecture,u);
        android.content.SharedPreferences options=getSharedPreferences("options",MODE_PRIVATE);
        boolean propose=options.getBoolean("dictee_seule",false);
        clavier.setText(propose?"Bouton Parler à la place des touches":"Taille, chiffres, vibrations");
        if(proposer.isChecked()!=propose) proposer.setChecked(propose);
        apparence.setText(Themes.NOMS[Themes.rang(Habillage.theme(this))]+"  ·  "
                +new String[]{"Clarté du téléphone","Claire","Sombre"}[Habillage.clarte(this)]);
    }

    private void activer() {
        try {
            if(etape==0) {
                android.content.SharedPreferences prefs=getSharedPreferences("options",MODE_PRIVATE);
                if(!prefs.getBoolean("asked",false) || shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                    prefs.edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},8);
                } else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            } else if(etape==1) startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            else if(etape==2) imm.showInputMethodPicker();
        } catch(RuntimeException ignored) {
            Toast.makeText(this,"Ouvre les paramètres Android, puis la liste des claviers.",Toast.LENGTH_LONG).show();
        }
    }
}
