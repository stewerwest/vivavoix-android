package fr.parlance.clavier;

import android.app.ActivityManager;
import android.content.Context;

/** Ce que l'appareil peut porter sans qu'Android ferme le clavier en pleine dictée. */
final class Puissance {
    private Puissance() {}

    /**
     * Charger Parakeet monte à 1,5 Go le temps de le préparer : Android 16 a fermé le clavier sur un
     * appareil de 2,7 Go (essai du 24/12/2026). En dessous de 6 Go vendus (environ 5,2 à 5,9 déclarés),
     * Canary, trois fois plus petit, relit le français.
     */
    static final long GRAND_MODELE = 4_800_000_000L;

    static boolean grandModele(Context c) {
        ActivityManager a = c.getSystemService(ActivityManager.class);
        if (a == null) return false;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        a.getMemoryInfo(m);
        return !a.isLowRamDevice() && m.totalMem >= GRAND_MODELE;
    }
}
