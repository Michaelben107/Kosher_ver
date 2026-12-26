package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class SpeedDialTest {

    @Test
    public void onlyKeysOneToNine() {
        for (int k = 1; k <= 9; k++) assertTrue(SpeedDial.isKey(String.valueOf(k)));
        for (String s : new String[]{"0", "*", "#", "", "12", null}) assertFalse(SpeedDial.isKey(s));
    }

    @Test
    public void entryIsKeptExactly() {
        SpeedDial.Entry e = SpeedDial.Entry.decode(new SpeedDial.Entry(7, "+972 50-123", "דוד | אבא").encode());
        assertEquals(7, e.contactId);
        assertEquals("+972 50-123", e.number);
        assertEquals("דוד | אבא", e.name);
        assertEquals("050", new SpeedDial.Entry(1, "050", null).label());
        for (String bad : new String[]{null, "", "x|050|a", "3||a", "3|050"}) assertNull(SpeedDial.Entry.decode(bad));
    }

    @Test
    public void followsANumberChangedInTheContact() {
        assertEquals("0501", SpeedDial.currentNumber("0501", null));                          // contact effacé
        assertEquals("0501", SpeedDial.currentNumber("0501", Collections.emptyList()));
        assertEquals("0501", SpeedDial.currentNumber("0501", Arrays.asList("0502", "050-1")));
        assertEquals("0502", SpeedDial.currentNumber("0501", Arrays.asList("0502", "0503")));
    }
}
