package dev.srwi.gintype.extension.thicctopbar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public final class ThiccTopBarWordMenuTest {

    @After
    public void clearBlocklist() {
        ThiccTopBarWordBlocklist.resetForTest(null);
    }

    @Test
    public void blocklistIsCaseSensitive() {
        List<String> out = ThiccTopBarWordBlocklist.filter(
                Arrays.asList("Oder", "oder", "Ode"), w -> w,
                new HashSet<>(Collections.singletonList("Oder")), null);
        assertEquals(Arrays.asList("oder", "Ode"), out);
    }

    @Test
    public void blocklistKeepsTypedWord() {
        List<String> out = ThiccTopBarWordBlocklist.filter(
                Arrays.asList("Oder", "oder", "Ode"), w -> w,
                new HashSet<>(Collections.singletonList("Oder")), "Oder");
        assertEquals(Arrays.asList("Oder", "oder", "Ode"), out);
    }

    @Test
    public void blocklistNeverEmptiesTheList() {
        List<String> in = Collections.singletonList("Oder");
        assertSame(in, ThiccTopBarWordBlocklist.filter(
                in, w -> w, new HashSet<>(Collections.singletonList("Oder")), null));
    }

    @Test
    public void filterBlockedUsesCachedSnapshotForMultiGlide() {
        ThiccTopBarWordBlocklist.resetForTest(new HashSet<>(Collections.singletonList("Oder")));
        List<String> out = ThiccTopBarWordBlocklist.filterBlocked(
                null, Arrays.asList("Oder", "oder"), w -> w);
        assertEquals(Collections.singletonList("oder"), out);
    }

    @Test
    public void hitTestMatchesRowsByHeightWithHorizontalSlack() {
        int[] tops = {100, 150};
        int[] bottoms = {150, 200};
        assertEquals(0, ThiccTopBarWordMenu.hitTest(50, 120, tops, bottoms, 40, 300, 48));
        assertEquals(1, ThiccTopBarWordMenu.hitTest(330, 160, tops, bottoms, 40, 300, 48));
        assertEquals(-1, ThiccTopBarWordMenu.hitTest(360, 160, tops, bottoms, 40, 300, 48));
        assertEquals(-1, ThiccTopBarWordMenu.hitTest(100, 90, tops, bottoms, 40, 300, 48));
        assertEquals(-1, ThiccTopBarWordMenu.hitTest(100, 200, tops, bottoms, 40, 300, 48));
    }
}
