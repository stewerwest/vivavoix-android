package fr.parlance.clavier;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import app.getknit.translatenative.TranslateJni;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Consumer;

/** CLD2 local. Aucun historique, aucun indice tiré d’un message précédent. */
final class Detection {
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final String INCONNU="und";
    private Detection() {}

    static void identifier(Context c,String texte,Consumer<String> fin) {
        Pont.enArrierePlan(()->{
            String code=identifier(texte);
            UI.post(()->fin.accept(code));
        });
    }

    private static String identifier(String texte) {
        if(texte==null || texte.codePoints().filter(Character::isLetter).limit(4).count()<4) return INCONNU;
        try {
            if(!Pont.compatible()) return INCONNU;
            String resultat=TranslateJni.nativeDetect(texte.getBytes(StandardCharsets.UTF_8),"");
            String[] champs=resultat.split("\\|");
            String[] premier=champs[0].split(" ")[0].split(":");
            int score=Integer.parseInt(premier[1]);
            if(score<60 || (!"1".equals(champs[1]) && (score<85 || texte.length()<14))) return INCONNU;
            String code=premier[0].toLowerCase(Locale.ROOT);
            if("no".equals(code)) return "nb";
            if("iw".equals(code)) return "he";
            return code.matches("[a-z]{2}")?code:INCONNU;
        } catch(RuntimeException | LinkageError ex) {return INCONNU;}
    }
}
