package dev.srwi.gintype.extension.multiglide;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import dev.srwi.gintype.extension.multiglide.MultiGlideInputToken.WordCandidate;

/**
 * Applies user-set word importance (-3..+3, set from the top bar's long-press menu) to decoded
 * candidates (MG-17). Each step scales a candidate's score by {@link #STEP}.
 */
public final class MultiGlideImportance {

    public static final double STEP = 1.2;
    public static final int MIN_LEVEL = -3;
    public static final int MAX_LEVEL = 3;

    private MultiGlideImportance() {
    }

    public static float multiplier(int level) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return (float) Math.pow(STEP, clamped);
    }

    /** Rescales and re-sorts candidates; returns the input list when no candidate has a level. */
    public static List<WordCandidate> rerank(List<WordCandidate> candidates, ToIntFunction<String> levelOf) {
        if (candidates == null || candidates.size() < 2 || levelOf == null) {
            return candidates;
        }
        boolean any = false;
        List<WordCandidate> out = new ArrayList<>(candidates.size());
        for (WordCandidate c : candidates) {
            int level = c == null || c.word == null ? 0 : levelOf.applyAsInt(c.word);
            if (level == 0) {
                out.add(c);
                continue;
            }
            any = true;
            out.add(new WordCandidate(
                    c.word,
                    c.totalScore * multiplier(level),
                    c.spatialScore,
                    c.frequencyScore,
                    c.bigramScore,
                    c.scoringFeatures));
        }
        if (!any) {
            return candidates;
        }
        // List.sort is stable, so equal scores keep the decoder's order.
        out.sort((a, b) -> Float.compare(
                b == null ? Float.NEGATIVE_INFINITY : b.totalScore,
                a == null ? Float.NEGATIVE_INFINITY : a.totalScore));
        return out;
    }
}
