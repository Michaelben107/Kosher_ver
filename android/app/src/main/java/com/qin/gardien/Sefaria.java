package com.qin.gardien;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Textes du Siddour (Edot HaMizrah) et des Tehillim, pris sur Sefaria (site autorisé par le filtre),
 * puis gardés sur le téléphone : la 2e fois, ça s'ouvre sans Internet.
 */
final class Sefaria {

    static final String SIDDUR = "Siddur Edot HaMizrach";
    private static final String API = "https://www.sefaria.org/api/";

    /** Un chapitre du Siddour : titre hébreu, référence Sefaria, sous-chapitres (vide = texte). */
    static final class Node {
        final String he;
        final String ref;
        final List<Node> children = new ArrayList<>();
        Node(String he, String ref) { this.he = he; this.ref = ref; }
        boolean leaf() { return children.isEmpty(); }
    }

    static Node siddurIndex(Context c) throws Exception {
        JSONObject idx = new JSONObject(get(c, API + "v2/index/" + enc(SIDDUR.replace(' ', '_'))));
        JSONObject schema = idx.getJSONObject("schema");
        Node root = new Node("סידור", SIDDUR);
        addChildren(root, schema, SIDDUR);
        return root;
    }

    private static void addChildren(Node parent, JSONObject node, String refPrefix) throws Exception {
        JSONArray nodes = node.optJSONArray("nodes");
        if (nodes == null) return;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.getJSONObject(i);
            String en = n.optString("title", n.optString("key", ""));
            String he = n.optString("heTitle", en);
            boolean isDefault = n.optBoolean("default", false) || en.isEmpty();
            String ref = isDefault ? refPrefix : refPrefix + ", " + en;
            Node child = new Node(he.isEmpty() ? en : he, ref);
            addChildren(child, n, ref);
            parent.children.add(child);
        }
    }

    /** Le texte hébreu d'une référence (« Psalms 23 », « Siddur Edot HaMizrach, Havdalah, Havdala »). */
    static List<String> hebrewText(Context c, String ref) throws Exception {
        // Siddour : d'abord le texte de « תורת אמת » (bibliothèque de textes de la tradition) ;
        // s'il manque pour un passage, le texte par défaut de Sefaria. La source est écrite en bas.
        if (ref.startsWith(SIDDUR)) {
            try {
                JSONObject o = new JSONObject(get(c, API + "texts/" + enc(ref) + "/he/"
                        + enc(SIDDUR_VERSION.replace(' ', '_')) + "?commentary=0&context=0&pad=0"));
                List<String> out = new ArrayList<>();
                flatten(o.opt("he"), out);
                if (!out.isEmpty()) {
                    out.add(sourceLine(o.optString("heVersionTitle", SIDDUR_VERSION)));
                    return out;
                }
            } catch (Exception ignored) {
                // passe au texte par défaut
            }
        }
        JSONObject o = new JSONObject(get(c, API + "texts/" + enc(ref) + "?commentary=0&context=0&pad=0"));
        List<String> out = new ArrayList<>();
        flatten(o.opt("he"), out);
        if (!out.isEmpty()) out.add(sourceLine(o.optString("heVersionTitle", "")));
        return out;
    }

    static final String SIDDUR_VERSION = "Torat Emet 357";

    /** Dernière ligne de chaque texte : d'où vient le texte (pur, testable). */
    static String sourceLine(String versionTitle) {
        String v = versionTitle == null ? "" : versionTitle.trim();
        String he;
        if (v.startsWith("Torat Emet")) he = "תורת אמת";
        else if (v.startsWith("Miqra according to the Masorah")) he = "מקרא על פי המסורה";
        else if (v.isEmpty()) he = "ספריא";
        else he = v;
        return "— מקור הנוסח: " + he + " (" + (v.isEmpty() ? "Sefaria" : v) + ")";
    }

    /** Aplati les tableaux imbriqués de Sefaria en une liste de paragraphes (pur, testable). */
    static void flatten(Object he, List<String> out) {
        if (he instanceof JSONArray) {
            JSONArray a = (JSONArray) he;
            for (int i = 0; i < a.length(); i++) flatten(a.opt(i), out);
        } else if (he instanceof String) {
            String s = ((String) he).trim();
            if (!s.isEmpty()) out.add(s);
        }
    }

    // --------------------------------------------------------------- réseau + cache

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (IOException e) {
            return s;
        }
    }

    static String get(Context c, String url) throws IOException {
        File dir = new File(c.getFilesDir(), "sefaria");
        if (!dir.exists()) dir.mkdirs();
        File cache = new File(dir, Integer.toHexString(url.hashCode()) + ".json");
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("Accept", "application/json");
            try (InputStream in = conn.getInputStream()) {
                String body = new String(readAll(in), StandardCharsets.UTF_8);
                if (conn.getResponseCode() == 200 && body.startsWith("{")) {
                    try (FileOutputStream f = new FileOutputStream(cache)) {
                        f.write(body.getBytes(StandardCharsets.UTF_8));
                    }
                    return body;
                }
            } finally {
                conn.disconnect();
            }
        } catch (IOException e) {
            if (!cache.exists()) throw e;
        }
        if (cache.exists()) {
            try (FileInputStream in = new FileInputStream(cache)) {
                return new String(readAll(in), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("pas de réponse");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }

    // --------------------------------------------------------------- Tehillim

    /** Partage du livre de Tehillim selon le jour du mois hébraïque : {premier, dernier} (pur, testable). */
    static final int[][] MONTHLY = {
            {1, 9}, {10, 17}, {18, 22}, {23, 28}, {29, 34}, {35, 38}, {39, 43}, {44, 48}, {49, 54}, {55, 59},
            {60, 65}, {66, 68}, {69, 71}, {72, 76}, {77, 78}, {79, 82}, {83, 87}, {88, 89}, {90, 96}, {97, 103},
            {104, 105}, {106, 107}, {108, 112}, {113, 118}, {119, 119}, {119, 119}, {120, 134}, {135, 139},
            {140, 144}, {145, 150},
    };

    /** Chapitres du jour ; le 29 d'un mois de 29 jours, on termine le livre (pur, testable). */
    static int[] tehillimForDay(int day, int daysInMonth) {
        int d = Math.max(1, Math.min(30, day));
        int[] r = MONTHLY[d - 1].clone();
        if (d == 29 && daysInMonth == 29) r[1] = 150;
        return r;
    }

    /** 1 → א, 15 → טו, 16 → טז, 119 → קיט (pur, testable). */
    static String hebrewNumber(int n) {
        StringBuilder sb = new StringBuilder();
        int rest = n;
        while (rest >= 400) { sb.append("ת"); rest -= 400; }
        String[] hundreds = {"", "ק", "ר", "ש"};
        sb.append(hundreds[rest / 100]);
        rest %= 100;
        if (rest == 15) return sb.append("טו").toString();
        if (rest == 16) return sb.append("טז").toString();
        String[] tens = {"", "י", "כ", "ל", "מ", "נ", "ס", "ע", "פ", "צ"};
        String[] units = {"", "א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט"};
        return sb.append(tens[rest / 10]).append(units[rest % 10]).toString();
    }

    private Sefaria() {}
}
