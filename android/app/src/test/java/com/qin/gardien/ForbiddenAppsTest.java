package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

/** Applis interdites pour toujours, et touches qui ouvrent le menu (façon Nokia). */
public class ForbiddenAppsTest {

    @Test
    public void googleStoreBrowserAndVideoAreForbidden() {
        String[] forbidden = {
                "com.android.vending",                      // Play
                "com.android.chrome",                       // Chrome
                "com.google.android.youtube",               // YouTube
                "com.google.android.apps.youtube.music",    // YouTube Music
                "com.google.android.googlequicksearchbox",  // Google
                "com.google.android.apps.tachyon",          // Meet
                "com.google.android.apps.meetings",         // Meet
                "com.google.android.apps.photos",           // Photos
                "com.google.android.apps.nbu.files",        // Files by Google
                "com.google.android.apps.docs",             // Drive
        };
        for (String p : forbidden) assertTrue(p + " doit être interdit", Policy.isForbidden(p));
    }

    @Test
    public void wantedAppsAreNotForbidden() {
        String[] ok = {
                "com.whatsapp", "com.google.android.gm", "org.fossify.calendar", "org.fossify.gallery",
                "org.fossify.contacts", "net.sourceforge.opencamera", "com.waze", "com.qin.gardien",
        };
        for (String p : ok) assertFalse(p + " ne doit pas être interdit", Policy.isForbidden(p));
    }

    @Test
    public void nullIsNotForbidden() {
        assertFalse(Policy.isForbidden(null));
    }

    @Test
    public void onlyOkOpensTheMenu() {
        assertTrue(Launcher.opensMenu(KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(Launcher.opensMenu(KeyEvent.KEYCODE_ENTER));
        assertTrue(Launcher.opensMenu(KeyEvent.KEYCODE_NUMPAD_ENTER));
        assertFalse(Launcher.opensMenu(KeyEvent.KEYCODE_MENU));   // touche « chat » = contacts
    }

    @Test
    public void homeKeysLikeAKeypadPhone() {
        for (int k = KeyEvent.KEYCODE_0; k <= KeyEvent.KEYCODE_9; k++) {
            assertEquals(Launcher.KEY_DIAL, Launcher.homeAction(k));
        }
        assertEquals(Launcher.KEY_DIAL, Launcher.homeAction(KeyEvent.KEYCODE_STAR));
        assertEquals(Launcher.KEY_DIAL, Launcher.homeAction(KeyEvent.KEYCODE_POUND));
        assertEquals(Launcher.KEY_CALL_LOG, Launcher.homeAction(KeyEvent.KEYCODE_CALL));
        assertEquals(Launcher.KEY_CONTACTS, Launcher.homeAction(KeyEvent.KEYCODE_MENU));
        assertEquals(Launcher.KEY_CONTACTS, Launcher.homeAction(KeyEvent.KEYCODE_SOFT_LEFT));
        assertEquals(Launcher.KEY_MENU, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_CENTER));
        assertEquals(Launcher.KEY_NONE, Launcher.homeAction(KeyEvent.KEYCODE_BACK));
        assertEquals(Launcher.KEY_NONE, Launcher.homeAction(KeyEvent.KEYCODE_VOLUME_UP));
    }

    @Test
    public void digitsAndCallKeysDoNotOpenTheMenu() {
        for (int k = KeyEvent.KEYCODE_0; k <= KeyEvent.KEYCODE_9; k++) assertFalse(Launcher.opensMenu(k));
        assertFalse(Launcher.opensMenu(KeyEvent.KEYCODE_CALL));
        assertFalse(Launcher.opensMenu(KeyEvent.KEYCODE_ENDCALL));
        assertFalse(Launcher.opensMenu(KeyEvent.KEYCODE_BACK));
        assertFalse(Launcher.opensMenu(KeyEvent.KEYCODE_DPAD_UP));
    }
}
