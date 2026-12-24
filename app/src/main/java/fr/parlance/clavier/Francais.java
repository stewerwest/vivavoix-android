package fr.parlance.clavier;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Francais {
    // The recognizer can punctuate a spoken punctuation command on either side.
    // Limit deduplication to the command itself, leaving ordinary text untouched.
    private static final String PUNCT = "(?:\\.{3}|[.,;:?!…])";
    private static final Pattern MARKS = Pattern.compile(
        "(?:("+PUNCT+") *)?\\b(point d['’]interrogation|point d['’]exclamation|points? de suspension|point[- ]virgule|deux[- ]points|à la ligne|nouvelle ligne|virgule)\\b(?: *"+PUNCT+")?",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern INITIAL_A = Pattern.compile("a (?:part|demain)\\b",Pattern.CASE_INSENSITIVE);
    // At least three isolated consonants. Never join free-standing words
    // such as « a », « à », « y » or letters attached to apostrophes.
    private static final Pattern INITIALS = Pattern.compile(
        "(?<![\\p{L}\\p{M}\\p{N}'’_-])(?i:[b-df-hj-np-tv-xz](?: [b-df-hj-np-tv-xz]){2,7})(?![\\p{L}\\p{M}\\p{N}'’_-])");

    private static String initials(String s) {
        Matcher m=INITIALS.matcher(s);
        StringBuffer b=new StringBuffer();
        while(m.find()) m.appendReplacement(b,m.group().replace(" ","").toUpperCase(Locale.ROOT));
        m.appendTail(b);
        return b.toString();
    }
    static String prefix(String left) {
        int i=left.length();
        while(i>0) {
            char c=left.charAt(i-1);
            if(!Character.isLetter(c) && "'’-".indexOf(c)<0) break;
            i--;
        }
        return left.substring(i);
    }

    static boolean sentence(String left) {
        for(int i=left.length()-1;i>=0;i--) {
            char c=left.charAt(i);
            if(c=='\n' || c=='\r') return true;
            if(!Character.isWhitespace(c)) return ".!?…".indexOf(c)>=0;
        }
        return true;
    }

    static String format(String raw,String left,boolean end,boolean period) {
        String s=raw.trim().replaceAll("\\s+"," ")
                .replaceAll("\\s*['’]\\s*","’").replaceAll("\\s*-\\s*","-");
        s=Tirets.remettre(s);
        if(s.isEmpty()) return "";
        // Zipformer emits all caps. The second pass already recovers case and names.
        if(s.equals(s.toUpperCase(Locale.FRENCH)) && !s.matches("(SMS|TGV|TV|USB|GPS|SNCF|RER|SAV|OK|CV|PDF|PSG)[.!?]?"))
            s=s.toLowerCase(Locale.FRENCH);
        if(!end || !period) s=s.replaceFirst("(?<!\\.)\\.$","");
        if(s.isEmpty()) return "";
        if(end) s=initials(s);
        s=s.replaceAll("(?i)\\bwhat[s’']?\\s*app\\b","WhatsApp")
                .replaceAll("(?i)\\bwi-fi\\b","Wi-Fi");
        Matcher m=MARKS.matcher(s);
        StringBuffer b=new StringBuffer();
        while(m.find()) {
            String key=m.group(2).toLowerCase(Locale.FRENCH).replace('-',' ');
            String mark=key.endsWith("interrogation") ? "?" : key.endsWith("exclamation") ? "!" :
                    key.endsWith("suspension") ? "…" : key.equals("point virgule") ? ";" :
                    key.equals("deux points") ? ":" : key.equals("virgule") ? "," : "\n";
            if(mark.equals("\n")) {
                // Keep a genuine sentence ending immediately before a line break.
                String prior=m.group(1);
                if(prior!=null && !prior.equals(",")) mark=prior+mark;
            } else if(m.end()<s.length() && Character.isLetter(s.charAt(m.end()))) {
                mark+=" ";
            }
            m.appendReplacement(b,mark);
        }
        m.appendTail(b);
        s=b.toString().replaceAll(" *\\n *","\n")
                .replaceAll(" +([,…])","$1")
                .replaceAll("([,;:?!…])\\.","$1")
                .replaceAll("(?<=[\\p{L}\\d»)])([?!;])"," $1")
                .replaceAll("(?<=\\p{L}):(?= |$)"," :");
        StringBuilder text=new StringBuilder();
        char previous=left.isEmpty() ? ' ' : left.charAt(left.length()-1);
        if (!Character.isWhitespace(previous) && "’'(-«".indexOf(previous)<0 &&
                ",.\n…".indexOf(s.charAt(0))<0) text.append(' ');
        boolean upper=sentence(left);
        for(int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            if(upper && Character.isLetter(c)) {
                c=Character.toUpperCase(c);
                if(c=='A' && INITIAL_A.matcher(s).region(i,s.length()).lookingAt()) c='À';
                upper=false;
            }
            else if(".?!…\n".indexOf(c)>=0) upper=true;
            text.append(c);
        }
        if(end && period && Character.isLetterOrDigit(s.charAt(s.length()-1))) text.append('.');
        return text.toString();
    }
}
