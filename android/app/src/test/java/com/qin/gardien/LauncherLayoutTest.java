package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Vérifie le calcul colonnes / taille d'icône de l'écran d'accueil (petit / moyen / grand). */
public class LauncherLayoutTest {

    @Test
    public void columnsPerSize() {
        assertEquals(5, Launcher.columnsFor(0));   // petit = plus de colonnes = icônes plus petites
        assertEquals(4, Launcher.columnsFor(1));   // moyen
        assertEquals(3, Launcher.columnsFor(2));   // grand
    }

    @Test
    public void columnsClampOutOfRange() {
        assertEquals(5, Launcher.columnsFor(-10));
        assertEquals(3, Launcher.columnsFor(99));
    }

    @Test
    public void iconDpPerSize() {
        assertEquals(40, Launcher.iconDpFor(0));
        assertEquals(52, Launcher.iconDpFor(1));
        assertEquals(64, Launcher.iconDpFor(2));
    }

    @Test
    public void iconDpClampOutOfRange() {
        assertEquals(40, Launcher.iconDpFor(-10));
        assertEquals(64, Launcher.iconDpFor(99));
    }

    @Test
    public void smallerSizeMeansSmallerIconsAndMoreColumns() {
        assertTrue(Launcher.iconDpFor(0) < Launcher.iconDpFor(1));
        assertTrue(Launcher.iconDpFor(1) < Launcher.iconDpFor(2));
        assertTrue(Launcher.columnsFor(0) > Launcher.columnsFor(1));
        assertTrue(Launcher.columnsFor(1) > Launcher.columnsFor(2));
    }
}
