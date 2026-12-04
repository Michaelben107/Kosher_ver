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
    public void emptyWordListMatchesNothing() {
        assertNull(ContentGuardService.scan("n'importe quoi interditxyz", new HashSet<>()));
    }
}
