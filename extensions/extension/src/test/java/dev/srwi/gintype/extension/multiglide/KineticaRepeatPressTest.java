package dev.srwi.gintype.extension.multiglide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class KineticaRepeatPressTest {

    private static int code(char c) {
        return MultiGlideAlphabet.charIndex(c);
    }

    private static MultiGlideInputToken swipe(int stream, String keys, long t0, long t1) {
        List<MultiGlideInputToken.TouchPoint> pts = Arrays.asList(
                new MultiGlideInputToken.TouchPoint(0f, 0f, t0, 0),
                new MultiGlideInputToken.TouchPoint(100f, 0f, t1, 0));
        List<MultiGlideInputToken.KeyContact> contacts = new ArrayList<>();
        long step = (t1 - t0) / keys.length();
        for (int i = 0; i < keys.length(); i++) {
            contacts.add(new MultiGlideInputToken.KeyContact(code(keys.charAt(i)), t0 + i * step, t0 + (i + 1) * step));
        }
        return MultiGlideInputToken.swipe(0, stream, pts, 100f, t0, t1, contacts,
                Collections.emptyList(), false, false);
    }

    private static MultiGlideInputToken tap(int stream, char c, long t0, long t1) {
        return MultiGlideInputToken.tap(0, stream, c, 0f, 0f, t0, t1);
    }

    @Test
    public void swipeEndingOnKeyThenSwipeStartingOnItIsARepeat() {
        // "bes" + "ser" for "besser"
        Set<Integer> r = KineticaDtwDecoder.repeatedPressCodes(Arrays.asList(
                tap(1, 'b', 0, 179), swipe(0, "es", 149, 322), swipe(0, "ser", 450, 746)));
        assertEquals(Collections.singleton(code('s')), r);
    }

    @Test
    public void swipeEndingOnKeyThenTapOnItIsARepeat() {
        // "das" swipe + tap "s" for "dass"
        Set<Integer> r = KineticaDtwDecoder.repeatedPressCodes(Arrays.asList(
                swipe(0, "dsas", 0, 361), tap(0, 's', 1583, 1657)));
        assertEquals(Collections.singleton(code('s')), r);
    }

    @Test
    public void overlappingPressesAreNotARepeat() {
        // The second press starts while the first is still down (two-thumb handover)
        Set<Integer> r = KineticaDtwDecoder.repeatedPressCodes(Arrays.asList(
                swipe(0, "es", 0, 300), swipe(1, "ser", 250, 600)));
        assertTrue(r.isEmpty());
    }

    @Test
    public void differentKeysAreNotARepeat() {
        Set<Integer> r = KineticaDtwDecoder.repeatedPressCodes(Arrays.asList(
                swipe(0, "op", 0, 300), tap(1, 'o', 400, 500)));
        assertTrue(r.isEmpty());
    }

    @Test
    public void doubledLetterDetectionHandlesEszettAndCase() {
        assertTrue(KineticaDtwDecoder.hasDoubledLetter("dass", code('s')));
        assertTrue(KineticaDtwDecoder.hasDoubledLetter("daß", code('s')));
        assertTrue(KineticaDtwDecoder.hasDoubledLetter("Tonne", code('n')));
        assertFalse(KineticaDtwDecoder.hasDoubledLetter("das", code('s')));
        assertFalse(KineticaDtwDecoder.hasDoubledLetter("Tinten", code('n')));
        assertFalse(KineticaDtwDecoder.hasDoubledLetter("sasa", code('s')));
    }

    @Test
    public void readingThatCollapsesTheRepeatIsLowered() {
        List<KineticaDtwDecoder.Candidate> list = Arrays.asList(
                new KineticaDtwDecoder.Candidate("das", 0.52f, 0.34f, false),
                new KineticaDtwDecoder.Candidate("dass", 0.47f, 0.22f, false));
        List<KineticaDtwDecoder.Candidate> out = KineticaDtwDecoder.applyRepeatPressKeep(
                list, Collections.singleton(code('s')));
        assertEquals("dass", out.get(0).word);
        assertEquals(0.47f, out.get(0).score, 1e-6f);
        assertEquals(0.52f * KineticaConstants.REPEAT_PRESS_MISS_KEEP, out.get(1).score, 1e-6f);
    }

    @Test
    public void noRepeatLeavesCandidatesUntouched() {
        List<KineticaDtwDecoder.Candidate> list = Collections.singletonList(
                new KineticaDtwDecoder.Candidate("das", 0.52f, 0.34f, false));
        assertSame(list, KineticaDtwDecoder.applyRepeatPressKeep(list, Collections.emptySet()));
    }
}
