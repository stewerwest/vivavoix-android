package fr.parlance.clavier;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import app.getknit.translatenative.TranslateJni;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

/** One native model at a time, never on the keyboard or microphone threads. */
final class Pont {
    static final int LISTE=1, INSTALLER=2, SUPPRIMER=3, TRADUIRE=4;
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ExecutorService FILE=file();
    private static final ExecutorService RESEAU=file();
    private static final AtomicBoolean MODIFICATION=new AtomicBoolean();
    private static final Runnable VEILLE=()->FILE.execute(Pont::liberer);
    private static Packs catalogue;
    private static String direction;
    private static long moteur;

    private Pont() {}
    interface Reponse {void resultat(Bundle data);}

    private static ExecutorService file() {
        return new ThreadPoolExecutor(0,1,25,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    }

    static boolean compatible() {return Build.VERSION.SDK_INT>=29 && TranslateJni.available();}
    static void enArrierePlan(Runnable t) {FILE.execute(t);}
    static void liste(Context c,Reponse cb) {appeler(c,LISTE,null,null,null,cb);}
    static void francais(Context c,String langue,String texte,Reponse cb) {appeler(c,TRADUIRE,langue,"fr",texte,cb);}

    static void appeler(Context c,int action,String source,String cible,String texte,Reponse cb) {
        appeler(c,action,source,cible,texte,p->{},cb);
    }

    static void appeler(Context c,int action,String source,String cible,String texte,IntConsumer progression,Reponse cb) {
        Context app=c.getApplicationContext();
        FILE.execute(()->{
            if(!compatible()) {
                erreur(cb,"La traduction de texte nécessite un appareil compatible sous Android 10 ou plus récent.");
                return;
            }
            try {
                if(catalogue==null) catalogue=new Packs(app);
                if(action==TRADUIRE) {
                    if(texte==null || texte.trim().isEmpty() || texte.length()>65536 || source==null || source.equals(cible)) {
                        erreur(cb,"Vérifie le texte et les langues choisies.");
                    } else if(!catalogue.present(source) || !catalogue.present(cible)) {
                        erreur(cb,"Installe les langues de départ et d’arrivée dans Vivavoix.");
                    } else {
                        String pivot="en".equals(source)?texte:traduire(source,"en",texte);
                        String finalise="en".equals(cible)?pivot:traduire("en",cible,pivot);
                        Bundle resultat=new Bundle();
                        resultat.putString("text",finalise);
                        UI.post(()->cb.resultat(resultat));
                    }
                } else if(action==LISTE) inventaire(cb);
                else if(!MODIFICATION.compareAndSet(false,true)) erreur(cb,"Un pack est déjà en cours de modification.");
                else if(action==INSTALLER) {
                    RESEAU.execute(()->{
                        try {
                            catalogue.installer(cible,Packs::telecharger,p->UI.post(()->progression.accept(p)));
                            FILE.execute(()->inventaire(cb));
                        } catch(Exception e) {
                            erreur(cb,"Installation impossible. Vérifie la connexion et l’espace disponible.");
                        } finally {MODIFICATION.set(false);}
                    });
                } else {
                    try {
                        liberer();
                        catalogue.supprimer(cible);
                        inventaire(cb);
                    } finally {MODIFICATION.set(false);}
                }
            } catch(Exception | LinkageError | OutOfMemoryError ex) {
                liberer();
                erreur(cb,"Traitement local impossible. Vérifie les packs et réessaie.");
            }
        });
    }

    private static void inventaire(Reponse cb) {
        Bundle d=new Bundle();
        d.putStringArrayList("installed",catalogue.langues(true));
        d.putStringArrayList("supported",catalogue.langues(false));
        for(String code:d.getStringArrayList("supported"))
            if(!"en".equals(code)) d.putInt(code,Math.round(catalogue.taille(code)/1000000f));
        UI.post(()->cb.resultat(d));
    }

    private static void erreur(Reponse cb,String cause) {
        Bundle d=new Bundle();
        d.putString("error",cause);
        UI.post(()->cb.resultat(d));
    }

    private static String traduire(String de,String vers,String texte) throws IOException {
        String paire=de+"-"+vers;
        if(!paire.equals(direction)) {
            liberer();
            File dir=catalogue.dossier("en".equals(de)?vers:de);
            File modele=new File(dir,paire+".model");
            moteur=TranslateJni.nativeLoad(modele.getPath(),new File(dir,paire+".vocab").getPath(),
                    new File(dir,paire+".lex").getPath(),6,Packs.profondeur(modele));
            if(moteur==0) throw new IOException();
            direction=paire;
        }
        UI.removeCallbacks(VEILLE);
        try {
            byte[] resultat=TranslateJni.nativeTranslate(moteur,texte.getBytes(StandardCharsets.UTF_8));
            if(resultat==null || resultat.length==0) throw new IOException();
            String traduction=new String(resultat,StandardCharsets.UTF_8).trim();
            if(traduction.isEmpty()) throw new IOException();
            return traduction;
        } finally {UI.postDelayed(VEILLE,20000L);}
    }

    private static void liberer() {
        UI.removeCallbacks(VEILLE);
        if(moteur!=0) TranslateJni.nativeFree(moteur);
        moteur=0;
        direction=null;
    }
}
