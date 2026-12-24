package fr.parlance.clavier;

import android.content.Context;
import android.content.SharedPreferences;

/** One local profile per Android user. No recording, transcript or identity. */
final class ConfigurationVoix {
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("rythme_local",Context.MODE_PRIVATE);
    }
    static Profil lire(Context c) {
        SharedPreferences s=prefs(c);
        try {
            Profil p=new Profil(s.getInt("seuil",0),s.getInt("facteur",0),
                    s.getInt("normal",0),s.getInt("rapide",0));
            return p.valide() ? p : Profil.DEFAUT;
        } catch(ClassCastException ignored) {return Profil.DEFAUT;}
    }
    static void appliquer(Context c,Profil p) {
        if(!p.valide()) throw new IllegalArgumentException();
        prefs(c).edit().clear().putInt("seuil",p.seuil).putInt("facteur",p.facteur)
                .putInt("normal",p.habituel).putInt("rapide",p.rapide).apply();
    }
    static void effacer(Context c) {prefs(c).edit().clear().apply();}
}
