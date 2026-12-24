package fr.parlance.clavier;

import static org.junit.Assert.*;

import android.app.ActivityManager;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Le grand modèle de relecture n'est chargé que sur un appareil qui peut le porter. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PuissanceTest {
    private static boolean avec(long ko, boolean faible) {
        Context c = RuntimeEnvironment.getApplication();
        ActivityManager a = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        m.totalMem = ko * 1024;
        Shadows.shadowOf(a).setMemoryInfo(m);
        Shadows.shadowOf(a).setIsLowRamDevice(faible);
        return Puissance.grandModele(c);
    }

    @Test public void selonLaMemoire() {
        assertFalse("téléphone simulé, 2,7 Go", avec(2789888, false));
        assertFalse("téléphone de 4 Go", avec(3900000, false));
        assertTrue("tablette Redmi de 6 Go", avec(5850392, false));
        assertTrue("Galaxy Z Flip5, 8 Go", avec(7400000, false));
        assertFalse("Android Go", avec(5850392, true));
    }
}
