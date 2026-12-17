package dev.srwi.gintype.extension.multiglide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import dev.srwi.gintype.extension.multiglide.MultiGlideGeometry.KeySpec;
import dev.srwi.gintype.extension.multiglide.MultiGlideInputToken.TouchPoint;
import dev.srwi.gintype.extension.multiglide.MultiGlideInputToken.WordCandidate;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

public class MultiGlideDecoderTest {

    private MultiGlideGeometry geometry;
    private MultiGlideTrie trie;
    private MultiGlideBigramTable bigrams;
    private KineticaDtwDecoder decoder;

    @Before
    public void setUp() {
        geometry = MultiGlideGeometry.createStandardLayout(1080f, 680f, true);
        trie = new MultiGlideTrie(4096);
        bigrams = new MultiGlideBigramTable();

        insertQuantized("hallo", 85000, false, "de");
        insertQuantized("halten", 40000, false, "de");
        insertQuantized("heute", 92000, false, "de");
        insertQuantized("Welt", 78000, true, "de");
        insertQuantized("müssen", 88000, false, "de");
        insertQuantized("schreiben", 75000, false, "de");
        insertQuantized("wir", 98000, false, "de");
        insertQuantized("als", 95000, false, "de");
        insertQuantized("las", 42000, false, "de");
        insertQuantized("as", 25000, false, "de");
        insertQuantized("sie", 97000, false, "de");
        insertQuantized("Hunde", 70000, true, "de");
        insertQuantized("hunde", 70000, false, "de");
        insertQuantized("wie", 96000, false, "de");
        insertQuantized("nochmal", 91000, false, "de");
        insertQuantized("Monica", 20000, true, "de");
        insertQuantized("sempre", 84000, false, "it");

        bigrams.put("wir", "müssen", 1200);
        bigrams.put("wir", "schreiben", 900);
        bigrams.freeze();

        decoder = new KineticaDtwDecoder();
    }

    @Test
    public void decodesSingleSwipeForHallo() {
        MultiGlideInputToken swipeHallo = buildSwipeToken(0, "halo", 100L, 350L);
        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipeHallo), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("hallo", results.get(0).word);
    }

    @Test
    public void decodesTwoFingerSwipeAndSwipe() {
        // Finger 0 swipes h -> a -> l, Finger 1 swipes l -> o
        MultiGlideInputToken leftSwipe = buildSwipeToken(0, "hal", 100L, 220L);
        MultiGlideInputToken rightSwipe = buildSwipeToken(1, "lo", 210L, 330L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, rightSwipe), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("hallo", results.get(0).word);
    }

    @Test
    public void decodesTapPlusSwipeCombination() {
        // Finger 0 taps 'h', Finger 1 swipes e -> u -> t -> e
        KeySpec hKey = geometry.keySpec('h');
        assertNotNull(hKey);
        MultiGlideInputToken tapH = MultiGlideInputToken.tap(
                0, 'h', hKey.centerX, hKey.centerY, 100L, 140L);
        MultiGlideInputToken swipeEute = buildSwipeToken(1, "eute", 130L, 320L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(tapH, swipeEute), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("heute", results.get(0).word);
    }

    @Test
    public void decodesSwipePlusTapAndPreservesGermanNounCapitalization() {
        // Finger 0 swipes w -> e -> l, Finger 1 taps 't' -> "Welt"
        MultiGlideInputToken swipeWel = buildSwipeToken(0, "wel", 100L, 260L);
        KeySpec tKey = geometry.keySpec('t');
        assertNotNull(tKey);
        MultiGlideInputToken tapT = MultiGlideInputToken.tap(
                1, 't', tKey.centerX, tKey.centerY, 380L, 420L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipeWel, tapT), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("Welt", results.get(0).word);
    }

    @Test
    public void decodesGermanUmlautWithBigram() {
        MultiGlideInputToken swipeMussen = buildSwipeToken(0, "muesen", 100L, 360L);
        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipeMussen), trie, bigrams, geometry, "wir");

        assertFalse(results.isEmpty());
        assertEquals("müssen", results.get(0).word);
    }

    @Test
    public void decodesAlternatingDualThumbSwipeForSchreiben() {
        // User scenario: Left thumb swipes s -> c -> r -> e (stream 0)
        // Right thumb swipes h -> i -> b -> n (stream 1)
        MultiGlideInputToken leftSwipe = buildSwipeToken(0, "scre", 100L, 380L);
        MultiGlideInputToken rightSwipe = buildSwipeToken(1, "hibn", 160L, 460L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, rightSwipe), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("schreiben", results.get(0).word);
    }

    @Test
    public void decodesTapPlusTapPlusSwipeForNochmal() {
        // Scenario reported by user: tap 'c' and 'a' on left thumb, swipe "nohml" on right thumb
        KeySpec cKey = geometry.keySpec('c');
        KeySpec aKey = geometry.keySpec('a');
        assertNotNull(cKey);
        assertNotNull(aKey);

        MultiGlideInputToken tapC = MultiGlideInputToken.tap(0, 0, 'c', cKey.centerX, cKey.centerY, 100L, 140L);
        MultiGlideInputToken tapA = MultiGlideInputToken.tap(0, 0, 'a', aKey.centerX, aKey.centerY, 300L, 340L);
        MultiGlideInputToken swipeNohml = buildSwipeToken(1, "nohml", 120L, 420L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(tapC, tapA, swipeNohml), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("nochmal", results.get(0).word);
    }

    @Test
    public void decodesSingleSwipeForWie() {
        MultiGlideInputToken swipeWie = buildSwipeToken(0, "wie", 100L, 300L);
        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipeWie), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("wie", results.get(0).word);
    }

    @Test
    public void decodesSwipePlusTapForWie() {
        // User swipes w -> i and then taps 'e'
        MultiGlideInputToken swipeWi = buildSwipeToken(0, "wi", 100L, 250L);
        KeySpec eKey = geometry.keySpec('e');
        assertNotNull(eKey);
        MultiGlideInputToken tapE = MultiGlideInputToken.tap(1, 1, 'e', eKey.centerX, eKey.centerY, 300L, 340L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipeWi, tapE), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("wie", results.get(0).word);
    }

    @Test
    public void dynamicMidlineIgnoresAsymmetricUmlautColumn() {
        MultiGlideGeometry geo = MultiGlideGeometry.createStandardLayout(1080f, 680f, true);
        // Add German 11th-column umlauts on the far right (should NOT shift t/z & g/h midline)
        List<KeySpec> specs = new ArrayList<>(30);
        for (int i = 0; i < MultiGlideAlphabet.ALPHABET_SIZE; i++) {
            KeySpec ks = geo.keySpecByIdx(i);
            if (ks != null) specs.add(ks);
        }
        specs.add(new KeySpec('ü', 1140f, geo.keySpec('p').centerY, 98f, 140f));
        specs.add(new KeySpec('ö', 1140f, geo.keySpec('l').centerY, 98f, 140f));
        specs.add(new KeySpec('ä', 1190f, geo.keySpec('l').centerY, 98f, 140f));
        geo.setKeys(specs, 98f, 140f, true);

        float tZMid = (geo.keySpec('t').centerX + geo.keySpec('z').centerX) * 0.5f;
        float gHMid = (geo.keySpec('g').centerX + geo.keySpec('h').centerX) * 0.5f;
        float expectedMid = (tZMid + gHMid) * 0.5f;
        assertEquals(expectedMid, geo.midlinePx(), 0.5f);
        assertTrue(geo.hasDedicatedUmlauts());
    }

    static final class FakeSoftKeyDef {
        final List<CharSequence> i; // labels
        final String m; // contentDescription

        FakeSoftKeyDef(String label) {
            this.i = Arrays.asList((CharSequence) label);
            this.m = label;
        }
    }

    static final class FakeSoftKeyView {
        final FakeSoftKeyDef e;

        FakeSoftKeyView(String label) {
            this.e = new FakeSoftKeyDef(label);
        }
    }

    @Test
    public void extractsNativeLayoutKeysWithoutTextViewsIncludingUmlauts() {
        String letters = "qwertzuiopasdfghjklyxcvbnmüöä";
        int n = letters.length();
        Object[] keyObjs = new Object[n];
        float[] cx = new float[n];
        float[] cy = new float[n];
        int[] w = new int[n];
        int[] h = new int[n];
        for (int idx = 0; idx < n; idx++) {
            char ch = letters.charAt(idx);
            keyObjs[idx] = new FakeSoftKeyView(String.valueOf(ch));
            cx[idx] = 50f + (idx % 11) * 98f;
            cy[idx] = 220f + (idx / 11) * 145f; // realistic offset from suggestion bar
            w[idx] = 96;
            h[idx] = 140;
        }
        boolean[] hasUmlaut = new boolean[] {false};
        List<KeySpec> extracted = GboardMultiGlideRuntime.extractKeysFromNativeLayoutArrays(
                keyObjs, cx, cy, w, h, hasUmlaut);

        assertEquals(n, extracted.size());
        assertTrue(hasUmlaut[0]);

        MultiGlideGeometry geo = new MultiGlideGeometry();
        geo.setKeys(extracted, 96f, 140f, hasUmlaut[0]);
        assertTrue(geo.isValid());
        // Verify row Y offset from suggestion bar is preserved
        assertEquals(220f, geo.keySpec('q').centerY, 0.1f);
        assertEquals(geo.keySpec('q').centerX, extracted.get(0).centerX, 0.1f);
    }

    @Test
    public void decodesSimultaneousDualThumbEvenWhenArrivalOrderSwapped() {
        // Right thumb ("lo") arrives slightly earlier than left thumb ("hal") inside ORDER_AMBIG_MS (120ms)
        MultiGlideInputToken rightEarly = buildSwipeToken(1, "lo", 100L, 260L);
        MultiGlideInputToken leftSlightlyLater = buildSwipeToken(0, "hal", 145L, 290L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(rightEarly, leftSlightlyLater), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("hallo", results.get(0).word);
    }

    @Test
    public void decodesTapInterruptingSwipeMidGesture() {
        // Right thumb swipes h -> l -> o while left thumb interrupts with tap 'a'
        MultiGlideInputToken rightSwipe = buildSwipeToken(1, "hlo", 100L, 420L);
        KeySpec aKey = geometry.keySpec('a');
        assertNotNull(aKey);
        MultiGlideInputToken leftTapA = MultiGlideInputToken.tap(
                0, 0, 'a', aKey.centerX, aKey.centerY, 220L, 250L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(rightSwipe, leftTapA), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("hallo", results.get(0).word);
    }

    @Test
    public void decodesSwipeAroundSwipeInterleaveForSempre() {
        // Left thumb swipes s->e->r->e around right thumb swiping m->p
        MultiGlideInputToken leftOuter = buildSwipeToken(0, "sere", 100L, 520L);
        MultiGlideInputToken rightInner = buildSwipeToken(1, "mp", 240L, 380L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftOuter, rightInner), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("sempre", results.get(0).word);
    }

    @Test
    public void pointerTrackExtractsStickyKeyContactsAndDwellRuns() {
        KeySpec hKey = geometry.keySpec('h');
        KeySpec aKey = geometry.keySpec('a');
        KeySpec lKey = geometry.keySpec('l');
        KeySpec oKey = geometry.keySpec('o');
        assertNotNull(hKey);
        assertNotNull(aKey);
        assertNotNull(lKey);
        assertNotNull(oKey);

        GboardMultiGlideRuntime.PointerTrack track = new GboardMultiGlideRuntime.PointerTrack(
                0, hKey.centerX, hKey.centerY, 100L, 'h', true, 0, geometry);
        // Dwell inside DWELL_RADIUS_KW for >= 150ms without large displacement
        track.addPoint(hKey.centerX + 0.5f, hKey.centerY, 180L, geometry);
        track.addPoint(hKey.centerX + 0.8f, hKey.centerY, 270L, geometry);
        // Move to 'a', linger slightly inside STICKY_INFLATE_KW, then 'l' -> 'o'
        track.addPoint(aKey.centerX, aKey.centerY, 330L, geometry);
        track.addPoint(aKey.centerX + geometry.keyWidthPx * 0.55f, aKey.centerY, 360L, geometry);
        track.addPoint(lKey.centerX, lKey.centerY, 410L, geometry);
        track.addPoint(oKey.centerX, oKey.centerY, 470L, geometry);

        MultiGlideInputToken tok = track.toToken(geometry.keyWidthPx * 0.38f);
        assertNotNull(tok);
        assertEquals(MultiGlideInputToken.Kind.SWIPE, tok.kind);
        assertFalse("Expected stationary dwell run to be recorded", tok.dwells.isEmpty());
        assertTrue("Dwell must span >= 150ms",
                tok.dwells.get(0).tExit - tok.dwells.get(0).tEnter >= KineticaConstants.DWELL_MIN_MS);
        assertTrue("Expected key contacts along h-a-l-o", tok.keyContacts.size() >= 4);
    }

    @Test
    public void rescuePassFindsWordWhenEndpointStartsFarOutsideRadius() {
        // Build swipe for "hallo" whose first point starts 1.9 kw away above 'q' instead of 'h'
        KeySpec qKey = geometry.keySpec('q');
        KeySpec hKey = geometry.keySpec('h');
        KeySpec aKey = geometry.keySpec('a');
        KeySpec lKey = geometry.keySpec('l');
        KeySpec oKey = geometry.keySpec('o');
        List<TouchPoint> pts = Arrays.asList(
                new TouchPoint(qKey.centerX, qKey.centerY - geometry.keyWidthPx * 1.1f, 100L, 0),
                new TouchPoint(hKey.centerX, hKey.centerY, 160L, 0),
                new TouchPoint(aKey.centerX, aKey.centerY, 240L, 0),
                new TouchPoint(lKey.centerX, lKey.centerY, 310L, 0),
                new TouchPoint(oKey.centerX, oKey.centerY, 380L, 0)
        );
        MultiGlideInputToken noisy = MultiGlideInputToken.swipe(0, 0, pts, 600f, 100L, 380L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(noisy), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("hallo", results.get(0).word);
    }

    @Test
    public void quantizedCorpusFrequenciesPreventShortWordDomination() throws IOException {
        String corpus = ""
                + "ich\t5890279\t0\n"
                + "ist\t2900000\t0\n"
                + "hallo\t85000\t0\n"
                + "schreiben\t75000\t0\n"
                + "schreibt\t12000\t0\n";
        MultiGlideTrie loaded = MultiGlideDictionaryLoader.loadTrieFromStream(
                new ByteArrayInputStream(corpus.getBytes(StandardCharsets.UTF_8)), "de", false);

        int ichFreq = loaded.lookupFrequency("ich");
        int schreibenFreq = loaded.lookupFrequency("schreiben");
        assertTrue("Expected quantized frequency in [1,255], was " + ichFreq, ichFreq >= 1 && ichFreq <= 255);
        assertTrue("Expected quantized frequency in [1,255], was " + schreibenFreq,
                schreibenFreq >= 1 && schreibenFreq <= 255);
        assertTrue(ichFreq > schreibenFreq);

        MultiGlideInputToken leftSwipe = buildSwipeToken(0, "scre", 100L, 380L);
        MultiGlideInputToken rightSwipe = buildSwipeToken(1, "hibn", 160L, 460L);
        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, rightSwipe), loaded, new MultiGlideBigramTable(), geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("schreiben", results.get(0).word);
    }

    @Test
    public void streamPassDecodesInterleavedHandoverWithinAllowance() {
        // Right thumb swipes m->u->n (100..440ms), left thumb swipes e->s->e (190..380ms)
        // Right thumb finishes 'u' slightly around the time left starts 'e'; 1 cut (mu|n) decodes "müssen".
        MultiGlideInputToken rightSwipe = buildSwipeTokenWithContacts(1, 1, "mun", 100L, 440L);
        MultiGlideInputToken leftSwipe = buildSwipeTokenWithContacts(0, 0, "ese", 190L, 380L);

        List<WordCandidate> streamResults = decoder.streamPassOnly(
                Arrays.asList(rightSwipe, leftSwipe), trie, bigrams, geometry, null);
        assertFalse(streamResults.isEmpty());
        assertEquals("müssen", streamResults.get(0).word);

        // Also verify stream pass decodes interleaved swipe + double-handover taps ("nochmal": c, a + swipe "nohml")
        KeySpec cKey = geometry.keySpec('c');
        KeySpec aKey = geometry.keySpec('a');
        MultiGlideInputToken tapC = MultiGlideInputToken.tap(0, 0, 'c', cKey.centerX, cKey.centerY, 180L, 210L);
        MultiGlideInputToken tapA = MultiGlideInputToken.tap(0, 0, 'a', aKey.centerX, aKey.centerY, 320L, 350L);
        MultiGlideInputToken swipeNohml = buildSwipeTokenWithContacts(1, 1, "nohml", 100L, 440L);
        List<WordCandidate> mixedStream = decoder.streamPassOnly(
                Arrays.asList(swipeNohml, tapC, tapA), trie, bigrams, geometry, null);
        assertFalse(mixedStream.isEmpty());
        assertEquals("nochmal", mixedStream.get(0).word);
    }

    @Test
    public void runtimePointerTrackRejectsJitterAndDropsRestingFinger() {
        KeySpec kKey = geometry.keySpec('k');
        assertNotNull(kKey);
        float swipeThreshold = Math.max(22f, geometry.keyWidthPx * 0.24f);

        GboardMultiGlideRuntime.PointerTrack jitterTrack = new GboardMultiGlideRuntime.PointerTrack(
                0, kKey.centerX, kKey.centerY, 100L, 'k', true, 1, geometry);
        jitterTrack.overlapped = true;
        // Oscillate 6px back and forth: cumulative arc > swipeThreshold, net displacement ~6px
        for (int i = 1; i <= 10; i++) {
            float dx = (i % 2 == 0) ? 0f : 6f;
            jitterTrack.addPoint(kKey.centerX + dx, kKey.centerY, 100L + i * 50L, geometry);
        }
        assertFalse(jitterTrack.isSwipe(swipeThreshold));
        assertTrue(jitterTrack.isRestingFinger(swipeThreshold));
    }

    /**
     * Real two-thumb "und" from a user trace: right thumb swipes down from "u" but drifts left
     * (u-h-b), left thumb taps "d" while the swipe is ending. "Dub" needs the "d" read before
     * the whole swipe although it landed 162ms after the swipe started; that order must
     * not win over "und".
     */
    @Test
    public void tapLandingDuringOtherThumbSwipeIsNotReadBeforeIt() {
        List<MultiGlideGeometry.KeySpec> specs = new ArrayList<>();
        specs.add(new MultiGlideGeometry.KeySpec('y', 218.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('x', 325.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('c', 432.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('v', 539.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('b', 646.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('n', 753.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('m', 860.0f, 387.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('a', 112.0f, 240.0f, 106.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('s', 218.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('d', 325.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('f', 432.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('g', 539.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('h', 646.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('j', 753.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('k', 860.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('l', 967.0f, 240.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('q', 58.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('w', 165.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('e', 272.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('r', 379.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('t', 486.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('z', 593.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('u', 700.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('i', 807.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('o', 914.0f, 93.0f, 107.0f, 147.0f));
        specs.add(new MultiGlideGeometry.KeySpec('p', 1021.0f, 93.0f, 107.0f, 147.0f));
        MultiGlideGeometry userGeometry = new MultiGlideGeometry();
        userGeometry.setKeys(specs, 107.0f, 147.0f, false);

        insertQuantized("und", 98000, false, "de");
        insertQuantized("Dub", 8000, true, "de");

        float[][] raw = new float[][]{
                new float[]{0, 703.3f, 145.3f}, new float[]{25, 698.4f, 164.2f}, new float[]{27, 696.6f, 172.8f},
                new float[]{29, 694.4f, 183.2f}, new float[]{34, 689.4f, 204.2f}, new float[]{35, 688.4f, 211.0f},
                new float[]{38, 686.4f, 224.2f}, new float[]{42, 682.4f, 244.2f}, new float[]{43, 681.9f, 249.0f},
                new float[]{47, 680.4f, 263.2f}, new float[]{51, 679.4f, 280.2f}, new float[]{52, 679.4f, 282.5f},
                new float[]{55, 679.4f, 294.2f}, new float[]{60, 678.4f, 305.2f}, new float[]{64, 679.4f, 317.2f},
                new float[]{69, 681.3f, 326.9f}, new float[]{73, 683.4f, 336.2f}, new float[]{77, 684.3f, 342.6f},
                new float[]{82, 686.4f, 349.2f}, new float[]{85, 687.2f, 353.3f}, new float[]{90, 689.4f, 359.2f},
                new float[]{94, 690.8f, 361.3f}, new float[]{99, 693.4f, 365.2f}, new float[]{102, 694.5f, 366.9f},
                new float[]{104, 695.4f, 368.2f}, new float[]{110, 696.9f, 368.9f}, new float[]{116, 698.4f, 373.2f},
                new float[]{120, 700.4f, 374.2f}, new float[]{127, 701.9f, 375.7f}, new float[]{133, 703.3f, 378.2f},
                new float[]{138, 704.3f, 380.1f}, new float[]{142, 706.3f, 381.1f}, new float[]{147, 706.3f, 384.1f},
                new float[]{151, 707.3f, 386.1f}, new float[]{162, 708.3f, 389.1f}, new float[]{167, 708.3f, 391.1f},
                new float[]{172, 709.3f, 393.1f}, new float[]{177, 710.2f, 394.9f}, new float[]{183, 710.3f, 397.1f},
                new float[]{188, 711.3f, 399.1f}
        };
        List<MultiGlideInputToken.TouchPoint> pts = new ArrayList<>(raw.length);
        for (float[] p : raw) {
            pts.add(new MultiGlideInputToken.TouchPoint(p[1], p[2], (long) p[0], 0));
        }
        MultiGlideInputToken swipe = MultiGlideInputToken.swipe(
                0, 1, pts, 265.5f, 0L, 203L,
                Arrays.asList(new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('u'), 0L, 34L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('h'), 34L, 73L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('b'), 73L, 203L)),
                Collections.emptyList(), false, false);
        MultiGlideInputToken tapD = MultiGlideInputToken.tap(
                1, 0, 'd', 325.7f, 212.2f, 162L, 203L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(swipe, tapD), trie, bigrams, userGeometry, null);
        assertFalse(results.isEmpty());
        assertEquals("und", results.get(0).word.toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Two-thumb "glaube" from a user trace (left g→a→e, right l→u→b) fits "glaube" at d≈0.45,
     * while "gelb" fits at d≈1.3. With the 0.5 saturation cap both fits scored almost the same,
     * and the more frequent "gelb" won; two-thumb swipes now use the wider cap.
     */
    @Test
    public void twoThumbSwipeKeepsWellFittingWordOverFrequentPoorFit() {
        MultiGlideGeometry userGeometry = traceKeyboardGeometry();
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "glaube", 124, false, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "Glaube", 125, true, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "gelb", 141, false, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "Höhe", 136, true, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "hohe", 135, false, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "frohe", 127, false, "de", false);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, "Folge", 140, true, "de", false);

        float[][] leftRaw = new float[][]{
                new float[]{0, 537.5f, 246.2f},
                new float[]{35, 528.5f, 250.2f},
                new float[]{37, 525.2f, 251.5f},
                new float[]{40, 520.5f, 253.2f},
                new float[]{44, 510.5f, 256.2f},
                new float[]{45, 507.8f, 256.8f},
                new float[]{49, 500.5f, 258.2f},
                new float[]{53, 487.5f, 261.2f},
                new float[]{54, 485.3f, 261.5f},
                new float[]{57, 472.6f, 263.2f},
                new float[]{62, 455.6f, 264.2f},
                new float[]{66, 439.6f, 265.2f},
                new float[]{70, 423.6f, 266.1f},
                new float[]{75, 405.6f, 267.2f},
                new float[]{79, 390.1f, 267.2f},
                new float[]{84, 372.7f, 268.2f},
                new float[]{88, 356.7f, 269.2f},
                new float[]{93, 339.7f, 270.2f},
                new float[]{99, 322.7f, 271.2f},
                new float[]{109, 306.7f, 272.2f},
                new float[]{112, 286.1f, 274.6f},
                new float[]{114, 271.7f, 276.2f},
                new float[]{120, 256.8f, 279.2f},
                new float[]{120, 254.7f, 279.6f},
                new float[]{125, 243.8f, 282.2f},
                new float[]{129, 236.8f, 284.1f},
                new float[]{131, 232.8f, 285.2f},
                new float[]{136, 221.8f, 288.2f},
                new float[]{137, 220.3f, 288.6f},
                new float[]{142, 210.8f, 291.2f},
                new float[]{145, 204.0f, 293.2f},
                new float[]{147, 200.8f, 294.2f},
                new float[]{153, 192.8f, 297.2f},
                new float[]{158, 185.8f, 300.2f},
                new float[]{162, 181.7f, 302.2f},
                new float[]{164, 179.8f, 303.2f},
                new float[]{170, 174.8f, 306.2f},
                new float[]{175, 169.8f, 308.2f},
                new float[]{179, 168.0f, 309.4f},
                new float[]{186, 163.8f, 311.2f},
                new float[]{192, 161.9f, 311.2f},
                new float[]{198, 159.9f, 312.2f},
                new float[]{220, 160.9f, 310.2f},
                new float[]{226, 161.9f, 308.2f},
                new float[]{232, 163.8f, 306.2f},
                new float[]{237, 165.8f, 303.3f},
                new float[]{243, 169.8f, 298.2f},
                new float[]{245, 172.3f, 294.4f},
                new float[]{249, 175.8f, 289.2f},
                new float[]{254, 183.1f, 279.2f},
                new float[]{260, 193.8f, 264.2f},
                new float[]{262, 198.2f, 257.5f},
                new float[]{266, 204.8f, 247.2f},
                new float[]{271, 215.4f, 229.6f},
                new float[]{271, 216.8f, 227.2f},
                new float[]{277, 227.8f, 206.2f},
                new float[]{279, 231.4f, 199.7f},
                new float[]{282, 237.8f, 188.2f},
                new float[]{287, 246.2f, 173.9f},
                new float[]{288, 247.8f, 171.2f},
                new float[]{294, 256.8f, 158.2f},
                new float[]{296, 258.9f, 154.5f},
                new float[]{299, 263.8f, 146.2f},
                new float[]{304, 268.4f, 138.4f},
                new float[]{305, 269.8f, 136.3f},
                new float[]{311, 274.7f, 126.3f},
                new float[]{312, 275.9f, 123.3f},
                new float[]{316, 278.7f, 116.3f},
                new float[]{321, 281.1f, 109.1f},
                new float[]{322, 281.7f, 107.3f},
                new float[]{327, 283.7f, 98.3f},
                new float[]{329, 284.8f, 95.4f},
                new float[]{332, 286.7f, 90.3f},
                new float[]{337, 287.7f, 84.6f},
                new float[]{343, 289.7f, 79.3f},
                new float[]{346, 290.2f, 76.7f},
                new float[]{348, 290.7f, 74.3f},
                new float[]{354, 290.7f, 71.3f},
                new float[]{360, 291.7f, 68.3f},
                new float[]{362, 291.7f, 66.7f},
                new float[]{370, 292.7f, 63.3f},
                new float[]{376, 292.7f, 60.3f},
                new float[]{379, 292.7f, 58.4f},
                new float[]{386, 293.7f, 54.3f},
                new float[]{391, 293.7f, 51.3f},
                new float[]{396, 294.6f, 48.8f},
                new float[]{402, 294.7f, 45.3f},
                new float[]{407, 294.7f, 42.3f},
                new float[]{412, 294.7f, 40.3f},
                new float[]{417, 294.7f, 38.3f},
                new float[]{425, 293.7f, 36.3f},
                new float[]{429, 291.9f, 37.2f},
                new float[]{433, 289.7f, 39.3f}
        };
        float[][] rightRaw = new float[][]{
                new float[]{99, 955.1f, 165.2f},
                new float[]{142, 947.1f, 159.2f},
                new float[]{145, 941.7f, 156.5f},
                new float[]{147, 939.1f, 155.2f},
                new float[]{153, 932.1f, 150.2f},
                new float[]{154, 930.7f, 149.5f},
                new float[]{158, 924.1f, 146.2f},
                new float[]{162, 918.0f, 144.2f},
                new float[]{164, 915.2f, 143.3f},
                new float[]{170, 906.2f, 139.3f},
                new float[]{170, 904.7f, 138.8f},
                new float[]{175, 897.2f, 136.3f},
                new float[]{179, 891.1f, 134.4f},
                new float[]{181, 887.2f, 133.3f},
                new float[]{186, 877.2f, 130.3f},
                new float[]{192, 866.2f, 128.3f},
                new float[]{195, 859.8f, 127.1f},
                new float[]{198, 855.2f, 126.3f},
                new float[]{203, 844.2f, 124.3f},
                new float[]{209, 833.2f, 123.3f},
                new float[]{212, 826.8f, 122.8f},
                new float[]{215, 820.2f, 122.3f},
                new float[]{220, 805.3f, 121.3f},
                new float[]{226, 791.3f, 120.3f},
                new float[]{229, 782.9f, 119.8f},
                new float[]{232, 773.3f, 119.3f},
                new float[]{237, 756.8f, 120.2f},
                new float[]{243, 739.3f, 121.3f},
                new float[]{245, 732.6f, 122.5f},
                new float[]{249, 723.3f, 124.3f},
                new float[]{254, 709.8f, 127.0f},
                new float[]{260, 694.4f, 131.3f},
                new float[]{262, 689.6f, 134.4f},
                new float[]{266, 682.4f, 139.3f},
                new float[]{271, 673.6f, 146.3f},
                new float[]{271, 672.4f, 147.2f},
                new float[]{277, 664.4f, 155.2f},
                new float[]{279, 661.8f, 158.9f},
                new float[]{282, 657.4f, 165.2f},
                new float[]{287, 653.2f, 172.8f},
                new float[]{288, 652.4f, 174.2f},
                new float[]{294, 646.4f, 182.2f},
                new float[]{296, 644.9f, 185.0f},
                new float[]{299, 641.4f, 191.2f},
                new float[]{304, 637.5f, 199.8f},
                new float[]{305, 636.4f, 202.2f},
                new float[]{311, 629.4f, 216.2f},
                new float[]{312, 627.3f, 220.4f},
                new float[]{316, 622.4f, 230.2f},
                new float[]{321, 618.4f, 240.6f},
                new float[]{322, 617.4f, 243.2f},
                new float[]{327, 613.4f, 255.2f},
                new float[]{329, 612.7f, 259.1f},
                new float[]{332, 611.4f, 266.2f},
                new float[]{337, 609.5f, 275.7f},
                new float[]{343, 608.4f, 285.2f},
                new float[]{346, 609.0f, 288.8f},
                new float[]{348, 609.4f, 292.2f},
                new float[]{354, 611.4f, 298.2f},
                new float[]{360, 613.4f, 303.2f},
                new float[]{362, 614.5f, 305.3f},
                new float[]{365, 615.4f, 307.2f},
                new float[]{370, 617.4f, 310.2f},
                new float[]{376, 620.4f, 313.2f},
                new float[]{379, 621.7f, 314.5f},
                new float[]{386, 625.4f, 318.2f},
                new float[]{391, 627.4f, 320.2f},
                new float[]{396, 628.3f, 322.7f},
                new float[]{402, 629.4f, 326.2f},
                new float[]{407, 630.4f, 329.2f},
                new float[]{412, 630.4f, 333.2f},
                new float[]{417, 630.4f, 336.2f}
        };
        MultiGlideInputToken left = MultiGlideInputToken.swipe(
                0, 0, tracePoints(leftRaw, 0), 704.3f, 0L, 437L,
                Arrays.asList(new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('g'), 0L, 62L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('f'), 62L, 88L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('d'), 88L, 125L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('s'), 125L, 304L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('e'), 304L, 437L)),
                Collections.emptyList(), false, false);
        MultiGlideInputToken right = MultiGlideInputToken.swipe(
                1, 1, tracePoints(rightRaw, 1), 510.0f, 99L, 421L,
                Arrays.asList(new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('o'), 99L, 209L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('i'), 209L, 249L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('u'), 249L, 299L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('h'), 299L, 417L), new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('b'), 417L, 421L)),
                Collections.emptyList(), false, false);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(left, right), trie, bigrams, userGeometry, null);
        assertFalse(results.isEmpty());
        assertEquals("glaube", results.get(0).word.toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Sticky contacts miss a turn that only dips ~18 px into the next key (the "a" of a left
     * thumb g→a→e that turns at x≈150): the path entering a key counts as a contact.
     */
    @Test
    public void pathDippingIntoKeyCountsAsContacted() {
        MultiGlideGeometry g = traceKeyboardGeometry();
        float kw = g.keyWidthPx;
        float[][] px = {{539f, 240f}, {432f, 250f}, {325f, 270f}, {218f, 290f}, {175f, 296f},
                {147f, 300f}, {160f, 290f}, {200f, 230f}, {240f, 150f}, {272f, 93f}};
        List<DtwMatcher.Point2D> pts = new ArrayList<>();
        for (float[] p : px) pts.add(new DtwMatcher.Point2D(p[0] / kw, p[1] / kw, 0L));
        List<MultiGlideInputToken.KeyContact> contacts = Arrays.asList(
                new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('g'), 0L, 60L),
                new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('f'), 60L, 90L),
                new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('d'), 90L, 120L),
                new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('s'), 120L, 300L),
                new MultiGlideInputToken.KeyContact(MultiGlideAlphabet.charIndex('e'), 300L, 380L));
        KineticaMatcher.Segment seg = KineticaMatcher.buildSegment(
                pts, 0L, 380L, g, 0, new DtwMatcher(), contacts, false, false);
        assertTrue(seg.isContacted(MultiGlideAlphabet.charIndex('a')));
        assertTrue(seg.isContacted(MultiGlideAlphabet.charIndex('s')));
        assertFalse(seg.isContacted(MultiGlideAlphabet.charIndex('k')));
        assertFalse(seg.isContacted(MultiGlideAlphabet.charIndex('q')));
    }

    private static List<MultiGlideInputToken.TouchPoint> tracePoints(float[][] raw, int pointerId) {
        List<MultiGlideInputToken.TouchPoint> pts = new ArrayList<>(raw.length);
        for (float[] p : raw) {
            pts.add(new MultiGlideInputToken.TouchPoint(p[1], p[2], (long) p[0], pointerId));
        }
        return pts;
    }

    /** QWERTZ key centers from the user traces (1080 px wide, 107x147 keys). */
    private static MultiGlideGeometry traceKeyboardGeometry() {
        String rows = "qwertzuiop";
        String mid = "asdfghjkl";
        String low = "yxcvbnm";
        float[] rowX = {58f, 165f, 272f, 379f, 486f, 593f, 700f, 807f, 914f, 1021f};
        float[] midX = {112f, 218f, 325f, 432f, 539f, 646f, 753f, 860f, 967f};
        float[] lowX = {218f, 325f, 432f, 539f, 646f, 753f, 860f};
        List<MultiGlideGeometry.KeySpec> specs = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) specs.add(new MultiGlideGeometry.KeySpec(rows.charAt(i), rowX[i], 93f, 107f, 147f));
        for (int i = 0; i < mid.length(); i++) specs.add(new MultiGlideGeometry.KeySpec(mid.charAt(i), midX[i], 240f, i == 0 ? 106f : 107f, 147f));
        for (int i = 0; i < low.length(); i++) specs.add(new MultiGlideGeometry.KeySpec(low.charAt(i), lowX[i], 387f, 107f, 147f));
        MultiGlideGeometry g = new MultiGlideGeometry();
        g.setKeys(specs, 107f, 147f, false);
        return g;
    }

    private void insertQuantized(String word, int rawCount, boolean isProperFlag, String lang) {
        int freqByte = MultiGlideTrie.freqByteFor(rawCount, 98_000L);
        MultiGlideDictionaryLoader.insertWordIntoTrie(trie, word, freqByte, isProperFlag, lang, false);
    }

    private MultiGlideInputToken buildSwipeTokenWithContacts(
            int pointerId,
            int streamId,
            String keySequence,
            long startTimeMs,
            long endTimeMs
    ) {
        MultiGlideInputToken base = buildSwipeToken(pointerId, keySequence, startTimeMs, endTimeMs);
        List<MultiGlideInputToken.KeyContact> contacts = new ArrayList<>(keySequence.length());
        long totalSpan = Math.max(1L, base.endTimeMs - startTimeMs);
        int n = keySequence.length();
        for (int i = 0; i < n; i++) {
            int code = MultiGlideAlphabet.charIndex(keySequence.charAt(i));
            if (code < 0) continue;
            long enter = startTimeMs + (totalSpan * i) / n;
            long exit = startTimeMs + (totalSpan * (i + 1)) / n;
            contacts.add(new MultiGlideInputToken.KeyContact(code, enter, exit));
        }
        return MultiGlideInputToken.swipe(
                pointerId,
                streamId,
                base.points,
                base.pathLengthPx,
                base.startTimeMs,
                base.endTimeMs,
                contacts,
                java.util.Collections.emptyList(),
                false,
                false
        );
    }

    private MultiGlideInputToken buildSwipeToken(
            int pointerId,
            String keySequence,
            long startTimeMs,
            long endTimeMs
    ) {
        List<TouchPoint> pts = new ArrayList<>();
        int stepsPerSegment = 6;
        int totalSegments = Math.max(1, keySequence.length() - 1);
        int totalSteps = totalSegments * stepsPerSegment;
        float pathLen = 0f;
        float prevX = 0f;
        float prevY = 0f;

        for (int s = 0; s <= totalSteps; s++) {
            float progress = (float) s / (float) totalSteps;
            float exactIdx = progress * (keySequence.length() - 1);
            int idx0 = Math.min(keySequence.length() - 1, (int) Math.floor(exactIdx));
            int idx1 = Math.min(keySequence.length() - 1, idx0 + 1);
            float frac = exactIdx - idx0;

            KeySpec k0 = geometry.keySpec(keySequence.charAt(idx0));
            KeySpec k1 = geometry.keySpec(keySequence.charAt(idx1));
            float x = k0.centerX + (k1.centerX - k0.centerX) * frac;
            float y = k0.centerY + (k1.centerY - k0.centerY) * frac;
            long t = startTimeMs + (long) ((endTimeMs - startTimeMs) * progress);

            if (s > 0) {
                pathLen += (float) Math.hypot(x - prevX, y - prevY);
            }
            prevX = x;
            prevY = y;
            pts.add(new TouchPoint(x, y, t, pointerId));
        }

        int streamId = (pointerId == 0) ? 0 : 1;
        long finalEnd = pts.get(pts.size() - 1).timeMs;
        return MultiGlideInputToken.swipe(pointerId, streamId, pts, Math.max(60f, pathLen), startTimeMs, finalEnd);
    }

    private MultiGlideInputToken buildTapToken(int pointerId, char ch, long startTimeMs, long endTimeMs) {
        KeySpec k = geometry.keySpec(ch);
        assertNotNull("Missing key: " + ch, k);
        return MultiGlideInputToken.tap(pointerId, ch, k.centerX, k.centerY, startTimeMs, endTimeMs);
    }

    @Test
    public void decodesRealGermanDictionaryFunktioniertAndUntersuchen() throws IOException {
        MultiGlideTrie deTrie = GboardLmReaderTest.loadGermanTestTrieFromSyntheticLm();

        // Pattern A: "funktioniert" - Left thumb taps 'f', 'u'/'n' transitions, or dual-swipe
        // 1) Pure tap prefix 'f' + swipe "unktioniert" (single chord)
        List<MultiGlideInputToken> funkTapSwipe = Arrays.asList(
                buildTapToken(0, 'f', 100L, 140L),
                buildSwipeTokenWithContacts(1, 1, "unktioniert", 130L, 480L)
        );
        List<WordCandidate> r1 = decoder.decode(funkTapSwipe, deTrie, bigrams, geometry, null);
        assertFalse("r1 empty", r1.isEmpty());
        assertEquals("funktioniert (tap f + swipe unktioniert), got=" + r1, "funktioniert", r1.get(0).word);

        // 2) Tap 'f', tap 'u', dual-thumb "nkt" + "ioniert"
        List<MultiGlideInputToken> funkMulti = Arrays.asList(
                buildTapToken(0, 'f', 100L, 140L),
                buildTapToken(1, 'u', 150L, 190L),
                buildSwipeTokenWithContacts(0, 0, "nkt", 210L, 340L),
                buildSwipeTokenWithContacts(1, 1, "ioniert", 310L, 560L)
        );
        List<WordCandidate> r2 = decoder.decode(funkMulti, deTrie, bigrams, geometry, null);
        assertFalse("r2 empty", r2.isEmpty());
        assertEquals("funktioniert (multi), got=" + r2, "funktioniert", r2.get(0).word);

        // 3) Dual-swipe split around thumbs: "funkt" / "ioniert" or "fun" + "ktio" + "niert"
        List<MultiGlideInputToken> funkDual = Arrays.asList(
                buildSwipeTokenWithContacts(0, 0, "fun", 100L, 240L),
                buildSwipeTokenWithContacts(1, 1, "ktio", 200L, 360L),
                buildSwipeTokenWithContacts(0, 0, "niert", 330L, 520L)
        );
        List<WordCandidate> r3 = decoder.decode(funkDual, deTrie, bigrams, geometry, null);
        assertFalse("r3 empty", r3.isEmpty());
        assertEquals("funktioniert (dual), got=" + r3, "funktioniert", r3.get(0).word);

        // Pattern B: "untersuchen"
        // 1) Tap 'u' + tap 'n' + swipe "tersuchen"
        List<MultiGlideInputToken> untTapSwipe = Arrays.asList(
                buildTapToken(1, 'u', 100L, 140L),
                buildTapToken(0, 'n', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "tersuchen", 230L, 560L)
        );
        List<WordCandidate> u1 = decoder.decode(untTapSwipe, deTrie, bigrams, geometry, null);
        assertFalse("u1 empty", u1.isEmpty());
        assertEquals("untersuchen (tap+swipe), got=" + u1, "untersuchen", u1.get(0).word);

        // 2) Dual-thumb: "unter" + "suchen"
        List<MultiGlideInputToken> untDual = Arrays.asList(
                buildSwipeTokenWithContacts(1, 1, "unter", 100L, 310L),
                buildSwipeTokenWithContacts(0, 0, "suchen", 270L, 510L)
        );
        List<WordCandidate> u2 = decoder.decode(untDual, deTrie, bigrams, geometry, null);
        assertFalse("u2 empty", u2.isEmpty());
        assertEquals("untersuchen (dual), got=" + u2, "untersuchen", u2.get(0).word);

        // 3) Near-miss prefix taps preserved (as when user aims near u/n before swiping):
        List<WordCandidate> nearMissF = decoder.decode(Arrays.asList(
                buildTapToken(0, 'f', 100L, 140L),
                buildTapToken(1, 'm', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "ktio", 220L, 360L),
                buildSwipeTokenWithContacts(1, 1, "niert", 330L, 520L)
        ), deTrie, bigrams, geometry, null);
        assertFalse(nearMissF.isEmpty());
        assertEquals("funktioniert (fm near-miss prefix + swipe), got=" + nearMissF,
                "funktioniert", nearMissF.get(0).word);

        List<WordCandidate> fnSkipU = decoder.decode(Arrays.asList(
                buildTapToken(0, 'f', 100L, 140L),
                buildTapToken(1, 'n', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "ktio", 220L, 360L),
                buildSwipeTokenWithContacts(1, 1, "niert", 330L, 520L)
        ), deTrie, bigrams, geometry, null);
        assertFalse(fnSkipU.isEmpty());
        assertEquals("funktioniert (fn prefix), got=" + wordsOf(fnSkipU),
                "funktioniert", fnSkipU.get(0).word);

        // Near-miss 'i' (left of u) + 'n' + "ter" + "suchen" -> "untersuchen"
        List<WordCandidate> nearMissIn = decoder.decode(Arrays.asList(
                buildTapToken(1, 'i', 100L, 140L),
                buildTapToken(0, 'n', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "ter", 220L, 340L),
                buildSwipeTokenWithContacts(1, 1, "suchen", 300L, 520L)
        ), deTrie, bigrams, geometry, null);
        assertFalse(nearMissIn.isEmpty());
        assertEquals("untersuchen (in near-miss prefix + swipe), got=" + wordsOf(nearMissIn),
                "untersuchen", nearMissIn.get(0).word);

        // Near-miss 'u' + 'm' (right of n) + "ter" + "suchen" -> "untersuchen"
        List<WordCandidate> nearMissUm = decoder.decode(Arrays.asList(
                buildTapToken(1, 'u', 100L, 140L),
                buildTapToken(0, 'm', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "ter", 220L, 340L),
                buildSwipeTokenWithContacts(1, 1, "suchen", 300L, 520L)
        ), deTrie, bigrams, geometry, null);
        assertFalse(nearMissUm.isEmpty());
        assertEquals("untersuchen (um near-miss prefix + swipe), got=" + wordsOf(nearMissUm),
                "untersuchen", nearMissUm.get(0).word);

        // Near-miss upper edge of 'j' (under 'u') + 'n' + "ter" + "suchen" -> "untersuchen"
        KeySpec uKey = geometry.keySpec('u');
        KeySpec jKey = geometry.keySpec('j');
        MultiGlideInputToken jNearU = MultiGlideInputToken.tap(
                1, 'j', (uKey.centerX + jKey.centerX) * 0.5f,
                jKey.centerY - (jKey.centerY - uKey.centerY) * 0.45f, 100L, 140L);
        List<WordCandidate> nearMissU = decoder.decode(Arrays.asList(
                jNearU,
                buildTapToken(0, 'n', 160L, 200L),
                buildSwipeTokenWithContacts(0, 0, "ter", 220L, 340L),
                buildSwipeTokenWithContacts(1, 1, "suchen", 300L, 520L)
        ), deTrie, bigrams, geometry, null);
        assertFalse(nearMissU.isEmpty());
        assertEquals("untersuchen (jn upper-edge near-miss prefix + swipe), got=" + wordsOf(nearMissU),
                "untersuchen", nearMissU.get(0).word);
    }

    private static List<String> wordsOf(List<WordCandidate> candidates) {
        List<String> out = new ArrayList<>(candidates.size());
        for (WordCandidate c : candidates) {
            out.add(c.word);
        }
        return out;
    }

    @Test
    public void passiveTapBufferPromotesTapPrefixAcrossLiftsAndRollsBackSlidingWindow() {
        GboardMultiGlideRuntime.PassiveTapBuffer buf = new GboardMultiGlideRuntime.PassiveTapBuffer();

        // Stroke 1: single tap 'f' -> Stock Gboard inserts "f"
        buf.recordStroke(
                Arrays.asList(buildTapToken(0, 'f', 100L, 130L)),
                false, false, false, "das ", 130L);
        assertEquals(1, buf.tokens.size());
        assertFalse(buf.hadMultiTouch);

        // Stroke 2: quick tap 'n' -> Stock Gboard now shows "das fn"
        buf.validateOnActionDown("das f", true, 220L);
        assertEquals(1, buf.tokens.size());
        buf.recordStroke(
                Arrays.asList(buildTapToken(1, 'n', 220L, 250L)),
                false, false, false, "das f", 250L);
        assertEquals(2, buf.tokens.size());

        // Stroke 3: MultiGlide swipe arrives within gap; baseline restores to "das " and deletes "fn"
        buf.validateOnActionDown("das fn", true, 340L);
        assertEquals(2, buf.tokens.size());
        List<MultiGlideInputToken> dest = new ArrayList<>();
        String restored = buf.promoteInto(dest, "das fn");
        assertEquals("das ", restored);
        assertEquals(2, dest.size());
        assertTrue(buf.tokens.isEmpty());
        assertEquals(2, GboardMultiGlideRuntime.computeExtraCharsAfterBaseline("das ", "das fn"));

        // Rollover multi-touch tap prefix enables subsequent swipe promotion
        buf.recordStroke(
                Arrays.asList(
                        buildTapToken(1, 'u', 100L, 140L),
                        buildTapToken(0, 'n', 120L, 160L)),
                false, false, true, "ich ", 160L);
        assertTrue(buf.canPromoteMultiTouchSwipe(
                Arrays.asList(buildSwipeToken(0, "tersuchen", 240L, 500L))));

        // Space, non-letter (Backspace), 1-thumb swipe, or >750ms pause clears buffer (Stock Gboard untouched)
        buf.validateOnActionDown("ich in ", false, 200L);
        assertTrue(buf.tokens.isEmpty());

        buf.recordStroke(
                Arrays.asList(buildTapToken(0, 'u', 100L, 130L)),
                false, true, false, "ich ", 130L);
        assertTrue(buf.tokens.isEmpty());

        buf.recordStroke(
                Arrays.asList(buildSwipeToken(0, "und", 100L, 250L)),
                true, false, false, "ich ", 250L);
        assertTrue(buf.tokens.isEmpty());

        buf.recordStroke(
                Arrays.asList(buildTapToken(0, 'f', 100L, 130L)),
                false, false, false, "ich ", 130L);
        buf.validateOnActionDown("ich f", true, 950L);
        assertTrue(buf.tokens.isEmpty());

        // Sliding-window >=256-char rollback detection
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 256; i++) {
            sb.append((char) ('a' + (i % 20)));
        }
        String longBaseline = sb.toString();
        String shiftedAfterFn = longBaseline.substring(2) + "fn";
        assertEquals(2, GboardMultiGlideRuntime.computeExtraCharsAfterBaseline(longBaseline, shiftedAfterFn));

        StringBuilder repeated = new StringBuilder();
        for (int i = 0; i < 256; i++) {
            repeated.append('a');
        }
        assertEquals(0, GboardMultiGlideRuntime.computeExtraCharsAfterBaseline(
                repeated.toString(), repeated.toString()));
    }

    @Test
    public void traceLoggerEmitsGeometryOnceAndSerializesRawTouchPointsAndCandidates() {
        List<String> lines = new ArrayList<>();
        GboardMultiGlideTraceLogger.setTraceSinkForTesting((ctx, jsonLine) -> lines.add(jsonLine));
        try {
            MultiGlideInputToken tapH = buildTapToken(0, 'h', 1000L, 1040L);
            MultiGlideInputToken swipeEute = buildSwipeTokenWithContacts(1, 1, "eute", 1030L, 1250L);
            List<MultiGlideInputToken> tokens = Arrays.asList(tapH, swipeEute);
            List<WordCandidate> candidates = decoder.decode(tokens, trie, bigrams, geometry, "wir");
            assertFalse(candidates.isEmpty());

            GboardMultiGlideTraceLogger.logWordDecode(
                    null, geometry, true, 1080, 680, "de",
                    tokens, "heute", false, "wir", "wir ", 1, 2, 1, candidates);
            GboardMultiGlideTraceLogger.logSkippedGesture(
                    null, geometry, true, 1080, 680, "de",
                    "rollover_no_swipe", false, true, 2, 0, "ich ", Arrays.asList(tapH));
            GboardMultiGlideTraceLogger.logCommit(null, "heute", true, "wir");

            // Expected order: 1x geom (only once for same geometry), 1x word, 1x pass, 1x commit
            assertEquals(4, lines.size());
            String geomLine = lines.get(0);
            assertTrue(geomLine.contains("\"type\":\"geom\""));
            assertTrue(geomLine.contains("\"midX\":"));
            assertTrue(geomLine.contains("\"keys\":{"));

            String wordLine = lines.get(1);
            assertTrue(wordLine.contains("\"type\":\"word\""));
            assertTrue(wordLine.contains("\"best\":\"heute\""));
            assertTrue(wordLine.contains("\"passiveCount\":1"));
            assertTrue(wordLine.contains("\"rollback\":2"));
            assertTrue(wordLine.contains("\"restingDropped\":1"));
            assertTrue(wordLine.contains("\"kind\":\"TAP\""));
            assertTrue(wordLine.contains("\"kind\":\"SWIPE\""));
            assertTrue(wordLine.contains("\"pts\":["));
            assertTrue(wordLine.contains("\"contacts\":["));

            String passLine = lines.get(2);
            assertTrue(passLine.contains("\"type\":\"pass\""));
            assertTrue(passLine.contains("\"reason\":\"rollover_no_swipe\""));

            String commitLine = lines.get(3);
            assertTrue(commitLine.contains("\"type\":\"commit\""));
            assertTrue(commitLine.contains("\"word\":\"heute\""));
        } finally {
            GboardMultiGlideTraceLogger.setTraceSinkForTesting(null);
        }
    }

    @Test
    public void decodesRevisitedLetterWithPassInTimeForVielleicht() {
        insertQuantized("vielleicht", 92000, false, "de");
        insertQuantized("vichy", 40000, false, "de");

        // Stream 0 (left thumb) covers v -> e -> e -> c -> t, crossing early around 100..620ms
        // Stream 1 (right thumb) swipes i -> l -> p -> i -> h, visiting 'i' early (120ms) and again later (560ms)
        MultiGlideInputToken leftSwipe = buildSwipeTokenWithContacts(0, 0, "veect", 100L, 650L);
        MultiGlideInputToken rightSwipe = buildSwipeTokenWithContacts(1, 1, "ilpih", 120L, 680L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, rightSwipe), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("vielleicht", results.get(0).word);
    }

    @Test
    public void decodesSoftHandoverPast200MsAllowance() {
        insertQuantized("heute", 92000, false, "de");
        // Left thumb taps 't' at 150ms, well before right thumb reaches 'u' (~450ms) inside 800ms charge window
        MultiGlideInputToken leftSwipe = buildSwipeTokenWithContacts(0, 0, "he", 100L, 280L);
        MultiGlideInputToken rightSwipe = buildSwipeTokenWithContacts(1, 1, "ue", 350L, 620L);
        KeySpec tKey = geometry.keySpec('t');
        assertNotNull(tKey);
        MultiGlideInputToken earlyTapT = MultiGlideInputToken.tap(
                2, 0, 't', tKey.centerX, tKey.centerY, 200L, 230L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, rightSwipe, earlyTapT), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("heute", results.get(0).word);
    }

    @Test
    public void decodesDroppedStrayTapInDualThumbBeam() {
        insertQuantized("schreiben", 90000, false, "de");
        MultiGlideInputToken leftSwipe = buildSwipeTokenWithContacts(0, 0, "scre", 100L, 380L);
        KeySpec qKey = geometry.keySpec('q');
        assertNotNull(qKey);
        MultiGlideInputToken strayTapQ = MultiGlideInputToken.tap(
                2, 0, 'q', qKey.centerX, qKey.centerY, 390L, 420L);
        MultiGlideInputToken rightSwipe = buildSwipeTokenWithContacts(1, 1, "hibn", 160L, 500L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(leftSwipe, strayTapQ, rightSwipe), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals("schreiben", results.get(0).word);
    }

    @Test
    public void decodesCompoundWordOver24LettersWithinMaxWordLen40() {
        String longCompound = "donauschifffahrtsgesellschaftskapitaen";
        assertEquals(38, longCompound.length());
        insertQuantized(longCompound, 80000, false, "de");
        assertTrue(trie.getMaxWordLen(0) >= 38);

        MultiGlideInputToken p1 = buildSwipeTokenWithContacts(0, 0, "donauschif", 100L, 400L);
        MultiGlideInputToken p2 = buildSwipeTokenWithContacts(1, 1, "fahrts", 420L, 650L);
        MultiGlideInputToken p3 = buildSwipeTokenWithContacts(0, 0, "gesellschaf", 670L, 1000L);
        MultiGlideInputToken p4 = buildSwipeTokenWithContacts(1, 1, "tskapitaen", 1020L, 1350L);

        List<WordCandidate> results = decoder.decode(
                Arrays.asList(p1, p2, p3, p4), trie, bigrams, geometry, null);
        assertFalse(results.isEmpty());
        assertEquals(longCompound, results.get(0).word);
    }

    @Test
    public void singleTouchCombineBufferPromotesSequentialSwipesAndSwipeTapWithinTimeout() {
        GboardMultiGlideRuntime.SingleTouchCombineBuffer buf =
                new GboardMultiGlideRuntime.SingleTouchCombineBuffer();

        // 1) Stock swipe "mi" followed 10ms later by tap 'r' -> promotes to [mi, r] with baseline restored
        MultiGlideInputToken swipeMi = buildSwipeToken(0, "mi", 100L, 300L);
        MultiGlideInputToken tapR = buildTapToken(0, 'r', 310L, 360L);
        buf.recordStroke(Collections.singletonList(swipeMi), true, false, "das", 300L, 150);
        assertEquals(1, buf.tokens.size());
        buf.validateOnActionDown("das Mi", true, 310L, 150);
        assertTrue(buf.canPromoteWith(Collections.singletonList(tapR), false));

        List<MultiGlideInputToken> dest = new ArrayList<>();
        String restored = buf.promoteInto(dest, "das Mi r");
        assertEquals("das", restored);
        assertEquals(1, dest.size());
        assertEquals(5, GboardMultiGlideRuntime.computeExtraCharsAfterBaseline("das", "das Mi r"));
        assertTrue(GboardMultiGlideRuntime.shouldPrependLeadingSpace("das", true));
        assertTrue(buf.tokens.isEmpty());

        // 2) Stock swipe "hal" followed 80ms later by swipe "lo" -> promotes both
        MultiGlideInputToken swipeHal = buildSwipeToken(0, "hal", 100L, 260L);
        MultiGlideInputToken swipeLo = buildSwipeToken(0, "lo", 340L, 500L);
        buf.recordStroke(Collections.singletonList(swipeHal), true, false, "Sage ", 260L, 150);
        buf.validateOnActionDown("Sage Hal", true, 340L, 150);
        assertTrue(buf.canPromoteWith(Collections.singletonList(swipeLo), false));
        dest.clear();
        assertEquals("Sage ", buf.promoteInto(dest, "Sage Hal"));
        assertEquals(1, dest.size());

        // 3) Pure taps without swipe do NOT promote; timeout > combineDelayMs clears buffer
        MultiGlideInputToken tapA = buildTapToken(0, 'a', 100L, 130L);
        MultiGlideInputToken tapB = buildTapToken(0, 'b', 180L, 210L);
        buf.recordStroke(Collections.singletonList(tapA), false, false, "ok ", 130L, 150);
        buf.validateOnActionDown("ok a", true, 180L, 150);
        assertFalse(buf.canPromoteWith(Collections.singletonList(tapB), false));
        buf.validateOnActionDown("ok ab", true, 400L, 150);
        assertTrue(buf.tokens.isEmpty());

        // 4) Disabled combine timeout (0ms) ignores single-touch swipes
        buf.recordStroke(Collections.singletonList(swipeHal), true, false, "Sage ", 260L, 0);
        assertTrue(buf.tokens.isEmpty());

        // 5) Trailing space after a committed word (e.g. "Seiten ") or non-letter tap clears buffer
        assertTrue(GboardMultiGlideRuntime.isCombinePrefix(" Mi"));
        assertTrue(GboardMultiGlideRuntime.isCombinePrefix(" Mi r"));
        assertFalse(GboardMultiGlideRuntime.isCombinePrefix("Seiten "));

        buf.recordStroke(Collections.singletonList(swipeHal), true, false, "", 260L, 150);
        buf.validateOnActionDown("Seiten ", true, 300L, 150);
        assertTrue(buf.tokens.isEmpty());

        buf.recordStroke(Collections.singletonList(swipeHal), true, false, "", 260L, 150);
        buf.validateOnActionDown("Seiten", false, 300L, 150); // e.g. Backspace tap
        assertTrue(buf.tokens.isEmpty());
    }

    @Test
    public void isOnLetterAreaRejectsNonLetterKeysAndAcceptsLetterKeysAndUmlauts() {
        MultiGlideGeometry geo = new MultiGlideGeometry();
        List<KeySpec> specs = new ArrayList<>();
        // Bottom letter row + dedicated umlaut keys: y=500, x=200..800, each 96x140
        specs.add(new KeySpec('z', 200f, 500f, 96f, 140f));
        specs.add(new KeySpec('m', 700f, 500f, 96f, 140f));
        specs.add(new KeySpec('ü', 910f, 220f, 96f, 140f));
        specs.add(new KeySpec('ö', 910f, 360f, 96f, 140f));
        specs.add(new KeySpec('ä', 815f, 360f, 96f, 140f));
        // Non-letter keys: Shift left of 'z', Backspace right of 'm', Comma & Space below
        specs.add(new KeySpec('\0', 90f, 500f, 120f, 140f));   // Shift
        specs.add(new KeySpec('\0', 815f, 500f, 120f, 140f));  // Backspace
        specs.add(new KeySpec(',', 250f, 650f, 96f, 140f));    // Comma
        specs.add(new KeySpec('\0', 500f, 650f, 400f, 140f));  // Space
        geo.setKeys(specs, 96f, 140f, true);

        assertTrue(geo.isOnLetterArea(200f, 500f));
        assertTrue(geo.isOnLetterArea(700f, 500f));
        assertTrue(geo.isOnLetterArea(910f, 220f)); // 'ü'
        assertTrue(geo.isOnLetterArea(910f, 360f)); // 'ö'
        assertTrue(geo.isOnLetterArea(815f, 360f)); // 'ä'
        assertEquals('ü', geo.nearestLetterKey(910f, 220f).character);
        assertEquals('ö', geo.nearestLetterKey(910f, 360f).character);
        assertEquals('ä', geo.nearestLetterKey(815f, 360f).character);
        assertFalse(geo.isOnLetterArea(90f, 500f));   // Shift
        assertFalse(geo.isOnLetterArea(815f, 500f));  // Backspace
        assertFalse(geo.isOnLetterArea(250f, 650f));  // Comma
        assertFalse(geo.isOnLetterArea(500f, 650f));  // Space
        assertFalse(geo.isOnLetterArea(500f, 100f));  // Above letter rows (e.g. number row)
        assertTrue(geo.isSpaceKeyAt(500f, 650f));
        assertFalse(geo.isSpaceKeyAt(815f, 500f));
        assertTrue(geo.isPunctuationAt(250f, 650f));
    }

    @Test
    public void suppressesLeadingSpaceAndLowercasesWhenAttachingAfterBackspace() {
        assertTrue(GboardMultiGlideRuntime.shouldSuppressLeadingSpaceAfterDeletion("Seiten ", "Seiten"));
        assertTrue(GboardMultiGlideRuntime.shouldSuppressLeadingSpaceAfterDeletion("Seiten", "Seite"));
        assertFalse(GboardMultiGlideRuntime.shouldSuppressLeadingSpaceAfterDeletion("Seiten", "Seiten "));
        assertFalse(GboardMultiGlideRuntime.shouldSuppressLeadingSpaceAfterDeletion(null, "Seiten"));

        assertTrue(GboardMultiGlideRuntime.isAttachingDirectlyToWord("Seiten", false));
        assertFalse(GboardMultiGlideRuntime.isAttachingDirectlyToWord("Seiten", true));
        assertFalse(GboardMultiGlideRuntime.isAttachingDirectlyToWord("Seiten ", false));
        assertEquals("leiste", GboardMultiGlideRuntime.lowercaseFirstChar("Leiste"));
    }

    @Test
    public void foldsLigaturesAndRecognizesExtendedLatinGeometryLetters() {
        assertEquals("coeur", MultiGlideAccentFolder.fold("cœur"));
        assertEquals("aeon", MultiGlideAccentFolder.fold("Æon"));
        assertEquals("oeuvre", MultiGlideAccentFolder.fold("Œuvre"));

        for (char c : new char[] {'ñ', 'å', 'ø', 'æ', 'œ', 'ç', 'ş', 'ğ', 'ä', 'ö', 'ü'}) {
            assertTrue("Expected foldable Latin letter: " + c, MultiGlideAccentFolder.isFoldableLatinLetter(c));
            assertTrue("Expected supported geometry char: " + c, GboardMultiGlideRuntime.isSupportedGeometryChar(c));
        }
        assertFalse(GboardMultiGlideRuntime.isSupportedGeometryChar('ж'));
        assertFalse(GboardMultiGlideRuntime.isSupportedGeometryChar('ع'));

        MultiGlideGeometry nonLatinGeo = new MultiGlideGeometry();
        List<KeySpec> nonLatinSpecs = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            nonLatinSpecs.add(new KeySpec('\0', 100f + (i % 10) * 96f, 200f + (i / 10) * 140f, 96f, 140f));
        }
        nonLatinGeo.setKeys(nonLatinSpecs, 96f, 140f, false);
        assertFalse(nonLatinGeo.isValid());
        assertFalse(nonLatinGeo.isOnLetterArea(200f, 200f));
    }

    @Test
    public void handoverKeepLookupTableMatchesFormula() {
        for (long backMs = -50L; backMs <= 1000L; backMs++) {
            float expected = (backMs <= KineticaConstants.HANDOVER_ALLOWANCE_MS)
                    ? 1f
                    : (float) Math.pow(
                            KineticaConstants.HANDOVER_CHARGE_KEEP,
                            KineticaConstants.handoverExcess(backMs));
            assertEquals("backMs=" + backMs, expected, KineticaConstants.handoverKeep(backMs), 0f);
        }
    }

    @Test
    public void freqPullLnLookupTableMatchesFormulaAndUpdatesWithRuntimeTuning() {
        KineticaConstants.RuntimeTuning before = KineticaConstants.runtimeTuning();
        try {
            float[] floors = new float[] {0.05f, 0.25f, 0.60f, 1.0f};
            for (float floor : floors) {
                KineticaConstants.applyRuntimeTuning(
                        before.beamWidth, floor, before.geoExponent, before.beamFreqWeight);
                float[] table = KineticaConstants.runtimeTuning().freqPullLn;
                assertEquals(256, table.length);
                for (int b = 0; b < 256; b++) {
                    float fwMax = floor + (1.0f - floor) * (b / 255.0f);
                    float expected = (float) Math.log(fwMax);
                    assertEquals("floor=" + floor + " b=" + b, expected, table[b], 0f);
                }
            }
        } finally {
            KineticaConstants.applyRuntimeTuning(
                    before.beamWidth, before.freqWeightFloor, before.geoExponent, before.beamFreqWeight);
        }
    }
}
