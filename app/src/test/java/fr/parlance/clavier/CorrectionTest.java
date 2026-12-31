package fr.parlance.clavier;

import static org.junit.Assert.*;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import java.io.File;
import java.io.FileOutputStream;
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

/** Le vrai clavier relié à un vrai champ de texte : choisir, taper, vérifier, retenir, reprendre. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = PhotosTest.FLIP)
public final class CorrectionTest {
    private Clavier clavier;
    private Disposition ecran;
    private EditText champ;
    private Activity activite;
    private View vue;

    @Before public void ouvrir() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        Habillage.options(app).edit().clear().putBoolean("vibrate", false).commit();
        app.getSharedPreferences("corrections_locales", 0).edit().clear().commit();
    }

    private void demarrer(String texte) throws Exception {
        activite = Robolectric.buildActivity(Activity.class).setup().get();
        champ = new EditText(activite);
        champ.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        champ.setText(texte);
        champ.setSelection(texte.length());
        clavier = Robolectric.buildService(Clavier.class).create().get();
        EditorInfo e = new EditorInfo();
        InputConnection c = champ.onCreateInputConnection(e);
        poser("mStartedInputConnection", c);
        poser("mInputEditorInfo", e);
        e.initialSelStart = e.initialSelEnd = texte.length();
        clavier.onStartInput(e, false);
        vue = clavier.onCreateInputView();
        clavier.onStartInputView(e, false);
        Field f = Clavier.class.getDeclaredField("layout");
        f.setAccessible(true);
        ecran = (Disposition) f.get(clavier);
        vue = ecran.root;
        int l = Math.round(activite.getResources().getDisplayMetrics().widthPixels);
        activite.setContentView(vue, new ViewGroup.LayoutParams(l, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Le dictionnaire se charge sur un autre fil.
        Field d = Clavier.class.getDeclaredField("dict");
        d.setAccessible(true);
        for (int i = 0; i < 200 && d.get(clavier) == null; i++) { Thread.sleep(20); ShadowLooper.idleMainLooper(); }
        assertNotNull(d.get(clavier));
        attendre();
    }

    private void poser(String nom, Object v) throws Exception {
        Field f = InputMethodService.class.getDeclaredField(nom);
        f.setAccessible(true);
        f.set(clavier, v);
    }

    /** Android prévient le clavier de la position du curseur ; ici, c'est au test de le faire. */
    private void attendre() throws Exception {
        for (int i = 0; i < 4; i++) {
            ShadowLooper.idleMainLooper(120, TimeUnit.MILLISECONDS);
            int a = champ.getSelectionStart(), z = champ.getSelectionEnd();
            clavier.onUpdateSelection(-1, -1, a, z, -1, -1);
            Thread.sleep(15);
        }
        for (int i = 0; i < 4; i++) { ShadowLooper.idleMainLooper(150, TimeUnit.MILLISECONDS); Thread.sleep(40); }
        ShadowLooper.idleMainLooper();
    }

    private static View trouver(View v, String nom) {
        if (v.getVisibility() != View.VISIBLE) return null;
        CharSequence d = v.getContentDescription();
        if (v.hasOnClickListeners() && (nom.contentEquals(d == null ? "" : d)
                || v instanceof android.widget.TextView && nom.contentEquals(((android.widget.TextView) v).getText()))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = trouver(((ViewGroup) v).getChildAt(i), nom);
            if (r != null) return r;
        }
        return null;
    }

    private void toucher(String nom) throws Exception {
        View v = trouver(vue, nom);
        assertNotNull("bouton absent : " + nom, v);
        assertTrue("bouton éteint : " + nom, v.isEnabled());
        v.performClick();
        attendre();
    }

    private void taper(String s) throws Exception {
        for (int i = 0; i < s.length(); i++) clavier.type(s.substring(i, i + 1));
        attendre();
    }

    private void photo(String nom) throws Exception {
        attendre();
        Bitmap b = Bitmap.createBitmap(vue.getWidth(), vue.getHeight(), Bitmap.Config.ARGB_8888);
        vue.draw(new Canvas(b));
        File d = new File(System.getProperty("photos", "out-tests/photos"));
        d.mkdirs();
        try (FileOutputStream f = new FileOutputStream(new File(d, nom + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, f); }
    }

    private String choisi() { return champ.getText().subSequence(champ.getSelectionStart(), champ.getSelectionEnd()).toString(); }

    private Object prive(Object o, String nom) throws Exception {
        Field f = o.getClass().getDeclaredField(nom);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Le doigt, sur le message de l'écran de correction. */
    private void doigt(String de, String vers) throws Exception {
        Object panneau = prive(ecran, "correction");
        android.widget.TextView m = (android.widget.TextView) prive(panneau, "message");
        float[] a = place(m, de), z = place(m, vers);
        long t = android.os.SystemClock.uptimeMillis();
        m.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, a[0], a[1], 0));
        if (!de.equals(vers)) for (int i = 1; i <= 8; i++)
            m.dispatchTouchEvent(MotionEvent.obtain(t, t + i * 10, MotionEvent.ACTION_MOVE, a[0] + (z[0] - a[0]) * i / 8, a[1] + (z[1] - a[1]) * i / 8, 0));
        m.dispatchTouchEvent(MotionEvent.obtain(t, t + 100, MotionEvent.ACTION_UP, z[0], z[1], 0));
        attendre();
    }

    private static float[] place(android.widget.TextView m, String mot) {
        int i = m.getText().toString().indexOf(mot) + mot.length() / 2, l = m.getLayout().getLineForOffset(i);
        return new float[]{m.getTotalPaddingLeft() + m.getLayout().getPrimaryHorizontal(i),
                m.getTotalPaddingTop() + (m.getLayout().getLineTop(l) + m.getLayout().getLineBottom(l)) / 2f - m.getScrollY()};
    }

    @Test public void taperPuisRetenir() throws Exception {
        demarrer("Je dicte avec vive voix tous les jours");
        photo("clavier-repos");
        int hauteur = vue.getHeight();
        toucher("Corriger le message");
        photo("correction-vide");
        doigt("vive", "voix");
        assertEquals("vive voix", choisi());
        photo("correction-choisi");
        assertEquals("le message au-dessus ne bouge pas", hauteur, vue.getHeight());
        toucher("Taper à la place de ce qui est choisi");
        taper("Vivavoi");
        photo("correction-taper");
        taper("x");
        toucher("OK : vérifier le texte tapé");
        photo("correction-verifier");
        assertEquals("Vivavoix", choisi());
        toucher("C’est bien écrit, revenir au clavier");
        assertEquals("Je dicte avec Vivavoix tous les jours", champ.getText().toString());
        assertEquals("retour à la fin du message", champ.length(), champ.getSelectionStart());
        assertFalse(clavier.enCorrection());
        assertEquals("Vivavoix écrit bien", new Memoire(clavier).appliquer("vive voix écrit bien"));
        // Le mot appris est ensuite proposé pendant la frappe.
        taper(" viva");
        assertNotNull(trouver(vue, "Vivavoix"));
        photo("clavier-predictions");
        toucher("Vivavoix");
        clavier.type("je");
        clavier.type(" ");
        attendre();
        assertNotNull("mot suivant", trouver(vue, "suis"));
        photo("clavier-mot-suivant");
        assertEquals(hauteur, vue.getHeight());
    }

    /** Une prise de {@code mots}, sans micro ni modèle : seul le moteur est remplacé. */
    private void dire(Runnable lancer, String... mots) throws Exception {
        org.robolectric.Shadows.shadowOf((android.app.Application) RuntimeEnvironment.getApplication())
                .grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        lancer.run();
        Object job = prive(prive(clavier, "voice"), "job");
        assertNotNull("le micro s'ouvre", job);
        Voix.Listener ecoute = (Voix.Listener) prive(job, "callback");
        ((Voix) prive(clavier, "voice")).cancel();
        ecoute.live();
        ecoute.words(mots[0], false, 0, 0, true);
        for (String m : mots) ecoute.words(m, true, 0, 0, true);
        clavier.toggleMic();
        ecoute.done(null);
        attendre();
    }

    private Runnable bouton(String nom) {
        return () -> {
            View v = trouver(vue, nom);
            assertNotNull("bouton absent : " + nom, v);
            v.performClick();
        };
    }

    @Test public void redirePuisContinuer() throws Exception {
        new Memoire(RuntimeEnvironment.getApplication()).retenir("en", "envie");
        demarrer("");
        dire(() -> clavier.toggleMic(), "je suis en train");
        assertEquals("Je suis envie train.", champ.getText().toString());
        photo("dictee-puis-corriger");
        toucher("Corriger envie");
        assertEquals("envie", choisi());
        dire(bouton("Redire ce qui est choisi"), "en");
        assertEquals("le mot redit reste celui qui est dit", "Je suis en train.", champ.getText().toString());
        assertEquals("en", choisi());
        // « Oui, la suite » : la règle fautive part, le micro se rouvre à la fin du message.
        dire(bouton("C’est bien écrit, continuer à dicter à la fin du message"), "je range en ville");
        assertEquals("Je suis en train. Je range en ville.", champ.getText().toString());
        assertFalse(clavier.enCorrection());
    }

    @Test public void redireUnePhrase() throws Exception {
        demarrer("Bonjour Marie. Je sue en r'tard ! À demain");
        clavier.corriger(18, 21);
        attendre();
        toucher("Choisir toute la phrase");
        assertEquals("Je sue en r'tard", choisi());
        dire(bouton("Redire ce qui est choisi"), "je suis en retard");
        assertEquals("Bonjour Marie. Je suis en retard ! À demain", champ.getText().toString());
        photo("correction-phrase");
        assertNotNull("rien n’est retenu d’office", trouver(vue, "Toujours écrire « Je suis en retard » pour « Je sue en r'tard ». Désactivé."));
        dire(bouton("Redire encore"), "je serai en retard");
        assertEquals("Bonjour Marie. Je serai en retard ! À demain", champ.getText().toString());
        toucher("Remettre le texte d’avant");
        assertEquals("Bonjour Marie. Je sue en r'tard ! À demain", champ.getText().toString());
    }

    @Test public void remettreEtMotProche() throws Exception {
        demarrer("Il et parti. Merci");
        clavier.corriger(3, 5);
        attendre();
        photo("correction-proches");
        toucher("Remplacer par est");
        assertEquals("Il est parti. Merci", champ.getText().toString());
        toucher("Remettre le texte d’avant");
        assertEquals("Il et parti. Merci", champ.getText().toString());
        assertEquals("et", choisi());
        toucher("Choisir toute la phrase");
        assertEquals("Il et parti", choisi());
        toucher("Supprimer ce qui est choisi");
        assertTrue(clavier.enCorrection());
        assertTrue(vue.isShown());
        toucher("Fermer la correction");
        assertEquals(champ.length(), champ.getSelectionStart());
        assertTrue("rien d'appris sur un petit mot", new Memoire(clavier).liste().isEmpty());
    }

    @Test public void fausseRegleSupprimee() throws Exception {
        new Memoire(RuntimeEnvironment.getApplication()).retenir("en", "envie");
        demarrer("Je suis envie train");
        clavier.corriger(8, 13);
        attendre();
        toucher("Taper à la place de ce qui est choisi");
        taper("en");
        clavier.finTaper();
        attendre();
        photo("correction-regle-fausse");
        toucher("C’est bien écrit, revenir au clavier");
        assertEquals("Je suis en train", champ.getText().toString());
        assertEquals("Je suis en train", new Memoire(clavier).appliquer("Je suis en train"));
    }

    @Test public void options() throws Exception {
        demarrer("Bonjour");
        int hauteur = vue.getHeight();
        toucher("Options du clavier");
        photo("options");
        assertEquals(hauteur, vue.getHeight());
        assertTrue(ecran.retour());
        attendre();
        assertNotNull(trouver(vue, "Options du clavier"));
        ecran.rappel();
        photo("clavier-rappel");
    }

    @Test @Config(qualifiers = PhotosTest.PAYSAGE) public void paysage() throws Exception {
        demarrer("Je dicte avec vive voix tous les jours");
        clavier.corriger(14, 23);
        photo("correction-paysage");
        toucher("Taper à la place de ce qui est choisi");
        taper("Vivavoix");
        clavier.finTaper();
        photo("correction-verifier-paysage");
        toucher("C’est bien écrit, revenir au clavier");
        taper(" bon");
        photo("clavier-predictions-paysage");
        toucher("bonne");
        assertTrue(champ.getText().toString().endsWith(" bonne "));
    }
}
