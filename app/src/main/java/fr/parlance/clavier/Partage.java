package fr.parlance.clavier;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Donne en lecture seule, à l'app choisie par l'utilisateur, un vocal du dossier
 * cache/vocaux. Aucun autre fichier n'est accessible ; rien n'est exporté par défaut.
 */
public final class Partage extends ContentProvider {
    static File dossier(Context c) {
        File d = new File(c.getCacheDir(), "vocaux");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    static Uri adresse(Context c, File f) {
        return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".partage")
                .appendPath(f.getName()).build();
    }

    /** Efface les vocaux de plus d'un jour. */
    static void menage(Context c) {
        File[] f = dossier(c).listFiles();
        if (f == null) return;
        long limite = System.currentTimeMillis() - 24L * 3600 * 1000;
        for (File x : f) if (x.lastModified() < limite) x.delete();
    }

    private File fichier(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        if (n == null || u.getPathSegments().size() != 1 || n.contains("/") || n.startsWith(".")
                || !n.matches("[A-Za-z0-9_-]+\\.m4a")) throw new FileNotFoundException();
        File f = new File(dossier(getContext()), n);
        if (!f.isFile()) throw new FileNotFoundException();
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("lecture seule");
        return ParcelFileDescriptor.open(fichier(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "audio/mp4"; }

    @Override public Cursor query(Uri uri, String[] colonnes, String s, String[] a, String tri) {
        File f;
        try { f = fichier(uri); } catch (FileNotFoundException e) { return null; }
        String[] noms = colonnes != null ? colonnes : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(noms, 1);
        Object[] ligne = new Object[noms.length];
        for (int i = 0; i < noms.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(noms[i])) ligne[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(noms[i])) ligne[i] = f.length();
        }
        c.addRow(ligne);
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
