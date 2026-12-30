package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class ContentTest {

    private static final Set<String> WORDS = new HashSet<>(Arrays.asList("interditxyz", "mauvais mot"));

    /** La recherche rapide trouve exactement la même chose que l'ancienne, mot par mot. */
    @Test
    public void fastSearchSameAsWordByWord() throws Exception {
        java.util.List<String> all = new java.util.ArrayList<>();
        for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("src/main/assets/content_block.txt"))) {
            l = l.trim().toLowerCase(java.util.Locale.ROOT);
            if (!l.isEmpty() && !l.startsWith("#")) all.add(l);
        }
        ContentGuardService.Words fast = new ContentGuardService.Words(new HashSet<>(all));
        java.util.Random r = new java.util.Random(7);
        String[] glue = {" ", "", "-", ".", "x", "é", "ש", "1", "\n", "'", "_"};
        String[] plain = {"bonjour", "שלום", "claude", "maison", "2026", "ok"};
        int hits = 0;
        for (int i = 0; i < 3000; i++) {
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < 4; k++) {
                b.append(r.nextInt(4) == 0 ? all.get(r.nextInt(all.size())) : plain[r.nextInt(plain.length)]);
                b.append(glue[r.nextInt(glue.length)]);
            }
            String t = b.toString().toLowerCase(java.util.Locale.ROOT);
            boolean slow = false;
            for (String w : all) {
                if (w.indexOf(' ') >= 0 ? t.contains(w) : ContentGuardService.containsWord(t, w)) {
                    slow = true;
                    break;
                }
            }
            if (slow) hits++;
            assertEquals("texte n° " + i, slow, fast.find(b.toString()) != null);
        }
        assertTrue(hits > 300 && hits < 2700);
    }

    @Test
    public void findsForbiddenWordAnyCase() {
        assertEquals("interditxyz", ContentGuardService.scan("blabla INTERDITxyz blabla", WORDS));
        assertEquals("mauvais mot", ContentGuardService.scan("un Mauvais Mot ici", WORDS));
    }

    @Test
    public void ignoresCleanText() {
        assertNull(ContentGuardService.scan("un texte tout à fait normal", WORDS));
        assertNull(ContentGuardService.scan("", WORDS));
        assertNull(ContentGuardService.scan(null, WORDS));
    }

    @Test
    public void matchesWholeWordsOnlyNotSubstrings() {
        Set<String> w = new HashSet<>(Arrays.asList("ass"));
        assertEquals("ass", ContentGuardService.scan("the ass sat down", w));
        assertEquals("ass", ContentGuardService.scan("ASS!", w));
        assertNull(ContentGuardService.scan("classified document", w));   // sous-chaîne ignorée
        assertNull(ContentGuardService.scan("passer la balle", w));
    }

    @Test
    public void matchesHebrewWholeWord() {
        Set<String> w = new HashSet<>(Arrays.asList("מילהרעה"));
        assertEquals("מילהרעה", ContentGuardService.scan("יש כאן מילהרעה בתוך משפט", w));
        assertNull(ContentGuardService.scan("משפט נקי לגמרי", w));
    }

    @Test
    public void matchesMultiWordPhraseAsSubstring() {
        Set<String> w = new HashSet<>(Arrays.asList("mauvais contenu"));
        assertEquals("mauvais contenu", ContentGuardService.scan("voici du mauvais contenu caché", w));
    }

    @Test
    public void emptyWordListMatchesNothing() {
        assertNull(ContentGuardService.scan("n'importe quoi interditxyz", new HashSet<>()));
    }
}
