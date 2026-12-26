package com.qin.gardien;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Textes du Siddour (Edot HaMizrah, nossah « תורת אמת ») et des Tehillim (« מקרא על פי המסורה »),
 * intégrés dans l'appli (dossier assets/sefer, préparé une fois depuis Sefaria par
 * tools/fetch_texts.py) : tout s'ouvre sans Internet.
 */
final class Sefaria {

    static final String SIDDUR = "Siddur Edot HaMizrach";
    static final String SIDDUR_VERSION = "Torat Emet 357";

    /** Un chapitre du Siddour : titre hébreu, référence Sefaria, sous-chapitres (vide = texte). */
    static final class Node {
        final String he;
        final String ref;
        final List<Node> children = new ArrayList<>();
        Node(String he, String ref) { this.he = he; this.ref = ref; }
        boolean leaf() { return children.isEmpty(); }
    }

    static Node siddurIndex(Context c) throws Exception {
        JSONObject idx = new JSONObject(asset(c, "sefer/siddur_index.json"));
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

    /** Le texte hébreu d'une référence (« Psalms 23 », « Psalms 1-9 », « Siddur Edot HaMizrach, … »). */
    static List<String> hebrewText(Context c, String ref) throws Exception {
        int[] range = psalmRange(ref);
        List<String> out = new ArrayList<>();
        if (range != null) {
            String version = "";
            for (int n = range[0]; n <= range[1]; n++) {
                JSONObject o = new JSONObject(asset(c, "sefer/psalms/" + n + ".json"));
                if (range[1] > range[0]) out.add("<b>פרק " + hebrewNumber(n) + "</b>");
                flatten(o.opt("p"), out);
                version = o.optString("v", version);
            }
            out.add(sourceLine(version));
            return out;
        }
        JSONObject o = new JSONObject(asset(c, "sefer/siddur/" + fileKey(ref) + ".json"));
        flatten(o.opt("p"), out);
        out.add(sourceLine(o.optString("v", "")));
        return out;
    }

    /** « Psalms 23 » → {23, 23} ; « Psalms 1-9 » → {1, 9} ; autre chose → null (pur, testable). */
    static int[] psalmRange(String ref) {
        if (ref == null || !ref.startsWith("Psalms ")) return null;
        try {
            String r = ref.substring(7).trim();
            int dash = r.indexOf('-');
            int a = Integer.parseInt(dash < 0 ? r : r.substring(0, dash).trim());
            int b = dash < 0 ? a : Integer.parseInt(r.substring(dash + 1).trim());
            if (a < 1 || b > 150 || b < a) return null;
            return new int[]{a, b};
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Nom du fichier d'un passage : 16 premiers caractères du SHA-1 de sa référence (pur). */
    static String fileKey(String ref) {
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(ref.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format(java.util.Locale.ROOT, "%02x", h[i] & 0xff));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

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

    /** Un fichier texte des assets (aucun accès à Internet). */
    static String asset(Context c, String path) throws IOException {
        try (InputStream in = c.getAssets().open(path)) {
            return new String(readAll(in), StandardCharsets.UTF_8);
        }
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

    /** Dans une phrase : א׳, י״ד (pur, testable). */
    static String punctuated(String letters) {
        int n = letters.length();
        return n < 2 ? letters + "׳" : letters.substring(0, n - 1) + "״" + letters.substring(n - 1);
    }

    /**
     * Chapitre visé quand on tape des chiffres : « 1 » puis « 1 » puis « 9 » → 119 ; si le nombre dépasse
     * 150, le chiffre commence un nouveau nombre ; 0 = rien (pur, testable).
     */
    static int typedPsalm(String before, int digit) {
        int n = before.isEmpty() ? digit : Integer.parseInt(before) * 10 + digit;
        return n > 150 ? digit : n;
    }

    private Sefaria() {}
}
