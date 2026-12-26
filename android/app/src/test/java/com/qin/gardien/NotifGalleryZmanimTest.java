package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kosherjava.zmanim.ComplexZmanimCalendar;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

public class NotifGalleryZmanimTest {

    /** Une notification sans groupe finit dans le paquet d'Android, dont l'appui bloque le tactile. */
    @Test
    public void everyNotificationHasItsOwnGroup() throws Exception {
        File dir = new File("src/main/java/com/qin/gardien");
        File[] files = dir.listFiles((d, n) -> n.endsWith(".java"));
        assertTrue(dir.getAbsolutePath(), files != null && files.length > 0);
        int found = 0;
        for (File f : files) {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            int at = -1;
            while ((at = s.indexOf("new Notification.Builder(", at + 1)) >= 0) {
                found++;
                String builder = s.substring(at, s.indexOf(';', at));
                assertTrue(f.getName(), builder.contains(".setGroup(NotifHider.group(")
                        || builder.contains(".setGroup(group("));
            }
        }
        assertTrue(found >= 4);
        assertNotEquals(NotifHider.group("rappel", 1), NotifHider.group("rappel", 2));
        assertNotEquals(NotifHider.group("rappel", 1), NotifHider.group("discret", 1));
    }

    /** Jérusalem, 26.12.2026 : mêmes heures que les louhot publiés (הנץ 6:37, שקיעה 16:42, צאת 17:22). */
    @Test
    public void jerusalemMatchesPublishedLuach() {
        TimeZone tz = TimeZone.getTimeZone("Asia/Jerusalem");
        Calendar day = Calendar.getInstance(tz);
        day.set(2026, Calendar.DECEMBER, 26, 12, 0, 0);
        ComplexZmanimCalendar z = LuachActivity.zmanim(LuachActivity.CITIES[0], day);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("H:mm", java.util.Locale.ROOT);
        f.setTimeZone(tz);
        assertEquals("6:37", f.format(z.getSunrise()));
        assertEquals("16:42", f.format(z.getSunset()));
        assertEquals("17:22", f.format(LuachActivity.tzeit(z.getSunset())));
    }

    @Test
    public void tzeitIsFortyMinutesAfterSunsetInEveryCityAllYear() {
        assertNull(LuachActivity.tzeit(null));
        TimeZone tz = TimeZone.getTimeZone("Asia/Jerusalem");
        for (Object[] city : LuachActivity.CITIES) {
            Calendar day = Calendar.getInstance(tz);
            day.set(2027, Calendar.JANUARY, 1, 12, 0, 0);
            for (int i = 0; i < 365; i++) {
                ComplexZmanimCalendar z = LuachActivity.zmanim(city, day);
                Date tzeit = LuachActivity.tzeit(z.getSunset());
                assertEquals(40 * 60_000L, tzeit.getTime() - z.getSunset().getTime());
                Date motzei = LuachActivity.later(tzeit, z.getTzaisGeonim8Point5Degrees());
                assertFalse(motzei.before(tzeit));
                assertTrue(motzei.before(z.getTzais72()));
                day.add(Calendar.DAY_OF_MONTH, 1);
            }
        }
    }
}
