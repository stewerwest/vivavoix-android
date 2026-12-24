package fr.parlance.clavier;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Clavier extends InputMethodService {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService lexicon=Executors.newSingleThreadExecutor();
    private Suggestions dict;
    private SharedPreferences prefs;
    private Disposition layout;
    private Voix voice;
    private LectureVoix lecture;
    private Signaux signaux;
    /** Dernier texte lu à voix haute, pour « Relire ». */
    private String dernierLu,derniereLangue;
    private boolean silenceSignale;
    private boolean predict,capitalize,shown;
    private int recording,action,generation,voiceId;
    private InputConnection target;
    private final Phrase phrase=new Phrase();
    private Memoire memory;
    private Apprentissage learning;
    private boolean learn;
    private final StringBuilder recognized=new StringBuilder(),ready=new StringBuilder();
    private int selStart=-1,selEnd=-1;
    /** Dictée seule : un mot du message a été touché pour être effacé ou redit. Une fois le mot
     * redit, le curseur revient à la fin du message. */
    private boolean correction,correctionEcrite,majusculeChoisie;
    private SaisieVocale saisie;
    boolean privateField;
    int caps;
    private final Runnable free=() -> voice.unload();
    private static final long MODEL_IDLE_MS=30000L;
    private final Runnable refresh=this::refresh;

    @Override public void onCreate() {
        super.onCreate();
        prefs=getSharedPreferences("options",MODE_PRIVATE);
        memory=new Memoire(this);
        learning=new Apprentissage(memory,ui,(label,action,accept,close)->{
            if(layout!=null) layout.memory(label,action,accept,close);
        });
        voice=new Voix(this);
        lecture=new LectureVoix(this);
        signaux=new Signaux(this);
        lexicon.execute(() -> {
            try {
                Suggestions loaded=new Suggestions(getAssets().open("mots.txt"));
                ui.post(() -> { dict=loaded; if(shown) later(); });
            } catch(IOException ignored) { /* Keep basic input available. */ }
        });
    }

    boolean opt(String name,boolean initial) { return prefs.getBoolean(name,initial); }
    String source() {return Langues.parole(this);}
    String sortie() {return Langues.sortie(this);}
    boolean langueModifiable() {return shown && recording==0 && !privateField;}
    void langues() {
        if(langueModifiable())
            startActivity(new Intent(this,GestionLangues.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }
    void lire() {
        if(recording!=0 || privateField || !shown) return;
        try {
            ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence text=clip!=null && clip.getItemCount()>0 ? clip.getItemAt(0).getText() : null;
            if(text==null || text.length()==0) {tell("Copie d’abord le message à traduire.");return;}
            if(text.length()>4000) {tell("Copie un extrait de 4 000 caractères au maximum.");return;}
            startActivity(new Intent(this,Traduire.class).putExtra(Intent.EXTRA_TEXT,text.toString())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch(RuntimeException e) {tell("Ouvre Vivavoix puis Traduire un texte pour coller ton message.");}
    }
    @Override public boolean onKeyDown(int code,KeyEvent event) {
        if(code==KeyEvent.KEYCODE_BACK && layout!=null && layout.fermerLangues()) return true;
        return super.onKeyDown(code,event);
    }
    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public View onCreateInputView() {
        layout=new Disposition(this);
        barreDuTelephone(layout.sombre());
        return layout.root;
    }

    /**
     * Depuis Android 15, le clavier passe sous la barre du téléphone, qui le voile de gris. Sans ce
     * voile, le clavier garde sa couleur jusqu'en bas ; ses boutons sont foncés sur un clavier clair.
     */
    private void barreDuTelephone(boolean sombre) {
        android.view.Window f=getWindow()==null ? null : getWindow().getWindow();
        if(android.os.Build.VERSION.SDK_INT<35 || f==null) return;
        f.setNavigationBarContrastEnforced(false);
        android.view.WindowInsetsController c=f.getInsetsController();
        int clair=android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(c!=null) c.setSystemBarsAppearance(sombre ? 0 : clair,clair);
    }

    @Override public void onStartInput(EditorInfo editor,boolean restarting) {
        if(recording!=0 && !restarting) tell("Dictée arrêtée : la conversation a changé.");
        halt();
        learning.clear();
        correction=correctionEcrite=false;
        selStart=Math.min(editor.initialSelStart,editor.initialSelEnd);
        selEnd=Math.max(editor.initialSelStart,editor.initialSelEnd);
        super.onStartInput(editor,restarting);
    }

    @Override public void onStartInputView(EditorInfo editor,boolean restarting) {
        super.onStartInputView(editor,restarting);
        halt();
        arreterLecture();
        shown=true;
        int type=editor.inputType,cls=type&InputType.TYPE_MASK_CLASS;
        int variation=type&InputType.TYPE_MASK_VARIATION;
        boolean number=cls==InputType.TYPE_CLASS_NUMBER || cls==InputType.TYPE_CLASS_PHONE ||
                cls==InputType.TYPE_CLASS_DATETIME;
        privateField=type==InputType.TYPE_NULL ||
            (cls==InputType.TYPE_CLASS_NUMBER && variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD) ||
            (cls==InputType.TYPE_CLASS_TEXT && (variation==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
        boolean plain=!privateField && cls==InputType.TYPE_CLASS_TEXT &&
                variation!=InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
                variation!=InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS &&
                variation!=InputType.TYPE_TEXT_VARIATION_URI;
        learn=plain && variation!=InputType.TYPE_TEXT_VARIATION_FILTER &&
                variation!=InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS &&
                (type&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0 &&
                (editor.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0;
        predict=learn && opt("suggest",true);
        capitalize=plain && (type&(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE))!=0;
        caps=capitalize && Francais.sentence(left()) ? 1 : 0;
        action=(editor.imeOptions&EditorInfo.IME_FLAG_NO_ENTER_ACTION)!=0 ?
                EditorInfo.IME_ACTION_NONE : editor.imeOptions&EditorInfo.IME_MASK_ACTION;
        if(layout==null || !layout.habit.equals(Habillage.clavier(this))) setInputView(onCreateInputView());
        layout.reset(number);
        // Typing by hand never loads an acoustic model.
        later();
    }

    private void leave() {
        shown=false;
        if(layout!=null) layout.fermerLangues();
        halt();
        arreterLecture();
        learning.clear();
        generation++;
        ui.removeCallbacks(refresh);
    }
    @Override public void onWindowHidden() { leave(); super.onWindowHidden(); }
    @Override public void onFinishInputView(boolean finishing) {
        leave();
        super.onFinishInputView(finishing);
    }
    @Override public void onFinishInput() { leave(); super.onFinishInput(); }
    @Override public void onDestroy() {
        shown=false;
        voiceId++;
        generation++;
        learning.clear();
        voice.destroy();
        lecture.detruire();
        signaux.relacher();
        lexicon.shutdownNow();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if(!shown) {
            voice.unload();
            lecture.libererMaintenant();
        }
    }
    @Override public void onUpdateSelection(int os,int oe,int ns,int ne,int start,int end) {
        super.onUpdateSelection(os,oe,ns,ne,start,end);
        selStart=Math.min(ns,ne);selEnd=Math.max(ns,ne);
        if(!shown) return;
        if(recording!=0) {
            if(saisie!=null && !saisie.selection(os,oe,ns,ne,start,end)) {
                // 1.5.3 arrêtait la dictée sans rien dire (revue, friction 2).
                halt();
                tell("Dictée arrêtée : le curseur a bougé. Touche le micro pour reprendre.");
            }
        } else {
            learning.cursor(selStart,selEnd);
            later();
        }
    }

    private String left() {
        InputConnection c=getCurrentInputConnection();
        if(c==null || privateField) return "";
        CharSequence s=c.getTextBeforeCursor(64,0);
        return s==null ? "" : s.toString();
    }

    private void later() {
        generation++;
        ui.removeCallbacks(refresh);
        if(shown && recording==0) ui.postDelayed(refresh,55);
    }
    private void refresh() {
        if(layout==null || recording!=0 || !shown) return;
        layout.texteParole();
        String prefix=predict ? Francais.prefix(left()) : "";
        if(dict==null || prefix.isEmpty()) {
            layout.candidates("",new String[0]);
            return;
        }
        int id=generation;
        lexicon.execute(() -> {
            String[] list=dict.propose(prefix);
            ui.post(() -> {
                if(generation==id && shown && recording==0) layout.candidates(prefix,list);
            });
        });
    }
    void replace(String typed,String suggestion) {
        InputConnection c=getCurrentInputConnection();
        if(c==null || privateField || recording!=0 || !Francais.prefix(left()).equals(typed)) return;
        CharSequence selection=c.getSelectedText(0);
        if(selection!=null && selection.length()>0) return;
        c.beginBatchEdit();
        try {
            c.finishComposingText();
            CharSequence next=c.getTextAfterCursor(1,0);
            String space=next==null || next.length()==0 ? " " : "";
            edited(c,selStart-typed.length(),selEnd,suggestion+space,true);
            if(!c.deleteSurroundingText(typed.length(),0) || !c.commitText(suggestion+space,1)) learning.clear();
        } finally { c.endBatchEdit(); }
        if(caps!=2) { caps=0; layout.updateCase(); }
        later();
    }

    private void edited(InputConnection c,int from,int to,String text,boolean complete) {
        learning.edit(c,from,to,text,complete);
        selStart=selEnd=from<0 ? -1 : from+text.length();
    }

    void type(String t) {
        if(recording!=0) return;
        InputConnection c=getCurrentInputConnection();
        if(c==null) return;
        if(getCurrentInputEditorInfo().inputType==InputType.TYPE_NULL && t.length()==1) sendKeyChar(t.charAt(0));
        else {
            edited(c,selStart,selEnd,t,false);
            if(!c.commitText(t,1)) learning.clear();
        }
        if(caps!=2) {
            caps=capitalize && (".!?\n…".contains(t) || (" ".equals(t) && Francais.sentence(left()))) ? 1 : 0;
            layout.updateCase();
        }
        later();
    }

    /** Le message autour du curseur, pour la dictée seule. */
    PanneauParole.Vue autourCurseur() {
        InputConnection c=getCurrentInputConnection();
        if(c==null || privateField) return new PanneauParole.Vue("",-1,-1,-1,false);
        CharSequence a=c.getTextBeforeCursor(600,0),s=c.getSelectedText(0),p=c.getTextAfterCursor(300,0);
        String avant=a==null ? "" : a.toString();
        String texte=avant+(s==null ? "" : s)+(p==null ? "" : p);
        return new PanneauParole.Vue(texte,selStart>=0 ? selStart-avant.length() : -1,selStart,selEnd,correction);
    }

    boolean enCorrection() { return correction; }
    /** Retour aux touches : la correction s'arrête sans bouger le curseur. */
    void sansCorrection() { correction=correctionEcrite=false; }

    /** Mot touché dans la dictée seule : il est sélectionné dans le champ, prêt à être effacé
     * (« Mot ») ou redit (Parler, qui le remplace). */
    void choisirMot(int debut,int fin,boolean majuscule) {
        if(recording!=0 || privateField) return;
        InputConnection c=getCurrentInputConnection();
        if(c==null) return;
        learning.clear();
        c.finishComposingText();
        correction=true;
        majusculeChoisie=majuscule;
        if(!c.setSelection(debut,fin)) correction=false;
        later();
    }

    /** Fin de la correction : le curseur revient à la fin du message, pour continuer à dicter. */
    void finCorrection() {
        correction=correctionEcrite=false;
        InputConnection c=getCurrentInputConnection();
        if(c!=null && !privateField && recording==0) {
            ExtractedText e=c.getExtractedText(new ExtractedTextRequest(),0);
            int fin=-1;
            if(e!=null && e.text!=null) fin=e.startOffset+e.text.length();
            else if(selEnd>=0) {
                CharSequence apres=c.getTextAfterCursor(100000,0);
                fin=selEnd+(apres==null ? 0 : apres.length());
            }
            if(fin>=0) c.setSelection(fin,fin);
        }
        later();
    }

    /** Bouton « Supprimer » : le mot choisi disparaît et le curseur revient à la fin du message. */
    void supprimerMot() {
        effacerMot();
        finCorrection();
    }

    /** Ce que fait « Mot » ou Entrée touché pendant une prise, une fois son texte écrit. */
    static final int APRES_MOT=1,APRES_ENTREE=2;
    private int apresPrise;
    void finirPuis(int suite) {
        if(recording!=2) return;
        apresPrise=suite;
        toggleMic();
    }

    /** Bouton « Mot » de la dictée seule : efface la sélection, sinon le dernier mot. */
    void effacerMot() {
        if(recording!=0 || privateField) return;
        InputConnection c=getCurrentInputConnection();
        if(c==null) return;
        learning.clear();
        CharSequence choisi=c.getSelectedText(0);
        if(choisi!=null && choisi.length()>0) {
            c.beginBatchEdit();
            c.commitText("",1);
            if(correction) {
                // Une seule espace entre les voisins du mot effacé : le mot redit s'y glissera.
                CharSequence g=c.getTextBeforeCursor(1,0),d=c.getTextAfterCursor(1,0);
                boolean espaceAvant=g!=null && g.length()==1 && g.charAt(0)==' ';
                boolean apresVide=d==null || d.length()==0;
                boolean espaceApres=!apresVide && d.charAt(0)==' ';
                if(espaceAvant && (espaceApres || apresVide || ",.;:!?…".indexOf(d.charAt(0))>=0)) c.deleteSurroundingText(1,0);
                else if(espaceApres && (g==null || g.length()==0)) c.deleteSurroundingText(0,1);
            }
            c.endBatchEdit();
        } else {
            CharSequence avant=c.getTextBeforeCursor(200,0);
            int n=Texte.dernierMot(avant==null ? "" : avant.toString());
            if(n>0) c.deleteSurroundingText(n,0);
        }
        if(capitalize && caps!=2) {
            caps=Francais.sentence(left()) ? 1 : 0;
            layout.updateCase();
        }
        later();
    }

    void erase() {
        if(recording!=0) return;
        edited(getCurrentInputConnection(),selStart==selEnd ? selStart-1 : selStart,selEnd,"",false);
        // Android editors implement selection and grapheme-aware deletion for DEL.
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        if(capitalize && caps!=2) {
            caps=Francais.sentence(left()) ? 1 : 0;
            layout.updateCase();
        }
        later();
    }

    void move(boolean right) {
        if(recording!=0) return;
        sendDownUpKeyEvents(right ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
    }

    String actionName() {
        switch(action) {
            case EditorInfo.IME_ACTION_NEXT: return "Suivant";
            case EditorInfo.IME_ACTION_SEARCH: return "Rechercher";
            case EditorInfo.IME_ACTION_GO: return "Accéder";
            case EditorInfo.IME_ACTION_DONE: return "Terminer";
            case EditorInfo.IME_ACTION_SEND: return "Envoyer";
            default: return "Retour à la ligne";
        }
    }
    int actionIcon() {
        return action>1 && action!=EditorInfo.IME_ACTION_PREVIOUS ? R.drawable.fleche : R.drawable.entree;
    }
    boolean sendKey() { return action==EditorInfo.IME_ACTION_SEND; }
    void enter() {
        if(recording!=0) { toggleMic(); return; }
        learning.flush();
        InputConnection c=getCurrentInputConnection();
        if(c!=null && action>1 && c.performEditorAction(action)) return;
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        if(capitalize && caps!=2) { caps=1; layout.updateCase(); }
    }
    void paste() {
        halt();
        learning.clear();
        InputConnection c=getCurrentInputConnection();
        if(!privateField && c!=null) c.performContextMenuAction(android.R.id.paste);
        later();
    }
    void picker() {
        halt();
        getSystemService(InputMethodManager.class).showInputMethodPicker();
    }
    /** Interprète face à face (module Duo). */
    void duo() {
        halt();
        // Duo charge ses propres modèles : libérer ceux de la dictée (dont Parakeet, ~640 Mo).
        ui.removeCallbacks(free);
        voice.unload();
        lecture.libererMaintenant();
        try { startActivity(Duo.intention(this)); } catch(RuntimeException e) { tell("Ouvre Duo depuis l’écran d’accueil."); }
    }
    /** Vocal traduit à envoyer (module Duo). */
    void vocal() {
        halt();
        // Duo charge ses propres modèles : libérer ceux de la dictée (dont Parakeet, ~640 Mo).
        ui.removeCallbacks(free);
        voice.unload();
        lecture.libererMaintenant();
        try { startActivity(Vocal.intention(this)); } catch(RuntimeException e) { tell("Ouvre Duo depuis l’écran d’accueil."); }
    }
    void settings() {
        halt();
        startActivity(new Intent(this,Accueil.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    private void halt() {
        if(recording==0) return;
        voice.cancel();
        resetVoice();
    }
    private void resetVoice() { resetVoice(false); }
    /** {@code garderPanneau} : le panneau de dictée reste ouvert pour la lecture à voix haute. */
    private void resetVoice(boolean garderPanneau) {
        voiceId++;
        if(saisie!=null && target!=null && target==getCurrentInputConnection()) saisie.fermer();
        saisie=null;
        target=null;
        phrase.clear();
        recognized.setLength(0);
        ready.setLength(0);
        recording=0;
        ui.removeCallbacks(free);
        ui.postDelayed(free,MODEL_IDLE_MS);
        if(layout!=null && !garderPanneau) layout.recording(0);
        later();
    }

    private void tell(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    void toggleMic() {
        if(!shown || privateField || recording==3) return;
        if(recording!=0) {
            recording=3;
            voice.stop();
            layout.recording(3);
            return;
        }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            tell("Autorise le micro dans Vivavoix, puis reviens au clavier.");
            settings();
            return;
        }
        target=getCurrentInputConnection();
        if(target==null) return;
        apresPrise=0;
        arreterLecture();
        ui.removeCallbacks(free);
        ui.removeCallbacks(refresh);
        learning.flush();
        learning.clear();
        final int id=++voiceId;
        final String from=source(),to=sortie();
        final boolean french="fr".equals(from);
        final boolean english=french && "en".equals(to);
        final boolean convert=!english && !from.equals(to);
        final boolean useMemory=learn && french && !english;
        final java.io.File pack=french || "en".equals(from) || "es".equals(from) || "de".equals(from)
                ? null : GestionVocale.dossier(this);
        target.finishComposingText();
        // Mot redit pendant une correction : écrit d'un coup à la fin, raccordé à la phrase.
        saisie=new SaisieVocale(target,selStart,selEnd,opt("direct_valide",true) && !correction);
        recognized.setLength(0);
        ready.setLength(0);
        recording=1;
        generation++;
        layout.preparerDictee(english || convert ? from.toUpperCase(java.util.Locale.ROOT)+" → "+to.toUpperCase(java.util.Locale.ROOT)
                : from.toUpperCase(java.util.Locale.ROOT),convert,saisie.direct(),LectureVoix.parle(to) && lecture.disponible());
        layout.recording(1);
        // Pas de relecture intermédiaire dans les champs sans écriture progressive :
        // elle retarderait la relecture finale (revue du 19/12). Le panneau y montre
        // les passages clos.
        voice.start(opt("precis",true),saisie.direct(),french && opt("debit",true),
                ConfigurationVoix.lire(this),english,from,pack,new Voix.Listener() {
            private String initial;
            private String enAttente;
            private boolean traductionEnCours,finEnAttente;
            private final Fil traduit=new Fil();
            private int versionTraduction;

            private boolean actif() {
                return id==voiceId && shown && recording!=0 && target!=null &&
                        target==getCurrentInputConnection();
            }

            @Override public void live() {
                if(actif() && recording==1) {
                    recording=2;
                    layout.recording(2);
                    // Le micro écoute : une vibration, jamais un son que le micro capterait.
                    if(opt("vibrate",true)) layout.root.performHapticFeedback(android.os.Build.VERSION.SDK_INT>=30
                            ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                }
            }

            @Override public void volume(float level) {
                if(recording==2 && id==voiceId) layout.level(level);
            }

            @Override public void words(String raw,boolean end,int pauseMs,int nuance,boolean fiable) {
                if(!actif()) {
                    if(id==voiceId) halt();
                    return;
                }
                if(!end && recording!=2) return;
                if(initial==null) {
                    initial=saisie.avant();
                    phrase.start(convert ? "" : initial);
                }
                // Même ponctuation et mêmes corrections pour l'affichage et
                // pour la fin de prise. Seul un segment clos avance la phrase.
                String formatted=french && !english ? phrase.format(raw,true,pauseMs,nuance)
                        : Multilingue.fragment(english ? "en" : from,raw,convert ? "" : initial,ready);
                if(formatted.isEmpty()) return;
                String text=formatted;
                if(useMemory) {
                    if(phrase.continuation()) text=memory.appliquer("x "+formatted).substring(2);
                    else text=memory.appliquer(formatted);
                }
                if(end) {
                    recognized.append(formatted);
                    ready.append(text);
                    phrase.accept(text);
                }
                layout.transcription(ready.toString(),end ? "" : text);
                if(recording!=2 || !fiable || !saisie.direct()) return;
                String cumul=end ? ready.toString() : ready.toString()+text;
                if(convert) traduireApercu(cumul,end);
                else afficher(cumul,end);
            }

            private void afficher(String texte,boolean valide) {
                if(!saisie.ecrire(texte,valide,false)) {
                    halt();
                    tell("Le champ a changé. Vérifie le message avant de reprendre.");
                }
            }

            // Les autres paires de langues passent par le pack local. Ne
            // jamais insérer la source à la place du texte traduit. Une seule
            // requête active et la plus récente en attente, sans file de retard.
            private void traduireApercu(String texte,boolean segmentClos) {
                if(traductionEnCours) {
                    enAttente=texte;
                    finEnAttente=segmentClos;
                    return;
                }
                traductionEnCours=true;
                int version=++versionTraduction;
                Pont.appeler(Clavier.this,Pont.TRADUIRE,from,to,texte,data->{
                    if(!actif() || recording!=2 || version!=versionTraduction) return;
                    traductionEnCours=false;
                    String resultat=data.getString("text","").trim();
                    if(data.getString("error")==null && !resultat.isEmpty()) layout.traduction(resultat);
                    if(data.getString("error")==null && !resultat.isEmpty() && (segmentClos || enAttente==null)) {
                        // La source d'un segment clos a déjà été relue en entier.
                        // La traduction reste modifiable jusqu'à l'arrêt du micro.
                        String stable=segmentClos ? resultat : traduit.confirmer(resultat,null);
                        if(segmentClos) traduit.reset();
                        if(!stable.isEmpty()) afficher(Multilingue.lier(to,initial,stable),false);
                    }
                    if(actif() && enAttente!=null) {
                        String suite=enAttente;
                        enAttente=null;
                        traduireApercu(suite,finEnAttente);
                    }
                });
            }

            @Override public void done(String problem) {
                String lu=null;
                if(!actif()) {
                    if(id==voiceId) resetVoice();
                    return;
                }
                versionTraduction++;
                enAttente=null;
                if(ready.length()>0 && ((french && !english && !convert) || problem==null)) {
                    String last=phrase.stop(recording==3 && opt("period",true));
                    if(!last.isEmpty()) last=Multilingue.point(from);
                    String text=ready.toString()+last;
                    if(convert) {
                        recording=3;
                        layout.recording(3);
                        Pont.appeler(Clavier.this,Pont.TRADUIRE,from,to,text,data->{
                            if(!actif() || recording!=3) {
                                if(id==voiceId) resetVoice();
                                return;
                            }
                            String result=data.getString("text","").trim();
                            String error=data.getString("error");
                            if(error==null && result.isEmpty()) error="La traduction n’a donné aucun résultat.";
                            if(error==null) {
                                layout.traduction(result);
                                error=insert(Multilingue.lier(to,initial,result),null);
                            }
                            finishVoice(error,error==null ? result : null,to);
                        });
                        return;
                    }
                    String failure=insert(text,useMemory ? recognized.toString()+last : null);
                    if(failure!=null) problem=failure;
                    else lu=text;
                }
                finishVoice(problem,lu,to);
            }
        });
    }

    private String insert(String text,String raw) {
        if(correction) {
            CharSequence apres=target.getTextAfterCursor(64,0);
            text=Texte.raccord(text,saisie.avant(),apres==null ? "" : apres.toString(),majusculeChoisie);
        }
        if(!saisie.ecrire(text,true,true)) return "Vérifie le message. Le champ a changé ou a refusé la fin du texte.";
        if(raw!=null && saisie.debut>=0) {
            learning.begin(target,saisie.debut);
            learning.commit(saisie.debut,raw,text);
        }
        if(saisie.debut>=0) selStart=selEnd=saisie.position();
        if(correction) correctionEcrite=true;
        return null;
    }

    private void finishVoice(String problem) { finishVoice(problem,null,null); }

    /** {@code lu} : texte écrit dans le message, à lire à voix haute dans {@code lang}. */
    private void finishVoice(String problem,String lu,String lang) {
        String texte=lu==null ? "" : lu.trim();
        // Rien d'écrit (rien entendu, champ changé) : « Mot » et Entrée ne font rien, surtout pas un envoi.
        int suite=problem==null && !texte.isEmpty() ? apresPrise : 0;
        apresPrise=0;
        boolean corrigeait=correction;
        // Seulement dans le panneau : il porte le bouton qui arrête la voix.
        boolean lire=suite==0 && !texte.isEmpty() && shown && opt("lire_voix",true) && LectureVoix.parle(lang) &&
                lecture.disponible() && layout!=null && layout.panneauOuvert();
        if(lire && lecture.silencieux()) {
            lire=false;
            if(!silenceSignale) tell("Téléphone en silencieux : la dictée n’est pas relue. Touche 🔊 dans la barre du clavier pour l’écouter.");
            silenceSignale=true;
        }
        resetVoice(lire);
        if(correctionEcrite) finCorrection();
        if(shown && problem!=null) tell(problem);
        else if(shown && !texte.isEmpty() && opt("signaux",true)) signaux.jouer(Signaux.ECRIT);
        if(caps!=2 && shown) {
            caps=capitalize && Francais.sentence(left()) ? 1 : 0;
            layout.updateCase();
        }
        if(shown && suite==APRES_MOT) effacerMot();
        // Pendant une correction, Entrée finit seulement la correction, comme hors dictée.
        else if(shown && suite==APRES_ENTREE && !corrigeait) enter();
        if(lire) lireTexte(texte,lang);
    }

    private void lireTexte(String texte,String lang) {
        dernierLu=texte;
        derniereLangue=lang;
        if(layout==null || !layout.lecture(texte,lecture::niveau)) {
            if(layout!=null) layout.recording(0);
            return;
        }
        if(lecture.volumeNul()) tell("Volume multimédia à zéro : monte le son avec les touches de volume pour entendre la voix.");
        lecture.lire(texte,lang,probleme -> {
            if(layout!=null) layout.finLecture();
            if(probleme!=null && shown) tell(probleme);
        });
    }

    // Boutons du grand panneau de dictée.
    /** ✕ : la prise s'arrête et son texte est retiré du message s'il est encore intact. */
    void annulerDictee() {
        if(recording==0) return;
        boolean retire=saisie!=null && target!=null && target==getCurrentInputConnection() && saisie.annuler();
        voice.cancel();
        resetVoice();
        if(shown && opt("signaux",true)) signaux.jouer(Signaux.ANNULE);
        if(!retire && shown) tell("Dictée annulée. Le message a changé : vérifie le texte déjà écrit.");
    }
    void arreterLecture() {
        lecture.couper();
        if(layout!=null) {
            layout.finLecture();
            layout.lectureMessage(0);
        }
    }
    /** 🔊 de la barre : lit la sélection, sinon tout le message ; un second appui arrête la voix. */
    void ecouterMessage() {
        if(layout==null || !shown || privateField) return;
        if(layout.lectureMessage()) {
            arreterLecture();
            return;
        }
        if(recording!=0) return;
        String texte=texteALire();
        if(texte.isEmpty()) {
            tell("Rien à lire : écris ou dicte d’abord un message.");
            return;
        }
        String lang=texte.equals(dernierLu) && LectureVoix.parle(derniereLangue) ? derniereLangue
                : LectureVoix.parle(source()) ? source() : "fr";
        if(lecture.volumeNul()) tell("Volume multimédia à zéro : monte le son avec les touches de volume pour entendre la voix.");
        layout.lectureMessage(1);
        lecture.lire(texte,lang,() -> { if(layout!=null) layout.lectureMessage(2); },probleme -> {
            if(layout!=null) layout.lectureMessage(0);
            if(probleme!=null && shown) tell(probleme);
        });
    }
    private String texteALire() {
        InputConnection ic=getCurrentInputConnection();
        if(ic==null) return "";
        CharSequence choisi=ic.getSelectedText(0);
        String t=choisi==null ? "" : choisi.toString().trim();
        if(t.isEmpty()) {
            CharSequence avant=ic.getTextBeforeCursor(3000,0),apres=ic.getTextAfterCursor(3000,0);
            t=((avant==null ? "" : avant.toString())+(apres==null ? "" : apres.toString())).trim();
        }
        return Texte.aLire(t,1500);
    }
    void relire() {
        if(dernierLu==null || !shown) return;
        lireTexte(dernierLu,derniereLangue);
    }
    /** Lecture automatique à la validation : oui ou non. Rend le nouvel état. */
    boolean basculerLecture() {
        boolean oui=!opt("lire_voix",true);
        prefs.edit().putBoolean("lire_voix",oui).apply();
        return oui;
    }
}
