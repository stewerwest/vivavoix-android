package fr.parlance.clavier;

import android.os.Handler;
import android.view.inputmethod.InputConnection;

/** Connect only locally issued edits of committed voice words to the dictionary. */
final class Apprentissage {
    interface Afficher { void barre(String label,String action,Runnable onAction,Runnable dismiss); }
    private final Memoire mem;
    private final Handler ui;
    private final Afficher view;
    private final Suivi track=new Suivi();
    private Suivi.Mot editing,notice;
    private Memoire.Paire old;
    private boolean stored;
    private InputConnection field;
    private int start=-1,end=-1;
    private final Runnable save=this::save;
    private final Runnable expire=this::clear;
    private final Runnable hide=this::hide;

    Apprentissage(Memoire m,Handler h,Afficher v) { mem=m;ui=h;view=v; }

    void begin(InputConnection c,int at) {
        clear();
        if(at>=0 && mem.mode()!=Memoire.OFF) {
            field=c; start=end=at;
            ui.postDelayed(expire,180000);
        }
    }

    void commit(int at,String original,String shown) {
        if(field==null) return;
        track.add(at,original,shown);
        start=end=at+shown.length();
        ui.removeCallbacks(expire);
        ui.postDelayed(expire,180000);
    }
    void cursor(int a,int b) {
        if(field==null) return;
        start=Math.min(a,b);end=Math.max(a,b);
        if(editing!=null && (start<editing.start || start>editing.end())) {
            ui.removeCallbacks(save);
            ui.postDelayed(save,90);
        }
    }

    // Only the edited word and minimal adjacent boundaries are compared. Nothing
    // from the editor is stored. Unsupported or stale editors fail closed.
    private boolean matches(Suivi.Mot w) {
        if(field==null || start<0 || end-start>80 || start<w.start-80 || end>w.end()+80) return false;
        int n=Math.max(0,start-w.start)+1;
        int k=Math.max(0,w.end()-end)+1;
        CharSequence l=field.getTextBeforeCursor(n,0),r=field.getTextAfterCursor(k,0);
        if(l==null || r==null || l.length()>n || r.length()>k) return false;
        CharSequence selected=end>start ? field.getSelectedText(0) : "";
        if(selected==null || selected.length()!=end-start) return false;
        String s=l.toString()+selected.toString()+r.toString();
        int a=w.start-start+l.length(),b=a+w.current.length();
        if(a<0 || b>s.length() || !s.regionMatches(a,w.current,0,w.current.length())) return false;
        return (a==0 || Suivi.boundary(s.charAt(a-1))) &&
               (b==s.length() || Suivi.boundary(s.charAt(b)));
    }

    // Call before sending the key to Android. The candidate must also match
    // the real editor after the batch before it may be remembered.
    void edit(InputConnection c,int from,int to,String text,boolean complete) {
        if(field==null) return;
        if(c!=field || mem.mode()==Memoire.OFF || from<0 || to<from) {clear();return;}
        Suivi.Mot w=track.find(from,to);
        if(w!=null && editing!=w && !matches(w)) {clear();return;}
        if(editing!=null && editing!=w) save();
        boolean separator=from==to && (text.equals(" ") || text.matches("[.,?!;:]"));
        if(!separator && w!=null && notice==w) {
            // Continuing the same word invalidates an intermediate spelling.
            if(stored) {mem.restaurer(w.source,old);track.forget(w);}
            hide();
        }
        Suivi.Mot changed=track.change(from,to,text);
        start=end=from+text.length();
        if(changed!=null) editing=changed;
        if(editing!=null) {
            ui.removeCallbacks(save);
            ui.postDelayed(save,separator || complete ? 90 : 1550);
        }
    }

    void flush() {
        if(editing!=null) save();
    }
    private void save() {
        ui.removeCallbacks(save);
        Suivi.Mot w=editing;
        if(w==null) return;
        if(!w.eligible() || !matches(w) || mem.mode()==Memoire.OFF) return;
        editing=null;
        if(!track.first(w)) return;
        hide();
        notice=w;
        old=mem.get(w.source);
        if(w.current.equals(w.source) && old!=null && old.active) {
            if(mem.mode()==Memoire.UNE) {
                mem.oublier(w.source);stored=true;undo("Règle supprimée");return;
            }
        } else if(Corrections.courant(w.source)) {
            // Correction ponctuelle : le texte est déjà bon, rien à retenir.
            hide();return;
        } else if(mem.observer(w.source,w.current)) {
            stored=true;
            Memoire.Paire next=mem.get(w.source);
            if(next!=null && next.active) {undo("Correction retenue");return;}
        }
        view.barre("Mot corrigé","Mémoriser",()->{
            if(notice!=w || mem.mode()==Memoire.OFF) return;
            if(w.current.equals(w.source)) mem.oublier(w.source);
            else if(!mem.retenir(w.source,w.current)) {
                view.barre("Mémoire pleine","Fermer",this::hide,this::hide);
                return;
            }
            stored=true;
            undo(w.current.equals(w.source) ? "Règle supprimée" : "Correction retenue");
        },()->{if(notice==w && stored) mem.restaurer(w.source,old);hide();});
        timer();
    }
    private void undo(String label) {
        final Suivi.Mot w=notice;
        view.barre(label,"Annuler",()->{
            if(notice!=w || !stored) return;
            mem.restaurer(w.source,old);
            hide();
        },this::hide);
        timer();
    }
    private void timer() {
        ui.removeCallbacks(hide);
        ui.postDelayed(hide,10000);
    }
    private void hide() {
        ui.removeCallbacks(hide);
        old=null;notice=null;stored=false;
        view.barre(null,null,null,null);
    }
    void clear() {
        ui.removeCallbacks(save);
        ui.removeCallbacks(expire);
        track.clear();
        field=null;editing=null;
        start=end=-1;
        hide();
    }
}
