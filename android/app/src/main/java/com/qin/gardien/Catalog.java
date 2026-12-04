package com.qin.gardien;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Le catalogue d'applis proposées pendant la configuration.
 *
 * Par défaut il est lu dans assets/catalog.json (livré avec l'appli). Pour les
 * tests, on peut passer une URL de catalogue (builds de test uniquement).
 *
 * Chaque entrée : paquet, nom, catégorie, cochée par défaut, et l'URL du fichier
 * APK officiel. Une entrée sans URL est affichée mais non installable (« source
 * à configurer ») — on n'héberge jamais soi-même les applis des autres.
 */
final class Catalog {

    static final class Entry {
        final String pkg;
        final String label;
        final String category;
        final boolean byDefault;
        final String url;

        Entry(String pkg, String label, String category, boolean byDefault, String url) {
            this.pkg = pkg;
            this.label = label;
            this.category = category;
            this.byDefault = byDefault;
            this.url = url == null ? "" : url;
        }

        boolean installable() {
            return !url.isEmpty();
        }
    }

    private Catalog() {}

    static List<Entry> load(Context c, String overrideUrl) throws IOException {
        String json;
        if (overrideUrl != null && !overrideUrl.isEmpty()) {
            json = new String(download(overrideUrl), StandardCharsets.UTF_8);
        } else {
            json = readAsset(c, "catalog.json");
        }
        return parse(json);
    }

    static List<Entry> parse(String json) throws IOException {
        try {
            List<Entry> out = new ArrayList<>();
            JSONArray arr = new JSONObject(json).getJSONArray("apps");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Entry(
                        o.getString("package"),
                        o.optString("label", o.getString("package")),
                        o.optString("category", ""),
                        o.optBoolean("default", false),
                        o.optString("url", "")));
            }
            return out;
        } catch (Exception e) {
            throw new IOException("catalogue illisible : " + e.getMessage(), e);
        }
    }

    private static String readAsset(Context c, String name) throws IOException {
        try (InputStream in = c.getAssets().open(name)) {
            return new String(readAll(in), StandardCharsets.UTF_8);
        }
    }

    static byte[] download(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code + " pour " + url);
            try (InputStream in = conn.getInputStream()) {
                return readAll(in);
            }
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
