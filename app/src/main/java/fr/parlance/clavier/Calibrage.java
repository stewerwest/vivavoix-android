package fr.parlance.clavier;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Arrays;
import java.util.concurrent.*;
import static fr.parlance.clavier.Ui.ALL;

/** The microphone can only start from a tap in the foreground. */
public final class Calibrage extends Ecran {
    private static final String[] PHRASES={
        "Je te rappelle ce soir dès que je rentre à la maison.",
        "Si tu veux, on peut se retrouver devant la gare après le travail.",
        "Je suis dans le métro, je t’envoie un message dès que je sors.",
        "Est-ce que tu peux me dire à quelle heure tu passes demain matin ?",
        "J’ai presque fini ce que je fais, j’arrive dans quelques minutes.",
        "On s’était dit qu’on irait chercher les enfants avant de faire les courses."
    };
    private final Profil.Mesure[] samples=new Profil.Mesure[Profil.N];
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Direct engine;
    private volatile Prise active;
    private boolean listening;
    private int index;
    private TextView title,hint,sentence,status,cta,back,reset;
    private ProgressBar bar,volume;
    private Profil.Bilan bilan;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        navigation("Calibrer ma voix");
        title=u.text("",20,u.ink,true);u.add(page,title,14);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(Profil.N);u.add(page,bar,ALL,u.dp(12),0,8);
        hint=u.text("",16,u.muted,false);u.add(page,hint,12);
        sentence=u.text("",22,u.ink,true);sentence.setLineSpacing(u.dp(4),1);
        sentence.setBackground(u.bg(u.paper,20));int pad=u.dp(18);
        sentence.setPadding(pad,pad,pad,pad);u.add(page,sentence,16);
        volume=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        volume.setMax(100);u.add(page,volume,ALL,u.dp(12),0,12);
        status=u.text("",14,u.muted,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(page,status,8);
        cta=u.button("",u.bouton,u.boutonTexte,v->action());
        u.pictogramme(cta,R.drawable.i_voix,u.boutonTexte);
        u.add(page,cta,14);
        back=u.button("",u.tint,u.accent,v->retry());u.add(page,back,10);
        reset=u.button("Effacer mon profil",0,u.live,v->forget());u.add(page,reset,10);
        u.add(page,u.text("Tes prises restent en mémoire le temps du calcul. Seuls tes deux débits et les réglages choisis sont enregistrés quand tu appliques le profil. Le dictionnaire de corrections reste séparé.",13,u.muted,false),16);
        render();
    }

    private void render() {
        volume.setVisibility(View.GONE);
        bar.setProgress(index);
        reset.setVisibility(index==0 && ConfigurationVoix.lire(this).valide() ? View.VISIBLE : View.GONE);
        back.setVisibility(index>0 ? View.VISIBLE : View.GONE);
        back.setText("Relire la phrase précédente");
        cta.setEnabled(true);cta.setAlpha(1f);
        if(index==Profil.N) {
            title.setText("Ton profil est prêt");
            hint.setText("Sur les six phrases lues, voici les débits estimés en mots par minute.");
            sentence.setText("Habituel   "+bilan.profil.habituel+"\nRapide      "+bilan.profil.rapide);
            String result=bilan.avant==bilan.apres ?
                "Même nombre d’erreurs avec les deux réglages. Le bénéfice sur ta voix reste à vérifier." :
                "Sur "+bilan.mots+" mots, le réglage choisi fait "+bilan.apres+" erreur(s), contre "+bilan.avant+" avec le réglage standard. Ce résultat porte sur ces phrases seulement.";
            status.setText(result);
            cta.setText("Utiliser ce profil");
        } else {
            title.setText("Phrase "+(index+1)+" sur "+Profil.N);
            hint.setText(index<Profil.NORMALES ?
                "Lis la phrase à ton rythme habituel. Touche le bouton puis attends « En écoute »." :
                "Lis à ton débit rapide habituel, comme dans un message à un proche. Attends « En écoute ».");
            sentence.setText(PHRASES[index]);
            status.setText(index==0 ? "Deux phrases à ton rythme puis quatre rapides. Tu disposes de 14 secondes par prise." :
                    "La phrase précédente est validée. Touche le bouton pour la suivante.");
            cta.setText("Démarrer le micro");
        }
    }

    private void action() {
        if(bilan!=null) {
            ConfigurationVoix.appliquer(this,bilan.profil);
            getSharedPreferences("options",MODE_PRIVATE).edit().putBoolean("precis",true).putBoolean("debit",true).apply();
            android.widget.Toast.makeText(this,"Profil activé pour tes prochaines transcriptions.",android.widget.Toast.LENGTH_SHORT).show();
            finish();return;
        }
        if(active!=null) {
            if(listening) {
                listening=false;active.terminer();
                cta.setEnabled(false);cta.setAlpha(.6f);status.setText("Vérification de la prise…");
                cta.setText("Analyse en cours");
            }
            return;
        }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},14);return;
        }
        Voix.libererSiInactif();
        Prise current=new Prise();active=current;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.setText("Préparation du micro…");
        reset.setVisibility(View.GONE);
        back.setText("Annuler cette prise");back.setVisibility(View.VISIBLE);
        cta.setEnabled(false);cta.setAlpha(.6f);
        volume.setProgress(0);volume.setVisibility(View.VISIBLE);
        final int item=index;
        worker.execute(()->runTake(current,item));
    }
    private void runTake(Prise current,int item) {
        float[] pcm=null;
        try {
            pcm=current.lire(new Prise.Etat() {
                public void pret() {publish(current,()->{
                    listening=true;status.setText("En écoute · lis la phrase puis arrête le micro.");
                    cta.setEnabled(true);cta.setAlpha(1f);cta.setText("J’ai terminé");
                    cta.requestRectangleOnScreen(new android.graphics.Rect(0,0,cta.getWidth(),cta.getHeight()));
                });}
                public void niveau(float rms) {publish(current,()->volume.setProgress(Math.min(100,(int)(rms*1500))));}
            });
            if(active!=current) return;
            publish(current,()->{
                volume.setVisibility(View.GONE);
                status.setText("Micro coupé. Préparation de la comparaison…");
            });
            if(engine==null) engine=new Direct(getAssets(),Puissance.grandModele(this));
            Profil.Mesure m=engine.calibrer(PHRASES[item],pcm,()->active!=current,
                n->publish(current,()->status.setText("Micro coupé · comparaison "+n+" sur "+Profil.ESSAIS.length)));
            if(m==null || !m.utilisable()) {
                error(current,"Phrase difficile à reconnaître. Lis tous les mots dans un endroit calme et recommence.");return;
            }
            publish(current,()->{
                cancel();
                samples[item]=m;
                index=item+1;
                if(index==Profil.N) {
                    bilan=Profil.apprendre(samples);worker.execute(this::release);
                }
                render();scroll.smoothScrollTo(0,0);
            });
        } catch(Prise.Probleme ex) {error(current,ex.getMessage());}
          catch(CancellationException ignored) { /* discarded locally */ }
          catch(Exception | OutOfMemoryError | LinkageError ex) {
            release();error(current,"L’analyse n’a pas abouti. Ferme les autres applications et réessaie.");
        } finally {if(pcm!=null) Arrays.fill(pcm,0);}
    }
    private void release() {
        if(engine!=null) { engine.release();engine=null; }
    }
    private void publish(Prise current,Runnable f) {
        ui.post(()->{if(active==current && !isFinishing() && !isDestroyed()) f.run();});
    }
    private void error(Prise current,String text) {
        publish(current,()->{cancel();render();status.setText(text);});
    }
    private void cancel() {
        Prise current=active;
        active=null;listening=false;
        if(current!=null) current.annuler();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void retry() {
        if(active!=null) {cancel();render();status.setText("Prise annulée.");return;}
        if(index>0){samples[--index]=null;bilan=null;render();}
    }
    private void forget() {
        new AlertDialog.Builder(this).setTitle("Effacer le profil de débit ?")
            .setMessage("Vivavoix utilisera les réglages standard et gardera tes corrections de mots.")
            .setNegativeButton("Annuler",null).setPositiveButton("Effacer",(d,i)->{
                ConfigurationVoix.effacer(this);render();status.setText("Profil effacé.");
            }).show();
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] r) {
        super.onRequestPermissionsResult(req,p,r);
        if(req==14)status.setText(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED ?
                "Micro autorisé. Touche Démarrer le micro pour commencer." :
                "Le micro est nécessaire. Tu peux l’autoriser dans les paramètres de Vivavoix.");
    }
    @Override protected void onPause() {
        if(active!=null){cancel();render();status.setText("Prise interrompue. Recommence quand tu es prêt.");}
        super.onPause();
    }
    @Override protected void onStop() {worker.execute(this::release);super.onStop();}
    @Override protected void onDestroy() {
        cancel();ui.removeCallbacksAndMessages(null);worker.shutdown();super.onDestroy();
    }
}
