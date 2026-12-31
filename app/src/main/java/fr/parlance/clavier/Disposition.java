package fr.parlance.clavier;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import static fr.parlance.clavier.Ui.ALL;

/** The key grid stays attached when letter case, candidates or sound levels change. */
final class Disposition {
    private final Clavier ime;
    private final Ui u;
    final LinearLayout root;
    private final LinearLayout bar, ligne, grid;
    private final ArrayList<TextView> letters=new ArrayList<>();
    private ImageView shift;
    private Meter meter;
    private TextView statutMicro;
    private View micro;
    private final SelecteurLangues selecteur;
    private PanneauLangues langues;
    private PanneauDictee dictee;
    private PanneauOptions options;
    private PanneauCorrection correction;
    /** On tape à la place du passage {@code aRemplacer} : les touches reviennent, la correction attend. */
    private String aRemplacer;
    /** Prédictions sur leur propre ligne, juste au-dessus des touches. */
    private boolean avecLigne;
    /** Après une dictée, les derniers mots prennent la ligne : un appui les corrige. */
    private boolean rappel;
    /** Dictée seule (option « dictee_seule ») : grand bouton Parler à la place des touches. */
    private PanneauParole parole;
    private boolean touchesPourLInstant,champChiffres;
    private String sensDictee="FR",avantDictee="",apresDictee="";
    private boolean redireDictee;
    private boolean dicteeTraduite,voixDictee,dicteeDirecte;
    private String derniereTouche;
    private int dernierEtat=-1;
    private String memoLabel,memoAction;
    private Runnable memoAccept,memoDismiss;
    private int page, h;
    private boolean compact, digits, numeric;
    private int voice;
    private String[] suggestions={};
    private String variants="";
    private String prefix="";
    private long lastShift;
    private static final String[] EMOJI={
        "😀 😃 😁 😅 😂 🤣 😊 😇",
        "😉 😍 🥰 😘 😋 😎 🥳 🤗",
        "🤔 😅 😭 😢 😡 😱 🙄 😴",
        "👍 👎 👏 🙏 💪 👌 🤝 👋",
        "❤️ 💙 💔 💕 💯 🔥 🎉 ✨",
        "🌞 🌹 🌈 ⭐ 🍀 🎂 🍻 ☕",
        "✅ ❌ ❗ ❓ 📞 📍 🚗 ✈️",
        "🐶 🐱 🥹 😬 🤞 😜 🫶 🫡"
    };

    Disposition(Clavier service) {
        ime=service;
        u=new Ui(service,ime.opt("noir",true));
        habit=Habillage.clavier(service);
        selecteur=new SelecteurLangues(u,ime,this::ouvrirLangues,this::actualiserMicro);
        root=u.stack(true);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setBackgroundColor(u.board);
        // La marée des panneaux de dictée descend jusque sous le geste Android.
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.setPadding(0,0,0,u.dp(6));
        if(android.os.Build.VERSION.SDK_INT>=30) {
            root.setOnApplyWindowInsetsListener((v,wi) -> {
                android.graphics.Insets in=wi.getInsets(WindowInsets.Type.navigationBars() |
                        WindowInsets.Type.displayCutout());
                int bas=in.bottom+u.dp(compact ? 2 : 8);
                boolean change=v.getPaddingBottom()!=bas || v.getPaddingLeft()!=in.left || v.getPaddingRight()!=in.right;
                v.setPadding(in.left,0,in.right,bas);
                deborder();
                // Android annonce parfois ces marges après avoir fixé la hauteur du clavier, et perd la
                // demande de mise en page faite ici : le bas passait alors sous la barre du téléphone.
                if(change) v.post(v::requestLayout);
                return wi;
            });
        }
        bar=u.stack(false);
        bar.setBackgroundColor(u.barre);
        bar.setPadding(u.dp(4),0,u.dp(4),0);
        ligne=u.stack(false);
        ligne.setBackgroundColor(u.board);
        ligne.setPadding(u.dp(5),u.dp(3),u.dp(5),0);
        grid=u.stack(true);
        grid.setPadding(u.dp(5),u.dp(2),u.dp(5),0);
        u.add(root,bar,ALL,u.dp(50),0,0);
        u.add(root,ligne,ALL,u.dp(LIGNE),0,0);
        u.add(root,grid,0);
    }

    private static final int LIGNE=40;
    private int barre() { return compact ? 43 : avecLigne ? 45 : 47; }

    boolean sombre() { return u.dark; }

    /** L'habillage avec lequel ces touches sont dessinées. */
    final String habit;

    void reset(boolean number) {
        fermerLangues();
        fermerDictee();
        fermerOptions();
        fermerCorrection();
        rappel=false;
        if(!ime.privateField) selecteur.charger();
        int oldHeight=h;
        boolean oldDigits=digits, oldNumeric=numeric;
        int screen=ime.getResources().getConfiguration().screenHeightDp;
        compact=screen>0 && screen<490;
        numeric=number;
        digits=ime.opt("digits",true) && !compact;
        h=compact ? 39 : ime.opt("big",false) ? 67 : 60;
        if(screen>0 && screen<690 && !compact) h=Math.min(h,47);
        // En paysage, la hauteur manque : les prédictions prennent la barre pendant la frappe.
        avecLigne=!compact && !number && !ime.privateField && ime.predictions() && ime.opt("ligne_mots",true);
        bar.getLayoutParams().height=u.dp(barre());
        ligne.setVisibility(avecLigne ? View.VISIBLE : View.GONE);
        root.requestApplyInsets();
        voice=0;
        memoLabel=null;
        prefix=variants="";
        suggestions=new String[0];
        int initial=number ? 5 : 0;
        touchesPourLInstant=false;
        champChiffres=number;
        if(grid.getChildCount()>0 && page==initial && oldHeight==h && oldDigits==digits && oldNumeric==numeric &&
                ime.actionName().equals(derniereTouche)) {
            updateCase();
            toolbar();
        } else page(initial);
        fermerParole();
        if(parolePossible()) ouvrirParole();
    }

    private boolean parolePossible() {
        return ime.opt("dictee_seule",false) && !ime.privateField && !champChiffres && !touchesPourLInstant;
    }

    /**
     * Hauteur de la barre et des touches de lettres, calculée : elles peuvent être cachées
     * ou pas encore mesurées. Barre, prédictions, marge haute de la grille, chiffres, quatre rangées.
     */
    private int hauteurTouches() {
        return u.dp(barre())+(avecLigne ? u.dp(LIGNE) : 0)+u.dp(2)+(digits ? u.dp(h-8) : 0)+4*u.dp(h);
    }

    private String sensParole() {
        String de=ime.source(),vers=ime.sortie();
        return de.equals(vers) ? de.toUpperCase(Locale.ROOT)
                : de.toUpperCase(Locale.ROOT)+" → "+vers.toUpperCase(Locale.ROOT);
    }

    private void deborder() {
        root.setBackgroundColor(parole!=null && aRemplacer==null || dictee!=null || correction!=null && aRemplacer==null ? u.paper : u.board);
        if(parole!=null) parole.deborder(root.getPaddingBottom());
        if(dictee!=null) dictee.deborder(root.getPaddingBottom());
    }

    // Dictée seule : à la même hauteur que les touches, pour que le message au-dessus ne bouge pas.
    private void ouvrirParole() {
        if(parole!=null) return;
        int hauteur=hauteurTouches();
        parole=new PanneauParole(ime,u,ime.opt("vibrate",true),hauteur,sensParole(),ime.actionName(),
                ime.actionIcon(),new PanneauParole.Actions() {
            @Override public void parler() { ime.toggleMic(); }
            @Override public void entree() { ime.enter(); }
            @Override public void effacerMot() { ime.effacerMot(); }
            @Override public void ecouter() { ime.ecouterMessage(); }
            @Override public void clavier() {
                touchesPourLInstant=true;
                fermerParole();
                toolbar();
            }
            @Override public void reglages() { ime.settings(); }
            @Override public void corriger(int debut,int fin) { ime.corriger(debut,fin); }
        });
        fermerLangues();
        u.add(root,parole,ALL,hauteur,0,0);
        montrer();
        parole.message(ime.autourCurseur());
        deborder();
    }

    private void fermerParole() {
        if(parole==null) return;
        root.removeView(parole);
        parole=null;
        montrer();
    }

    /** Un seul panneau à la fois, le plus récent devant ; sans panneau, la barre et les touches. */
    private void montrer() {
        View devant=dictee!=null ? dictee : langues!=null ? langues : options!=null ? options
                : aRemplacer!=null ? null : correction!=null ? correction : parole;
        for(View v:new View[]{dictee,langues,options,correction,parole})
            if(v!=null) v.setVisibility(v==devant ? View.VISIBLE : View.GONE);
        bar.setVisibility(devant==null ? View.VISIBLE : View.GONE);
        grid.setVisibility(devant==null ? View.VISIBLE : View.GONE);
        ligne.setVisibility(devant==null && avecLigne ? View.VISIBLE : View.GONE);
        deborder();
    }

    /** Hauteur de ce qui est à l'écran : un panneau qui s'ouvre ne fait pas bouger le message. */
    private int hauteurActuelle() {
        if(parole!=null && parole.isShown()) return parole.getHeight();
        if(correction!=null && correction.isShown()) return correction.getHeight();
        return bar.getHeight()+grid.getHeight()+(avecLigne ? ligne.getHeight() : 0);
    }

    /* ---------- Correction ---------- */

    void ouvrirCorrection() {
        fermerLangues();
        fermerOptions();
        rappel=false;
        if(correction==null) {
            int hauteur=hauteurActuelle();
            if(hauteur<=0) hauteur=hauteurTouches();
            correction=new PanneauCorrection(ime,u,ime.opt("vibrate",true),hauteur,new PanneauCorrection.Actions() {
                @Override public void choisir(int debut,int fin) {
                    PanneauParole.Vue v=ime.autourCurseur();
                    if(v.base>=0) ime.choisirPassage(v.base+debut,v.base+fin);
                }
                @Override public void redire() { ime.redire(); }
                @Override public void taper() { ime.taper(); }
                @Override public void supprimer() { ime.supprimerPassage(); }
                @Override public void prendre(String mot) { ime.prendre(mot); }
                @Override public void bon(boolean retenir,boolean suite) { ime.correctionBonne(retenir,suite); }
                @Override public void remettre() { ime.remettre(); }
                @Override public void fermer() { ime.finCorrection(); }
            });
            u.add(root,correction,ALL,hauteur,0,0);
            u.apparition(correction,0);
        }
        aRemplacer=null;
        correction.message(ime.autourCurseur());
        montrer();
        toolbar();
    }
    boolean correctionOuverte() { return correction!=null && aRemplacer==null; }
    void montrerCorrection() {
        if(correction==null) return;
        correction.choix();
        correction.message(ime.autourCurseur());
    }
    void proches(java.util.List<String> mots) { if(correction!=null) correction.proches(mots); }
    void verifier(Choix.Regle r) { if(correction!=null) correction.verifier(r); }
    void saisirCorrection(String ancien) {
        if(correction==null) return;
        aRemplacer=ancien;
        suggestions=new String[0];
        prefix="";
        if(page!=0) page(0);
        updateCase();
        montrer();
        toolbar();
    }
    void fermerCorrection() {
        if(correction==null) return;
        correction.animate().cancel();
        root.removeView(correction);
        correction=null;
        aRemplacer=null;
        montrer();
        toolbar();
        if(parole!=null) parole.message(ime.autourCurseur());
    }

    /** Bouton Retour d'Android : ferme le panneau ouvert, sinon laisse Android fermer le clavier. */
    boolean retour() {
        if(fermerLangues() || fermerOptions()) return true;
        if(aRemplacer!=null) { ime.finTaper(); return true; }
        if(correction!=null) { ime.finCorrection(); return true; }
        return false;
    }

    /** Une dictée vient d'être écrite : ses derniers mots sont à portée de doigt. */
    void rappel() { rappel=avecLigne; toolbar(); }
    void finRappel() { if(rappel) { rappel=false; toolbar(); } }

    /* ---------- Options ---------- */

    private void ouvrirOptions() {
        if(options!=null || voice!=0) return;
        int hauteur=hauteurActuelle();
        if(hauteur<=0) return;
        options=new PanneauOptions(ime,u,ime.opt("vibrate",true),hauteur,this::fermerOptions,
                new PanneauOptions.Option(R.drawable.coller,"Coller",ime::paste),
                new PanneauOptions.Option(R.drawable.haut_parleur,"Écouter le message",ime::ecouterMessage),
                new PanneauOptions.Option(R.drawable.i_duo,"Duo, face à face",ime::duo),
                new PanneauOptions.Option(R.drawable.i_vocal,"Vocal traduit",ime::vocal),
                new PanneauOptions.Option(R.drawable.i_trad,"Traduire le texte copié",ime::lire),
                new PanneauOptions.Option(R.drawable.i_monde,"Langues",() -> ouvrirLangues(true)),
                new PanneauOptions.Option(R.drawable.i_parole,"Grand bouton Parler",() -> { ime.toujoursParler(); revenirParole(); }),
                new PanneauOptions.Option(R.drawable.reglages,"Réglages",ime::settings));
        u.apparition(options,0);
        u.add(root,options,ALL,hauteur,0,0);
        montrer();
    }
    private boolean fermerOptions() {
        if(options==null) return false;
        options.animate().cancel();
        root.removeView(options);
        options=null;
        montrer();
        return true;
    }

    private void revenirParole() {
        touchesPourLInstant=false;
        if(parolePossible()) ouvrirParole();
    }

    /** Le message affiché dans la dictée seule. */
    void texteParole() {
        if(dictee!=null) return;
        if(correctionOuverte()) correction.message(ime.autourCurseur());
        else if(parole!=null) parole.message(ime.autourCurseur());
    }

    private void page(int next) {
        page=next;
        derniereTouche=ime.actionName();
        dernierEtat=-1;
        variants="";
        letters.clear();
        grid.removeAllViews();
        shift=null;
        if(next==0) {
            if(digits) chars(row(true),"1234567890",20);
            chars(row(false),"azertyuiop",21);
            chars(row(false),"qsdfghjklm",21);
            LinearLayout bottom=row(false);
            shift=icon(bottom,R.drawable.maj,"Majuscules",1.5f,u.control,u.ink,this::toggleCase);
            shift.setOnLongClickListener(v -> { ime.caps=2; updateCase(); return true; });
            chars(bottom,"wxcvbn'",21);
            backspace(bottom,1.5f);
        } else if(next<=2) {
            if(digits) chars(row(true),"1234567890",18);
            if(next==1) {
                chars(row(false),digits ? "@#€%&-+()/" : "1234567890",21);
                chars(row(false),digits ? "*,.:;!?\"=_" : "@#€%&-+()/",22);
            } else {
                chars(row(false),"~\u0060|•√π÷×{}" ,20);
                chars(row(false),"£$¥^°[]<>¤",21);
            }
            LinearLayout bottom=row(false);
            key(bottom,next==1 ? "1/2" : "2/2",1.5f,true,15,() -> page(3-page));
            chars(bottom,next==1 ? (digits ? "$£¥<>\\|" : ":;!?\"'_") : "©®™…«»§",20);
            backspace(bottom,1.5f);
        } else if(next<=4) {
            int start=page==3 ? 0 : 4;
            for(int i=start;i<start+4;i++) {
                LinearLayout r=row(false);
                for(String sym: EMOJI[i].split(" ")) key(r,sym,1,false,23,() -> ime.type(sym));
            }
        } else {
            for(String s:new String[]{"123-","456+","789/","*0.#"}) chars(row(false),s,22);
        }
        LinearLayout last=row(false);
        if(next==3 || next==4) {
            key(last,"ABC",1.6f,true,15,() -> page(0));
            key(last,next==3 ? "1/2" : "2/2",1.3f,true,15,() -> page(7-page));
            space(last);
            backspace(last,1.6f);
        } else if(next==5) {
            key(last,"ABC",1.5f,true,15,() -> page(0));
            key(last,",",1,false,23,() -> ime.type(","));
            space(last);
            backspace(last,1.4f);
        } else {
            key(last,next==0 ? (numeric ? "123" : "!#1") : "ABC",1.5f,true,20,
                    () -> page(next==0 ? (numeric ? 5 : 1) : 0));
            key(last,",",1,false,24,() -> ime.type(","));
            space(last);
            key(last,".",1,false,24,() -> ime.type(".")).setOnLongClickListener(v -> variants("?!:;…-/"));
        }
        if(ime.sendKey() && aRemplacer==null) {
            TextView send=key(last,"Envoyer",1.5f,true,11,ime::enter);
            send.setTextColor(u.accent);
            send.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,TypedValue.COMPLEX_UNIT_DIP);
        } else icon(last,ime.actionIcon(),ime.actionName(),1.5f,u.control,u.ink,ime::enter);
        updateCase();
        toolbar();
    }

    private LinearLayout row(boolean number) {
        LinearLayout l=u.stack(false);
        l.setMotionEventSplittingEnabled(true);
        u.add(grid,l,ALL,u.dp(number ? h-8 : h),0,0);
        return l;
    }

    private void chars(LinearLayout row,String chars,int size) {
        for(int i=0;i<chars.length();i++) {
            String c=chars.substring(i,i+1);
            boolean alpha=page==0 && Character.isLetter(c.charAt(0));
            TextView t=key(row,c,1,false,size,() -> ime.type(alpha && ime.caps!=0 ?
                    c.toUpperCase(Locale.FRENCH) : c));
            if(alpha) {
                t.setTag(c);
                letters.add(t);
            }
            String choices=accent(c);
            if(!choices.isEmpty()) t.setOnLongClickListener(v -> variants(ime.caps==0 ?
                    choices : choices.toUpperCase(Locale.FRENCH)));
        }
    }

    private static String accent(String c) {
        switch(c) {
            case "a":return "àâäæáã";
            case "e":return "éèêë€";
            case "i":return "îïíì";
            case "o":return "ôœöóò";
            case "u":return "ùûüú";
            case "c":return "ç";
            case "n":return "ñ";
            case "y":return "ÿý";
            case "'":return "’«»\"";
            case "s":return "ß";
            default:return "";
        }
    }

    private boolean variants(String choices) {
        if(voice!=0) return true;
        variants=choices;
        toolbar();
        return true;
    }

    private void toggleCase() {
        long now=SystemClock.uptimeMillis();
        ime.caps=ime.caps==2 ? 0 : (now-lastShift<360 ? 2 : 1-ime.caps);
        lastShift=now;
        updateCase();
    }

    void updateCase() {
        if(shift==null || dernierEtat==ime.caps) return;
        dernierEtat=ime.caps;
        shift.setImageResource(ime.caps==2 ? R.drawable.majfixe : R.drawable.maj);
        shift.setColorFilter(ime.caps==0 ? u.ink : u.accent);
        for(TextView t:letters) {
            String c=(String)t.getTag();
            t.setText(ime.caps==0 ? c : c.toUpperCase(Locale.FRENCH));
        }
    }

    private void space(LinearLayout row) {
        TextView space=key(row,"Français (FR)",5f,false,13,() -> ime.type(" "));
        space.setContentDescription("Espace. Appui long pour changer de clavier.");
        space.setTextColor(u.ink);
        space.setOnLongClickListener(v -> { ime.picker(); return true; });
        space.setOnTouchListener(new View.OnTouchListener() {
            float x;
            boolean slide;
            public boolean onTouch(View v,MotionEvent e) {
                switch(e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x=e.getX(); slide=false; break;
                    case MotionEvent.ACTION_MOVE:
                        float diff=e.getX()-x;
                        if(Math.abs(diff)>u.dp(slide ? 10 : 19)) {
                            slide=true;
                            v.cancelLongPress();
                            v.setPressed(false);
                            ime.move(diff>0);
                            x=e.getX();
                        }
                        return slide;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: return slide;
                }
                return false;
            }
        });
    }

    private void backspace(LinearLayout row,float weight) {
        ImageView del=icon(row,R.drawable.effacer,"Effacer",weight,u.control,u.ink,ime::erase);
        Runnable repeat=new Runnable() {
            @Override public void run() {
                if(del.isPressed() && del.isShown()) {
                    ime.erase();
                    del.postDelayed(this,65);
                }
            }
        };
        del.setOnLongClickListener(v -> { repeat.run(); return true; });
        del.setOnTouchListener((v,e) -> {
            if(e.getActionMasked()!=MotionEvent.ACTION_MOVE) del.removeCallbacks(repeat);
            return false;
        });
    }

    private void feedback(View v) {
        if(ime.opt("vibrate",true)) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void place(LinearLayout row,View v,float weight,int bg,Runnable action) {
        boolean top=row==bar;
        if(top && bg==u.bouton) u.pression(v,.955f);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ALL,weight);
        int dx=u.dp(3),dy=u.dp(top ? 6 : (h<50 ? 3 : 6.7f));
        // Extend hit areas through the gaps between keys.
        android.graphics.drawable.Drawable forme=top && bg==u.bouton
                ? u.primaire() : u.press(bg,top ? 19 : 6);
        v.setBackground(new InsetDrawable(forme,dx,dy,dx,dy));
        if(!top && !u.dark) v.setElevation(u.dp(0.7f));
        v.setFocusable(true);
        v.setOnClickListener(view -> {
            feedback(view);
            if(!top && !variants.isEmpty()) variants("");
            action.run();
        });
        row.addView(v,lp);
    }

    private TextView label(String name,int size,int fg) {
        TextView t=u.text(name,size,fg,false);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        // Les libellés restent dans la largeur de la touche dès la première image.
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView key(LinearLayout row,String name,float weight,boolean special,int size,Runnable press) {
        TextView t=label(name,size,u.ink);
        place(row,t,weight,special ? u.control : u.key,press);
        return t;
    }

    private ImageView icon(LinearLayout row,int res,String name,float weight,int bg,int color,Runnable press) {
        ImageView icon=new ImageView(ime);
        icon.setImageResource(res);
        icon.setContentDescription(name);
        icon.setColorFilter(row==bar && bg==0 ? u.ink : color);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        place(row,icon,weight,bg,press);
        if(row==bar && bg==0 && variants.isEmpty()) {
            int fill=u.teintes.pastille;
            android.graphics.drawable.LayerDrawable round=new android.graphics.drawable.LayerDrawable(
                    new Drawable[]{u.press(fill,40)});
            round.setLayerSize(0,u.dp(35),u.dp(35));
            round.setLayerGravity(0,Gravity.CENTER);
            icon.setBackground(round);
        }
        return icon;
    }

    void candidates(String typed,String[] list) {
        if(prefix.equals(typed) && java.util.Arrays.equals(suggestions,list)) return;
        prefix=typed;
        suggestions=list;
        if(voice==0 && variants.isEmpty()) toolbar();
    }

    /** Réglages de la prise qui commence : sens affiché, traduction, écriture progressive, voix possible. */
    void preparerDictee(String sens,boolean traduite,boolean directe,boolean voixPossible) {
        // Le message autour du curseur, avant que la prise n'y écrive.
        PanneauParole.Vue v=ime.autourCurseur();
        int a=v.base>=0 ? Math.max(0,Math.min(v.texte.length(),v.debut-v.base)) : v.texte.length();
        int z=v.base>=0 ? Math.max(a,Math.min(v.texte.length(),v.fin-v.base)) : v.texte.length();
        avantDictee=v.texte.substring(0,a);
        apresDictee=v.texte.substring(z);
        redireDictee=v.correction && aRemplacer==null;
        rappel=false;
        sensDictee=sens;
        dicteeTraduite=traduite;
        dicteeDirecte=directe;
        voixDictee=voixPossible;
    }

    void recording(int stage) {
        if(stage==voice) return;
        if(stage==PanneauDictee.PREPARATION && dictee==null) ouvrirDictee();
        if(dictee!=null) {
            if(stage==0) {
                fermerDictee();
                voice=0;
                variants="";
                toolbar();
            } else {
                voice=stage;
                dictee.stade(stage);
            }
            return;
        }
        if(stage==PanneauDictee.LECTURE) return;
        if(voice==1 && stage==2 && statutMicro!=null) {
            voice=2;
            statutMicro.setText("En écoute");
            return;
        }
        if(stage!=0) fermerLangues();
        voice=stage;
        if(stage!=0) {
            suggestions=new String[0];
        }
        variants="";
        toolbar();
    }
    void memory(String label,String action,Runnable accept,Runnable dismiss) {
        if(label==null && memoLabel==null) return;
        memoLabel=label;memoAction=action;memoAccept=accept;memoDismiss=dismiss;
        if(voice==0 && variants.isEmpty()) toolbar();
    }

    void level(float power) {
        if(dictee!=null) dictee.niveau(power);
        else if(meter!=null) meter.push(power);
    }

    /** Texte en direct du panneau : partie confirmée, puis partie encore provisoire. */
    void transcription(String confirme,String provisoire) {
        if(dictee!=null) dictee.transcription(confirme,provisoire);
    }
    void traduction(String texte) { if(dictee!=null) dictee.traduction(texte); }

    /** Lecture à voix haute dans le panneau encore ouvert. Rend false sans panneau. */
    boolean lecture(String texte,PanneauDictee.Niveau niveau) {
        if(dictee==null) return false;
        voice=PanneauDictee.LECTURE;
        dictee.lecture(texte,niveau);
        return true;
    }
    void finLecture() { if(voice==PanneauDictee.LECTURE) recording(0); }
    boolean panneauOuvert() { return dictee!=null; }

    // Grand panneau de dictée : il prend la place de la barre et des touches,
    // à la même hauteur, pour que le message au-dessus ne bouge pas.
    private void ouvrirDictee() {
        // En dictée seule, le grand panneau est le seul affichage possible de la prise.
        if(!ime.opt("panneau_dictee",true) && parole==null && correction==null) return;
        fermerLangues();
        fermerOptions();
        int hauteur=hauteurActuelle();
        if(hauteur<=0 && (parole!=null || correction!=null)) hauteur=hauteurTouches();
        if(hauteur<=0) return;
        dictee=new PanneauDictee(ime,u,ime.opt("vibrate",true),hauteur,ime.actionName(),ime.actionIcon(),new PanneauDictee.Actions() {
            @Override public void annuler() {
                if(voice==PanneauDictee.LECTURE) ime.arreterLecture();
                else ime.annulerDictee();
            }
            @Override public void valider() {
                if(voice==PanneauDictee.LECTURE) ime.arreterLecture();
                else if(voice==PanneauDictee.ECOUTE) ime.toggleMic();
            }
            @Override public void effacerMot() {
                if(voice==PanneauDictee.LECTURE) { ime.arreterLecture(); ime.effacerMot(); }
                else ime.finirPuis(Clavier.APRES_MOT);
            }
            @Override public void entree() {
                if(voice==PanneauDictee.LECTURE) { ime.arreterLecture(); ime.enter(); }
                else ime.finirPuis(Clavier.APRES_ENTREE);
            }
            @Override public void voix() {
                if(voice==PanneauDictee.LECTURE) ime.relire();
                else if(dictee!=null) dictee.lectureAuto(ime.basculerLecture());
            }
        });
        dictee.ouvrir(sensDictee,dicteeTraduite,dicteeDirecte,ime.opt("lire_voix",true),voixDictee,avantDictee,apresDictee,redireDictee);
        suggestions=new String[0];
        variants="";
        u.add(root,dictee,ALL,hauteur,0,0);
        montrer();
        // Depuis la dictée seule, rien ne bouge sauf la couleur ; depuis les touches, le panneau glisse.
        if(parole==null && correction==null) u.apparition(dictee,0);
    }

    private void fermerDictee() {
        if(dictee==null) return;
        dictee.animate().cancel();
        root.removeView(dictee);
        if(parole!=null && correction==null) parole.redescendre(dictee.maree);
        dictee=null;
        montrer();
        if(correctionOuverte()) correction.message(ime.autourCurseur());
        else if(parole!=null) {
            parole.message(ime.autourCurseur());
            parole.calmer();
        }
    }

    private void actualiserMicro() {
        if(micro==null) return;
        micro.setContentDescription(selecteur.microLabel());
        if(micro instanceof TextView) {
            ((TextView)micro).setText(selecteur.traduit() ? "Traduire":"Transcrire");
        }
    }

    private void ouvrirLangues(boolean parole) {
        if(langues!=null || !ime.langueModifiable() || voice!=0) return;
        int hauteur=hauteurActuelle();
        if(hauteur<=0) return;
        langues=new PanneauLangues(u,ime,parole,this::fermerLangues,()->{
            selecteur.charger();
            actualiserMicro();
        });
        u.apparition(langues,0);
        u.add(root,langues,ALL,hauteur,0,0);
        montrer();
    }

    boolean fermerLangues() {
        if(langues==null) return false;
        langues.animate().cancel();
        root.removeView(langues);
        langues=null;
        montrer();
        return true;
    }

    private void raccourci() {
        // The same switch is kept when suggestions appear. Tapping the switch
        // changes its two labels and the microphone, never the keyboard grid.
        u.add(bar,selecteur,0,ALL,2.95f,0);
    }

    private void ecoute() {
        String cible=ime.sortie();
        TextView langue=label(cible.toUpperCase(Locale.ROOT),13,u.ink);
        langue.setContentDescription(selecteur.microLabel());
        langue.setBackground(new InsetDrawable(u.bg(u.tint,24),u.dp(3),u.dp(7),u.dp(3),u.dp(7)));
        u.add(bar,langue,u.dp(46),ALL,0,0);
        if(voice==3) {
            TextView statut=label(ime.source().equals(cible) ? "Finalisation…" : "Traduction en cours…",15,u.ink);
            statut.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,TypedValue.COMPLEX_UNIT_DIP);
            u.add(bar,statut,0,ALL,1,0);
            ProgressBar attente=new ProgressBar(ime,null,android.R.attr.progressBarStyleSmall);
            attente.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(u.accent));
            u.add(bar,attente,u.dp(46),u.dp(24),0,0);
            return;
        }
        statutMicro=label(voice==1 ? "Préparation…" : "En écoute",14,u.ink);
        statutMicro.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_DIP);
        u.add(bar,statutMicro,0,ALL,1.35f,0);
        meter=new Meter();
        u.add(bar,meter,0,ALL,1.2f,0);
        TextView stop=label("Arrêter",15,u.ink);
        withIcon(stop,R.drawable.stop);
        u.pression(stop,.955f);
        place(bar,stop,1.65f,u.moi,ime::toggleMic);
    }

    /** Bouton 🔊 de la barre : 0 rien, 1 préparation de la voix, 2 lecture du message. */
    private int lectureMessage;
    void lectureMessage(int etat) {
        if(lectureMessage==etat) return;
        lectureMessage=etat;
        if(voice==0) toolbar();
    }
    boolean lectureMessage() { return lectureMessage!=0; }

    /** La ligne des prédictions : les mots proposés, sinon les derniers mots dictés à corriger. */
    private void predictions(LinearLayout l) {
        if(rappel && page==0 && variants.isEmpty()) {
            PanneauParole.Vue v=ime.autourCurseur();
            if(v.base>=0) {
                ArrayList<int[]> mots=new ArrayList<>();
                int[] m=Choix.mot(v.texte,Math.max(0,Math.min(v.texte.length(),v.debut-v.base)));
                while(m!=null && mots.size()<4) {
                    mots.add(0,m);
                    int[] avant=Choix.elargir(v.texte,m[0],m[1],-1);
                    m=avant[0]==m[0] ? null : Texte.motAutour(v.texte,avant[0]);
                }
                if(!mots.isEmpty()) {
                    ImageView crayon=icon(l,R.drawable.i_corriger,"Corriger le message",0,0,u.accent,() -> ime.corriger(-1,-1));
                    crayon.getLayoutParams().width=u.dp(38);
                    crayon.setBackground(u.press(0,14));
                    for(int[] mot:mots) {
                        String texte=v.texte.substring(mot[0],mot[1]);
                        TextView t=mot(l,texte,Math.max(3,texte.length()),() -> ime.corriger(v.base+mot[0],v.base+mot[1]));
                        t.setTextColor(u.accent);
                        t.setContentDescription("Corriger "+texte);
                    }
                    return;
                }
            }
        }
        if(page!=0) return;
        String original=prefix;
        for(String suggestion:suggestions) mot(l,suggestion,1,() -> ime.replace(original,suggestion));
    }

    private TextView mot(LinearLayout l,String texte,float poids,Runnable action) {
        TextView t=label(texte,18,u.ink);
        t.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,TypedValue.COMPLEX_UNIT_DIP);
        t.setPadding(u.dp(6),0,u.dp(6),0);
        t.setBackground(u.press(u.teintes.pastille,14));
        t.setFocusable(true);
        t.setOnClickListener(v -> { feedback(v); action.run(); });
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ALL,poids);
        p.setMargins(u.dp(3),0,u.dp(3),0);
        l.addView(t,p);
        return t;
    }

    private void toolbar() {
        bar.removeAllViews();
        ligne.removeAllViews();
        if(avecLigne && voice==0) predictions(ligne);
        micro=null;
        meter=null;
        statutMicro=null;
        if(voice!=0) {
            ecoute();
        } else if(lectureMessage!=0) {
            icon(bar,R.drawable.haut_parleur,"Voix hors ligne",0.9f,0,u.accent,ime::ecouterMessage);
            TextView etat=label(lectureMessage==1 ? "Préparation de la voix…" : "Lecture du message…",15,u.ink);
            etat.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,TypedValue.COMPLEX_UNIT_DIP);
            etat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            u.add(bar,etat,0,ALL,3f,0);
            TextView stop=label("Arrêter",15,u.boutonTexte);
            stop.setContentDescription("Arrêter la voix");
            place(bar,stop,1.7f,u.bouton,ime::ecouterMessage);
        } else if(!variants.isEmpty()) {
            for(int i=0;i<variants.length();i++) {
                String s=variants.substring(i,i+1);
                place(bar,label(s,21,u.accent),1,u.key,() -> { variants(""); ime.type(s); });
            }
            icon(bar,R.drawable.fermer,"Fermer",1,0,u.ink,() -> variants(""));
        } else if(aRemplacer!=null) {
            TextView info=label("À la place de « "+aRemplacer.replace('\n',' ')+" »",15,u.ink);
            info.setPadding(u.dp(8),0,u.dp(6),0);
            info.setGravity(Gravity.CENTER_VERTICAL);
            u.add(bar,info,0,ALL,3f,0);
            TextView ok=label("OK",15,u.boutonTexte);
            ok.setContentDescription("OK : vérifier le texte tapé");
            place(bar,ok,1.1f,u.bouton,ime::finTaper);
        } else if(memoLabel!=null && !ime.privateField) {
            TextView info=label(memoLabel,14,u.ink);
            info.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,TypedValue.COMPLEX_UNIT_DIP);
            u.add(bar,info,0,ALL,2.4f,0);
            TextView action=label(memoAction,14,u.accent);
            action.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,TypedValue.COMPLEX_UNIT_DIP);
            place(bar,action,1.6f,u.tint,memoAccept);
            icon(bar,R.drawable.fermer,"Fermer",0.76f,0,u.ink,memoDismiss);
            icon(bar,R.drawable.micro,selecteur.microLabel(),0.86f,u.bouton,u.boutonTexte,ime::toggleMic);
        } else if(!avecLigne && page==0 && suggestions.length>0 && !prefix.isEmpty() && !ime.privateField) {
            // Une seule ligne : pendant la frappe, les mots la prennent presque toute.
            LinearLayout mots=u.stack(false);
            mots.setPadding(0,u.dp(4),0,u.dp(4));
            predictions(mots);
            u.add(bar,mots,0,ALL,6f,0);
            micro=icon(bar,R.drawable.micro,selecteur.microLabel(),1f,u.bouton,u.boutonTexte,ime::toggleMic);
        } else {
            icon(bar,R.drawable.emoji,"Émojis",1,0,u.muted,() -> page(page==3 || page==4 ? 0 : 3));
            if(ime.privateField) {
                icon(bar,R.drawable.clavier,"Changer de clavier",1,0,u.muted,ime::picker);
                u.add(bar,label("Saisie privée",14,u.muted),0,ALL,2.7f,0);
                icon(bar,R.drawable.reglages,"Réglages de Vivavoix",1,0,u.muted,ime::settings);
                return;
            }
            icon(bar,R.drawable.i_corriger,"Corriger le message",1,0,u.ink,() -> ime.corriger(-1,-1));
            TextView mic=label("",15,u.boutonTexte);
            micro=mic;
            actualiserMicro();
            withIcon(mic,R.drawable.micro);
            place(bar,mic,3f,u.bouton,ime::toggleMic);
            raccourci();
            if(touchesPourLInstant && !champChiffres)
                icon(bar,R.drawable.i_parole,"Revenir au bouton Parler",1,0,u.accent,this::revenirParole);
            // Le reste (coller, écouter, Duo, traduire, réglages…) tient derrière ce bouton, avec son nom.
            icon(bar,R.drawable.i_options,"Options du clavier",1,0,u.ink,this::ouvrirOptions);
        }
    }

    private void withIcon(TextView t,int res) {
        Drawable d=ime.getDrawable(res).mutate();
        d.setTint(t.getCurrentTextColor());
        d.setBounds(0,0,u.dp(20),u.dp(20));
        t.setCompoundDrawables(d,null,null,null);
        t.setCompoundDrawablePadding(u.dp(3));
        t.setPaddingRelative(u.dp(8),0,u.dp(9),0);
        t.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,TypedValue.COMPLEX_UNIT_DIP);
    }

    private final class Meter extends View {
        final float[] points=new float[18];
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float niveau;
        Meter() {
            super(ime);
            paint.setColor(u.moi);
            paint.setStrokeWidth(u.dp(2.5f));
            paint.setStrokeCap(Paint.Cap.ROUND);
        }
        void push(float f) {
            niveau+= (f-niveau)*(f>niveau?.68f:.27f);
            System.arraycopy(points,1,points,0,points.length-1);
            points[points.length-1]=niveau;
            postInvalidateOnAnimation();
        }
        @Override public void onDraw(Canvas c) {
            float w=getWidth()/(float)(points.length+1),mid=getHeight()/2f;
            for(int i=0;i<points.length;i++) {
                float dy=u.dp(1.5f)+points[i]*mid*0.6f;
                c.drawLine((i+1)*w,mid-dy,(i+1)*w,mid+dy,paint);
            }
        }
    }
}
