package dev.srwi.gintype.extension.multiglide;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bigram conditional probability table P(word_i | word_{i-1}) for MultiGlide scoring.
 * Ported from Kinetica's BigramTable.kt.
 */
public final class MultiGlideBigramTable {

    public static final class NextWord implements Comparable<NextWord> {
        public final String word;
        public final int count;

        public NextWord(String word, int count) {
            this.word = word;
            this.count = count;
        }

        @Override
        public int compareTo(NextWord other) {
            return Integer.compare(other.count, this.count);
        }
    }

    private final Map<String, List<NextWord>> table = new HashMap<>(4096);
    private final Map<String, Integer> maxCount = new HashMap<>(4096);

    public int entryCount = 0;
    private boolean frozen = false;

    public void put(String prev, String next, int count) {
        String key = prev.toLowerCase(java.util.Locale.ROOT);
        String nw = next.toLowerCase(java.util.Locale.ROOT);

        List<NextWord> list = table.get(key);
        if (list == null) {
            list = new ArrayList<>(4);
            table.put(key, list);
        }

        int idx = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).word.equals(nw)) {
                idx = i;
                break;
            }
        }
        int effectiveCount = count;
        if (idx >= 0) {
            effectiveCount = list.get(idx).count + count;
            list.set(idx, new NextWord(nw, effectiveCount));
        } else {
            list.add(new NextWord(nw, count));
            entryCount++;
        }
        if (frozen && list.size() > 1) {
            Collections.sort(list);
        }

        Integer curMax = maxCount.get(key);
        if (curMax == null || effectiveCount > curMax) {
            maxCount.put(key, effectiveCount);
        }
    }

    public void freeze() {
        for (List<NextWord> list : table.values()) {
            Collections.sort(list);
        }
        frozen = true;
    }

    public float score(String prevWord, String candidate) {
        if (prevWord == null || prevWord.isEmpty()) return 0f;
        String key = prevWord.toLowerCase(java.util.Locale.ROOT);
        List<NextWord> list = table.get(key);
        if (list == null || list.isEmpty()) return 0f;

        String cand = candidate.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < list.size(); i++) {
            NextWord nw = list.get(i);
            if (nw.word.equals(cand)) return normalized(nw.count, maxCountOf(key));
        }
        return 0f;
    }

    private int maxCountOf(String key) {
        Integer mx = maxCount.get(key);
        return (mx != null) ? mx : 1;
    }

    private static float normalized(int count, int max) {
        float s = (float) (Math.log(count + 1.0) / Math.log((float) max + 1.0));
        if (s < 0f) return 0f;
        if (s > 1f) return 1f;
        return s;
    }

    /**
     * The continuations of one previous word, indexed for the many lookups of a single decode.
     * A common word has thousands of them, too many to scan for every scored candidate. Valid
     * only while the table is not written, i.e. inside the read lock it was made under.
     */
    static final class Context {
        private static final Context EMPTY = new Context(Collections.emptyMap(), 1);

        private final Map<String, Integer> counts;
        private final int max;

        private Context(Map<String, Integer> counts, int max) {
            this.counts = counts;
            this.max = max;
        }

        /** Same value as {@link MultiGlideBigramTable#score(String, String)}. */
        float score(String candidate) {
            if (counts.isEmpty()) return 0f;
            Integer count = counts.get(candidate.toLowerCase(java.util.Locale.ROOT));
            return (count != null) ? normalized(count, max) : 0f;
        }
    }

    Context contextOf(String prevWord) {
        if (prevWord == null || prevWord.isEmpty()) return Context.EMPTY;
        String key = prevWord.toLowerCase(java.util.Locale.ROOT);
        List<NextWord> list = table.get(key);
        if (list == null || list.isEmpty()) return Context.EMPTY;
        Map<String, Integer> counts = new HashMap<>(list.size() * 2);
        for (int i = 0; i < list.size(); i++) {
            counts.put(list.get(i).word, list.get(i).count);
        }
        return new Context(counts, maxCountOf(key));
    }

    public List<NextWord> topContinuations(String prevWord, int limit) {
        String key = prevWord.toLowerCase(java.util.Locale.ROOT);
        List<NextWord> list = table.get(key);
        if (list == null || list.isEmpty()) return Collections.emptyList();
        if (list.size() <= limit) return list;
        return list.subList(0, limit);
    }
}
