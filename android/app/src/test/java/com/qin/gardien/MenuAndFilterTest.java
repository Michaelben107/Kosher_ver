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
        assertEquals(Launcher.KEY_PANEL, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_UP));        // haut = volet
        assertEquals(Launcher.KEY_CONTACTS, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_DOWN));   // bas = contacts
        assertEquals(Launcher.KEY_MENU, Launcher.homeAction(KeyEvent.KEYCODE_DPAD_CENTER));     // OK = menu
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

    /** Le site de Kavim renvoie de kavim-t.co.il vers kavim-t.com : il faut les deux. */
    @Test
    public void kavimAddressesAreOpen() {
        assertTrue(FilterVpnService.matches("www.kavim-t.co.il", Policy.KOSHER_DOMAINS));
        assertTrue(FilterVpnService.matches("www.kavim-t.com", Policy.KOSHER_DOMAINS));
        assertFalse(FilterVpnService.matches("www.kavim-t.com", Policy.AD_DOMAINS));
        assertFalse(FilterVpnService.matches("autre-kavim-t.com", Policy.KOSHER_DOMAINS));
    }

    /** Le code permet d'ouvrir un site oublié, mais jamais un site grave. */
    @Test
    public void graveSitesCanNeverBeOpened() {
        java.util.Set<String> none = new java.util.HashSet<>();
        java.util.Set<String> words = new java.util.HashSet<>(java.util.Arrays.asList("abc", "motgrave"));
        for (String d : new String[]{"www.youtube.com", "www.google.com", "m.facebook.com", "www.tiktok.com",
                "ad.doubleclick.net", "xn--abc.com", "www.lemotgraveici.com", "abc.example"}) {
            assertTrue(d, Policy.neverOpen(d, none, words));
            // même déjà autorisé autrefois, il reste fermé
            assertFalse(d, FilterVpnService.whitelisted(d, java.util.Collections.singleton(d), none, words));
        }
        for (String d : new String[]{"api.exemple-bus.co.il", "zabcd.example", "mail.google.com", "www.kavim-t.com"}) {
            assertFalse(d, Policy.neverOpen(d, none, words));
            assertTrue(d, FilterVpnService.whitelisted(d, java.util.Collections.singleton(d), none, words));
        }
        assertFalse(FilterVpnService.whitelisted("api.exemple-bus.co.il", none, none, words));   // pas autorisé = fermé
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
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.Settings$AppNotificationSettingsActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.Settings$WifiSettingsActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.homepage.SettingsHomepageActivity"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin("com.android.settings.SubSettings"));
        assertFalse(Policy.settingsScreenAllowedWithoutPin(null));
    }

    // ---------------------------------------------------------- téléphone et calendrier

    @Test
    public void callDurationsLikeAPhone() {
        assertEquals("0:00", Calls.duration(0));
        assertEquals("1:05", Calls.duration(65));
        assertEquals("1:00:07", Calls.duration(3607));
        assertEquals("0:00", Calls.duration(-3));
    }

    @Test
    public void missedCallsAreMarked() {
        assertTrue(CallLogActivity.isMissed(android.provider.CallLog.Calls.MISSED_TYPE));
        assertTrue(CallLogActivity.isMissed(android.provider.CallLog.Calls.REJECTED_TYPE));
        assertFalse(CallLogActivity.isMissed(android.provider.CallLog.Calls.INCOMING_TYPE));
        assertEquals("✕", CallLogActivity.symbol(android.provider.CallLog.Calls.MISSED_TYPE));
        assertEquals("↗", CallLogActivity.symbol(android.provider.CallLog.Calls.OUTGOING_TYPE));
        assertEquals("↙", CallLogActivity.symbol(android.provider.CallLog.Calls.INCOMING_TYPE));
    }

    @Test
    public void oldHebrewCalendarAppIsReplaced() {
        assertTrue(Policy.isForbidden("com.hebrewcal"));
    }

    @Test
    public void jerusalemZmanimAreSane() {
        java.util.TimeZone tz = java.util.TimeZone.getTimeZone("Asia/Jerusalem");
        com.kosherjava.zmanim.util.GeoLocation geo =
                new com.kosherjava.zmanim.util.GeoLocation("ירושלים", 31.7683, 35.2137, 754, tz);
        com.kosherjava.zmanim.ComplexZmanimCalendar z = new com.kosherjava.zmanim.ComplexZmanimCalendar(geo);
        java.util.Calendar day = java.util.Calendar.getInstance(tz);
        day.set(2026, java.util.Calendar.JUNE, 21, 12, 0, 0);
        z.setCalendar(day);
        java.util.Calendar sunrise = java.util.Calendar.getInstance(tz);
        sunrise.setTime(z.getSunrise());
        java.util.Calendar sunset = java.util.Calendar.getInstance(tz);
        sunset.setTime(z.getSunset());
        // Été à Jérusalem : lever vers 5h30, coucher vers 19h50 (heure d'été)
        assertTrue(sunrise.get(java.util.Calendar.HOUR_OF_DAY) == 5);
        assertTrue(sunset.get(java.util.Calendar.HOUR_OF_DAY) == 19);
        assertTrue(z.getSofZmanShmaMGA().before(z.getSofZmanShmaGRA()));
    }

    @Test
    public void hebrewDateIsInHebrew() {
        com.kosherjava.zmanim.hebrewcalendar.JewishCalendar jc =
                new com.kosherjava.zmanim.hebrewcalendar.JewishCalendar(5787, 1, 15);   // 15 Nissan
        com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter f =
                new com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter();
        f.setHebrewFormat(true);
        String s = f.format(jc);
        assertTrue(s, s.contains("ניסן"));
        jc.setInIsrael(true);
        assertTrue(f.formatYomTov(jc), f.formatYomTov(jc).contains("פסח"));
    }

    @Test
    public void luachCitiesAreInIsrael() {
        assertTrue(LuachActivity.CITIES.length >= 20);
        for (Object[] c : LuachActivity.CITIES) {
            double lat = (Double) c[1], lon = (Double) c[2];
            assertTrue(c[0] + "", lat > 29 && lat < 34 && lon > 34 && lon < 36);
        }
        assertEquals("ירושלים", LuachActivity.CITIES[0][0]);
        assertEquals(40, LuachActivity.CITIES[0][3]);
    }

    // ---------------------------------------------------------- recherche par lettres (T9)

    @Test
    public void hebrewLettersFollowTheQinKeypad() {
        assertEquals("222", T9.digits("דוד"));
        assertEquals("3", T9.digits("א"));
        assertEquals("4", T9.digits("ם"));
        assertEquals("5", T9.digits("ך"));
        assertEquals("9", T9.digits("ף"));
        assertEquals("8", T9.digits("ץ"));
        assertEquals("7", T9.digits("ש"));
        assertEquals("6", T9.digits("ט"));
    }

    @Test
    public void latinLettersLikeOldPhones() {
        assertEquals("32843", T9.digits("David"));
        assertEquals("7777", T9.digits("pqrs"));
        assertEquals("9999", T9.digits("wxyz"));
    }

    @Test
    public void findDavidByTypingHisName() {
        assertEquals(3, T9.score("David Cohen", "0521234567", "328"));
        assertEquals(2, T9.score("David Cohen", "0521234567", "264"));     // « Coh… »
        assertEquals(3, T9.score("דוד לוי", "0521234567", "222"));
        assertEquals(1, T9.score("דוד לוי", "+972521234567", "0521"));    // par le numéro
        assertEquals(0, T9.score("דוד לוי", "0521234567", "999"));
        assertEquals(0, T9.score("David", "0521234567", "*2"));
        assertEquals(0, T9.score("David", "0521234567", ""));
    }

    @Test
    public void mailAppsAreForbiddenExceptGmail() {
        assertTrue(Policy.isForbidden("net.thunderbird.android"));
        assertTrue(Policy.isForbidden("com.fsck.k9"));
        assertTrue(Policy.isForbidden("com.microsoft.office.outlook"));
        assertFalse(Policy.isForbidden("com.google.android.gm"));
    }

    // ---------------------------------------------------------- סידור et תהילים

    @Test
    public void hebrewChapterNumbers() {
        assertEquals("א", Sefaria.hebrewNumber(1));
        assertEquals("טו", Sefaria.hebrewNumber(15));
        assertEquals("טז", Sefaria.hebrewNumber(16));
        assertEquals("כג", Sefaria.hebrewNumber(23));
        assertEquals("קיט", Sefaria.hebrewNumber(119));
        assertEquals("קטו", Sefaria.hebrewNumber(115));
        assertEquals("קנ", Sefaria.hebrewNumber(150));
    }

    @Test
    public void tehillimOfTheMonthCoversTheWholeBook() {
        int expected = 1;
        for (int d = 1; d <= 30; d++) {
            int[] r = Sefaria.tehillimForDay(d, 30);
            if (d == 26) { assertEquals(119, r[0]); continue; }   // 119 en deux jours
            assertEquals("jour " + d, expected, r[0]);
            expected = r[1] + 1;
        }
        assertEquals(151, expected);
        assertEquals(150, Sefaria.tehillimForDay(29, 29)[1]);   // mois de 29 jours : on finit
        assertEquals(144, Sefaria.tehillimForDay(29, 30)[1]);
    }

    @Test
    public void sefariaNestedTextIsFlattened() throws Exception {
        java.util.List<String> out = new java.util.ArrayList<>();
        Sefaria.flatten(new org.json.JSONArray("[[\"שיר\", \"\"], [\"מזמור\"], \"לדוד\"]"), out);
        assertEquals(java.util.Arrays.asList("שיר", "מזמור", "לדוד"), out);
    }

    @Test
    public void callLogGroupsByPersonAndDay() {
        int out = android.provider.CallLog.Calls.OUTGOING_TYPE, miss = android.provider.CallLog.Calls.MISSED_TYPE;
        long day = CallHistory.dayStart(System.currentTimeMillis()) + 12 * 3600_000L;
        java.util.List<CallHistory.Item> raw = new java.util.ArrayList<>();
        raw.add(new CallHistory.Item(1, "+972501234567", "חנה", miss, day + 3000, 0));
        raw.add(new CallHistory.Item(2, "1700707050", "קל קו", out, day + 2000, 65));
        raw.add(new CallHistory.Item(3, "050-1234567", "חנה", out, day + 1000, 30));
        raw.add(new CallHistory.Item(4, "0501234567", "חנה", miss, day - 86_400_000L, 0));
        java.util.List<CallHistory.Group> g = CallHistory.group(raw);
        assertEquals(3, g.size());
        assertEquals(2, g.get(0).count());            // חנה aujourd'hui : 2 appels (deux écritures du numéro)
        assertEquals(1, g.get(0).missed());
        assertEquals("חנה", g.get(0).name());
        assertEquals(1, g.get(1).count());            // קל קו
        assertEquals(1, g.get(2).count());            // חנה hier : à part
        assertTrue(g.get(2).day < g.get(0).day);
    }

    @Test
    public void dtmfToneLastsLongEnoughForVoiceServers() {
        assertTrue(Calls.DTMF_MS >= 150 && Calls.DTMF_MS <= 400);
    }

    @Test
    public void setupWizardNeverComesBack() {
        assertTrue(Policy.isForbidden("com.google.android.setupwizard"));
    }

    @Test
    public void calendarHolidaysAreDetected() {
        com.kosherjava.zmanim.hebrewcalendar.JewishCalendar jc =
                new com.kosherjava.zmanim.hebrewcalendar.JewishCalendar(5787, 7, 1);   // ראש השנה
        jc.setInIsrael(true);
        assertTrue(jc.isYomTov());
        com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter f =
                new com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter();
        f.setHebrewFormat(true);
        assertEquals("תשרי", f.formatMonth(jc));
    }
}
