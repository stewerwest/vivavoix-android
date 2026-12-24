package fr.parlance.clavier;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSystemClock;

/** Dessine les vrais écrans de l'appli sans appareil, dans out-tests/photos. Ne remplace pas un essai sur téléphone. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = PhotosTest.FLIP)
public final class PhotosTest {
    static final String FLIP = "fr-w384dp-h882dp-port-notnight-420dpi", TABLETTE = "fr-w800dp-h1280dp-port-notnight-320dpi",
            PAYSAGE = "fr-w882dp-h384dp-land-notnight-420dpi";
    private Context app;
    private SharedPreferences options;

    @Before public void preparer() {
        app = RuntimeEnvironment.getApplication();
        options = Habillage.options(app);
        options.edit().clear().commit();
    }

    private void photo(View v, String nom) throws Exception {
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        for (int i = 0; i < 45; i++) {
            ShadowSystemClock.advanceBy(16, TimeUnit.MILLISECONDS);
            v.draw(new Canvas(b));
        }
        File d = new File(System.getProperty("photos", "out-tests/photos"));
        d.mkdirs();
        try (FileOutputStream f = new FileOutputStream(new File(d, nom + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, f); }
    }

    private Activity ecran(Class<? extends Activity> c, int section) {
        return Robolectric.buildActivity(c, new Intent(app, c).putExtra("section", section)).setup().get();
    }

    /** Toute la page, sans défiler. */
    private void page(Activity a, String nom) throws Exception {
        ViewGroup racine = a.findViewById(android.R.id.content);
        View scroll = racine.getChildAt(0);
        if (a instanceof Ecran && ((Ecran) a).cadre == scroll) scroll = ((Ecran) a).scroll;
        int l = racine.getWidth(), h = l * 3;
        if (scroll instanceof android.widget.ScrollView) {
            View p = ((ViewGroup) scroll).getChildAt(0);
            p.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            h = p.getMeasuredHeight();
        }
        scroll.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        scroll.layout(0, 0, l, h);
        photo(scroll, nom);
    }

    @Test public void accueil() throws Exception {
        Accueil a = (Accueil) ecran(Accueil.class, 0);
        a.afficherEtat(3);
        page(a, "accueil");
    }

    @Test public void accueilPremiersPas() throws Exception { page(ecran(Accueil.class, 0), "accueil-premiers-pas"); }

    @Test @Config(qualifiers = TABLETTE) public void accueilTablette() throws Exception {
        Accueil a = (Accueil) ecran(Accueil.class, 0);
        a.afficherEtat(3);
        page(a, "accueil-tablette");
    }

    @Test @Config(qualifiers = TABLETTE) public void apparenceTablette() throws Exception { page(ecran(Preferences.class, Preferences.APPARENCE), "apparence-tablette"); }

    @Test public void apparence() throws Exception {
        for (int i = 0; i < Themes.CLES.length; i++) {
            options.edit().putString("theme", Themes.CLES[i]).putInt("clarte", i % 2 == 0 ? Habillage.CLAIR : Habillage.SOMBRE).commit();
            page(ecran(Preferences.class, Preferences.APPARENCE), "apparence-" + Themes.CLES[i]);
        }
    }

    @Test public void accueilThemes() throws Exception {
        for (int i = 0; i < Themes.CLES.length; i++) {
            options.edit().putString("theme", Themes.CLES[i]).putInt("clarte", i % 2 == 0 ? Habillage.SOMBRE : Habillage.CLAIR).commit();
            Accueil a = (Accueil) ecran(Accueil.class, 0);
            a.afficherEtat(3);
            page(a, "accueil-" + Themes.CLES[i]);
        }
    }

    private void panneaux(int largeur, int hauteur, String suite) throws Exception {
        for (int i = 0; i < Themes.CLES.length; i++) {
            boolean nuit = i % 2 == 0;
            options.edit().putString("theme", Themes.CLES[i]).commit();
            Activity a = Robolectric.buildActivity(Activity.class).setup().get();
            Ui u = new Ui(a, nuit);
            int l = u.dp(largeur), h = u.dp(hauteur);
            PanneauParole p = new PanneauParole(a, u, false, h, "FR", "Entrée", R.drawable.entree, new Rien());
            p.message(new PanneauParole.Vue("On se retrouve à 18 h devant la gare, j’apporte le", 0, 50, 50, false));
            poser(a, p, l, h);
            photo(p, "parler-" + Themes.CLES[i] + suite);
            a = Robolectric.buildActivity(Activity.class).setup().get();
            PanneauDictee d = new PanneauDictee(a, u, false, h, "Entrée", R.drawable.entree, new RienDictee());
            poser(a, d, l, h);
            d.ouvrir("FR", false, true, true, true, "On se retrouve à 18 h devant la gare,", "", false);
            d.stade(PanneauDictee.ECOUTE);
            d.transcription("j’apporte le dessert", " et les boissons");
            d.niveau(.9f);
            photo(d, "dictee-" + Themes.CLES[i] + suite);
        }
    }

    private static void poser(Activity a, View v, int l, int h) {
        a.setContentView(v, new ViewGroup.LayoutParams(l, h));
        v.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, l, h);
    }

    @Test public void dictee() throws Exception { panneaux(384, 300, ""); }
    @Test @Config(qualifiers = PAYSAGE) public void dicteePaysage() throws Exception { panneaux(882, 200, "-paysage"); }

    @Test public void clavier() throws Exception {
        for (int i = 0; i < Themes.CLES.length; i++) {
            options.edit().putString("theme", Themes.CLES[i]).putBoolean("noir", i % 2 == 1).commit();
            Clavier c = Robolectric.buildService(Clavier.class).create().get();
            View v = c.onCreateInputView();
            Activity a = Robolectric.buildActivity(Activity.class).setup().get();
            java.lang.reflect.Field f = Clavier.class.getDeclaredField("layout");
            f.setAccessible(true);
            ((Disposition) f.get(c)).reset(false);
            int l = new Ui(a, false).dp(384);
            v.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            poser(a, v, l, v.getMeasuredHeight());
            photo(v, "clavier-" + Themes.CLES[i]);
        }
    }

    @Test public void textes() throws Exception {
        page(ecran(Preferences.class, Preferences.PRIVE), "confidentialite");
        page(ecran(Preferences.class, Preferences.LICENCES), "licences");
        page(ecran(Preferences.class, Preferences.TOUCHES), "clavier-reglages");
        for (String[] l : Preferences.LICENCES_COMPLETES) try (java.io.InputStream s = app.getAssets().open(l[1])) {
            if (s.read() < 0) throw new AssertionError("licence vide : " + l[1]);
        }
    }

    /** Duo, chacun son tour, avec les thèmes où ma couleur est la plus proche du bleu, et les autres. */
    @Test public void duo() throws Exception {
        java.lang.reflect.Field f = Duo.class.getDeclaredField("maree");
        f.setAccessible(true);
        for (int i = 0; i < Themes.CLES.length; i++) {
            options.edit().putString("theme", Themes.CLES[i]).putInt("clarte", i % 2 == 0 ? Habillage.CLAIR : Habillage.SOMBRE).commit();
            Activity a = Robolectric.buildActivity(Duo.class).setup().get();
            Ui u = new Ui(a);
            Maree m = (Maree) f.get(a);
            View v = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
            m.aller(u.moi, u.moi2, .5f, 1f, 2f, .3f);
            photo(v, "duo-moi-" + Themes.CLES[i]);
            m.aller(u.lui, u.lui2, 0f, .5f, 2f, .3f);
            photo(v, "duo-autre-" + Themes.CLES[i]);
            a.finish();
        }
    }

    private static class Rien implements PanneauParole.Actions {
        public void parler() {} public void entree() {} public void effacerMot() {} public void supprimer() {} public void ecouter() {}
        public void clavier() {} public void reglages() {} public void choisir(int a, int b, boolean m) {} public void finCorrection() {}
    }

    private static class RienDictee implements PanneauDictee.Actions {
        public void annuler() {} public void valider() {} public void voix() {} public void effacerMot() {} public void entree() {}
    }
}
