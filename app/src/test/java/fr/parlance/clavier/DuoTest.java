package fr.parlance.clavier;

import static org.junit.Assert.*;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Une phrase de Duo se touche pour être réécoutée ou corrigée, et la conversation s'efface. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = PhotosTest.FLIP)
public final class DuoTest {
    private static Object lire(Object o, String nom) throws Exception {
        Field f = o.getClass().getDeclaredField(nom);
        f.setAccessible(true);
        return f.get(o);
    }
    private static void ecrire(Object o, String nom, Object v) throws Exception {
        Field f = o.getClass().getDeclaredField(nom);
        f.setAccessible(true);
        f.set(o, v);
    }
    private static Object appeler(Object o, String nom, Class<?>[] t, Object... a) throws Exception {
        Method m = o.getClass().getDeclaredMethod(nom, t);
        m.setAccessible(true);
        return m.invoke(o, a);
    }

    private Object tour(Duo d, int auteur, String original, String traduction) throws Exception {
        Class<?> c = Class.forName("fr.parlance.clavier.Duo$Tour");
        Constructor<?> k = c.getDeclaredConstructor(int.class, String.class, String.class, int.class);
        k.setAccessible(true);
        Object t = k.newInstance(auteur, auteur == 0 ? "fr" : "en", auteur == 0 ? "en" : "fr", 0);
        ecrire(t, "original", original);
        ecrire(t, "traduction", traduction);
        ecrire(t, "fini", true);
        appeler(d, "afficher", new Class<?>[]{c}, t);
        return t;
    }

    @Test public void phraseTouchee() throws Exception {
        Duo d = Robolectric.buildActivity(Duo.class).setup().get();
        tour(d, 0, "Où est la gare ?", "Where is the station?");
        Object t = tour(d, 1, "Turn left after the bridge.", "Tournez à gauche après le pont.");
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
        View v = ((ViewGroup) d.findViewById(android.R.id.content)).getChildAt(0);
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dossier = new File(System.getProperty("photos", "out-tests/photos"));
        dossier.mkdirs();
        try (FileOutputStream f = new FileOutputStream(new File(dossier, "duo-conversation.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, f); }

        View ligne = (View) lire(((Object[]) lire(t, "vues"))[0], "ligne");
        assertTrue(ligne.performClick());
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Turn left after the bridge.", Shadows.shadowOf(menu).getTitle().toString());
        assertEquals(3, menu.getListView().getCount());
        menu.getListView().performItemClick(null, 1, 1);
        AlertDialog saisie = ShadowAlertDialog.getLatestAlertDialog();
        assertNotSame(menu, saisie);
        assertEquals("Phrase en anglais", Shadows.shadowOf(saisie).getTitle().toString());
        saisie.dismiss();

        ViewGroup liste = (ViewGroup) lire(((Object[]) lire(d, "moitie"))[0], "liste");
        assertEquals(2, liste.getChildCount());
        appeler(d, "effacer", new Class<?>[0]);
        assertEquals("il ne reste que l'aide", 1, liste.getChildCount());
        d.finish();
    }
}
