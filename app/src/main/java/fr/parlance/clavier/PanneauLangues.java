package fr.parlance.clavier;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/** Sélection locale dans l’espace des touches. Aucun changement de champ de saisie. */
final class PanneauLangues extends LinearLayout {
    private final Ui u;
    private final Clavier ime;
    private final Runnable fermer,appliquer;
    private final TextView parler,ecrire;
    private final ListView liste;
    private final String source,sortie;
    private final List<String> destinations;
    private final Map<String,String> noms=new HashMap<>();
    private boolean parole;

    PanneauLangues(Ui ui,Clavier clavier,boolean entree,Runnable fermer,Runnable appliquer) {
        super(clavier);
        this.ime=clavier;
        u=ui;
        this.fermer=fermer;
        this.appliquer=appliquer;
        setOrientation(VERTICAL);
        setBackgroundColor(u.surface);
        setPadding(u.dp(12),0,u.dp(12),u.dp(4));
        source=ime.source();
        sortie=ime.sortie();
        destinations=Langues.sorties(ime,source);
        LinearLayout haut=u.stack(false);
        TextView titre=u.text("Langues",18,u.ink,true);
        titre.setPadding(u.dp(6),0,0,0);
        u.add(haut,titre,0,AUTO,1,0);
        TextView packs=u.text("Gérer les packs",14,u.accent,true);
        packs.setBackground(u.press(0,16));
        packs.setGravity(Gravity.CENTER);
        packs.setPadding(u.dp(10),0,u.dp(10),0);
        packs.setFocusable(true);
        packs.setOnClickListener(v->{fermer.run();ime.langues();});
        u.add(haut,packs,AUTO,ALL,0,0);
        ImageView quitter=new ImageView(ime);
        quitter.setContentDescription("Fermer les langues");
        quitter.setImageResource(R.drawable.fermer);
        quitter.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        quitter.setColorFilter(u.ink);
        quitter.setFocusable(true);
        quitter.setBackground(u.press(0,22));
        quitter.setOnClickListener(v->fermer.run());
        u.add(haut,quitter,u.dp(46),ALL,0,0);
        u.add(this,haut,ALL,u.dp(46),0,0);

        LinearLayout onglets=u.stack(false);
        onglets.setPadding(u.dp(3),u.dp(3),u.dp(3),u.dp(3));
        onglets.setBackground(u.bg(u.paper,18));
        parler=onglet(onglets,"Je parle",Langues.nom(source),true);
        ecrire=onglet(onglets,"J’écris",Langues.nom(sortie),false);
        u.add(this,onglets,ALL,u.dp(54),0,0);
        liste=new ListView(ime);
        liste.setDivider(null);
        liste.setCacheColorHint(0);
        liste.setBackground(u.bg(u.paper,17));
        liste.setPadding(u.dp(5),u.dp(2),u.dp(5),u.dp(2));
        liste.setClipToPadding(true);
        liste.setSelector(u.press(0,12));
        liste.setDrawSelectorOnTop(true);
        liste.setOnItemClickListener((parent,v,index,id)->choisir((String)parent.getItemAtPosition(index)));
        u.add(this,liste,ALL,0,1,7);
        afficher(entree);
    }

    private TextView onglet(LinearLayout ligne,String titre,String nom,boolean entree) {
        TextView t=u.text(titre+"\n"+nom,14,u.ink,true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_DIP);
        t.setFocusable(true);
        t.setOnClickListener(v->{if(parole!=entree) afficher(entree);});
        u.add(ligne,t,0,ALL,1,0);
        return t;
    }

    private void style(TextView bouton,boolean choisi) {
        bouton.setSelected(choisi);
        bouton.setBackground(u.press(choisi?u.tint:0,15));
        bouton.setTextColor(choisi?u.accent:u.muted);
    }

    private void afficher(boolean entree) {
        parole=entree;
        style(parler,entree);
        style(ecrire,!entree);
        String actuel=entree?source:sortie;
        List<String> codes=new ArrayList<>(entree?Langues.voix(ime):destinations);
        for(String code:codes) noms.computeIfAbsent(code,Langues::nom);
        Collator tri=Collator.getInstance(Locale.FRENCH);
        codes.sort((a,b)->tri.compare(noms.get(a),noms.get(b)));
        codes.remove(actuel);
        codes.add(0,actuel);
        if(!entree) {
            codes.remove(source);
            codes.add(0,source);
        }
        liste.setAdapter(new ArrayAdapter<String>(ime,android.R.layout.simple_list_item_1,codes){
            @Override public View getView(int i,View ancien,android.view.ViewGroup parent) {
                TextView t=ancien instanceof TextView ? (TextView)ancien : u.text("",15,u.ink,false);
                String code=getItem(i);
                boolean choisi=actuel.equals(code);
                String nom=noms.get(code);
                String legende=!entree && source.equals(code)?"Sans traduction · "+nom:nom;
                t.setText((choisi?"✓   ":"")+legende);
                t.setContentDescription(legende+(choisi?", sélectionné":""));
                t.setTextColor(choisi?u.accent:u.ink);
                t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                t.setPadding(u.dp(13),u.dp(6),u.dp(13),u.dp(6));
                t.setMinHeight(u.dp(46));
                return t;
            }
        });
        liste.setSelection(0);
    }

    private void choisir(String code) {
        if(!ime.langueModifiable()) {fermer.run();return;}
        if(parole && !source.equals(code)) Langues.memoriser(ime,code,code);
        if(!parole && destinations.contains(code)) Langues.memoriser(ime,source,code);
        appliquer.run();
        fermer.run();
    }
}
