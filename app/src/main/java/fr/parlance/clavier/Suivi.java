package fr.parlance.clavier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the last voice insertion in the current editor. No surrounding message. */
final class Suivi {
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}'’ʼ\\-‐‑]+");
    private static final Pattern SAFE=Pattern.compile("[\\p{L}\\p{M}'’ʼ\\-‐‑]*");
    private static final Pattern RISK=Pattern.compile("[@#_/\\\\=+%$&~|\\x60<>\\p{N}]|[\\p{L}\\p{M}][.。．][\\p{L}\\p{M}]");
    static final class Mot {
        int start;
        final String source,shown;
        String current;
        boolean inserted,deleted;
        Mot(int start,String source,String shown) {
            this.start=start;this.source=source;this.shown=shown;current=shown;
        }
        int end() {return start+current.length();}
        boolean eligible() {
            if(!Corrections.valid(current) || current.equals(shown)) return false;
            if(current.replace('’','\'').equals(shown.replace('’','\''))) return false;
            // Revenir exactement au mot entendu annule une règle, même par simple effacement.
            if(current.equals(source)) return true;
            // Do not save an abandoned erasure or an appended new word.
            if(!inserted && shown.length()-current.length()>2) return false;
            return deleted || current.length()<=shown.length()+3;
        }
    }

    private final ArrayList<Mot> words=new ArrayList<>();
    private final HashSet<String> seen=new HashSet<>();
    void clear() { words.clear();seen.clear(); }
    boolean first(Mot m) {return seen.add(Corrections.key(m.source));}
    void forget(Mot m) {seen.remove(Corrections.key(m.source));}
    void add(int start,String original,String written) {
        if(start<0 || original==null || written==null) return;
        Matcher a=WORD.matcher(original), b=WORD.matcher(written);
        while(a.find() && b.find()) {
            if(!Corrections.valid(a.group()) || !Corrections.valid(b.group())) continue;
            int lo=b.start(),hi=b.end();
            while(lo>0 && !Character.isWhitespace(written.charAt(lo-1))) lo--;
            while(hi<written.length() && !Character.isWhitespace(written.charAt(hi))) hi++;
            if(RISK.matcher(written).region(lo,hi).find()) continue;
            if(words.size()>=256) words.remove(0);
            words.add(new Mot(start+b.start(),a.group(),b.group()));
        }
    }
    Mot find(int from,int to) {
        if(from<0 || to<from) return null;
        for(Mot w:words) if(from>=w.start && to<=w.end()) return w;
        return null;
    }
    // Mirror only edits issued by this keyboard, within the original word.
    // Unknown or multiword edits invalidate all overlapping spans.
    Mot change(int from,int to,String typed) {
        if(from<0 || to<from || typed==null) {clear();return null;}
        Mot hit=find(from,to);
        String word=typed;
        if(word.endsWith(" ")) word=word.substring(0,word.length()-1);
        int delta=typed.length()-(to-from);
        Mot result=null;
        for(int i=words.size()-1;i>=0;i--) {
            Mot w=words.get(i);
            if(w==hit && SAFE.matcher(word).matches() && !(typed.equals(" ") && from==to)) {
                String s=w.current.substring(0,from-w.start)+word+w.current.substring(to-w.start);
                if(s.length()>80) { words.remove(i);continue; }
                w.inserted|=!word.isEmpty();
                w.deleted|=to>from;
                w.current=s;
                result=w;
            } else if(to<=w.start) w.start+=delta;
            else if(from<w.end() && to>w.start) words.remove(i);
        }
        return result;
    }

    static boolean boundary(char c) {
        return !Character.isLetterOrDigit(c) && "'’ʼ‐‑-_@#\\/".indexOf(c)<0;
    }
}
