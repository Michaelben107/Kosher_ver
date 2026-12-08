package com.qin.gardien;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Vérifie qu'une appli est proposable si téléchargeable OU déjà installée (ex. Gmail préinstallé). */
public class SetupLogicTest {

    private static final String URL = "https://f-droid.org/repo/x_1.apk";

    private static Catalog.Entry entry(boolean byDefault, String url) {
        return new Catalog.Entry("pkg", "App", "Cat", byDefault, url);
    }

    @Test
    public void downloadableIsSelectable() {
        assertTrue(SetupActivity.selectable(entry(false, URL), false));
    }

    @Test
    public void preinstalledWithoutUrlIsSelectable() {
        assertTrue(SetupActivity.selectable(entry(false, ""), true));   // ex. Gmail déjà sur le téléphone
    }

    @Test
    public void neitherInstalledNorDownloadableIsNotSelectable() {
        assertFalse(SetupActivity.selectable(entry(false, ""), false));
    }

    @Test
    public void defaultAndDownloadableIsPreselected() {
        assertTrue(SetupActivity.preselected(entry(true, URL), false));
    }

    @Test
    public void defaultAndPreinstalledIsPreselected() {
        assertTrue(SetupActivity.preselected(entry(true, ""), true));   // Gmail coché par défaut
    }

    @Test
    public void notDefaultIsNotPreselected() {
        assertFalse(SetupActivity.preselected(entry(false, URL), true));
    }

    @Test
    public void notSelectableIsNotPreselected() {
        assertFalse(SetupActivity.preselected(entry(true, ""), false));
    }
}
