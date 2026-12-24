package fr.parlance.clavier;

import java.util.Arrays;

/** Transient mono audio. Trim the time spent reaching for the stop button. */
final class Echantillon implements AutoCloseable {
    private static final int HZ=16000;
    final float[] son;
    final int duree;
    private Echantillon(float[] a,int n) {son=a;duree=n;}

    int rythme(int mots) {return Math.round(mots*60f*HZ/duree);}

    static Echantillon extraire(float[] audio) {
        if(audio==null || audio.length<HZ || audio.length>14*HZ) return null;
        final int pas=320;
        float[] rms=new float[audio.length/pas];
        float max=0;
        int clipped=0;
        for(int i=0;i<rms.length;i++) {
            double e=0;
            for(int j=i*pas;j<(i+1)*pas;j++) {
                float v=audio[j];
                if(!Float.isFinite(v) || Math.abs(v)>1.01f) return null;
                if(Math.abs(v)>=0.995f) clipped++;
                e+=v*v;
            }
            rms[i]=(float)Math.sqrt(e/pas);
            max=Math.max(max,rms[i]);
        }
        for(int i=rms.length*pas;i<audio.length;i++) {
            float v=audio[i];
            if(!Float.isFinite(v) || Math.abs(v)>1.01f) return null;
            if(Math.abs(v)>=0.995f) clipped++;
        }
        if(max<.002f || clipped>audio.length/40) return null;
        float[] rank=rms.clone();
        Arrays.sort(rank);
        float floor=rank[rank.length/10];
        if(floor>max*.40f) return null;
        float cut=Math.max(.00055f,Math.max(max*.032f,Math.min(floor*2.7f,max*.16f)));
        int i=0,j=rms.length;
        while(i+2<j && (rms[i]<cut || rms[i+1]<cut)) i++;
        while(j>i+2 && (rms[j-1]<cut || rms[j-2]<cut)) j--;
        if((j-i)*pas<HZ) return null;
        int start=Math.max(0,i*pas-2880),end=Math.min(audio.length,j*pas+3840);
        return new Echantillon(Arrays.copyOfRange(audio,start,end),(j-i)*pas);
    }
    @Override public void close() {Arrays.fill(son,0);}
}
