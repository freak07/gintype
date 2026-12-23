/*
 * Contains code ported from Kinetica, a two-thumb gesture keyboard for Android
 * (https://github.com/EZ-eta/kinetica), up to version 4.0.0.
 * Copyright (C) 2026 Elia Zanella and the Kinetica contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Kotlin to Java and modified for GinType. See NOTICE.
 */
package dev.srwi.gintype.extension.multiglide;

import java.util.Arrays;

/**
 * Picks a beam layer's cheapest states without sorting the whole layer.
 * Ported from Kinetica 4.0's FirstByPriority.kt.
 */
final class BeamFrontier {

    private BeamFrontier() {}

    /**
     * Indices of the first {@code width} entries of a stable ascending sort of {@code priorities}
     * by {@link Float#compare}. The cut priority is selected in linear time and only the entries
     * kept are sorted, as (priority, place) pairs packed in a long.
     */
    static int[] firstByPriority(float[] priorities, int width) {
        int n = priorities.length;
        if (width <= 0 || n == 0) return new int[0];
        int[] keys = new int[n];
        for (int i = 0; i < n; i++) keys[i] = orderKey(priorities[i]);

        long[] packed = new long[Math.min(n, width)];
        if (n > width) {
            int cut = selectNth(keys.clone(), width - 1);
            int m = 0;
            for (int i = 0; i < n; i++) {
                if (keys[i] < cut) packed[m++] = pack(keys[i], i);
            }
            for (int i = 0; i < n && m < width; i++) {
                if (keys[i] == cut) packed[m++] = pack(keys[i], i);
            }
        } else {
            for (int i = 0; i < n; i++) packed[i] = pack(keys[i], i);
        }
        Arrays.sort(packed);
        int[] out = new int[packed.length];
        for (int i = 0; i < out.length; i++) out[i] = (int) packed[i];
        return out;
    }

    private static long pack(int key, int place) {
        return ((long) key << 32) | place;
    }

    /** An int that orders as {@link Float#compare} orders {@code f}. */
    private static int orderKey(float f) {
        int b = Float.floatToIntBits(f);
        return b ^ ((b >> 31) & 0x7fffffff);
    }

    /** The {@code k}th smallest of {@code a}, counted from 0. Reorders {@code a}. */
    private static int selectNth(int[] a, int k) {
        int lo = 0;
        int hi = a.length - 1;
        while (hi > lo) {
            int x = a[lo];
            int y = a[(lo + hi) >>> 1];
            int z = a[hi];
            int pivot = Math.max(Math.min(x, y), Math.min(Math.max(x, y), z));
            int i = lo;
            int j = hi;
            while (i <= j) {
                while (a[i] < pivot) i++;
                while (a[j] > pivot) j--;
                if (i <= j) {
                    int t = a[i];
                    a[i++] = a[j];
                    a[j--] = t;
                }
            }
            if (k <= j) {
                hi = j;
            } else if (k >= i) {
                lo = i;
            } else {
                return a[k];
            }
        }
        return a[k];
    }
}
