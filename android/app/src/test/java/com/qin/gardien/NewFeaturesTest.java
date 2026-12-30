package com.qin.gardien;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rendez-vous du לוח עברי, rangement du menu, contacts, fonds d'écran. */
public class NewFeaturesTest {

    private static Events.Event event(int y, int m, int d, int minute, int remind, int repeat) {
        Events.Event e = new Events.Event();
        e.id = 1;
        e.title = "רופא";
        e.year = y;
        e.month = m;
        e.day = d;
        e.minute = minute;
        e.remind = remind;
        e.repeat = repeat;
        return e;
    }

    // ---------------------------------------------------------- répétitions

    @Test
    public void oneTimeEventOnlyOnItsDay() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 600, 0, Events.REPEAT_NONE);
        assertTrue(Events.occursOn(e, 2026, Calendar.DECEMBER, 9));
        assertFalse(Events.occursOn(e, 2026, Calendar.DECEMBER, 10));
        assertFalse(Events.occursOn(e, 2026, Calendar.DECEMBER, 16));
    }

    @Test
    public void weeklyEventSameWeekdayOnlyAfterStart() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 600, 0, Events.REPEAT_WEEK);
        assertTrue(Events.occursOn(e, 2026, Calendar.DECEMBER, 16));
        assertTrue(Events.occursOn(e, 2027, Calendar.JANUARY, 6));
        assertFalse(Events.occursOn(e, 2026, Calendar.DECEMBER, 2));     // avant le début
        assertFalse(Events.occursOn(e, 2026, Calendar.DECEMBER, 17));
    }

    @Test
    public void monthlyAndYearlyCivil() {
        Events.Event m = event(2026, Calendar.JANUARY, 15, -1, 0, Events.REPEAT_MONTH);
        assertTrue(Events.occursOn(m, 2026, Calendar.MARCH, 15));
        assertFalse(Events.occursOn(m, 2026, Calendar.MARCH, 16));
        Events.Event y = event(2026, Calendar.MAY, 3, -1, 0, Events.REPEAT_YEAR);
        assertTrue(Events.occursOn(y, 2030, Calendar.MAY, 3));
        assertFalse(Events.occursOn(y, 2030, Calendar.JUNE, 3));
    }

    private static int[] civil(int jy, int jm, int jd) {
        Calendar g = new JewishCalendar(jy, jm, jd).getGregorianCalendar();
        return new int[]{g.get(Calendar.YEAR), g.get(Calendar.MONTH), g.get(Calendar.DAY_OF_MONTH)};
    }

    @Test
    public void hebrewYearlyFollowsTheHebrewDate() {
        int[] start = civil(5787, JewishCalendar.KISLEV, 29);
        Events.Event e = event(start[0], start[1], start[2], -1, 0, Events.REPEAT_HEBREW_YEAR);
        int[] next = civil(5788, JewishCalendar.KISLEV, 29);
        assertTrue(Events.occursOn(e, next[0], next[1], next[2]));
        int[] sameCivil = {start[0] + 1, start[1], start[2]};
        assertFalse(Events.occursOn(e, sameCivil[0], sameCivil[1], sameCivil[2]));
    }

    @Test
    public void adarGoesToAdarBetInLeapYear() {
        int[] purim = civil(5786, JewishCalendar.ADAR, 14);           // année simple
        Events.Event e = event(purim[0], purim[1], purim[2], -1, 0, Events.REPEAT_HEBREW_YEAR);
        int[] adarBet = civil(5787, JewishCalendar.ADAR_II, 14);      // année embolismique
        int[] adarAleph = civil(5787, JewishCalendar.ADAR, 14);
        assertTrue(Events.occursOn(e, adarBet[0], adarBet[1], adarBet[2]));
        assertFalse(Events.occursOn(e, adarAleph[0], adarAleph[1], adarAleph[2]));
    }

    // ---------------------------------------------------------- rappels

    private static long at(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, h, min, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void reminderBeforeTheEvent() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 10 * 60, 30, Events.REPEAT_NONE);
        assertEquals(at(2026, Calendar.DECEMBER, 9, 9, 30), Events.reminderTime(e, 2026, Calendar.DECEMBER, 9));
        assertEquals(at(2026, Calendar.DECEMBER, 9, 9, 30),
                Events.nextReminder(e, at(2026, Calendar.DECEMBER, 9, 8, 0)));
        assertEquals(-1, Events.nextReminder(e, at(2026, Calendar.DECEMBER, 9, 9, 31)));
    }

    @Test
    public void allDayReminderAtEightAndDayBefore() {
        Events.Event e = event(2026, Calendar.DECEMBER, 10, -1, 0, Events.REPEAT_NONE);
        assertEquals(at(2026, Calendar.DECEMBER, 10, 8, 0), Events.reminderTime(e, 2026, Calendar.DECEMBER, 10));
        e.remind = 1440;
        assertEquals(at(2026, Calendar.DECEMBER, 9, 8, 0),
                Events.nextReminder(e, at(2026, Calendar.DECEMBER, 9, 7, 0)));
    }

    @Test
    public void weeklyReminderGoesToNextWeek() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 10 * 60, 0, Events.REPEAT_WEEK);
        assertEquals(at(2026, Calendar.DECEMBER, 16, 10, 0),
                Events.nextReminder(e, at(2026, Calendar.DECEMBER, 9, 10, 0)));
    }

    @Test
    public void noReminderMeansNoAlarm() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 600, -1, Events.REPEAT_WEEK);
        assertEquals(-1, Events.nextReminder(e, at(2026, Calendar.DECEMBER, 1, 0, 0)));
        assertEquals(-1, Events.reminderTime(e, 2026, Calendar.DECEMBER, 9));
    }

    @Test
    public void eventsOfADaySortedAllDayFirst() {
        List<Events.Event> all = new ArrayList<>();
        all.add(event(2026, Calendar.DECEMBER, 9, 15 * 60, 0, Events.REPEAT_NONE));
        all.add(event(2026, Calendar.DECEMBER, 9, -1, 0, Events.REPEAT_NONE));
        all.add(event(2026, Calendar.DECEMBER, 9, 8 * 60, 0, Events.REPEAT_NONE));
        all.add(event(2026, Calendar.DECEMBER, 10, 8 * 60, 0, Events.REPEAT_NONE));
        List<Events.Event> on = Events.on(all, 2026, Calendar.DECEMBER, 9);
        assertEquals(3, on.size());
        assertEquals(-1, on.get(0).minute);
        assertEquals(8 * 60, on.get(1).minute);
        assertEquals(15 * 60, on.get(2).minute);
    }

    @Test
    public void saveFormatRoundTrip() {
        Events.Event e = event(2026, Calendar.DECEMBER, 9, 570, 1440, Events.REPEAT_HEBREW_YEAR);
        e.title = "יום\tהולדת\nשל אבא";
        List<Events.Event> list = new ArrayList<>();
        list.add(e);
        List<Events.Event> back = Events.decode(Events.encode(list));
        assertEquals(1, back.size());
        Events.Event b = back.get(0);
        assertEquals("יום הולדת של אבא", b.title);
        assertEquals(570, b.minute);
        assertEquals(1440, b.remind);
        assertEquals(Events.REPEAT_HEBREW_YEAR, b.repeat);
        assertEquals(9, b.day);
        assertTrue(Events.decode("pas\tbon").isEmpty());
        assertEquals("09:30", Events.time(570));
    }

    @Test
    public void timeTypedWithKeys() {
        assertEquals(9 * 60 + 30, EventEditActivity.parseTime("0930"));
        assertEquals(-1, EventEditActivity.parseTime("2575"));
        assertEquals(-1, EventEditActivity.parseTime("09"));
        assertEquals("09:__", EventEditActivity.formatPartial("09"));
    }

    // ---------------------------------------------------------- menu

    @Test
    public void arrowsMoveAnAppInTheGrid() {
        assertEquals(-1, Launcher.moveStep(KeyEvent.KEYCODE_DPAD_LEFT, 4, false));
        assertEquals(1, Launcher.moveStep(KeyEvent.KEYCODE_DPAD_LEFT, 4, true));   // hébreu : de droite à gauche
        assertEquals(-4, Launcher.moveStep(KeyEvent.KEYCODE_DPAD_UP, 4, false));
        assertEquals(3, Launcher.moveStep(KeyEvent.KEYCODE_DPAD_DOWN, 3, true));
        assertEquals(0, Launcher.moveStep(KeyEvent.KEYCODE_DPAD_CENTER, 4, false));
    }

    @Test
    public void backgroundsKnownColors() {
        assertTrue(Backgrounds.isColor("green"));
        assertFalse(Backgrounds.isColor(Backgrounds.PHOTO));
        assertEquals(Backgrounds.gradient("blue")[0], Backgrounds.gradient("n'existe pas")[0]);
        assertEquals(2, Backgrounds.gradient("black").length);
    }

    @Test
    public void avatarColorIsStable() {
        assertEquals(Ui.avatarColor("חנה"), Ui.avatarColor("חנה"));
        boolean known = false;
        for (int c : Ui.AVATAR_COLORS) known |= c == Ui.avatarColor("David");
        assertTrue(known);
        Ui.avatarColor(null);
    }

    // ---------------------------------------------------------- contacts / calendrier intégrés

    @Test
    public void googleContactsReplacedByOurContacts() {
        boolean found = false;
        for (String[] r : Policy.REPLACEMENTS) {
            if (r[0].equals("com.google.android.contacts")) found = r[1].equals("@self");
        }
        assertTrue(found);
    }

    @Test
    public void sameNumberWrittenDifferently() {
        List<String> list = new ArrayList<>();
        list.add("050-123 4567");
        assertTrue(ContactsStore.containsNumber(list, "0501234567"));
        assertFalse(ContactsStore.containsNumber(list, "0501234568"));
    }

    @Test
    public void catalogNoLongerInstallsSecondCalendarOrContacts() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/catalog.json")), StandardCharsets.UTF_8);
        Map<String, Catalog.Entry> by = new HashMap<>();
        for (Catalog.Entry e : Catalog.parse(json)) by.put(e.pkg, e);
        assertNotNull(by.get("org.fossify.calendar"));
        assertFalse(by.get("org.fossify.calendar").byDefault);
        assertFalse(by.get("org.fossify.contacts").byDefault);
    }

    // ---------------------------------------------------------- Claude

    @Test
    public void claudePageOpensOnlyClaude() {
        for (String d : ClaudeActivity.SITES) assertTrue(d, FilterVpnService.matches(d, Policy.KOSHER_DOMAINS));
        // Sans eux, la connexion répond « couldn't verify your browser ».
        for (String d : new String[]{"hcaptcha.com", "newassets.hcaptcha.com", "challenges.cloudflare.com"}) {
            assertTrue(d, FilterVpnService.matches(d, Policy.KOSHER_DOMAINS));
            assertFalse(d, ClaudeActivity.allowedPage("https://" + d + "/"));
        }
        assertTrue(ClaudeActivity.allowedPage(ClaudeActivity.HOME));
        assertTrue(ClaudeActivity.allowedPage("https://claude.ai/magic-link#abc:def"));
        String[] no = {null, "", "http://claude.ai/", "https://claude.ai.evil.com/", "https://evil.com/claude.ai",
                "https://claude.ai@evil.com/", "https://notclaude.ai/", "javascript:alert(1)", "file:///sdcard/x",
                "intent://claude.ai/#Intent;end", "https://www.google.com/"};
        for (String u : no) assertFalse(String.valueOf(u), ClaudeActivity.allowedPage(u));
    }

    @Test
    public void claudeLinkNeedsARecentOpening() {
        long now = 1_000_000_000L, w = Policy.CLAUDE_LINK_MS;
        assertTrue(Policy.recent(now - 60_000, now, w));
        assertFalse("jamais ouvert", Policy.recent(0, now, w));
        assertFalse("trop vieux", Policy.recent(now - w, now, w));
        assertFalse("horloge reculée", Policy.recent(now + 60_000, now, w));
    }

    @Test
    public void onlyClaudeGetsTheMicrophone() {
        assertTrue(ClaudeActivity.micSite("https://claude.ai/", "claude.ai"));
        String[] no = {null, "https://hcaptcha.com/", "https://evil.claude.ai/", "http://claude.ai/",
                "https://claude.ai.evil.com/", "https://claude.com/"};
        for (String u : no) assertFalse(String.valueOf(u), ClaudeActivity.micSite(u, "claude.ai"));
    }

    @Test
    public void playStoreOpensOnlyForAFewMinutes() {
        long now = 1_000_000_000L;
        assertTrue(Policy.playOpen(now + 60_000, now));
        assertFalse("jamais ouvert", Policy.playOpen(0, now));
        assertFalse("fini", Policy.playOpen(now, now));
        assertFalse("horloge reculée", Policy.playOpen(now + Policy.PLAY_MS + 1, now));
        assertTrue(Policy.isForbidden(Policy.PLAY));
        for (String d : Policy.PLAY_DOMAINS) assertFalse(d, FilterVpnService.matches(d, Policy.KOSHER_DOMAINS));
    }

    @Test
    public void chatGptPageOpensOnlyChatGpt() {
        for (String d : ChatGptActivity.SITES) assertTrue(d, FilterVpnService.matches(d, Policy.KOSHER_DOMAINS));
        assertTrue(ClaudeActivity.allowedPage(ChatGptActivity.HOME, ChatGptActivity.SITES));
        assertTrue(ClaudeActivity.allowedPage("https://auth.openai.com/log-in", ChatGptActivity.SITES));
        String[] no = {"https://openai.com/", "https://claude.ai/", "https://accounts.google.com/",
                "https://chatgpt.com.evil.com/", "http://chatgpt.com/", "https://sora.com/"};
        for (String u : no) assertFalse(u, ClaudeActivity.allowedPage(u, ChatGptActivity.SITES));
        assertFalse(ClaudeActivity.allowedPage(ChatGptActivity.HOME));
        assertTrue(ClaudeActivity.micSite("https://chatgpt.com/", "chatgpt.com"));
        assertFalse(ClaudeActivity.micSite("https://chatgpt.com/", "claude.ai"));
        assertFalse(ClaudeActivity.micSite("https://auth.openai.com/", "chatgpt.com"));
    }

    // ---------------------------------------------------------- Clalit, Leumi, max

    @Test
    public void clalitLeumiMaxCanConnect() {
        String[] ok = {"www.clalit.co.il", "e-services.clalit.co.il",
                "www.leumi.co.il", "hb2.bankleumi.co.il", "online.max.co.il", "www.leumi-card.co.il"};
        for (String d : ok) assertTrue(d, FilterVpnService.matches(d, Policy.KOSHER_DOMAINS));
        assertFalse(FilterVpnService.matches("example.org", Policy.KOSHER_DOMAINS));
        assertFalse(FilterVpnService.matches("clalit.co.il.evil.com", Policy.KOSHER_DOMAINS));
    }

    @Test
    public void clalitLeumiMaxKnownAndAllowed() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/catalog.json")), StandardCharsets.UTF_8);
        Map<String, Catalog.Entry> by = new HashMap<>();
        for (Catalog.Entry e : Catalog.parse(json)) by.put(e.pkg, e);
        for (String p : new String[]{"clalit.android", "com.leumi.leumiwallet", "com.ideomobile.leumicard"}) {
            assertNotNull(p, by.get(p));
            assertFalse(p, by.get(p).byDefault);
            assertFalse(p, Policy.isForbidden(p));
        }
    }

    @Test
    public void drawnWallpapersKnown() {
        assertEquals(7, WallpaperArt.KEYS.length);
        assertTrue(WallpaperArt.isArt("art_jerusalem"));
        assertFalse(WallpaperArt.isArt("blue"));
        assertFalse(Backgrounds.isColor("art_sea"));
    }

    @Test
    public void psalmJumpFollowsTypedDigits() {
        assertEquals(1, Sefaria.typedPsalm("", 1));
        assertEquals(119, Sefaria.typedPsalm("11", 9));
        assertEquals(150, Sefaria.typedPsalm("15", 0));
        assertEquals(1, Sefaria.typedPsalm("15", 1));      // 151 n'existe pas : on recommence
        assertEquals(0, Sefaria.typedPsalm("", 0));
    }

    @Test
    public void hebrewNumbersInSentences() {
        assertEquals("ה׳", Sefaria.punctuated("ה"));
        assertEquals("י״ד", Sefaria.punctuated("יד"));
        assertEquals("קי״ט", Sefaria.punctuated("קיט"));
    }

    @Test
    public void catalogNamesFollowPhoneLanguage() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/catalog.json")), StandardCharsets.UTF_8);
        List<Catalog.Entry> he = Catalog.parse(json, "iw"), fr = Catalog.parse(json, "fr");
        assertEquals(fr.size(), he.size());
        for (int i = 0; i < he.size(); i++) {
            assertEquals(fr.get(i).pkg, he.get(i).pkg);
            assertEquals(fr.get(i).url, he.get(i).url);
            assertTrue(he.get(i).category, he.get(i).category.matches("[א-ת]+"));
        }
    }

    @Test
    public void bothThemesStayReadable() {
        for (Ui.Palette p : new Ui.Palette[]{Ui.NIGHT, Ui.DAY}) {
            for (int back : new int[]{p.bgTop, p.bg, p.card, p.cardOn}) {
                assertTrue(contrast(p.text, back) >= 7);
                assertTrue(contrast(p.sub, back) >= 4.5);
                assertTrue(contrast(p.gold, back) >= 4.5);
            }
            assertTrue(contrast(p.onGold, p.gold) >= 4.5);
        }
    }

    /** Contraste entre deux couleurs (règle WCAG : 4,5 au moins pour bien lire). */
    private static double contrast(int a, int b) {
        double x = light(a), y = light(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double light(int c) {
        double[] weights = {0.2126, 0.7152, 0.0722};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double v = ((c >> (16 - 8 * i)) & 0xFF) / 255.0;
            sum += weights[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    // ---------------------------------------------------------- écrire avec les touches

    @Test
    public void multiTapLettersFollowQinKeys() {
        assertEquals("דהו", MultiTap.letters(MultiTap.HEBREW, 2));
        assertEquals("אבג", MultiTap.letters(MultiTap.HEBREW, 3));
        assertEquals("סעפף", MultiTap.letters(MultiTap.HEBREW, 9));
        assertEquals("pqrs", MultiTap.letters(MultiTap.LATIN, 7));
        assertEquals(" ", MultiTap.letters(MultiTap.LATIN, 0));
        assertEquals(null, MultiTap.letters(MultiTap.DIGITS, 5));
        assertEquals("123", MultiTap.modeName(MultiTap.DIGITS));
        // chaque lettre hébraïque des touches correspond à la recherche T9
        for (int d = 2; d <= 9; d++) {
            for (char ch : MultiTap.letters(MultiTap.HEBREW, d).toCharArray()) {
                assertEquals((char) ('0' + d), T9.key(ch));
            }
        }
    }

    @Test
    public void contactSearchByLetters() {
        assertEquals(3, ContactsActivity.letterScore("דוד כהן", "דו"));
        assertEquals(2, ContactsActivity.letterScore("דוד כהן", "כה"));
        assertEquals(3, ContactsActivity.letterScore("אברהם", "אברהמ"));    // ם = מ
        assertEquals(0, ContactsActivity.letterScore("David", "x"));
        assertEquals(3, ContactsActivity.letterScore("David", "DA"));
    }

    @Test
    public void herWallpapersAreBuiltIn() {
        java.io.File dir = new java.io.File("src/main/assets/wallpapers");
        String[] files = dir.list();
        assertNotNull(files);
        assertEquals(14, files.length);
        assertTrue(Backgrounds.isPicture(Backgrounds.ASSET + "wallpapers/fond01.jpg"));
        assertTrue(Backgrounds.isPicture("art_sea"));
        assertFalse(Backgrounds.isPicture("blue"));
        assertTrue(Backgrounds.isPicture(Backgrounds.FILE + "w1.jpg"));
        assertTrue(Backgrounds.isUserWallpaper(Backgrounds.FILE + "w1.jpg"));
        assertFalse(Backgrounds.isUserWallpaper(Backgrounds.ASSET + "wallpapers/fond01.jpg"));
    }

    @Test
    public void secretCodesInThePhoneApp() {
        assertEquals(Policy.SECRET_ADVANCED, Policy.secretKind("*#3420#"));
        assertEquals(Policy.SECRET_TOUCH, Policy.secretKind("*#3420*#"));
        assertEquals(Policy.SECRET_NONE, Policy.secretKind("*#06#"));          // code Android normal (IMEI)
        assertEquals(Policy.SECRET_NONE, Policy.secretKind("0501234567"));
        assertEquals(Policy.SECRET_NONE, Policy.secretKind("#3420#"));
        assertEquals("3420", Policy.secretDigits("*#3420*#"));
    }

    @Test
    public void simSignalStaysVisibleWifiHidden() {
        assertFalse(Policy.HIDDEN_ICONS.contains("mobile"));
        assertTrue(Policy.HIDDEN_ICONS.contains("wifi"));
    }

    @Test
    public void textSourceIsWrittenBelow() {
        assertTrue(Sefaria.sourceLine("Torat Emet 357").contains("תורת אמת"));
        assertTrue(Sefaria.sourceLine("Miqra according to the Masorah").contains("מקרא על פי המסורה"));
        assertTrue(Sefaria.sourceLine("").contains("Sefaria"));
    }

    @Test
    public void hebrewDateOnHome() {
        assertFalse(Launcher.hebrewDateToday().isEmpty());
    }

    @Test
    public void callLogNumberKey() {
        assertEquals("501234567", CallHistory.key("+972-50-123-4567"));
        assertEquals("501234567", CallHistory.key("0501234567"));
        assertEquals("1234", CallHistory.key("1234"));
        assertEquals("", CallHistory.key(null));
    }

    @Test
    public void lastCallSinceToday() {
        long noon = CallHistory.dayStart(System.currentTimeMillis()) + 12 * 3600_000L;
        assertEquals(CallHistory.AGO_NOW, CallHistory.agoParts(noon - 20_000, noon)[0]);
        assertArrayEquals(new int[]{CallHistory.AGO_MINUTES, 25}, CallHistory.agoParts(noon - 25 * 60_000L, noon));
        assertArrayEquals(new int[]{CallHistory.AGO_HOURS, 3}, CallHistory.agoParts(noon - 3 * 3600_000L - 60_000, noon));
        assertEquals(CallHistory.AGO_OTHER_DAY, CallHistory.agoParts(noon - 13 * 3600_000L, noon)[0]);
    }

    @Test
    public void recordingFilesAndTheirCall() {
        String n = CallRecorder.fileName(1733750000000L, "+972501234567");
        assertEquals("rec_1733750000000_501234567.m4a", n);
        assertEquals(1733750000000L, CallRecorder.startOf(n));
        assertEquals("501234567", CallRecorder.keyOf(n));
        assertEquals(-1, CallRecorder.startOf("notes.txt"));
        long[] calls = {500_000, 300_000, 100_000};      // du plus récent au plus ancien
        assertEquals(1, CallRecorder.callFor(400_000, calls));
        assertEquals(0, CallRecorder.callFor(900_000, calls));
        assertEquals(0, CallRecorder.callFor(498_000, calls));            // 3 s de marge
        assertEquals(-1, CallRecorder.callFor(50_000, calls));
    }

    @Test
    public void sideKeyIsNotAnOrdinaryKey() {
        assertTrue(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_CAMERA));
        assertTrue(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_F12));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_5));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_POUND));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_DPAD_CENTER));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_CALL));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_BACK));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_VOLUME_UP));
        assertFalse(CallKeysService.isSideKey(android.view.KeyEvent.KEYCODE_MENU));
    }

    @Test
    public void calendarShowsOnlyNeededWeeks() {
        assertEquals(5, HebrewCalendarActivity.weeksShown(2, 31));   // décembre 2026 : commence un mardi
        assertEquals(4, HebrewCalendarActivity.weeksShown(0, 28));   // février qui commence un dimanche
        assertEquals(6, HebrewCalendarActivity.weeksShown(6, 31));
    }

    @Test
    public void contactLetterHeaders() {
        assertEquals("ד", ContactsActivity.letterOf("דוד"));
        assertEquals("A", ContactsActivity.letterOf("avi"));
        assertEquals("#", ContactsActivity.letterOf("050"));
        assertEquals("#", ContactsActivity.letterOf(""));
    }

    @Test
    public void miRemoteIsNotScanned() {
        assertTrue(ContentGuardService.trusted("com.duokan.phone.remotecontroller"));
        assertTrue(ContentGuardService.trusted("com.xiaomi.mitv.phone.remotecontroller"));
        assertFalse(ContentGuardService.trusted("com.whatsapp"));
    }

    @Test
    public void psalmReferences() {
        assertArrayEquals(new int[]{23, 23}, Sefaria.psalmRange("Psalms 23"));
        assertArrayEquals(new int[]{1, 9}, Sefaria.psalmRange("Psalms 1-9"));
        assertNull(Sefaria.psalmRange("Siddur Edot HaMizrach, Havdalah"));
        assertNull(Sefaria.psalmRange("Psalms 151"));
        // même nom de fichier que tools/fetch_texts.py : sha1("Psalms 23")[:16]
        assertEquals("71b91a640b4678b6", Sefaria.fileKey("Psalms 23"));
    }

    @Test
    public void ordinaryMailTextIsNotBlocked() throws Exception {
        java.util.Set<String> words = new java.util.HashSet<>();
        for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("src/main/assets/content_block.txt"))) {
            if (!l.trim().isEmpty() && !l.startsWith("#")) words.add(l.trim().toLowerCase(java.util.Locale.ROOT));
        }
        String[] mails = {
                "Hi, I am at the office. 13. Please confirm the trio meeting, del 5 mars.",
                "Bonjour, c'est pire, tant pis ! Le con... Cordialement, Anita. Lund, Sweden. Franc",
                "We use your data according to our privacy policy, including sexual orientation fields.",
                "Thank you for your order. Your escort service... unsubscribe | manage preferences",
                "שלום, מצורף מתחת לחשבונית. תחת הכותרת: כוס קפה, תבנית ביצים, זריקה בקופת חולים. כלי זין. ביאת המשיח.",
        };
        for (String m : mails) {
            String t = m.toLowerCase(java.util.Locale.ROOT);
            for (String w : words) {
                assertFalse("« " + w + " » bloque un mail ordinaire", ContentGuardService.containsWord(t, w));
            }
        }
    }

    @Test
    public void textSizesGrowAndStayInBounds() {
        assertEquals(1f, Ui.textScale(0), 0f);
        assertTrue(Ui.textScale(1) > Ui.textScale(0));
        assertTrue(Ui.textScale(2) > Ui.textScale(1));
        assertEquals(Ui.textScale(0), Ui.textScale(-1), 0f);     // réglage abîmé : pas de plantage
        assertEquals(Ui.textScale(2), Ui.textScale(9), 0f);
    }

    @Test
    public void sideKeyPressesAreNeverLost() {
        assertTrue(TouchLockActivity.samePress(1600, false));    // raccourci du Qin puis touche tenue 2 s
        assertFalse(TouchLockActivity.samePress(1600, true));    // deux vraies pressions
        assertTrue(TouchLockActivity.samePress(100, true));
        assertFalse(TouchLockActivity.samePress(3500, false));
    }
}
