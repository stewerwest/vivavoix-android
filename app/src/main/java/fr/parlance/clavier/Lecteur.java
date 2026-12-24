package fr.parlance.clavier;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;

/** Lecture en continu de la voix de synthèse sur le haut-parleur, interruptible. */
final class Lecteur {
    private AudioTrack piste;
    private int frequence;
    private long ecrits;
    private volatile boolean coupe;

    synchronized void ouvrir(int rate) {
        coupe = false;
        if (piste != null && frequence == rate) return;
        fermer();
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
        // Grand tampon (10 s) : la phrase suivante se calcule pendant que la précédente est dite.
        try {
            piste = construire(rate, Math.max(min * 2, rate * 4 * 10));
        } catch (RuntimeException e) {
            piste = construire(rate, Math.max(min * 4, rate * 2));
        }
        frequence = rate;
        ecrits = 0;
        coupe = false;
    }

    private static AudioTrack construire(int rate, int octets) {
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(octets)
                .build();
        if (t.getState() != AudioTrack.STATE_INITIALIZED) {
            t.release();
            throw new IllegalStateException("piste");
        }
        // Par défaut, Android attend que TOUT le tampon (10 s) soit rempli avant de jouer : une
        // phrase de 2 à 8 s n'était jamais dite, puis attendre() la vidait. Moteur audio du Flip5,
        // 21/12 à 22 h 11 : piste « en remplissage », 0 image jouée, toutes les images jetées.
        if (Build.VERSION.SDK_INT >= 31) {
            try { t.setStartThresholdInFrames(Math.max(1, rate / 5)); }
            catch (RuntimeException ignored) { /* attendre() force la lecture */ }
        }
        return t;
    }

    /** Écrit un morceau ; rend false si la lecture a été coupée. */
    boolean ecrire(float[] s) {
        AudioTrack p;
        synchronized (this) { p = piste; }
        if (p == null || coupe) return false;
        if (p.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) p.play();
        int fait = 0;
        while (fait < s.length && !coupe) {
            int n = p.write(s, fait, s.length - fait, AudioTrack.WRITE_BLOCKING);
            if (n <= 0) return false;
            fait += n;
        }
        synchronized (this) { ecrits += fait; }
        return !coupe;
    }

    /** Échantillons déjà joués depuis le début de la lecture (onde du clavier). */
    long position() {
        AudioTrack p;
        synchronized (this) { p = piste; }
        if (p == null) return 0;
        try { return p.getPlaybackHeadPosition() & 0xffffffffL; }
        catch (IllegalStateException e) { return 0; }
    }

    /** Attend la fin réelle de la lecture (au plus le temps restant + 1 s). */
    void attendre() {
        AudioTrack p;
        long total;
        synchronized (this) { p = piste; total = ecrits; }
        if (p == null) return;
        int f = Math.max(1, frequence);
        long maintenant = System.currentTimeMillis();
        long limite = maintenant + 1000 + total * 1000 / f;
        long dernier = -1, immobile = maintenant;
        boolean vidange = false;
        while (!coupe && System.currentTimeMillis() < limite) {
            long joue = p.getPlaybackHeadPosition() & 0xffffffffL;
            if (!vidange && joue >= total) break;
            maintenant = System.currentTimeMillis();
            if (joue != dernier) { dernier = joue; immobile = maintenant; }
            else if (!vidange && maintenant - immobile > 400) {
                // La lecture n'avance pas (seuil de démarrage non atteint, Android < 12) :
                // stop() fait jouer tout ce qui est écrit, puis arrête la piste. Ne plus la vider.
                try { p.stop(); vidange = true; } catch (IllegalStateException e) { break; }
                limite = maintenant + 300 + (total - Math.min(joue, total)) * 1000 / f;
            }
            try { Thread.sleep(25); } catch (InterruptedException e) { break; }
        }
        synchronized (this) {
            if (vidange && !coupe) { ecrits = 0; return; }
            if (piste == p) {
                p.pause();
                p.flush();
                p.stop();
                ecrits = 0;
            }
        }
    }

    void couper() {
        coupe = true;
        synchronized (this) {
            if (piste != null) {
                try { piste.pause(); piste.flush(); piste.stop(); } catch (IllegalStateException ignored) { }
                ecrits = 0;
            }
        }
    }

    synchronized void fermer() {
        coupe = true;
        if (piste != null) {
            try { piste.stop(); } catch (IllegalStateException ignored) { }
            piste.release();
            piste = null;
        }
    }
}
