package fr.parlance.clavier;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * L'enregistrement de ma voix, pour l'imiter : dix secondes en 16 kHz, gardées dans le dossier
 * privé de l'application (jamais sauvegardées ni envoyées), effaçables depuis l'écran Voix.
 */
final class MaVoix {
    private static final String NOM = "ma-voix.pcm";
    /** Moins de quatre secondes de parole ne suffisent pas pour reprendre un timbre. */
    static final int MINIMUM = 4 * 16000, MAXIMUM = 14 * 16000;

    private MaVoix() {}

    static byte[] coder(float[] x) {
        byte[] b = new byte[x.length * 2];
        for (int i = 0; i < x.length; i++) {
            int v = Math.round(Math.max(-1f, Math.min(1f, x[i])) * 32767f);
            b[2 * i] = (byte) v;
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }

    static float[] decoder(byte[] b) {
        float[] x = new float[b.length / 2];
        for (int i = 0; i < x.length; i++) x[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32767f;
        return x;
    }

    static boolean existe(File dossier) {
        long n = new File(dossier, NOM).length();
        return n >= MINIMUM * 2L && n <= MAXIMUM * 2L;
    }

    /** Date de l'enregistrement, 0 sans enregistrement : pour ne le relire que s'il a changé. */
    static long date(File dossier) { return existe(dossier) ? new File(dossier, NOM).lastModified() : 0; }

    /** L'enregistrement, ou null s'il n'y en a pas ou s'il est illisible. */
    static float[] lire(File dossier) {
        if (!existe(dossier)) return null;
        File f = new File(dossier, NOM);
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream s = new FileInputStream(f)) {
            int k = 0;
            while (k < b.length) {
                int n = s.read(b, k, b.length - k);
                if (n <= 0) return null;
                k += n;
            }
            return decoder(b);
        } catch (IOException e) {
            return null;
        }
    }

    /** Écrit à côté puis remplace : un arrêt en plein milieu laisse l'ancienne voix intacte. */
    static void ecrire(File dossier, float[] x) throws IOException {
        File f = new File(dossier, NOM), neuf = new File(dossier, NOM + ".neuf");
        try (FileOutputStream s = new FileOutputStream(neuf)) {
            s.write(coder(x));
            s.getFD().sync();
        }
        if (!neuf.renameTo(f)) {
            // Windows (tests) ne remplace pas un fichier existant en le renommant.
            if (!f.delete() || !neuf.renameTo(f)) {
                neuf.delete();
                throw new IOException("remplacement impossible");
            }
        }
    }

    static boolean effacer(File dossier) {
        File f = new File(dossier, NOM);
        return !f.exists() || f.delete();
    }
}
