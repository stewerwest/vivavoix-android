package fr.parlance.clavier;

import android.content.Context;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Catalogue signé dans l’APK. Un pack contient les deux sens de traduction via l’anglais. */
final class Packs {
    private static final String CDN="https://firefox-settings-attachments.cdn.mozilla.net/main-workspace/translations-models/";
    private static final String VALIDE=".v1";
    private final Map<String,List<Fichier>> index=new TreeMap<>();
    private final File racine;
    interface Source {InputStream ouvrir(String identifiant) throws IOException;}

    private static final class Fichier {
        final String nom,empreinte,id;
        final int taille;
        Fichier(String[] p) {
            nom=p[1];
            taille=Integer.parseInt(p[2]);
            empreinte=p[3];
            id=p[4];
        }
    }

    Packs(Context app) throws IOException {
        racine=new File(app.getNoBackupFilesDir(),"traductions");
        try(BufferedReader r=new BufferedReader(new InputStreamReader(
                app.getAssets().open("catalogue.txt"),StandardCharsets.US_ASCII))) {
            for(String s;(s=r.readLine())!=null;) {
                String[] p=s.split(" ");
                index.computeIfAbsent(p[0],k->new ArrayList<>()).add(new Fichier(p));
            }
        }
        for(List<Fichier> fichiers:index.values()) if(fichiers.size()!=6) throw new IOException();
    }

    ArrayList<String> langues(boolean installees) {
        ArrayList<String> choix=new ArrayList<>();
        choix.add("en");
        for(String code:index.keySet()) if(!installees || present(code)) choix.add(code);
        return choix;
    }

    int taille(String code) {
        int n=0;
        for(Fichier f:index.get(code)) n+=f.taille;
        return n;
    }

    File dossier(String code) {
        if(!index.containsKey(code)) throw new IllegalArgumentException();
        return new File(racine,code);
    }

    boolean present(String code) {
        if("en".equals(code)) return true;
        if(!index.containsKey(code)) return false;
        File dir=dossier(code);
        if(!new File(dir,VALIDE).isFile()) return false;
        for(Fichier f:index.get(code)) if(new File(dir,f.nom).length()!=f.taille) return false;
        return true;
    }

    private static void effacer(File dir) throws IOException {
        if(!dir.exists()) return;
        File[] contenu=dir.listFiles();
        if(contenu==null) throw new IOException();
        for(File f:contenu) if(!f.delete()) throw new IOException();
        if(!dir.delete()) throw new IOException();
    }

    void supprimer(String code) throws IOException { effacer(dossier(code)); }

    static InputStream telecharger(String id) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)new URL(CDN+id).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("Accept-Encoding","identity");
        c.setUseCaches(false);
        try {
            if(c.getResponseCode()!=200) throw new IOException();
            return new FilterInputStream(c.getInputStream()) {
                @Override public void close() throws IOException {
                    try {super.close();} finally {c.disconnect();}
                }
            };
        } catch(IOException | RuntimeException e) {c.disconnect();throw e;}
    }

    void installer(String code,Source source,IntConsumer progression) throws Exception {
        File destination=dossier(code);
        if(present(code)) return;
        File temporaire=new File(racine,code+".part");
        effacer(temporaire);
        if(!temporaire.mkdirs()) throw new IOException();
        byte[] tampon=new byte[65536];
        int total=taille(code),fait=0,dernier=-1;
        try {
            if(temporaire.getUsableSpace()<total+4194304L) throw new IOException();
            for(Fichier f:index.get(code)) {
                File cible=new File(temporaire,f.nom);
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                int taille=0;
                try(InputStream entree=source.ouvrir(f.id);
                        FileOutputStream sortie=new FileOutputStream(cible)) {
                    for(int n;(n=entree.read(tampon))!=-1;) {
                        taille+=n;
                        if(taille>f.taille) throw new IOException();
                        hash.update(tampon,0,n);
                        sortie.write(tampon,0,n);
                        fait+=n;
                        int valeur=(int)(99L*fait/total);
                        if(valeur!=dernier) {dernier=valeur;progression.accept(valeur);}
                    }
                    sortie.getFD().sync();
                }
                byte[] digest=hash.digest();
                if(taille!=f.taille) throw new IOException();
                for(int i=0;i<digest.length;i++) {
                    int octet=Integer.parseInt(f.empreinte.substring(i*2,i*2+2),16);
                    if(octet!=(digest[i]&255)) throw new IOException();
                }
                if(f.nom.endsWith(".model")) profondeur(cible);
            }
            if(!new File(temporaire,VALIDE).createNewFile()) throw new IOException();
            effacer(destination);
            if(!temporaire.renameTo(destination)) throw new IOException();
            progression.accept(100);
        } finally {effacer(temporaire);}
    }

    // Le format Marian nomme ses tenseurs dans l’en-tête du fichier.
    static int profondeur(File modele) throws IOException {
        byte[] entete=new byte[65536];
        try(DataInputStream d=new DataInputStream(new FileInputStream(modele))) {d.readFully(entete);}
        Matcher m=Pattern.compile("(encoder|decoder)_l([0-9]+)_").matcher(
                new String(entete,StandardCharsets.ISO_8859_1));
        int encodeur=0,decodeur=0;
        while(m.find()) {
            int n=Integer.parseInt(m.group(2));
            if("encoder".equals(m.group(1))) encodeur=Math.max(encodeur,n);
            else decodeur=Math.max(decodeur,n);
        }
        if(encodeur!=6 || (decodeur!=2 && decodeur!=4)) throw new IOException();
        return decodeur;
    }
}
