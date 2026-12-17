package dev.srwi.gintype.extension.multiglide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import dev.srwi.gintype.extension.multiglide.MultiGlideInputToken.WordCandidate;
import dev.srwi.gintype.extension.personaldictionary.PersonalDictionaryBackup;

public final class PersonalDictionaryBackupTest {

    @Test
    public void roundTripsEverySection() {
        PersonalDictionaryBackup b = new PersonalDictionaryBackup();
        b.added.put("Außenspiegel", 1765000000000L);
        b.blocked.add("Oder");
        b.importance.put("oder", 2);
        b.importance.put("dub", -3);
        b.learned.put(PersonalDictionaryBackup.learnedKey("de", "Eingestellt"),
                new PersonalDictionaryBackup.Learned(4, "eingestellt"));
        b.bigrams.put(PersonalDictionaryBackup.bigramKey("de", "dies", "oder"), 3);
        b.settings.put("pref_multiglide_adaptive_tuning_buffer", "s:2|5|a\tb\nc");
        b.settings.put("pref_multiglide_adaptive_geo_exponent", "f:3.5");

        PersonalDictionaryBackup r = PersonalDictionaryBackup.parse(b.serialize());

        assertEquals(Long.valueOf(1765000000000L), r.added.get("Außenspiegel"));
        assertEquals(Arrays.asList("Oder"), r.blocked);
        assertEquals(Integer.valueOf(2), r.importance.get("oder"));
        assertEquals(Integer.valueOf(-3), r.importance.get("dub"));
        PersonalDictionaryBackup.Learned l = r.learned.get("de|eingestellt");
        assertNotNull(l);
        assertEquals(4, l.count);
        assertEquals("eingestellt", l.form);
        assertEquals(Integer.valueOf(3), r.bigrams.get("de|dies|oder"));
        assertEquals("s:2|5|a\tb\nc", r.settings.get("pref_multiglide_adaptive_tuning_buffer"));
        assertEquals("f:3.5", r.settings.get("pref_multiglide_adaptive_geo_exponent"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsFilesThatAreNotBackups() {
        PersonalDictionaryBackup.parse("hello\nworld\n");
    }

    @Test
    public void skipsDamagedLinesAndClampsImportance() {
        PersonalDictionaryBackup r = PersonalDictionaryBackup.parse(
                PersonalDictionaryBackup.HEADER + "\n"
                        + "importance\toder\t9\n"
                        + "importance\tdas\tx\n"
                        + "learned\tde\tund\tnope\tund\n"
                        + "setting\tbad key!\tYjp0cnVl\n"
                        + "future\tsomething\n"
                        + "added\tHaus\n");
        assertEquals(Integer.valueOf(3), r.importance.get("oder"));
        assertFalse(r.importance.containsKey("das"));
        assertTrue(r.learned.isEmpty());
        assertTrue(r.settings.isEmpty());
        assertTrue(r.added.containsKey("Haus"));
    }

    @Test
    public void importanceReordersCandidatesBySteps() {
        List<WordCandidate> in = Arrays.asList(
                new WordCandidate("Dub", 1.10f, 0f, 0f, 0f),
                new WordCandidate("und", 1.00f, 0f, 0f, 0f),
                new WordCandidate("uns", 0.90f, 0f, 0f, 0f));
        // No levels: same list instance.
        assertSame(in, MultiGlideImportance.rerank(in, w -> 0));
        // +1 on "und" (x1.2) beats a 1.10 lead.
        List<WordCandidate> out = MultiGlideImportance.rerank(in, w -> "und".equals(w) ? 1 : 0);
        assertEquals("und", out.get(0).word);
        assertEquals("Dub", out.get(1).word);
        assertEquals(1.2f, out.get(0).totalScore, 1e-5f);
        // -1 on "Dub" also flips them.
        out = MultiGlideImportance.rerank(in, w -> "Dub".equals(w) ? -1 : 0);
        assertEquals("und", out.get(0).word);
    }
}
