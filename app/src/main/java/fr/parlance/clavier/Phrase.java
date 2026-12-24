package fr.parlance.clavier;

/**
 * Join reviewed segments without rewriting a previous insertion. A pause is
 * never a full stop. Only an explicit stop may add the automatic period.
 */
final class Phrase {
    private String previous="";
    private String left="";
    void start(String before) { previous="";left=before; }
    void clear() { start(""); }
    boolean continuation() {
        return !Francais.sentence(previous.isEmpty() ? left : previous);
    }
    String format(String raw,boolean reviewed,int gapMs,int pitch) {
        // Keep spoken punctuation, including an explicit "point final".
        String input=raw;
        boolean explicit=raw.matches("(?isu).*\\bpoint final\\.?\\s*$");
        if(explicit) input=raw.replaceFirst("(?iu)\\s*\\bpoint final\\.?\\s*$","");
        String s=Francais.format(input,previous.isEmpty()?left:"",reviewed,false);
        if(explicit && !s.endsWith(".") && !s.endsWith("?") && !s.endsWith("!")) s+=".";
        if(s.isEmpty() || previous.isEmpty()) return s;
        // A falling pitch favours a comma only when the grammar also permits it.
        int gap=gapMs<=0 ? 0 : Math.max(0,gapMs-160*Integer.signum(pitch));
        return Reprise.lier(previous,s,gap,false);
    }
    void accept(String value) {
        String all=previous+value;
        previous=all.substring(Math.max(0,all.length()-320));
        left="";
    }
    String stop(boolean automatic) {
        if(!automatic || previous.isEmpty()) return "";
        char last=previous.charAt(previous.length()-1);
        return Character.isLetterOrDigit(last) || "»”)".indexOf(last)>=0 ? "." : "";
    }
}
