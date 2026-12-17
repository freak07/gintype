package dev.srwi.gintype.extension.multiglide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.srwi.gintype.extension.multiglide.KineticaDtwDecoder.Candidate;

public final class KineticaMergeBeamTest {

    private static List<String> words(List<Candidate> cs) {
        List<String> out = new ArrayList<>();
        for (Candidate c : cs) out.add(c.word);
        return out;
    }

    /**
     * From a user trace: the whole-swipe passes fill the list (Globe 0.142, then poor fits down
     * to 0.027) and only the two-thumb beam reads "glaube" (0.129). It must not be dropped just
     * because it doesn't beat the pass lead.
     */
    @Test
    public void beamWordBelowPassLeadStillCompetesOnScore() {
        List<Candidate> passes = Arrays.asList(
                new Candidate("Globe", 0.142f, 0.52f, true),
                new Candidate("Gleb", 0.079f, 0.57f, true),
                new Candidate("Flöhe", 0.060f, 0.77f, true),
                new Candidate("gelb", 0.060f, 1.24f, false),
                new Candidate("flöhe", 0.050f, 0.77f, false),
                new Candidate("halbe", 0.049f, 0.76f, false),
                new Candidate("Gelb", 0.049f, 1.24f, true),
                new Candidate("gelbe", 0.046f, 1.01f, false),
                new Candidate("Fliesen", 0.038f, 1.05f, true),
                new Candidate("Felgen", 0.027f, 1.14f, true));
        List<Candidate> beam = Arrays.asList(
                new Candidate("Globe", 0.142f, 0.52f, true),
                new Candidate("glaube", 0.129f, 0.45f, false),
                new Candidate("Glaube", 0.128f, 0.45f, true),
                new Candidate("glauben", 0.107f, 0.52f, false));

        List<String> merged = words(KineticaDtwDecoder.mergeBeam(passes, beam));

        assertEquals(KineticaConstants.TOP_K, merged.size());
        assertEquals("Globe", merged.get(0));
        assertEquals("glaube", merged.get(1));
        assertEquals("Glaube", merged.get(2));
        // At most BEAM_MAX_NEW new beam words enter when the pass list is full.
        assertFalse(merged.contains("glauben"));
        assertFalse(merged.contains("Felgen"));
    }

    @Test
    public void beamWordAboveLeadStillTakesTheTop() {
        List<Candidate> passes = Arrays.asList(
                new Candidate("fällig", 0.117f, 0.44f, false),
                new Candidate("Globe", 0.100f, 0.55f, true));
        List<Candidate> beam = Arrays.asList(new Candidate("glaube", 0.150f, 0.40f, false));
        List<String> merged = words(KineticaDtwDecoder.mergeBeam(passes, beam));
        assertEquals(Arrays.asList("glaube", "fällig", "Globe"), merged);
        assertTrue(merged.size() <= KineticaConstants.TOP_K);
    }
}
