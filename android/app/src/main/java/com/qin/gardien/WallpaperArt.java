package com.qin.gardien;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Random;

/**
 * Fonds d'écran dessinés par le téléphone lui-même (pas d'images téléchargées) :
 * Jérusalem au coucher du soleil, montagnes, nuit étoilée, mer, collines, désert, ciel violet.
 */
final class WallpaperArt {

    static final String[] KEYS = {"art_jerusalem", "art_sunset", "art_night", "art_sea", "art_hills",
            "art_desert", "art_galaxy"};

    static boolean isArt(String key) {
        for (String k : KEYS) if (k.equals(key)) return true;
        return false;
    }

    static String name(Context c, String key) {
        switch (key) {
            case "art_jerusalem": return c.getString(R.string.art_jerusalem);
            case "art_sunset": return c.getString(R.string.art_sunset);
            case "art_night": return c.getString(R.string.art_night);
            case "art_sea": return c.getString(R.string.art_sea);
            case "art_hills": return c.getString(R.string.art_hills);
            case "art_desert": return c.getString(R.string.art_desert);
            default: return c.getString(R.string.art_galaxy);
        }
    }

    static synchronized Bitmap draw(String key, int w, int h) {
        Bitmap b = Bitmap.createBitmap(Math.max(w, 64), Math.max(h, 64), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        w = b.getWidth();
        h = b.getHeight();
        switch (key) {
            case "art_jerusalem": jerusalem(c, w, h); break;
            case "art_sunset": sunset(c, w, h); break;
            case "art_night": night(c, w, h); break;
            case "art_sea": sea(c, w, h); break;
            case "art_hills": hills(c, w, h); break;
            case "art_desert": desert(c, w, h); break;
            default: galaxy(c, w, h);
        }
        return b;
    }

    // ------------------------------------------------------------ briques

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static void sky(Canvas c, int w, int h, float to, int... colors) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h * to, colors, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    private static void glow(Canvas c, float x, float y, float r, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    private static void disc(Canvas c, float x, float y, float r, int color) {
        P.setShader(null);
        P.setColor(color);
        c.drawCircle(x, y, r, P);
    }

    /** Ligne de crête (montagnes, collines, dunes) remplie jusqu'en bas. */
    private static void ridge(Canvas c, int w, int h, float base, float amp, long seed, float wave, int color) {
        Random r = new Random(seed);
        float s1 = r.nextFloat() * 6, s2 = r.nextFloat() * 6, s3 = r.nextFloat() * 6;
        Path path = new Path();
        path.moveTo(0, h);
        for (int x = 0; x <= w; x += 3) {
            float t = x / (float) w * wave;
            float y = (float) (Math.sin(t * 2.1 + s1) + 0.55 * Math.sin(t * 4.3 + s2) + 0.25 * Math.sin(t * 9.7 + s3));
            path.lineTo(x, base + amp * y / 1.8f);
        }
        path.lineTo(w, h);
        path.close();
        P.setShader(null);
        P.setColor(color);
        c.drawPath(path, P);
    }

    private static void stars(Canvas c, int w, float maxY, int count, long seed) {
        Random r = new Random(seed);
        P.setShader(null);
        for (int i = 0; i < count; i++) {
            float x = r.nextFloat() * w, y = r.nextFloat() * maxY;
            float size = 0.6f + r.nextFloat() * (r.nextInt(12) == 0 ? 2.4f : 1.2f);
            P.setColor((Math.round(120 + r.nextFloat() * 135) << 24) | 0xFFFFFF);
            c.drawCircle(x, y, size, P);
        }
    }

    private static void cloud(Canvas c, float x, float y, float s, int color) {
        P.setShader(null);
        P.setColor(color);
        c.drawOval(x - s * 1.6f, y - s * 0.45f, x + s * 1.6f, y + s * 0.45f, P);
        c.drawCircle(x - s * 0.5f, y - s * 0.3f, s * 0.55f, P);
        c.drawCircle(x + s * 0.35f, y - s * 0.45f, s * 0.7f, P);
    }

    // ------------------------------------------------------------ tableaux

    /** « ירושלים של זהב » : ciel doré, remparts et tours de la Vieille Ville. */
    private static void jerusalem(Canvas c, int w, int h) {
        sky(c, w, h, 0.78f, 0xFF2E1A47, 0xFF8E3B5E, 0xFFE8875A, 0xFFF9C46B);
        glow(c, w * 0.62f, h * 0.66f, w * 0.75f, 0x66FFD27A);
        disc(c, w * 0.62f, h * 0.66f, w * 0.11f, 0xFFFFE3A3);
        ridge(c, w, h, h * 0.70f, h * 0.035f, 3, 2.5f, 0xFF7A4A5E);
        // Remparts en pierre dorée, avec créneaux et tours
        int stone = 0xFFC9975A, dark = 0xFF8A5A33;
        float top = h * 0.76f;
        P.setShader(new LinearGradient(0, top, 0, h, stone, dark, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, P);
        P.setShader(null);
        P.setColor(stone);
        float step = w / 22f;
        for (float x = 0; x < w; x += step) c.drawRect(x, top - step * 0.45f, x + step * 0.55f, top + 1, P);
        float[] towers = {0.12f, 0.45f, 0.83f};
        for (float tx : towers) {
            float tw = w * 0.11f, tt = h * (tx == 0.45f ? 0.64f : 0.69f);
            float x0 = w * tx - tw / 2;
            P.setShader(new LinearGradient(0, tt, 0, h, 0xFFD8A866, dark, Shader.TileMode.CLAMP));
            c.drawRect(x0, tt, x0 + tw, h, P);
            P.setShader(null);
            P.setColor(0xFFD8A866);
            float s = tw / 5f;
            for (int i = 0; i < 5; i += 2) c.drawRect(x0 + i * s, tt - s * 0.8f, x0 + (i + 1) * s, tt + 1, P);
            P.setColor(0xFF4A2C1A);                     // fenêtre en arc
            c.drawRect(x0 + tw * 0.4f, tt + tw * 0.5f, x0 + tw * 0.6f, tt + tw * 0.95f, P);
            c.drawCircle(x0 + tw * 0.5f, tt + tw * 0.5f, tw * 0.1f, P);
        }
        // Lignes de pierres
        P.setColor(0x22000000);
        for (float y = top + step * 0.6f; y < h; y += step * 0.6f) c.drawRect(0, y, w, y + 1.5f, P);
    }

    private static void sunset(Canvas c, int w, int h) {
        sky(c, w, h, 0.7f, 0xFF2B1055, 0xFF7E3B8A, 0xFFD16BA5, 0xFFFFB86C);
        glow(c, w * 0.5f, h * 0.6f, w * 0.7f, 0x66FFD29A);
        disc(c, w * 0.5f, h * 0.6f, w * 0.17f, 0xFFFFE29A);
        ridge(c, w, h, h * 0.62f, h * 0.06f, 11, 3f, 0xFF8A3B6E);
        ridge(c, w, h, h * 0.72f, h * 0.05f, 12, 2.4f, 0xFF5B2453);
        ridge(c, w, h, h * 0.83f, h * 0.04f, 13, 1.8f, 0xFF2C1030);
    }

    private static void night(Canvas c, int w, int h) {
        sky(c, w, h, 1f, 0xFF070B1E, 0xFF141E46, 0xFF2B3A67);
        stars(c, w, h * 0.75f, 220, 7);
        glow(c, w * 0.74f, h * 0.17f, w * 0.3f, 0x44F5F3CE);
        disc(c, w * 0.74f, h * 0.17f, w * 0.09f, 0xFFF5F3CE);
        disc(c, w * 0.70f, h * 0.15f, w * 0.085f, 0xFF0C1330);   // croissant de lune
        ridge(c, w, h, h * 0.8f, h * 0.04f, 21, 2.2f, 0xFF0F1835);
        ridge(c, w, h, h * 0.88f, h * 0.03f, 22, 1.6f, 0xFF070B18);
    }

    private static void sea(Canvas c, int w, int h) {
        sky(c, w, h, 0.55f, 0xFF5AA9E6, 0xFF9ED0F0, 0xFFFDE2C4);
        glow(c, w * 0.3f, h * 0.5f, w * 0.5f, 0x66FFF1C9);
        disc(c, w * 0.3f, h * 0.5f, w * 0.08f, 0xFFFFF4D6);
        cloud(c, w * 0.72f, h * 0.18f, w * 0.12f, 0xCCFFFFFF);
        cloud(c, w * 0.25f, h * 0.27f, w * 0.08f, 0xAAFFFFFF);
        P.setShader(new LinearGradient(0, h * 0.55f, 0, h, 0xFF2C7DA0, 0xFF0B3954, Shader.TileMode.CLAMP));
        c.drawRect(0, h * 0.55f, w, h, P);
        P.setShader(null);
        Random r = new Random(5);
        for (int i = 0; i < 26; i++) {           // reflets sur l'eau
            float y = h * 0.57f + r.nextFloat() * h * 0.4f;
            float x = r.nextFloat() * w, len = w * (0.05f + r.nextFloat() * 0.12f);
            P.setColor(0x55FFFFFF);
            c.drawRect(x, y, x + len, y + 2, P);
        }
        P.setColor(0xFFE9D8A6);                  // plage
        Path sand = new Path();
        sand.moveTo(0, h);
        sand.lineTo(0, h * 0.9f);
        sand.quadTo(w * 0.5f, h * 0.85f, w, h * 0.93f);
        sand.lineTo(w, h);
        sand.close();
        c.drawPath(sand, P);
    }

    private static void hills(Canvas c, int w, int h) {
        sky(c, w, h, 0.65f, 0xFF7EC8F0, 0xFFBFE6FA, 0xFFEAF8FF);
        disc(c, w * 0.8f, h * 0.15f, w * 0.08f, 0xFFFFF3B0);
        cloud(c, w * 0.3f, h * 0.17f, w * 0.11f, 0xEEFFFFFF);
        cloud(c, w * 0.7f, h * 0.32f, w * 0.08f, 0xDDFFFFFF);
        ridge(c, w, h, h * 0.58f, h * 0.05f, 31, 2.2f, 0xFF9BCF8B);
        ridge(c, w, h, h * 0.68f, h * 0.05f, 32, 1.8f, 0xFF6DB36A);
        ridge(c, w, h, h * 0.8f, h * 0.045f, 33, 1.5f, 0xFF3F8C46);
        ridge(c, w, h, h * 0.91f, h * 0.03f, 34, 1.2f, 0xFF2A6B33);
    }

    private static void desert(Canvas c, int w, int h) {
        sky(c, w, h, 0.6f, 0xFFF6A55E, 0xFFF6D365, 0xFFFDE8B5);
        glow(c, w * 0.7f, h * 0.38f, w * 0.5f, 0x55FFFFFF);
        disc(c, w * 0.7f, h * 0.38f, w * 0.1f, 0xFFFFF8E1);
        ridge(c, w, h, h * 0.6f, h * 0.05f, 41, 1.4f, 0xFFE8B36D);
        ridge(c, w, h, h * 0.71f, h * 0.06f, 42, 1.2f, 0xFFD69450);
        ridge(c, w, h, h * 0.84f, h * 0.05f, 43, 1.0f, 0xFFB86F35);
    }

    private static void galaxy(Canvas c, int w, int h) {
        sky(c, w, h, 1f, 0xFF0F0C29, 0xFF302B63, 0xFF24243E);
        glow(c, w * 0.3f, h * 0.35f, w * 0.7f, 0x557B2FF7);
        glow(c, w * 0.75f, h * 0.6f, w * 0.6f, 0x4400C6FF);
        glow(c, w * 0.5f, h * 0.85f, w * 0.5f, 0x44F72585);
        stars(c, w, h, 300, 9);
    }

    /** Accueil du thème : la tour de David et les remparts, de nuit ou de jour (dessin en 480 × 604). */
    static synchronized Bitmap theme(int w, int h, boolean day) {
        Bitmap b = Bitmap.createBitmap(Math.max(w, 64), Math.max(h, 64), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / 480f, b.getHeight() / 604f);
        Paint sky = new Paint();
        sky.setShader(new LinearGradient(0, 0, 0, 604,
                day ? new int[]{0xFF9EC0E6, 0xFFCFE0F0, 0xFFF3E2C2, 0xFFB79D70}
                        : new int[]{0xFF1C2A55, 0xFF2A3466, 0xFF3C3A6A, 0xFF0B1124},
                new float[]{0, 0.62f, 0.8f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 480, 604, sky);
        float[][] stars = {{40, 60, 1.6f}, {120, 30, 1.2f}, {210, 70, 1.4f}, {330, 40, 1.2f}, {430, 90, 1.8f},
                {450, 30, 1.1f}, {90, 300, 1.2f}, {400, 330, 1.4f}, {300, 380, 1.1f}, {20, 420, 1.2f},
                {160, 400, 1f}, {460, 250, 1.1f}};
        if (day) {
            disc(c, 78, 96, 24, 0xF2FFF3C4);
        } else {
            for (float[] s : stars) disc(c, s[0], s[1], s[2], 0x99F3F5FA);
            disc(c, 78, 96, 15, 0xD9EDE6CC);
            disc(c, 86, 90, 14, 0xFF1D2B57);         // croissant de lune
        }
        P.setColor(day ? 0xFFD8C49E : 0xFF141B38);
        Path far = new Path();
        far.moveTo(0, 520);
        far.cubicTo(70, 500, 120, 508, 170, 498);
        far.cubicTo(260, 482, 360, 492, 480, 478);
        far.lineTo(480, 604);
        far.lineTo(0, 604);
        far.close();
        c.drawPath(far, P);
        P.setColor(day ? 0xFFB79D70 : 0xFF0B1124);
        c.drawRect(190, 492, 422, 532, P);           // remparts et créneaux
        for (int x = 196; x <= 412; x += 18) c.drawRect(x, 482, x + 10, 492, P);
        c.drawRect(140, 440, 174, 532, P);           // tour de David
        c.drawRect(136, 432, 178, 442, P);
        c.drawRect(150, 414, 164, 434, P);
        c.drawRect(155, 400, 159, 416, P);
        c.drawRect(174, 470, 194, 532, P);
        Path near = new Path();
        near.moveTo(0, 548);
        near.cubicTo(120, 530, 220, 540, 300, 534);
        near.cubicTo(380, 528, 430, 532, 480, 526);
        near.lineTo(480, 604);
        near.lineTo(0, 604);
        near.close();
        c.drawPath(near, P);
        return b;
    }

    private WallpaperArt() {}
}
