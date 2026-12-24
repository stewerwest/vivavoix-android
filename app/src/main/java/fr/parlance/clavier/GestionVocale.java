package fr.parlance.clavier;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;

/** Writes one verified, versioned speech pack in private storage. */
final class GestionVocale {
    private static final String MARQUE = ".ok-" + Integer.toHexString(Arrays.hashCode(PackVocal.SHA256));
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static Transfert courant;

    interface Callback {
        void avancement(int pourcent);
        void fini(String erreur);
    }

    private GestionVocale() {}

    static File dossier(Context contexte) {
        return new File(contexte.getNoBackupFilesDir(), "whisper");
    }

    private static File temporaire(Context contexte) {
        return new File(contexte.getNoBackupFilesDir(), "whisper.part");
    }

    static long octets() {
        long total = 0;
        for (long taille : PackVocal.TAILLES) total += taille;
        return total;
    }

    static boolean installe(Context contexte) {
        return present(dossier(contexte));
    }

    private static boolean present(File dir) {
        if (!new File(dir, MARQUE).isFile()) return false;
        for (int i = 0; i < PackVocal.FICHIERS.length; i++) {
            if (new File(dir, PackVocal.FICHIERS[i]).length() != PackVocal.TAILLES[i]) return false;
        }
        return true;
    }

    private static void effacer(File dir) {
        File[] fichiers = dir.listFiles();
        if (fichiers != null) for (File f : fichiers) f.delete();
        dir.delete();
    }

    static synchronized void supprimer(Context contexte) {
        if (courant != null) courant.interrupt();
        effacer(dossier(contexte));
        effacer(temporaire(contexte));
    }

    static synchronized void installer(Context contexte, Callback callback) {
        if (courant != null) {
            UI.post(() -> callback.fini("Une installation est déjà en cours."));
            return;
        }
        courant = new Transfert(dossier(contexte), temporaire(contexte), callback);
        courant.start();
    }


    private static HttpsURLConnection ouvrir(int index) throws IOException {
        // Pas d'URL fournie par le client. Les gros modèles sont redirigés vers le CDN Hugging Face.
        URL url = new URL(PackVocal.URLS[index]);
        for (int saut = 0; saut < 6; saut++) {
            String hote = url.getHost();
            if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                    || (url.getPort() != -1 && url.getPort() != 443)
                    || !("huggingface.co".equals(hote) || hote.endsWith(".huggingface.co")
                    || hote.endsWith(".hf.co"))) throw new IOException();
            HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
            boolean valide = false;
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(20000);
                c.setReadTimeout(35000);
                c.setUseCaches(false);
                c.setRequestProperty("Accept-Encoding", "identity");
                int code = c.getResponseCode();
                if (code == 200) {
                    long longueur = c.getContentLengthLong();
                    if (longueur >= 0 && longueur != PackVocal.TAILLES[index]) throw new IOException();
                    valide = true;
                    return c;
                }
                String suivant = c.getHeaderField("Location");
                if (suivant == null || (code != 301 && code != 302 && code != 303
                        && code != 307 && code != 308)) throw new IOException();
                url = new URL(url, suivant);
            } finally {
                if (!valide) c.disconnect();
            }
        }
        throw new IOException();
    }

    private static final class Transfert extends Thread {
        final File cible, temporaire;
        final Callback callback;
        private int dernier=-1;

        Transfert(File cible, File temporaire, Callback callback) {
            super("Parlance-Voix");
            this.cible=cible;
            this.temporaire=temporaire;
            this.callback=callback;
        }

        private void progression(int valeur) {
            if(valeur<=dernier) return;
            dernier=valeur;
            UI.post(()->callback.avancement(valeur));
        }

        private void obtenir(File dir) throws Exception {
            byte[] bloc=new byte[65536];
            long total=0;
            for(int i=0;i<PackVocal.FICHIERS.length;i++) {
                if(isInterrupted()) throw new InterruptedException();
                File cible=new File(dir,PackVocal.FICHIERS[i]);
                if(!cible.createNewFile()) throw new IOException();
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                HttpsURLConnection connexion=ouvrir(i);
                long taille=0;
                try(InputStream entree=connexion.getInputStream();
                        FileOutputStream sortie=new FileOutputStream(cible)) {
                    int n;
                    while((n=entree.read(bloc))!=-1) {
                        if(isInterrupted()) throw new InterruptedException();
                        taille+=n;
                        if(taille>PackVocal.TAILLES[i]) throw new IOException();
                        sortie.write(bloc,0,n);
                        hash.update(bloc,0,n);
                        total+=n;
                        progression((int)Math.min(99,100L*total/octets()));
                    }
                    sortie.getFD().sync();
                } finally {connexion.disconnect();}
                StringBuilder hex=new StringBuilder(64);
                for(byte b:hash.digest()) {
                    hex.append(Character.forDigit((b&255)>>>4,16));
                    hex.append(Character.forDigit(b&15,16));
                }
                if(taille!=PackVocal.TAILLES[i] || cible.length()!=taille ||
                        !PackVocal.SHA256[i].contentEquals(hex)) throw new IOException();
            }
        }

        @Override public void run() {
            File dir = temporaire;
            String erreur = null;
            try {
                progression(0);
                effacer(dir);
                if (!present(cible)) {
                    if (cible.getParentFile().getUsableSpace() < octets() + 4194304L) {
                        erreur = "Espace insuffisant pour le pack vocal.";
                        return;
                    }
                    if (!dir.mkdir()) throw new IOException();
                    obtenir(dir);
                    synchronized (GestionVocale.class) {
                        if (isInterrupted()) throw new InterruptedException();
                        if (!new File(dir, MARQUE).createNewFile()) throw new IOException();
                        effacer(cible);
                        if (!dir.renameTo(cible)) throw new IOException();
                    }
                }
                progression(100);
            } catch (InterruptedException e) {
                erreur = "Installation annulée.";
            } catch (Exception e) {
                erreur = "Impossible de télécharger ou de vérifier le pack vocal. Réessaie.";
            } finally {
                effacer(dir);
                synchronized (GestionVocale.class) {
                    courant = null;
                }
                String resultat = erreur;
                UI.post(() -> callback.fini(resultat));
            }
        }
    }
}
