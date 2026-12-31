package fr.parlance.clavier;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

/**
 * Les écrans de la fiche des magasins, dessinés par les vraies vues de l'appli avec des phrases
 * d'exemple. Résultat dans out-tests/fiche, mis en page ensuite par outils/fiche_images.py.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "fr-w412dp-h692dp-port-notnight-420dpi")
public final class FicheTest {
    private Context app;
    private SharedPreferences options;

    @Before public void preparer() {
        app = RuntimeEnvironment.getApplication();
        options = Habillage.options(app);
        options.edit().clear().commit();
    }

    private static void photo(View v, String nom) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        for (int i = 0; i < 45; i++) {
            ShadowSystemClock.advanceBy(16, TimeUnit.MILLISECONDS);
            v.draw(new Canvas(b));
        }
        File d = new File("out-tests/fiche");
        d.mkdirs();
        try (FileOutputStream f = new FileOutputStream(new File(d, nom + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, f); }
    }

    private static void calmer() { ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS); }

    private static void poser(Activity a, View v, int l, int h) {
        a.setContentView(v, new ViewGroup.LayoutParams(l, h));
        v.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, l, h);
    }

    private void dictee(String nom, String theme, boolean nuit, String avant, String sur, String attente) throws Exception {
        options.edit().putString("theme", theme).commit();
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Ui u = new Ui(a, nuit);
        PanneauDictee d = new PanneauDictee(a, u, false, u.dp(300), "Entrée", R.drawable.entree, new PanneauDictee.Actions() {
            public void annuler() {} public void valider() {} public void voix() {} public void effacerMot() {} public void entree() {}
        });
        poser(a, d, u.dp(412), u.dp(300));
        d.ouvrir("FR", false, true, false, true, avant, "", false);
        d.stade(PanneauDictee.ECOUTE);
        d.transcription(sur, attente);
        d.niveau(.9f);
        ShadowLooper.idleMainLooper(4200, TimeUnit.MILLISECONDS);
        photo(d, nom);
    }

    private void parole(String nom, String theme, boolean nuit, String texte, String mot) throws Exception {
        options.edit().putString("theme", theme).commit();
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Ui u = new Ui(a, nuit);
        if (mot != null) {
            int i = texte.indexOf(mot);
            PanneauCorrection k = new PanneauCorrection(a, u, false, u.dp(340), new PanneauCorrection.Actions() {
                public void choisir(int x, int y) {} public void redire() {} public void taper() {} public void supprimer() {}
                public void prendre(String m) {} public void bon(boolean r, boolean q) {} public void remettre() {} public void fermer() {}
            });
            poser(a, k, u.dp(412), u.dp(340));
            k.message(new PanneauParole.Vue(texte, 0, i, i + mot.length(), true));
            k.proches(java.util.Arrays.asList("pâtes", "pâtés", "patte"));
            calmer();
            photo(k, nom);
            return;
        }
        PanneauParole p = new PanneauParole(a, u, false, u.dp(300), "FR", "Entrée", R.drawable.entree, new PanneauParole.Actions() {
            public void parler() {} public void entree() {} public void effacerMot() {} public void ecouter() {}
            public void clavier() {} public void reglages() {} public void corriger(int x, int y) {}
        });
        int i = texte.length();
        p.message(new PanneauParole.Vue(texte, 0, i, i, false));
        poser(a, p, u.dp(412), u.dp(300));
        p.message(new PanneauParole.Vue(texte, 0, i, i, false));
        calmer();
        photo(p, nom);
    }

    @Test public void panneaux() throws Exception {
        dictee("parle", "corail", false, "", "On arrive dans dix minutes, on passe prendre", " le pain");
        parole("relu", "soleil", false, "On se retrouve samedi matin au marché ? J’apporte le café, et vous les croissants !", null);
        dictee("avion", "ocean", true, "", "Louer la voiture dès l’arrivée, puis filer voir", " les cascades");
        parole("corriger", "algue", false, "Ce soir je fais des pattes, vous amenez le dessert ?", "pattes");
        for (String t : Themes.CLES) dictee("couleur-" + t, t, false, "", "Choisis ta couleur", "");
    }

    @Test public void clavier() throws Exception {
        for (boolean noir : new boolean[]{false, true}) {
            options.edit().putString("theme", "crepuscule").putBoolean("noir", noir).commit();
            Clavier c = Robolectric.buildService(Clavier.class).create().get();
            View v = c.onCreateInputView();
            Activity a = Robolectric.buildActivity(Activity.class).setup().get();
            Field f = Clavier.class.getDeclaredField("layout");
            f.setAccessible(true);
            ((Disposition) f.get(c)).reset(false);
            int l = new Ui(a, false).dp(412);
            v.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            poser(a, v, l, v.getMeasuredHeight());
            calmer();
            photo(v, noir ? "clavier-sombre" : "clavier-clair");
        }
    }

    private static Object lire(Object o, String champ) throws Exception {
        Field f = o.getClass().getDeclaredField(champ);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void ecrire(Object o, String champ, Object v) throws Exception {
        Field f = o.getClass().getDeclaredField(champ);
        f.setAccessible(true);
        f.set(o, v);
    }

    @Test @Config(qualifiers = "fr-w412dp-h635dp-port-notnight-420dpi") public void duo() throws Exception {
        options.edit().putString("theme", "corail").putInt("clarte", Habillage.CLAIR).commit();
        Duo a = Robolectric.buildActivity(Duo.class).setup().get();
        calmer();
        Ui u = new Ui(a);
        Class<?> tour = Class.forName("fr.parlance.clavier.Duo$Tour");
        Constructor<?> neuf = tour.getDeclaredConstructor(int.class, String.class, String.class, int.class);
        neuf.setAccessible(true);
        Method afficher = Duo.class.getDeclaredMethod("afficher", tour);
        afficher.setAccessible(true);
        String[][] dits = {{"0", "Bonjour, vous avez une chambre pour ce soir ?", "Hello, do you have a room for tonight?"},
                {"1", "Yes, and it has a view of the sea.", "Oui, et elle a vue sur la mer."}};
        for (String[] d : dits) {
            int qui = Integer.parseInt(d[0]);
            Object t = neuf.newInstance(qui, qui == 0 ? "fr" : "en", qui == 0 ? "en" : "fr", 0);
            ecrire(t, "original", d[1]);
            ecrire(t, "traduction", d[2]);
            afficher.invoke(a, t);
        }
        calmer();
        // L'invité vient de parler : Duo dit sa phrase en français.
        Scene s = Scene.duo(true, false, -1, -1, 1, true, -1);
        Object[] moitie = (Object[]) lire(a, "moitie");
        for (int c = 0; c < 2; c++) {
            Method etat = moitie[c].getClass().getDeclaredMethod("etat", int.class, int.class);
            etat.setAccessible(true);
            etat.invoke(moitie[c], s.etat[c], s.bouton[c]);
        }
        ((Maree) lire(a, "maree")).aller(s.couleur == 0 ? u.moi : u.lui, s.couleur == 0 ? u.moi2 : u.lui2, s.haut, s.bas, s.houle, s.vitesse);
        View v = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
        v.measure(View.MeasureSpec.makeMeasureSpec(v.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(v.getHeight(), View.MeasureSpec.EXACTLY));
        v.layout(0, 0, v.getWidth(), v.getHeight());
        photo(v, "duo");
    }

    @Test public void vocal() throws Exception {
        options.edit().putString("theme", "bruyere").putInt("clarte", Habillage.CLAIR).commit();
        Vocal a = Robolectric.buildActivity(Vocal.class).setup().get();
        calmer();
        ((TextView) lire(a, "texteOriginal")).setText("Bon anniversaire ! On pense fort à vous, vivement cet été.");
        ((TextView) lire(a, "traduction")).setText("Happy birthday! We’re thinking of you, can’t wait for this summer.");
        ((TextView) lire(a, "minuteur")).setText("");
        ((Pilule) lire(a, "bouton")).dire(R.drawable.micro, "Recommencer l’enregistrement", null);
        ((View) lire(a, "actions")).setVisibility(View.VISIBLE);
        ((TextView) lire(a, "etat")).setText("");
        View s = ((Ecran) a).scroll, p = ((ViewGroup) s).getChildAt(0);
        int l = s.getWidth();
        p.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int h = p.getMeasuredHeight();
        s.measure(View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        s.layout(0, 0, l, h);
        photo(s, "vocal");
    }
}
