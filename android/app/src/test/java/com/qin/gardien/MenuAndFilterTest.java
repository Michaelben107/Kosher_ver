package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

import java.util.List;

public class MenuAndFilterTest {

    // ---------------------------------------------------------- ordre du menu

    @Test
    public void noSavedOrderKeepsDefault() {
        assertEquals(MenuOrder.of("a", "b", "c"),
                MenuOrder.ordered(MenuOrder.of("a", "b", "c"), MenuOrder.of()));
    }

    @Test
    public void savedOrderWinsAndNewAppsGoLast() {
        List<String> r = MenuOrder.ordered(MenuOrder.of("a", "b", "c", "new"), MenuOrder.of("c", "a", "b"));
        assertEquals(MenuOrder.of("c", "a", "b", "new"), r);
    }

    @Test
    public void removedAppsDisappearFromOrder() {
        List<String> r = MenuOrder.ordered(MenuOrder.of("a", "c"), MenuOrder.of("c", "gone", "a"));
        assertEquals(MenuOrder.of("c", "a"), r);
    }

    @Test
    public void moveDown() {
        assertEquals(MenuOrder.of("b", "c", "a", "d"),
                MenuOrder.moved(MenuOrder.of("a", "b", "c", "d"), 0, 2));
    }

    @Test
    public void moveUp() {
        assertEquals(MenuOrder.of("d", "a", "b", "c"),
                MenuOrder.moved(MenuOrder.of("a", "b", "c", "d"), 3, 0));
    }

    @Test
    public void moveOutOfRangeChangesNothing() {
        assertEquals(MenuOrder.of("a", "b"), MenuOrder.moved(MenuOrder.of("a", "b"), 0, 5));
        assertEquals(MenuOrder.of("a", "b"), MenuOrder.moved(MenuOrder.of("a", "b"), -1, 0));
        assertEquals(MenuOrder.of("a", "b"), MenuOrder.moved(MenuOrder.of("a", "b"), 1, 1));
    }

    @Test
    public void advancedTileCanBeMovedLikeAnApp() {
        List<String> r = MenuOrder.moved(MenuOrder.of("a", "b", Launcher.ITEM_MANAGER), 2, 0);
        assertEquals(Launcher.ITEM_MANAGER, r.get(0));
    }

    // ---------------------------------------------------------- touches de l'accueil

    @Test
    public void arrowsOpenMenuAndPanel() {
        assertEquals(Launcher.KEY_MENU, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(Launcher.KEY_PANEL, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(Launcher.KEY_CONTACTS, Launcher.homeAction(KeyEvent.KEYCODE_MENU));   // touche « chat »
    }

    // ---------------------------------------------------------- filtre : pubs toujours bloquées

    @Test
    public void wazeWorksButItsAdsAreBlocked() {
        assertTrue(FilterVpnService.matches("rtproxy-row.waze.com", Policy.KOSHER_DOMAINS));
        assertTrue(FilterVpnService.matches("ads-resources.waze.com", Policy.AD_DOMAINS));
        assertTrue(FilterVpnService.matches("adsassets.waze.com", Policy.AD_DOMAINS));
        assertFalse(FilterVpnService.matches("rtproxy-row.waze.com", Policy.AD_DOMAINS));
        assertTrue(FilterVpnService.matches("ad.doubleclick.net", Policy.AD_DOMAINS));
    }

    @Test
    public void googleCalendarIsForbidden() {
        assertTrue(Policy.isForbidden("com.google.android.calendar"));
    }

    @Test
    public void blockedLogKeepsMostRecentFirstWithoutDuplicates() {
        FilterVpnService.noteBlocked("a.example");
        FilterVpnService.noteBlocked("b.example");
        FilterVpnService.noteBlocked("a.example");
        List<String> r = FilterVpnService.recentBlocked();
        assertEquals("a.example", r.get(0));
        assertEquals("b.example", r.get(1));
        FilterVpnService.forgetBlocked("a.example");
        assertFalse(FilterVpnService.recentBlocked().contains("a.example"));
    }

    @Test
    public void blockedLogIsBounded() {
        for (int i = 0; i < 100; i++) FilterVpnService.noteBlocked("d" + i + ".example");
        assertTrue(FilterVpnService.recentBlocked().size() <= 40);
    }

    // ---------------------------------------------------------- Paramètres : seulement avec le code

    @Test
    public void settingsNeedTheCodeExceptBluetoothAndNotifications() {
        assertTrue(Policy.settingsScreenAllowedWithoutPin("com.android.settings.Settings$BluetoothSettingsActivity"));
        assertTrue(Policy.settingsScreenAllowedWithoutPin("com.android.settings.Settings$AppNotificationSettingsActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.Settings$WifiSettingsActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.homepage.SettingsHomepageActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.SubSettings"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin(null));
    }
}
