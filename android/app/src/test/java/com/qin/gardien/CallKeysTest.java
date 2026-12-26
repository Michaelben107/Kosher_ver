package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.view.KeyEvent;

import org.junit.Test;

/** Vérifie la correspondance touche physique -> chiffre du pavé, pendant un appel. */
public class CallKeysTest {

    @Test
    public void topRowDigitsZeroToNine() {
        for (int d = 0; d <= 9; d++) {
            assertEquals(String.valueOf(d), CallKeysService.digitFor(KeyEvent.KEYCODE_0 + d));
        }
    }

    @Test
    public void numpadDigitsZeroToNine() {
        for (int d = 0; d <= 9; d++) {
            assertEquals(String.valueOf(d), CallKeysService.digitFor(KeyEvent.KEYCODE_NUMPAD_0 + d));
        }
    }

    @Test
    public void starKeys() {
        assertEquals("*", CallKeysService.digitFor(KeyEvent.KEYCODE_STAR));
        assertEquals("*", CallKeysService.digitFor(KeyEvent.KEYCODE_NUMPAD_MULTIPLY));
    }

    @Test
    public void poundKey() {
        assertEquals("#", CallKeysService.digitFor(KeyEvent.KEYCODE_POUND));
    }

    @Test
    public void lettersAndNavigationKeysAreIgnored() {
        int[] ignored = {
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME,
                KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER,
        };
        for (int k : ignored) {
            assertNull("le code " + k + " ne doit pas produire de chiffre", CallKeysService.digitFor(k));
        }
    }

    /** Sur le Qin, la touche rouge n'arrive qu'à la page affichée : chaque page doit savoir raccrocher. */
    @Test
    public void everyPageHandlesTheRedKey() {
        Class<?>[] pages = {
                Launcher.class, DialerActivity.class, InCallActivity.class, CallLogActivity.class,
                CallDetailsActivity.class, ContactsActivity.class, ContactActivity.class, ContactEditActivity.class,
                HebrewCalendarActivity.class, EventEditActivity.class, LuachActivity.class, SeferActivity.class,
                ReaderActivity.class, NotificationsActivity.class, AdvancedSettingsActivity.class,
                PhotoPickerActivity.class, CameraActivity.class, GalleryActivity.class, PinActivity.class,
                VaultActivity.class, MainActivity.class, SetupActivity.class,
        };
        for (Class<?> p : pages) {
            org.junit.Assert.assertTrue(p.getSimpleName(), KeyActivity.class.isAssignableFrom(p));
        }
    }

    /** Touche rouge : le bon appel est coupé, et un seul à la fois. */
    @Test
    public void redKeyHangsUpTheRightCall() {
        int ring = android.telecom.Call.STATE_RINGING, active = android.telecom.Call.STATE_ACTIVE;
        int hold = android.telecom.Call.STATE_HOLDING, dial = android.telecom.Call.STATE_DIALING;
        int ending = android.telecom.Call.STATE_DISCONNECTING, ended = android.telecom.Call.STATE_DISCONNECTED;
        assertEquals(-1, Calls.toHangUp(new int[]{}));
        assertEquals(0, Calls.toHangUp(new int[]{active}));
        assertEquals(0, Calls.toHangUp(new int[]{dial}));
        assertEquals(1, Calls.toHangUp(new int[]{hold, active}));
        assertEquals(1, Calls.toHangUp(new int[]{active, ring}));
        assertEquals(1, Calls.toHangUp(new int[]{ended, active}));
        assertEquals(-1, Calls.toHangUp(new int[]{hold, ending}));
        assertEquals(-1, Calls.toHangUp(new int[]{ended}));
    }
}
