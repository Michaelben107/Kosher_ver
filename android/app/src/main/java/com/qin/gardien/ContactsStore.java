package com.qin.gardien;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lire, ajouter, modifier et supprimer les contacts du téléphone (le carnet d'Android). */
final class ContactsStore {

    static final class Contact {
        long id;
        String name = "";
        final List<String> numbers = new ArrayList<>();
        final List<Long> phoneDataIds = new ArrayList<>();

        String firstNumber() {
            return numbers.isEmpty() ? "" : numbers.get(0);
        }
    }

    /** Tous les contacts, triés par nom (ordre alphabétique de la langue du téléphone). */
    static List<Contact> all(Context c) {
        Map<Long, Contact> byId = new LinkedHashMap<>();
        ContentResolver r = c.getContentResolver();
        try (Cursor cur = r.query(ContactsContract.Contacts.CONTENT_URI,
                new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY},
                null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                Contact ct = new Contact();
                ct.id = cur.getLong(0);
                ct.name = cur.getString(1) == null ? "" : cur.getString(1);
                byId.put(ct.id, ct);
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission
        }
        try (Cursor cur = r.query(Phone.CONTENT_URI,
                new String[]{Phone.CONTACT_ID, Phone.NUMBER, Phone._ID}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                Contact ct = byId.get(cur.getLong(0));
                String n = cur.getString(1);
                if (ct == null || n == null) continue;
                if (!containsNumber(ct.numbers, n)) {
                    ct.numbers.add(n);
                    ct.phoneDataIds.add(cur.getLong(2));
                }
            }
        } catch (RuntimeException ignored) {
        }
        List<Contact> out = new ArrayList<>(byId.values());
        Collator col = Collator.getInstance(Locale.getDefault());
        out.sort((a, b) -> col.compare(a.name, b.name));
        return out;
    }

    static boolean containsNumber(List<String> list, String n) {
        String d = digits(n);
        for (String s : list) if (digits(s).equals(d)) return true;
        return false;
    }

    static String digits(String n) {
        return n == null ? "" : n.replaceAll("[^0-9+*#]", "");
    }

    static Contact get(Context c, long id) {
        for (Contact ct : all(c)) if (ct.id == id) return ct;
        return null;
    }

    /** Un contact ouvert depuis une autre appli (lien content://…/lookup/…) → son numéro. */
    static long idFromUri(Context c, Uri uri) {
        if (uri == null) return 0;
        try {
            Uri contact = ContactsContract.Contacts.lookupContact(c.getContentResolver(), uri);
            if (contact != null) return ContentUris.parseId(contact);
        } catch (RuntimeException ignored) {
        }
        try {
            return ContentUris.parseId(uri);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Nouveau contact (sur le téléphone, sans compte). Renvoie son numéro, ou 0. */
    static long insert(Context c, String name, List<String> numbers) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null)
                .withValue(RawContacts.ACCOUNT_NAME, null)
                .build());
        ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name)
                .build());
        for (String n : numbers) {
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                    .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER, n)
                    .withValue(Phone.TYPE, Phone.TYPE_MOBILE)
                    .build());
        }
        try {
            android.content.ContentProviderResult[] res =
                    c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            long raw = ContentUris.parseId(res[0].uri);
            try (Cursor cur = c.getContentResolver().query(RawContacts.CONTENT_URI,
                    new String[]{RawContacts.CONTACT_ID}, RawContacts._ID + "=?",
                    new String[]{String.valueOf(raw)}, null)) {
                if (cur != null && cur.moveToFirst()) return cur.getLong(0);
            }
            return 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Le « vrai » enregistrement à modifier (pas celui de WhatsApp, Telegram…). */
    private static long editableRawContact(Context c, long contactId) {
        long fallback = 0;
        try (Cursor cur = c.getContentResolver().query(RawContacts.CONTENT_URI,
                new String[]{RawContacts._ID, RawContacts.ACCOUNT_TYPE},
                RawContacts.CONTACT_ID + "=? AND " + RawContacts.DELETED + "=0",
                new String[]{String.valueOf(contactId)}, null)) {
            while (cur != null && cur.moveToNext()) {
                String type = cur.getString(1);
                if (type == null || type.startsWith("com.google") || type.contains("local")
                        || type.contains("phone") || type.contains("sim")) {
                    return cur.getLong(0);
                }
                if (fallback == 0 && !type.contains("whatsapp") && !type.contains("telegram")) fallback = cur.getLong(0);
            }
        } catch (RuntimeException ignored) {
        }
        return fallback;
    }

    static boolean update(Context c, Contact old, String name, List<String> numbers) {
        long raw = editableRawContact(c, old.id);
        if (raw == 0) return false;
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection(Data.RAW_CONTACT_ID + "=? AND " + Data.MIMETYPE + "=?",
                        new String[]{String.valueOf(raw), StructuredName.CONTENT_ITEM_TYPE})
                .build());
        ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValue(Data.RAW_CONTACT_ID, raw)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name)
                .build());
        for (Long dataId : old.phoneDataIds) {
            ops.add(ContentProviderOperation.newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, dataId)).build());
        }
        for (String n : numbers) {
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValue(Data.RAW_CONTACT_ID, raw)
                    .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER, n)
                    .withValue(Phone.TYPE, Phone.TYPE_MOBILE)
                    .build());
        }
        try {
            c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean delete(Context c, long contactId) {
        try {
            return c.getContentResolver().delete(
                    ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId), null, null) > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private ContactsStore() {}
}
