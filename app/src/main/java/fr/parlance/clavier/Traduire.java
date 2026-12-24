package fr.parlance.clavier;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.textclassifier.TextClassifier;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static fr.parlance.clavier.Ui.AUTO;

/** Lecture locale d'un texte partagé ou sélectionné. Ne remplace jamais le texte de l'appelant. */
public final class Traduire extends Ecran {
    private static final int LISTE=Pont.LISTE, TRADUIRE=Pont.TRADUIRE, MAX=4000;
    private static final String LONG="Le texte dépasse 4 000 caractères. Sélectionne un extrait plus court.";
    private String source="en", cible="fr";
    private List<String> langues=Collections.emptyList(), installees=Collections.emptyList();
    private LinearLayout resultat;
    private EditText original;
    private TextView de, vers, taille, etat, bouton, traduction, titre;
    private int revision, inventaire;
    private boolean attente, automatique, verification, actualiser=true;
    private String erreurListe, erreurTexte;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setResult(RESULT_CANCELED);
        scroll.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if(Build.VERSION.SDK_INT>=30)
            scroll.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        navigation("Traduire un texte");
        TextView gestion=u.button("Gérer les langues",0,u.accent,v->{
            actualiser=true;
            startActivity(new Intent(this,GestionLangues.class));
        });
        u.add(page,gestion,AUTO,AUTO,0,6);

        LinearLayout choix=u.stack(false);
        de=u.button("",u.tint,u.accent,v->choisir(true));
        vers=u.button("",u.tint,u.accent,v->choisir(false));
        u.add(choix,de,0,AUTO,1,0);
        TextView inverse=u.button("⇄",0,u.accent,v->changer(cible,source));
        inverse.setTextSize(24);
        inverse.setContentDescription("Inverser les langues");
        u.add(choix,inverse,u.dp(54),AUTO,0,0);
        u.add(choix,vers,0,AUTO,1,0);
        u.add(page,choix,18);

        LinearLayout actions=u.stack(false);
        taille=u.text("",13,u.muted,false);
        u.add(actions,taille,0,AUTO,1,0);
        u.add(actions,u.button("Effacer",0,u.accent,v->original.setText("")),AUTO,AUTO,0,0);
        u.add(actions,u.button("Coller",0,u.accent,v->coller()),AUTO,AUTO,0,0);
        u.add(page,actions,6);
        original=champTexte();
        original.setSaveEnabled(false);
        original.setTextClassifier(TextClassifier.NO_OP);
        original.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        original.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        original.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX)});
        original.setHint("Colle ou écris le texte à traduire.");
        original.setTextColor(u.ink);
        original.setHintTextColor(u.muted);
        original.setTextSize(17);
        original.setGravity(Gravity.START|Gravity.TOP);
        original.setMinLines(3);
        original.setMaxLines(7);
        original.setBackground(u.bg(u.paper,18));
        int pad=u.dp(16);
        original.setPadding(pad,pad,pad,pad);
        u.add(page,original,0);
        bouton=u.button("Traduire",u.bouton,u.boutonTexte,v->{
            if(erreurListe!=null) {
                automatique=original.length()>0;
                languesLocales();
            } else traduire();
        });
        u.pictogramme(bouton,R.drawable.i_trad,u.boutonTexte);
        u.add(page,bouton,12);
        etat=u.text("",14,u.muted,false);
        etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(page,etat,10);
        resultat=u.stack(true);
        resultat.setBackground(u.bg(u.paper,18));
        resultat.setPadding(pad,pad,pad,pad);
        titre=u.text("",14,u.accent,true);
        u.add(resultat,titre,0);
        traduction=u.text("",19,u.ink,false);
        traduction.setSaveEnabled(false);
        traduction.setLineSpacing(u.dp(3),1f);
        u.add(resultat,traduction,8);
        u.add(resultat,u.button("Copier la traduction",u.tint,u.accent,v->copier()),12);
        u.add(page,resultat,8);
        original.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) { modifier(); }
        });
        recevoir(saved==null ? getIntent() : null);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        recevoir(intent);
    }

    private void recevoir(Intent i) {
        setIntent(new Intent(this,Traduire.class));
        source="en";cible="fr";
        original.setText("");
        if(i==null) return;
        try {
            String action=i.getAction();
            if(i.getData()!=null || i.hasExtra(Intent.EXTRA_STREAM)) {
                erreurTexte="Seul le texte brut peut être traduit.";
            } else if(Intent.ACTION_PROCESS_TEXT.equals(action) && "text/plain".equals(i.getType())) {
                remplir(i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT),true);
            } else if((Intent.ACTION_SEND.equals(action) && "text/plain".equals(i.getType())) ||
                    action==null) {
                remplir(i.getCharSequenceExtra(Intent.EXTRA_TEXT),true);
            }
        } catch(RuntimeException invalide) {
            erreurTexte="Le texte partagé est illisible. Tu peux le coller ici.";
        }
        afficher();
    }

    private void remplir(CharSequence valeur,boolean recu) {
        // Ne pas importer les styles, liens actifs ni objets de l’application source.
        if(valeur==null || valeur.length()==0) {
            if(!recu) erreurTexte="Aucun texte à coller.";
        } else if(valeur.length()>MAX) {
            erreurTexte=LONG;
        } else {
            original.setText(valeur.toString());
            automatique=recu && !original.getText().toString().trim().isEmpty();
        }
    }

    // Le thème est celui du framework Android. Intercepter aussi le collage par
    // appui long afin de ne jamais résoudre d’URI ni tronquer un long message.
    @android.annotation.SuppressLint("AppCompatCustomView")
    private EditText champTexte() {
        return new EditText(this) {
            @Override public boolean onTextContextMenuItem(int id) {
                if(id==android.R.id.paste || id==android.R.id.pasteAsPlainText) {
                    coller();
                    return true;
                }
                return super.onTextContextMenuItem(id);
            }
        };
    }

    private void coller() {
        try {
            ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
            // getText ne résout pas les URI du presse-papier.
            remplir(clip!=null && clip.getItemCount()>0 ? clip.getItemAt(0).getText() : null,false);
        } catch(RuntimeException e) { erreurTexte="Impossible de coller le texte."; }
        afficher();
    }

    private void copier() {
        if(traduction.length()==0 || resultat.getVisibility()!=View.VISIBLE) return;
        ClipData clip=ClipData.newPlainText("Traduction",traduction.getText().toString());
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean(Build.VERSION.SDK_INT>=33 ? ClipDescription.EXTRA_IS_SENSITIVE : "android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(extras);
        try {
            getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            etat.setText("Traduction copiée.");
        } catch(RuntimeException e) { etat.setText("Impossible de copier la traduction."); }
    }

    @Override protected void onResume() {
        super.onResume();
        if(actualiser) {
            actualiser=false;
            languesLocales();
        }
    }

    private void languesLocales() {
        int demande=++inventaire;
        verification=true;erreurListe=null;
        afficher();
        Pont.appeler(this,LISTE,"","","",data->runOnUiThread(()->{
            if(isDestroyed() || isFinishing() || demande!=inventaire) return;
            verification=false;
            ArrayList<String> tous=data.getStringArrayList("supported");
            ArrayList<String> presents=data.getStringArrayList("installed");
            erreurListe=data.getString("error");
            if(erreurListe==null && (tous==null || tous.isEmpty() || presents==null))
                erreurListe="Impossible de vérifier les langues. Ouvre « Gérer les langues ».";
            if(erreurListe==null) {
                langues=tous;installees=presents;
                Langues.actualiser(this,presents);
            }
            afficher();
        }));
    }

    private void choisir(boolean depart) {
        Langues.choisir(this,depart?"Langue du texte":"Langue de traduction",langues,
                depart?source:cible,code->{
                    if(code.equals(depart?cible:source)) changer(cible,source);
                    else changer(depart?code:source,depart?cible:code);
                });
    }

    private void changer(String s,String c) {
        if(source.equals(s) && cible.equals(c)) return;
        source=s;cible=c;
        modifier();
    }

    private void modifier() {
        revision++;
        attente=false;automatique=false;erreurTexte=null;
        traduction.setText("");
        resultat.setVisibility(View.GONE);
        afficher();
    }

    private String manquant() {
        if(!langues.contains(source) || !langues.contains(cible))
            return "Choisis deux langues prises en charge pour la traduction.";
        boolean a=!installees.contains(source), b=!installees.contains(cible);
        if(!a && !b) return null;
        String noms=(a?Langues.nom(source):"")+(a&&b?" et ":"")+(b?Langues.nom(cible):"");
        return "Installe « "+noms+" » dans « Gérer les langues » pour traduire hors ligne.";
    }

    private static void activer(TextView v,boolean actif) {
        v.setEnabled(actif);v.setAlpha(actif?1f:.55f);
    }

    private void afficher() {
        de.setText(Langues.nom(source));
        vers.setText(Langues.nom(cible));
        de.setContentDescription("Langue du texte, "+de.getText());
        vers.setContentDescription("Langue de traduction, "+vers.getText());
        activer(de,!langues.isEmpty());activer(vers,!langues.isEmpty());
        taille.setText(original.length()+" / 4 000");
        String probleme=erreurListe!=null ? erreurListe : manquant();
        boolean pret=!actualiser && !verification && !attente;
        boolean possible=pret && probleme==null && !original.getText().toString().trim().isEmpty();
        if(automatique && possible) { traduire();return; }
        activer(bouton,possible || (pret && erreurListe!=null));
        bouton.setText(erreurListe!=null?"Réessayer":attente?"Traduction en cours…":"Traduire");
        String info=erreurTexte!=null ? erreurTexte : (verification || actualiser) ?
                "Vérification des langues…" : probleme;
        etat.setText(info==null?"":info);
    }

    private void traduire() {
        String texte=original.getText().toString();
        if(attente || verification || texte.trim().isEmpty() || texte.length()>MAX || manquant()!=null) return;
        int demande=++revision;
        automatique=false;attente=true;erreurTexte=null;
        resultat.setVisibility(View.GONE);traduction.setText("");
        afficher();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(original.getWindowToken(),0);
        Pont.appeler(this,TRADUIRE,source,cible,texte,data->runOnUiThread(()->{
            if(isDestroyed() || isFinishing() || demande!=revision) return;
            attente=false;
            erreurTexte=data.getString("error");
            String valeur=data.getString("text");
            if(erreurTexte==null && (valeur==null || valeur.trim().isEmpty()))
                erreurTexte="La traduction n’a donné aucun résultat.";
            if(erreurTexte==null) {
                titre.setText(Langues.nom(cible));
                traduction.setText(valeur);
                resultat.setVisibility(View.VISIBLE);
                resultat.post(()->{
                    if(demande==revision && !isDestroyed() && !isFinishing())
                        resultat.requestRectangleOnScreen(new android.graphics.Rect(0,0,
                                resultat.getWidth(),Math.min(resultat.getHeight(),u.dp(240))),false);
                });
            }
            afficher();
        }));
    }
}
