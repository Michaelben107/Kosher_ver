package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class ContentTest {

    private static final Set<String> WORDS = new HashSet<>(Arrays.asList("interditxyz", "mauvais mot"));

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
