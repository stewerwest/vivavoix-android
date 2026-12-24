package fr.parlance.clavier;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** La barre du téléphone est parfois annoncée après le calcul de la hauteur : le clavier doit la redemander. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = PhotosTest.FLIP)
public class HauteurTest {
    private static WindowInsets barre(int px) {
        return new WindowInsets.Builder().setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, px)).build();
    }

    /** La fenêtre du clavier : compte les mises en page demandées une fois le passage terminé. */
    private static class Fenetre extends FrameLayout {
        int demandes;
        Fenetre(Context c) { super(c); }
        @Override public void requestLayout() { demandes++; super.requestLayout(); }

        /** Comme Android : marges, mesure et placement dans le même passage. */
        int passage(WindowInsets marges) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            getChildAt(0).dispatchApplyWindowInsets(marges);
            measure(MeasureSpec.makeMeasureSpec(1080, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(2640, MeasureSpec.AT_MOST));
            layout(0, 0, getMeasuredWidth(), getMeasuredHeight());
            demandes = 0;
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            return demandes;
        }
    }

    @Test public void barreAnnonceeTropTard() {
        Clavier c = Robolectric.buildService(Clavier.class).create().get();
        View v = c.onCreateInputView();
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Fenetre f = new Fenetre(a);
        f.addView(v, new FrameLayout.LayoutParams(-1, -2));
        a.setContentView(f);
        f.passage(barre(0));
        assertTrue("la barre apparaît : la hauteur doit être redemandée", f.passage(barre(126)) > 0);
        assertTrue(v.getPaddingBottom() >= 126);
        assertEquals("rien n'a changé : rien à refaire", 0, f.passage(barre(126)));
        assertTrue("la barre disparaît", f.passage(barre(0)) > 0);
    }
}
