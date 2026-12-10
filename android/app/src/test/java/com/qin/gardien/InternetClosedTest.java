package com.qin.gardien;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

/** Internet fermé (seuls les domaines des applis autorisées passent) et fermeture des applis quittées. */
public class InternetClosedTest {

    private static boolean open(String domain) {
        return FilterVpnService.matches(domain, Policy.KOSHER_DOMAINS);
    }

    @Test
    public void appDomainsStayOpen() {
        String[] ok = {
                "g.whatsapp.net", "mmg.whatsapp.net", "web.whatsapp.com",
                "mail.google.com", "imap.gmail.com", "android.googleapis.com",
                "mtalk.google.com", "lh3.googleusercontent.com", "www.gstatic.com",
                "www.waze.com", "f-droid.org", "time.android.com",
        };
        for (String d : ok) assertTrue(d + " doit rester ouvert", open(d));
    }

    @Test
    public void ordinarySitesAreClosed() {
        String[] closed = {
                "www.sefaria.org",                     // Siddour et Tehillim : dans l'appli, plus besoin
                "en.wikipedia.org", "wikipedia.org", "www.youtube.com", "youtube.com",
                "www.google.com", "google.com", "news.google.com", "www.facebook.com",
                "doubleclick.net", "www.ynet.co.il", "tiktok.com", "notwhatsapp.net",
                "whatsapp.net.evil.com",
        };
        for (String d : closed) assertFalse(d + " doit être bloqué", open(d));
    }

    @Test
    public void messagingAppsAreNeverClosed() {
        Set<String> none = Collections.emptySet();
        assertFalse(Policy.closable("com.whatsapp", "com.qin.gardien", none));
        assertFalse(Policy.closable("com.google.android.gm", "com.qin.gardien", none));
        assertFalse(Policy.closable("com.hebrewcal", "com.qin.gardien", none));
        assertFalse(Policy.closable("com.waze", "com.qin.gardien", none));
    }

    @Test
    public void ownAppAndProtectedAppsAreNeverClosed() {
        Set<String> keep = new HashSet<>();
        keep.add("com.android.dialer");
        assertFalse(Policy.closable("com.qin.gardien", "com.qin.gardien", keep));
        assertFalse(Policy.closable("com.android.dialer", "com.qin.gardien", keep));
        assertFalse(Policy.closable(null, "com.qin.gardien", keep));
    }

    @Test
    public void ordinaryAppsAreClosed() {
        Set<String> none = Collections.emptySet();
        assertTrue(Policy.closable("org.fossify.gallery", "com.qin.gardien", none));
        assertTrue(Policy.closable("com.android.calculator2", "com.qin.gardien", none));
        assertTrue(Policy.closable("net.sourceforge.opencamera", "com.qin.gardien", none));
    }
}
