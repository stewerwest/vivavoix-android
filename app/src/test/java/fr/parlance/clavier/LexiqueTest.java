package fr.parlance.clavier;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Le lexique embarqué ne contient ni insulte ni juron, et le clavier n'en propose aucun. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LexiqueTest {
    private static InputStream embarque() throws IOException {
        return RuntimeEnvironment.getApplication().getAssets().open("mots.txt");
    }

    private static Set<String> ecartes() throws IOException {
        Path f = Paths.get("../outils/mots-ecartes.txt");
        if (!Files.exists(f)) f = Paths.get("outils/mots-ecartes.txt");
        Set<String> s = new HashSet<>();
        for (String l : Files.readAllLines(f, StandardCharsets.UTF_8))
            if (!l.startsWith("#") && !l.trim().isEmpty()) s.addAll(Arrays.asList(l.trim().split("\\s+")));
        return s;
    }

    private static String nu(String mot) {
        return mot.replaceFirst("^(?:[ldjmtsnc]|qu)'", "");
    }

    @Test public void lexiqueEmbarque() throws IOException {
        Set<String> non = ecartes(), mots = new HashSet<>();
        assertTrue("liste vide", non.size() > 300);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(embarque(), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) {
                assertFalse(l, non.contains(l) || non.contains(nu(l)));
                mots.add(l);
            }
        }
        assertTrue("trop de mots retirés : " + mots.size(), mots.size() > 39600 && mots.size() < 40000);
        // Ceux qui leur ressemblent restent.
        for (String m : new String[] {"bonjour", "culotte", "culture", "pissenlit", "gitan", "pédale", "macaque",
                "enflure", "branle-bas", "connaître", "youpi", "bridge", "japon", "vietnamien", "député", "salon"})
            assertTrue(m, mots.contains(m));
    }

    @Test public void jamaisPropose() throws IOException {
        Suggestions s = new Suggestions(embarque());
        Set<String> non = ecartes();
        for (String mot : non)
            for (int n = 1; n <= mot.length(); n++)
                for (String p : s.propose(mot.substring(0, n)))
                    assertFalse(mot.substring(0, n) + " → " + p, non.contains(p) || non.contains(nu(p)));
        assertTrue(Arrays.asList(s.propose("bonj")).contains("bonjour"));
        assertTrue(Arrays.asList(s.propose("culo")).contains("culotte"));
    }
}
