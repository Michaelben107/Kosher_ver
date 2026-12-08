package com.qin.gardien;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Notification;

import org.junit.Test;

/** Apparence cachère : texte du badge / écran verrouillé, et tri des notifications du menu. */
public class KosherLookTest {

    @Test
    public void emptyTextFallsBackToDefault() {
        assertEquals(Policy.DEFAULT_KOSHER_TEXT, Policy.cleanKosherText(null));
        assertEquals(Policy.DEFAULT_KOSHER_TEXT, Policy.cleanKosherText(""));
        assertEquals(Policy.DEFAULT_KOSHER_TEXT, Policy.cleanKosherText("   "));
    }

    @Test
    public void customTextIsTrimmed() {
        assertEquals("מאושר", Policy.cleanKosherText("  מאושר  "));
        assertEquals("Téléphone cachère", Policy.cleanKosherText("Téléphone cachère"));
    }

    @Test
    public void defaultTextIsEmpty() {
        assertEquals("", Policy.DEFAULT_KOSHER_TEXT);
        assertEquals("", Policy.cleanKosherText(null));
    }

    @Test
    public void normalNotificationIsListed() {
        assertTrue(NotificationsActivity.listable(0, "com.whatsapp"));
        assertTrue(NotificationsActivity.listable(Notification.FLAG_AUTO_CANCEL, "com.whatsapp"));
    }

    @Test
    public void ongoingAndGroupSummaryAreHidden() {
        assertFalse(NotificationsActivity.listable(Notification.FLAG_ONGOING_EVENT, "com.whatsapp"));
        assertFalse(NotificationsActivity.listable(Notification.FLAG_GROUP_SUMMARY, "com.whatsapp"));
        assertFalse(NotificationsActivity.listable(
                Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY, "com.whatsapp"));
    }

    @Test
    public void notificationWithoutPackageIsHidden() {
        assertFalse(NotificationsActivity.listable(0, null));
    }
}
