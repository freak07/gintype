package dev.srwi.gintype.extension.multiglide;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.srwi.gintype.extension.multiglide.MultiGlideInputToken.WordCandidate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Covers the engine changes synced from Kinetica 4.0: they may cost less, never read differently. */
public final class Kinetica4PortTest {

    private static final float W = 1080f;
    private static final float H = 680f;

    private static final String[] WORDS = {
            "something", "some", "someone", "thing", "things", "soothing", "smoothing", "nothing",
            "sometimes", "method", "mothering", "hello", "help", "held", "world", "word", "would",
            "sorting", "sitting", "setting", "seeing", "being", "bring", "string", "strong"
    };

    private static MultiGlideTrie trie() {
        MultiGlideTrie trie = new MultiGlideTrie(1024);
        for (int i = 0; i < WORDS.length; i++) trie.insert(WORDS[i], 250 - i * 7);
        trie.compact();
        return trie;
    }

    private static MultiGlideInputToken stroke(
            MultiGlideGeometry g, String letters, int slot, long start, long perLetter
    ) {
        MultiGlideGeometry.KeySpec k = g.keySpec(letters.charAt(0));
        MultiGlideWordSession.PointerTrack track = new MultiGlideWordSession.PointerTrack(
                slot, k.centerX, k.centerY, start, letters.charAt(0), true, slot, g);
        long t = start;
        for (int i = 1; i < letters.length(); i++) {
            MultiGlideGeometry.KeySpec n = g.keySpec(letters.charAt(i));
            for (int s = 1; s <= 10; s++) {
                t = start + (i - 1) * perLetter + perLetter * s / 10;
                track.addPoint(
                        k.centerX + (n.centerX - k.centerX) * s / 10f,
                        k.centerY + (n.centerY - k.centerY) * s / 10f, t, g);
            }
            k = n;
        }
        return track.toToken(26f);
    }

    /** S (left tap), OM (right), E (left tap), THING (right): "something" as two thumbs type it. */
    private static List<MultiGlideInputToken> something(MultiGlideGeometry g) {
        return Arrays.asList(
                stroke(g, "s", 0, 1000, 100),
                stroke(g, "om", 1, 1060, 120),
                stroke(g, "e", 0, 1230, 100),
                stroke(g, "thing", 1, 1290, 110));
    }

    private static String describe(List<WordCandidate> list) {
        StringBuilder sb = new StringBuilder();
        for (WordCandidate c : list) {
            sb.append(c.word).append('=').append(Float.floatToIntBits(c.totalScore)).append(' ');
        }
        return sb.toString();
    }

    @Test
    public void firstByPriorityMatchesStableSort() {
        Random r = new Random(3);
        for (int round = 0; round < 300; round++) {
            int n = r.nextInt(400);
            float[] p = new float[n];
            List<Integer> expected = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                p[i] = (r.nextInt(40) - 20) / 8f; // many ties, both signs
                if (r.nextInt(25) == 0) p[i] = -0.0f;
                expected.add(i);
            }
            expected.sort((a, b) -> Float.compare(p[a], p[b]));
            int width = 1 + r.nextInt(256);
            int[] want = new int[Math.min(n, width)];
            for (int i = 0; i < want.length; i++) want[i] = expected.get(i);
            assertArrayEquals(want, BeamFrontier.firstByPriority(p, width));
        }
    }

    @Test
    public void childOrderFollowsLearnedFrequencies() {
        MultiGlideTrie trie = new MultiGlideTrie(1024);
        trie.insert("ab", 100);
        trie.insert("ac", 50);
        trie.insert("ad", 100);
        trie.compact();
        int[] out = new int[26];
        int a = trie.child(0, 0);
        assertEquals(3, trie.childrenByFreq(a, out));
        assertArrayEquals(new int[]{1, 3, 2}, Arrays.copyOf(out, 3)); // ties in letter order

        // Raising a word already in the trie adds no node, so the trie stays compacted.
        trie.insert("ac", 200);
        assertEquals(3, trie.childrenByFreq(a, out));
        assertArrayEquals(new int[]{2, 1, 3}, Arrays.copyOf(out, 3));
        trie.compact();
        trie.childrenByFreq(a, out);
        assertArrayEquals(new int[]{2, 1, 3}, Arrays.copyOf(out, 3));

        trie.insert("ae", 220);
        trie.compact();
        assertEquals(4, trie.childrenByFreq(a, out));
        assertArrayEquals(new int[]{4, 2, 1, 3}, Arrays.copyOf(out, 4));
    }

    @Test
    public void bigramContextScoresAsTheTableDoes() {
        MultiGlideBigramTable table = new MultiGlideBigramTable();
        table.put("The", "World", 900);
        table.put("the", "word", 30);
        table.put("the", "help", 1);
        table.freeze();
        table.put("the", "word", 50);
        for (String prev : new String[]{"the", "THE", "unknown", "", null}) {
            MultiGlideBigramTable.Context ctx = table.contextOf(prev);
            for (String w : new String[]{"world", "World", "word", "help", "nothing"}) {
                assertEquals(prev + " " + w, table.score(prev, w), ctx.score(w), 0f);
            }
        }
    }

    @Test
    public void keptDecoderReadsEveryLiftAsAFreshOne() {
        MultiGlideGeometry g = MultiGlideGeometry.createStandardLayout(W, H, false);
        MultiGlideTrie trie = trie();
        KineticaDtwDecoder kept = new KineticaDtwDecoder();
        List<MultiGlideInputToken> buffer = new ArrayList<>();
        List<WordCandidate> last = Collections.emptyList();
        for (MultiGlideInputToken t : something(g)) {
            buffer.add(t);
            last = kept.decode(buffer, trie, null, g, null);
            assertEquals(
                    describe(new KineticaDtwDecoder().decode(buffer, trie, null, g, null)),
                    describe(last));
        }
        assertEquals("something", last.get(0).word);
        // Stream pass alone, so the pieces are certainly cut whatever the other passes found.
        assertEquals(
                describe(new KineticaDtwDecoder().streamPassOnly(buffer, trie, null, g, null)),
                describe(kept.streamPassOnly(buffer, trie, null, g, null)));
        assertTrue(kept.pieceSourceCount() > 0);

        // Another keyboard geometry must not see pieces measured on the old one.
        MultiGlideGeometry other = MultiGlideGeometry.createStandardLayout(W * 0.9f, H, false);
        assertEquals(
                describe(new KineticaDtwDecoder().decode(buffer, trie, null, other, null)),
                describe(kept.decode(buffer, trie, null, other, null)));

        // A new word drops the old word's pieces.
        List<MultiGlideInputToken> next = Collections.singletonList(stroke(g, "hel", 1, 9000, 110));
        assertEquals(
                describe(new KineticaDtwDecoder().decode(next, trie, null, g, null)),
                describe(kept.decode(next, trie, null, g, null)));
        assertTrue(kept.pieceSourceCount() <= 1);
    }

    @Test
    public void supersededDecodeListsNothingAndLeavesTheDecoderUsable() {
        MultiGlideGeometry g = MultiGlideGeometry.createStandardLayout(W, H, false);
        MultiGlideTrie trie = trie();
        List<MultiGlideInputToken> tokens = something(g);
        String want = describe(new KineticaDtwDecoder().decode(tokens, trie, null, g, null));

        AtomicInteger checks = new AtomicInteger();
        KineticaDtwDecoder decoder = new KineticaDtwDecoder();
        assertEquals(want, describe(decoder.decode(tokens, trie, null, g, null, () -> {
            checks.incrementAndGet();
            return false;
        })));
        int total = checks.get();
        assertTrue(total > 5);

        // Superseded at any check, first to last: no candidates, and the next decode is whole.
        for (int stopAt = 1; stopAt <= total; stopAt++) {
            int limit = stopAt;
            AtomicInteger seen = new AtomicInteger();
            assertTrue(decoder.decode(tokens, trie, null, g, null,
                    () -> seen.incrementAndGet() >= limit).isEmpty());
            assertEquals("stops at the first check that says so", limit, seen.get());
        }
        assertFalse(want.isEmpty());
        assertEquals(want, describe(decoder.decode(tokens, trie, null, g, null)));
    }
}
