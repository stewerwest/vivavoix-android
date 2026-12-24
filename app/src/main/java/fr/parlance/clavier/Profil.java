package fr.parlance.clavier;

import java.util.Arrays;

/** Per-user tempo calibration, kept independent of Android and of the neural models. */
final class Profil {
    static final int N=6, NORMALES=2, STANDARD=150;
    static final int[] ESSAIS={100,108,114,120};
    static final Profil DEFAUT=new Profil(STANDARD,114,0,0);
    final int seuil,facteur,habituel,rapide;
    Profil(int seuil,int facteur,int habituel,int rapide) {
        this.seuil=seuil;this.facteur=facteur;this.habituel=habituel;this.rapide=rapide;
    }
    boolean valide() {
        return seuil>=110 && seuil<=230 && indice(facteur)>=0 &&
                habituel>=35 && habituel<=500 && rapide>=35 && rapide<=500;
    }
    int facteur(int densite) {return densite>=seuil ? facteur : 100;}
    static int indice(int pct) {
        for(int i=0;i<ESSAIS.length;i++) if(ESSAIS[i]==pct) return i;
        return -1;
    }

    /** No text, recording or neural features leave the temporary scoring pass. */
    static final class Mesure {
        final int densite,mots,mpm;
        final int[] erreurs;
        Mesure(int densite,int mots,int mpm,int[] erreurs) {
            this.densite=densite;this.mots=mots;this.mpm=mpm;this.erreurs=erreurs.clone();
        }
        boolean utilisable() {
            if(mpm<35 || mpm>500 || mots<5 || erreurs.length!=ESSAIS.length) return false;
            int best=Integer.MAX_VALUE;
            for(int e:erreurs) { if(e<0) return false;best=Math.min(best,e); }
            return best<=mots/2;
        }
        int erreur(Profil p) {return erreurs[indice(p.facteur(densite))];}
    }

    static final class Bilan {
        final Profil profil;
        final int avant,apres,mots;
        Bilan(Profil p,int a,int b,int n) { profil=p;avant=a;apres=b;mots=n; }
    }

    private static int mediane(Mesure[] samples,int lo,int hi,boolean words) {
        int[] values=new int[hi-lo];
        int n=0;
        for(int i=lo;i<hi;i++) {
            int v=words ? samples[i].mpm : samples[i].densite;
            if(v>0) values[n++]=v;
        }
        if(n==0) return 0;
        Arrays.sort(values,0,n);
        return (values[n/2]+values[(n-1)/2]+1)/2;
    }

    // Only the standard threshold and one threshold based on the speaker's
    // normal/fast medians are considered. No search for individual phrases.
    static Bilan apprendre(Mesure[] samples) {
        if(samples==null || samples.length!=N) throw new IllegalArgumentException();
        int words=0,base=0;
        for(Mesure m:samples) {
            if(m==null || !m.utilisable()) throw new IllegalArgumentException();
            words+=m.mots;
            base+=m.erreur(DEFAUT);
        }
        int normal=mediane(samples,0,NORMALES,true), fast=mediane(samples,NORMALES,N,true);
        int lent=mediane(samples,0,NORMALES,false), vite=mediane(samples,NORMALES,N,false);
        int seuil=STANDARD;
        if(lent>0 && vite>=lent+12 && fast>=normal+8)
            seuil=Math.max(110,Math.min(230,(lent+vite+1)/2));
        int best=base,rank=Integer.MAX_VALUE;
        Profil result=new Profil(STANDARD,114,normal,fast);
        for(int cut:new int[]{seuil,STANDARD}) for(int factor:ESSAIS) {
            Profil p=new Profil(cut,factor,normal,fast);
            int total=0,ordinary=0,changed=0,wins=0;
            for(int i=0;i<N;i++) {
                Mesure m=samples[i];
                int e=m.erreur(p),delta=e-m.erreur(DEFAUT);
                total+=e;
                if(i<NORMALES) ordinary+=delta;
                if(delta<0) wins++;
                if(p.facteur(m.densite)!=DEFAUT.facteur(m.densite)) changed++;
            }
            // Avoid fitting a constant to just one lucky recognition. On ties
            // keep the proven stretching factor unless it hurts the sample.
            if(ordinary>0 || total>best) continue;
            if(factor!=114 && (changed<2 || total>=base || (wins<2 && base-total<2))) continue;
            int penalty=(factor==114 ? 0 : 20+Math.abs(factor-114))+(cut==seuil ? 0 : 1);
            if(total<best || penalty<rank) {
                best=total;rank=penalty;result=p;
            }
        }
        return new Bilan(result,base,best,words);
    }
}
