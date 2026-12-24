package fr.parlance.clavier;

/** Join final segments without applying the French dictionary to foreign text. */
final class Multilingue {
    private Multilingue() {}

    static String point(String code) {
        switch(code) {
            case "zh":case "ja":return "。";
            case "hi":case "ne":case "bn":case "mr":return "।";
            case "ur":return "۔";
            default:return ".";
        }
    }

    static String lier(String code,String before,String text) {
        if(before.isEmpty() || text.isEmpty() || "ja".equals(code) || "zh".equals(code) ||
                "th".equals(code) || "km".equals(code) || "lo".equals(code)) return text;
        char end=before.charAt(before.length()-1);
        return Character.isWhitespace(end) || Character.isSpaceChar(end) || "('/’[«-".indexOf(end)>=0 ||
                ",.;:?!%…)]}،؟。".indexOf(text.charAt(0))>=0 ? text : " "+text;
    }

    static String fragment(String code,String raw,String initial,StringBuilder previous) {
        String before=previous.length()==0 ? initial : previous.substring(Math.max(0,previous.length()-64));
        if("en".equals(code)) return Anglais.format(raw,before,previous.length()!=0);
        String s=raw.trim();
        if(!s.isEmpty() && ".。।۔".indexOf(s.charAt(s.length()-1))>=0 && !s.endsWith(".."))
            s=s.substring(0,s.length()-1).trim();
        return lier(code,before,s);
    }
}
