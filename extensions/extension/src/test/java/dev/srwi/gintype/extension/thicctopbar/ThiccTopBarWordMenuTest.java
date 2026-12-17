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
    public void hitTestReturnsFirstContainingRect() {
        int[][] rects = {
                {0, 100, 50, 144},   // stepper cell
                {50, 100, 100, 144}, // stepper cell
                {-48, 150, 348, 200} // full-width option with slack
        };
        assertEquals(0, ThiccTopBarWordMenu.hitTest(10, 120, rects));
        assertEquals(1, ThiccTopBarWordMenu.hitTest(50, 120, rects));
        assertEquals(2, ThiccTopBarWordMenu.hitTest(-20, 160, rects));
        assertEquals(-1, ThiccTopBarWordMenu.hitTest(10, 146, rects));
        assertEquals(-1, ThiccTopBarWordMenu.hitTest(400, 160, rects));
    }

    @Test
    public void stepperCellsMapToLevelsMinusThreeToPlusThree() {
        assertEquals(7, ThiccTopBarWordMenu.CELL_COUNT);
        assertEquals(-3, ThiccTopBarWordMenu.levelForCell(0));
        assertEquals(0, ThiccTopBarWordMenu.levelForCell(3));
        assertEquals(3, ThiccTopBarWordMenu.levelForCell(6));
        assertEquals("+2", ThiccTopBarWordMenu.levelText(2));
        assertEquals("\u22121", ThiccTopBarWordMenu.levelText(-1));
    }

    @Test
    public void indicatorShowsDirectionAndStrength() {
        assertEquals("", ThiccTopBarWordMenu.indicatorText(0));
        assertEquals("\u25B2", ThiccTopBarWordMenu.indicatorText(1));
        assertEquals("\u25B23", ThiccTopBarWordMenu.indicatorText(3));
        assertEquals("\u25BC2", ThiccTopBarWordMenu.indicatorText(-2));
    }
}
