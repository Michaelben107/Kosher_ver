package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class CatalogTest {

    private static final String JSON =
            "{ \"apps\": [" +
            "{ \"package\": \"com.whatsapp\", \"label\": \"WhatsApp\", \"category\": \"Communication\", \"default\": true, \"url\": \"https://www.whatsapp.com/android/current/WhatsApp.apk\" }," +
            "{ \"package\": \"org.fossify.gallery\", \"label\": \"Galerie\", \"category\": \"Photos\", \"default\": true, \"url\": \"https://f-droid.org/repo/org.fossify.gallery_50.apk\" }," +
            "{ \"package\": \"org.fossify.contacts\", \"label\": \"Contacts\", \"category\": \"Telephone\", \"default\": true, \"url\": \"https://f-droid.org/repo/org.fossify.contacts_13.apk\" }," +
            "{ \"package\": \"net.sourceforge.opencamera\", \"label\": \"Appareil photo\", \"category\": \"Photos\", \"default\": true, \"url\": \"https://f-droid.org/repo/net.sourceforge.opencamera_96.apk\" }," +
            "{ \"package\": \"com.waze\", \"label\": \"Waze\", \"category\": \"Navigation\", \"default\": false, \"url\": \"\" }," +
            "{ \"package\": \"com.google.android.gm\", \"label\": \"Gmail\", \"category\": \"Communication\", \"default\": false, \"url\": \"\" }" +
            "] }";

    private static Map<String, Catalog.Entry> index(List<Catalog.Entry> list) {
        Map<String, Catalog.Entry> m = new HashMap<>();
        for (Catalog.Entry e : list) m.put(e.pkg, e);
        return m;
    }

    @Test
    public void parsesEveryEntry() throws IOException {
        assertEquals(6, Catalog.parse(JSON).size());
    }

    @Test
    public void appsWithUrlAreInstallable() throws IOException {
        Map<String, Catalog.Entry> by = index(Catalog.parse(JSON));
        assertTrue(by.get("com.whatsapp").installable());
        assertTrue(by.get("org.fossify.gallery").installable());
        assertTrue(by.get("org.fossify.contacts").installable());
        assertTrue(by.get("net.sourceforge.opencamera").installable());
    }

    @Test
    public void appsWithoutUrlAreNotInstallable() throws IOException {
        Map<String, Catalog.Entry> by = index(Catalog.parse(JSON));
        assertFalse(by.get("com.waze").installable());
        assertFalse(by.get("com.google.android.gm").installable());
    }

    @Test
    public void localAppsUseFdroidApkLinks() throws IOException {
        Map<String, Catalog.Entry> by = index(Catalog.parse(JSON));
        for (String pkg : new String[]{"org.fossify.gallery", "org.fossify.contacts", "net.sourceforge.opencamera"}) {
            assertTrue(pkg + " doit venir de F-Droid", by.get(pkg).url.startsWith("https://f-droid.org/repo/"));
            assertTrue(pkg + " doit finir par .apk", by.get(pkg).url.endsWith(".apk"));
        }
    }

    @Test
    public void labelsAndCategoriesKept() throws IOException {
        Map<String, Catalog.Entry> by = index(Catalog.parse(JSON));
        assertEquals("Galerie", by.get("org.fossify.gallery").label);
        assertEquals("Photos", by.get("org.fossify.gallery").category);
        assertEquals("Contacts", by.get("org.fossify.contacts").label);
    }

    @Test
    public void defaultFlagParsed() throws IOException {
        Map<String, Catalog.Entry> by = index(Catalog.parse(JSON));
        assertTrue(by.get("org.fossify.gallery").byDefault);
        assertFalse(by.get("com.waze").byDefault);
    }

    @Test(expected = IOException.class)
    public void malformedJsonThrows() throws IOException {
        Catalog.parse("ceci n'est pas du json");
    }

    @Test
    public void entryWithNullUrlIsNotInstallable() {
        Catalog.Entry e = new Catalog.Entry("x", "X", "C", false, null);
        assertFalse(e.installable());
        assertEquals("", e.url);
    }

    @Test
    public void entryWithEmptyUrlIsNotInstallable() {
        assertFalse(new Catalog.Entry("x", "X", "C", true, "").installable());
    }

    @Test
    public void missingOptionalFieldsFallBack() throws IOException {
        List<Catalog.Entry> e = Catalog.parse("{\"apps\":[{\"package\":\"only.pkg\"}]}");
        assertEquals(1, e.size());
        assertEquals("only.pkg", e.get(0).label);   // label par défaut = paquet
        assertEquals("", e.get(0).category);
        assertFalse(e.get(0).byDefault);
        assertFalse(e.get(0).installable());
    }
}
