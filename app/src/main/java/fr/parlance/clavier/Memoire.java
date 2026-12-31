package fr.parlance.clavier;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Private to this keyboard. Only individual pairs, never sentences or audio. */
final class Memoire {
    static final int OFF=0, CONFIRMER=1, DEUX=2, UNE=3;
    static final int DEFAUT=UNE;
    private static final String MODE="mode", PREFIX="mot.";
    private static final int MAX=500;
    private final SharedPreferences data;
    private final Map<String,Paire> pairs=new HashMap<>();
    private final Map<String,String> active=new HashMap<>();
    private long revision;

    static final class Paire {
        final String source,cible;
        final boolean active;
        Paire(String s,String c,boolean a) {source=s;cible=c;active=a;}
    }

    Memoire(Context ctx) {
        data=ctx.getSharedPreferences("corrections_locales",Context.MODE_PRIVATE);
        revision=-1;
    }

    int mode() { return data.getInt(MODE,DEFAUT); }
    void mode(int value) {
        if(value<OFF || value>UNE) return;
        data.edit().putInt(MODE,value).apply();
    }

    private void load() {
        long now=data.getLong("revision",0);
        if(now==revision) return;
        pairs.clear();
        active.clear();
        for(Map.Entry<String,?> entry:data.getAll().entrySet()) {
            if(!entry.getKey().startsWith(PREFIX) || !(entry.getValue() instanceof String)) continue;
            String[] v=((String)entry.getValue()).split("\\|",-1);
            if(v.length!=3 || !Corrections.expression(v[0]) || !Corrections.expression(v[1])) continue;
            String k=Corrections.key(v[0]);
            if(!entry.getKey().equals(PREFIX+k)) continue;
            Paire p=new Paire(v[0],v[1],"1".equals(v[2]));
            pairs.put(k,p);
            if(p.active) active.put(k,p.cible);
        }
        revision=now;
    }

    List<Paire> liste() {
        load();
        List<Paire> result=new ArrayList<>(pairs.values());
        Collections.sort(result,(a,b)->a.source.compareToIgnoreCase(b.source));
        return result;
    }
    Paire get(String source) { load();return pairs.get(Corrections.key(source)); }

    /** Le mot entendu qu'une règle active a remplacé par {@code cible}, ou null. */
    String entendu(String cible) {
        if(mode()==OFF) return null;
        load();
        String k=Corrections.key(cible);
        for(Paire p:pairs.values()) if(p.active && Corrections.key(p.cible).equals(k)) return p.source;
        return null;
    }

    /** Mots appris qui commencent par {@code prefixe} : noms propres et termes absents du dictionnaire. */
    List<String> appris(String prefixe) {
        List<String> r=new ArrayList<>();
        if(mode()==OFF || prefixe.length()<2) return r;
        load();
        String k=Corrections.key(prefixe);
        for(String c:active.values())
            if(r.size()<3 && !r.contains(c) && !c.equals(prefixe) && Corrections.key(c).startsWith(k)) r.add(c);
        Collections.sort(r);
        return r;
    }

    String appliquer(String text) {
        if(mode()==OFF) return text;
        load();
        return active.isEmpty() ? text : Corrections.apply(text,active);
    }

    private boolean put(Paire p) {
        if(!Corrections.expression(p.source) || !Corrections.expression(p.cible) || p.source.equals(p.cible))
            return false;
        load();
        String key=Corrections.key(p.source);
        if(pairs.size()>=MAX && !pairs.containsKey(key)) return false;
        data.edit().putString(PREFIX+key,p.source+"|"+p.cible+"|"+(p.active?"1":"0"))
                .putLong("revision",revision+1).apply();
        return true;
    }
    boolean retenir(String source,String cible) {
        return put(new Paire(source,cible,true));
    }
    // In the single-edit mode the latest correction takes precedence.
    boolean observer(String source,String cible) {
        int m=mode();
        if(m==OFF || m==CONFIRMER) return false;
        Paire last=get(source);
        if(last!=null && last.active && m!=UNE) return false;
        boolean certain=m==UNE || (last!=null && last.cible.equals(cible));
        return put(new Paire(source,cible,certain));
    }
    void oublier(String source) {
        load();
        data.edit().remove(PREFIX+Corrections.key(source)).putLong("revision",revision+1).apply();
    }
    void effacer() {
        load();
        data.edit().clear().putInt(MODE,mode()).putLong("revision",revision+1).apply();
        pairs.clear();active.clear();
    }
    void restaurer(String source,Paire old) {
        if(old==null) oublier(source); else put(old);
    }
}
