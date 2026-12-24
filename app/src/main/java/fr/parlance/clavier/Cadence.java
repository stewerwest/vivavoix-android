package fr.parlance.clavier;

/** WSOLA mono 16 kHz. Allonge dans le temps sans changer la fréquence d'échantillonnage. */
final class Cadence {
    private Cadence() {}
    private static final int PAS=320, FONDU=192, RAYON=112;

    static float[] ralentir(float[] x) { return allonger(x,114); }

    // Conservative text density from the first pass, before the final
    // recognizer runs. Discard only the quiet margins for this estimate.
    static boolean rapide(String draft,float[] x) {
        return densite(draft,x)>=150;
    }

    // Tenths of letters per second, with the same word-based lower bound
    // used in 1.3. Zero means that there is not enough reliable evidence.
    static int densite(String draft,float[] x) {
        if(draft==null || draft.length()<21 || x==null || x.length<32000) return 0;
        int letters=0,words=0;
        boolean space=true;
        for(int i=0;i<draft.length();i++) {
            char c=draft.charAt(i);
            if(Character.isWhitespace(c)) space=true;
            else if(Character.isLetter(c)) {
                letters++;
                if(space) words++;
                space=false;
            }
        }
        if(words<5 || letters<18) return 0;
        float max=0;
        for(float s:x) max=Math.max(max,Math.abs(s));
        if(max<0.002f) return 0;
        int a=0,z=x.length;
        float threshold=max*0.04f;
        while(a<z && Math.abs(x[a])<threshold) a++;
        while(z>a && Math.abs(x[z-1])<threshold) z--;
        int heard=Math.max(24000,z-a-6400); // Last draft trails actual speech.
        return (int)(Math.max(letters*960000L,words*4000000L)/(heard*6L));
    }

    static float[] allonger(float[] x,int pct) {
        if(x==null || x.length<1600 || pct<=100 || pct>125) return x;
        int taille=(x.length*pct+50)/100;
        float[] y=new float[taille];
        System.arraycopy(x,0,y,0,PAS+FONDU);
        for(int p=PAS;p<taille;p+=PAS) {
            int n=Math.min(PAS+FONDU,taille-p);
            int pos=(p*100+pct/2)/pct;
            boolean fin=p+PAS+FONDU>=taille;
            int k=fin ? x.length-n : chercher(x,y,p,Math.min(x.length-n,pos),x.length-n);
            for(int j=0;j<FONDU;j++) {
                float a=(j+1f)/(FONDU+1);
                y[p+j]+=(x[k+j]-y[p+j])*a;
            }
            System.arraycopy(x,k+FONDU,y,p+FONDU,n-FONDU);
            if(fin) break;
        }
        return y;
    }

    private static int chercher(float[] x,float[] y,int p,int pos,int limite) {
        double cible=0;
        for(int j=0;j<FONDU;j+=2) cible+=y[p+j]*y[p+j];
        if(cible<1e-5) return pos;
        double meilleur=-2;
        int choix=pos;
        for(int passe=0;passe<=1;passe++) {
            int centre=passe==0?pos:choix, rayon=passe==0?RAYON:2;
            int fin=Math.min(limite,centre+rayon);
            for(int i=Math.max(0,centre-rayon);i<=fin;i+=2-passe) {
                float somme=0,energie=0;
                for(int j=0;j<FONDU;j+=2) {
                    float s=x[i+j];
                    somme+=s*y[p+j];
                    energie+=s*s;
                }
                double score=somme/Math.sqrt(cible*energie+1e-16)-0.0007*Math.abs(i-pos);
                if(score>meilleur) { meilleur=score;choix=i; }
            }
        }
        return choix;
    }
}
