package fr.parlance.clavier;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/** La carte affiche le mode et le nombre de règles. Les mots restent dans les dialogues privés. */
final class ReglagesMemoire {
    private static final String[] MODES = {
        "Désactivée", "Sur confirmation avec « Mémoriser »",
        "Après deux corrections identiques", "Dès la première correction"
    };
    private final Ui u;
    private final Memoire memoire;
    private final TextView mode, explication, voir;

    ReglagesMemoire(Ui ui, LinearLayout carte) {
        u=ui;
        memoire=new Memoire(u.ctx);
        u.add(carte,u.text("Mémoire des corrections",16,u.ink,true),6);
        LinearLayout choix=u.stack(false);
        choix.setBackground(u.press(0,12));
        choix.setMinimumHeight(u.dp(48));
        choix.setFocusable(true);
        choix.setOnClickListener(v -> choisirMode());
        mode=u.text("",15,u.ink,false);
        u.add(choix,mode,0,AUTO,1,0);
        TextView changer=u.text("Changer",14,u.accent,true);
        changer.setPadding(u.dp(10),0,0,0);
        choix.addView(changer);
        u.add(carte,choix,2);
        explication=u.text("",13,u.muted,false);
        u.add(carte,explication,2);
        LinearLayout actions=u.stack(false);
        voir=u.button("",u.tint,u.accent,v -> afficherRegles());
        u.add(actions,voir,0,AUTO,1.6f,0);
        u.add(actions,u.button("Ajouter",0,u.accent,v -> ajouter()),0,AUTO,1,0);
        u.add(carte,actions,12);
        actualiser();
    }

    void actualiser() {
        int choix=memoire.mode();
        mode.setText(MODES[choix]);
        switch(choix) {
            case Memoire.OFF:
                explication.setText("Vivavoix n’apprend plus et n’applique aucune règle. Tu peux toujours gérer les règles enregistrées.");
                break;
            case Memoire.CONFIRMER:
                explication.setText("Après avoir corrigé un mot, touche « Mémoriser » pour appliquer ce changement aux prochaines transcriptions.");
                break;
            case Memoire.DEUX:
                explication.setText("La première correction reste en attente. Répète-la une fois pour l’appliquer aux prochaines transcriptions.");
                break;
            case Memoire.UNE:
                explication.setText("Chaque correction d’un mot est retenue pour tes prochaines transcriptions, sauf les petits mots courants (« en », « les »…). Touche « Annuler » sur le clavier pour revenir sur cet ajout.");
                break;
        }
        voir.setText("Voir les règles ("+memoire.liste().size()+")");
    }

    private AlertDialog.Builder dialogue(String titre) {
        return new AlertDialog.Builder(u.ctx,R.style.Dialogue).setTitle(titre);
    }

    private AlertDialog ouvrir(AlertDialog.Builder constructeur) {
        AlertDialog d=constructeur.create();
        // Évite les captures des règles dans l’aperçu des tâches récentes.
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
        return d;
    }

    private ScrollView defilement(View contenu) {
        ScrollView s=new ScrollView(u.ctx);
        s.setPadding(u.dp(20),u.dp(12),u.dp(20),u.dp(4));
        s.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        s.addView(contenu,ALL,AUTO);
        return s;
    }

    private void choisirMode() {
        RadioGroup groupe=new RadioGroup(u.ctx);
        groupe.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<MODES.length;i++) {
            RadioButton option=new RadioButton(groupe.getContext());
            option.setId(View.generateViewId());
            option.setText(MODES[i]);
            option.setTextColor(u.ink);
            option.setTextSize(15);
            option.setMinHeight(u.dp(52));
            option.setPadding(u.dp(8),u.dp(6),0,u.dp(6));
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(u.accent));
            groupe.addView(option,ALL,AUTO);
            if(i==memoire.mode()) groupe.check(option.getId());
        }
        ouvrir(dialogue("Mémoire des corrections").setView(defilement(groupe))
                .setNegativeButton("Annuler",null)
                .setPositiveButton("Valider",(d,n) -> {
                    int i=groupe.indexOfChild(groupe.findViewById(groupe.getCheckedRadioButtonId()));
                    if(i>=0) memoire.mode(i);
                    actualiser();
                }));
    }

    private void afficherRegles() {
        List<Memoire.Paire> regles=memoire.liste();
        if(regles.isEmpty()) {
            ouvrir(dialogue("Mes règles").setMessage("Aucune correction enregistrée.")
                    .setPositiveButton("Fermer",null).setNeutralButton("Ajouter",(d,n) -> ajouter()));
            return;
        }
        boolean suspendue=memoire.mode()==Memoire.OFF;
        ArrayAdapter<Memoire.Paire> liste=new ArrayAdapter<Memoire.Paire>(
                u.ctx,android.R.layout.simple_list_item_1,regles) {
            @Override public View getView(int index,View vue,ViewGroup parent) {
                Memoire.Paire paire=getItem(index);
                LinearLayout ligne=u.stack(false);
                ligne.setPadding(u.dp(20),u.dp(6),u.dp(10),u.dp(6));
                LinearLayout mots=u.stack(true);
                u.add(mots,u.text(paire.source+" → "+paire.cible,16,u.ink,true),0);
                String statut=!paire.active ? "En attente" : suspendue ? "Active · suspendue" : "Active";
                u.add(mots,u.text(statut,13,paire.active && !suspendue ? u.success : u.muted,false),4);
                u.add(ligne,mots,0,AUTO,1,0);
                TextView oublier=u.button("Oublier",0,u.live,v -> {
                    memoire.oublier(paire.source);
                    remove(paire);
                    actualiser();
                });
                oublier.setContentDescription("Oublier la correction de "+paire.source+" en "+paire.cible);
                u.add(ligne,oublier,AUTO,AUTO,0,0);
                return ligne;
            }
        };
        AlertDialog d=ouvrir(dialogue("Mes règles").setAdapter(liste,null)
                .setNeutralButton("Tout effacer",null).setPositiveButton("Fermer",null));
        liste.registerDataSetObserver(new android.database.DataSetObserver() {
            @Override public void onChanged() { if(liste.isEmpty()) d.dismiss(); }
        });
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(u.live);
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            if(memoire.liste().isEmpty()) { d.dismiss(); return; }
            ouvrir(dialogue("Effacer toutes les règles ?")
                    .setMessage("Les corrections actives et celles en attente seront définitivement supprimées.")
                    .setNegativeButton("Annuler",null)
                    .setPositiveButton("Tout effacer",(confirmation,n) -> {
                        memoire.effacer();
                        d.dismiss();
                        actualiser();
                    }));
        });
    }

    private EditText champ(LinearLayout parent,String libelle,int action) {
        EditText mot=new EditText(u.ctx);
        mot.setId(View.generateViewId());
        mot.setSingleLine(true);
        mot.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        mot.setSaveEnabled(false);
        mot.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        mot.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | action);
        mot.setTextColor(u.ink);
        mot.setTextSize(17);
        mot.setBackground(u.bg(u.surface,12));
        int p=u.dp(12);
        mot.setPadding(p,p,p,p);
        TextView nom=u.text(libelle,14,u.ink,true);
        nom.setLabelFor(mot.getId());
        u.add(parent,nom,14);
        u.add(parent,mot,6);
        return mot;
    }

    private void ajouter() {
        LinearLayout formulaire=u.stack(true);
        u.add(formulaire,u.text("Un mot, ou quelques mots qui se suivent (quatre au plus). Par exemple « vive voix » remplacé par « Vivavoix ».",14,u.muted,false),0);
        EditText source=champ(formulaire,"Ce que Vivavoix écrit",EditorInfo.IME_ACTION_NEXT);
        EditText cible=champ(formulaire,"Remplacer par",EditorInfo.IME_ACTION_DONE);
        if(memoire.mode()==Memoire.OFF)
            u.add(formulaire,u.text("Réactive la mémoire pour appliquer cette règle aux prochaines transcriptions.",13,u.muted,false),12);
        AlertDialog d=ouvrir(dialogue("Ajouter une règle").setView(defilement(formulaire))
                .setNegativeButton("Annuler",null).setPositiveButton("Ajouter",null));
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String a=source.getText().toString().trim(), b=cible.getText().toString().trim();
            if(!Corrections.expression(a)) { erreur(source,"Entre un mot, ou quatre au plus, sans chiffre."); return; }
            if(!Corrections.expression(b)) { erreur(cible,"Entre un mot, ou quatre au plus, sans chiffre."); return; }
            String cle=Corrections.key(a);
            if(a.equals(b)) { erreur(cible,"Choisis un mot différent."); return; }
            for(Memoire.Paire connue:memoire.liste()) {
                if(!cle.equals(Corrections.key(connue.source))) continue;
                if(connue.cible.equals(b)) {
                    if(connue.active) { erreur(cible,"Cette règle existe déjà."); return; }
                    break;
                }
                ouvrir(dialogue("Remplacer la correction ?")
                        .setMessage("Pour « "+a+" », la règle actuelle propose « "+connue.cible+" ». Utiliser « "+b+" » à la place ?")
                        .setNegativeButton("Annuler",null)
                        .setPositiveButton("Remplacer",(confirmation,n) -> enregistrer(d,a,b,cible)));
                return;
            }
            enregistrer(d,a,b,cible);
        });
    }

    private void erreur(EditText champ,String message) {
        champ.requestFocus();
        champ.setError(message);
    }

    private void enregistrer(AlertDialog d,String source,String cible,EditText champ) {
        if(!memoire.retenir(source,cible)) {
            erreur(champ,"Impossible d’enregistrer cette correction. Vérifie les deux textes.");
            return;
        }
        d.dismiss();
        actualiser();
        Toast.makeText(u.ctx,"Règle enregistrée.",Toast.LENGTH_SHORT).show();
    }
}
