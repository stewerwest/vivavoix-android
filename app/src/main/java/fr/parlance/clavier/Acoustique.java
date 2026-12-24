package fr.parlance.clavier;

/**
 * Analysis on 20 ms frames at 16 kHz. Only a hint for scheduling work.
 * The VAD or an explicit stop is still required to commit text.
 */
final class Acoustique {
    private static final int FRAME=320;
    private static final int PAUSE=12*FRAME;
    private static final int MIN_AUDIO=16000;
    private int partial,quiet;
    private float sum,peak;
    private boolean started;

    /** Any new sound invalidates the provisional end, including a partial frame. */
    boolean append(float[] x) {
        boolean sound=false;
        for(float v:x) {
            sum+=v*v;
            partial++;
            // At least 30 dB below speech and at most about -54 dBFS.
            if(sum>Math.min(0.000004f*FRAME,peak*0.001f)) {
                quiet=0;
                sound=true;
                started=false;
            }
            if(partial==FRAME) {
                if(sum<=Math.min(0.000004f*FRAME,peak*0.001f)) quiet+=FRAME;
                peak=Math.max(peak,sum);
                sum=0;
                partial=0;
            }
        }
        return sound;
    }

    boolean anticipate(int size) {
        if(started || size<MIN_AUDIO || peak==0 || quiet<PAUSE) return false;
        started=true;
        return true;
    }

    void reset() {
        partial=quiet=0;
        sum=peak=0;
        started=false;
    }

    // Centre très brièvement les réponses courtes dans une seconde de signal.
    static float[] reviewClip(float[] buffer,int size) {
        int missing=Math.max(0,MIN_AUDIO-size);
        float[] clip=new float[size+missing];
        System.arraycopy(buffer,0,clip,missing/2,size);
        return clip;
    }
}
