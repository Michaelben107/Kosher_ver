package com.qin.gardien;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.DisplayMetrics;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Fonds d'écran : derrière le menu (couleur, fond du téléphone ou photo de la galerie)
 * et sur l'écran d'accueil (couleur ou photo, posée comme vrai fond d'écran Android).
 */
final class Backgrounds {

    static final String WALLPAPER = "wallpaper";
    static final String PHOTO = "photo";
    /** Couleurs proposées (dégradé du haut vers le bas). */
    static final String[] COLORS = {"blue", "green", "purple", "wine", "teal", "gold", "black"};
    private static final int[][] GRADIENTS = {
            {0xFF23408E, 0xFF16233F},
            {0xFF1E7A4D, 0xFF0D2B20},
            {0xFF5B3A9E, 0xFF20143D},
            {0xFF8E2342, 0xFF34101C},
            {0xFF13777E, 0xFF0A2C30},
            {0xFF8A6420, 0xFF2B1F0A},
            {0xFF2B2D33, 0xFF0B0B0E},
    };

    /** Accueil : le dessin de Jérusalem du thème choisi (nuit ou jour). */
    static final String THEME_ART = "theme";

    static int[] gradient(String key) {
        for (int i = 0; i < COLORS.length; i++) if (COLORS[i].equals(key)) return GRADIENTS[i];
        return GRADIENTS[0];
    }

    static boolean isColor(String key) {
        for (String k : COLORS) if (k.equals(key)) return true;
        return false;
    }

    /** Photos de fond livrées avec le téléphone (dossier assets/wallpapers). */
    static final String ASSET = "asset:";

    static String[] builtInPhotos(Context c) {
        try {
            String[] names = c.getAssets().list("wallpapers");
            if (names == null) return new String[0];
            java.util.Arrays.sort(names);
            String[] out = new String[names.length];
            for (int i = 0; i < names.length; i++) out[i] = ASSET + "wallpapers/" + names[i];
            return out;
        } catch (java.io.IOException e) {
            return new String[0];
        }
    }

    /** Fonds ajoutés par l'utilisateur à la collection (copiés dans l'appli). */
    static final String FILE = "file:";

    static File userDir(Context c) {
        File d = new File(c.getFilesDir(), "wallpapers");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static boolean isUserWallpaper(String key) {
        return key != null && key.startsWith(FILE);
    }

    /** Les fonds ajoutés, le plus récent d'abord. */
    static java.util.List<String> userWallpapers(Context c) {
        File[] files = userDir(c).listFiles((d, n) -> n.endsWith(".jpg"));
        java.util.List<String> out = new java.util.ArrayList<>();
        if (files == null) return out;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : files) out.add(FILE + f.getName());
        return out;
    }

    /** Ajoute une photo de la galerie à la collection de fonds (copie réduite). Renvoie sa clé ou null. */
    static String addUserWallpaper(Context c, Uri uri) {
        Bitmap b = decode(c, uri);
        if (b == null) return null;
        String name = "w" + System.currentTimeMillis() + ".jpg";
        File f = new File(userDir(c), name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            return FILE + name;
        } catch (Exception e) {
            return null;
        }
    }

    static void removeUserWallpaper(Context c, String key) {
        if (!isUserWallpaper(key)) return;
        //noinspection ResultOfMethodCallIgnored
        new File(userDir(c), new File(key.substring(FILE.length())).getName()).delete();
        if (key.equals(menuKey(c))) setMenuKey(c, "blue");
    }

    /** Fond « image » : photo livrée, ajoutée, ou fond dessiné (pas une simple couleur). */
    static boolean isPicture(String key) {
        return key != null && (key.startsWith(ASSET) || key.startsWith(FILE) || WallpaperArt.isArt(key));
    }

    /** Petite image pour la grille des fonds (couleurs comprises). */
    static Bitmap thumbnail(Context c, String key, int w, int h) {
        if (THEME_ART.equals(key)) return WallpaperArt.theme(w, h, Ui.isDay(c));
        if (isColor(key)) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    DEFAULT.equals(key) ? new int[]{Ui.BG_TOP, Ui.BG} : gradient(key));
            g.setBounds(0, 0, w, h);
            g.draw(new Canvas(b));
            return b;
        }
        return render(c, key, w, h);
    }

    /** L'image d'un fond à la taille demandée (recadrée au centre), ou null pour une couleur. */
    static Bitmap render(Context c, String key, int w, int h) {
        if (WallpaperArt.isArt(key)) return WallpaperArt.draw(key, w, h);
        if (isUserWallpaper(key)) {
            File f = new File(userDir(c), new File(key.substring(FILE.length())).getName());
            Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
            return b == null ? null : cropTo(b, w, h);
        }
        if (key == null || !key.startsWith(ASSET)) return null;
        try (java.io.InputStream in = c.getAssets().open(key.substring(ASSET.length()))) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            return b == null ? null : cropTo(b, w, h);
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** Recadre au centre pour remplir w × h sans déformer. */
    static Bitmap cropTo(Bitmap b, int w, int h) {
        float scale = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        int sw = Math.round(w / scale), sh = Math.round(h / scale);
        int x = Math.max(0, (b.getWidth() - sw) / 2), y = Math.max(0, (b.getHeight() - sh) / 2);
        sw = Math.min(sw, b.getWidth() - x);
        sh = Math.min(sh, b.getHeight() - y);
        Bitmap part = Bitmap.createBitmap(b, x, y, sw, sh);
        return Bitmap.createScaledBitmap(part, w, h, true);
    }

    static String colorName(Context c, String key) {
        if (WallpaperArt.isArt(key)) return WallpaperArt.name(c, key);
        if (key != null && (key.startsWith(ASSET) || key.startsWith(FILE))) return c.getString(R.string.bg_builtin_photo);
        switch (key) {
            case "green": return c.getString(R.string.bg_green);
            case "purple": return c.getString(R.string.bg_purple);
            case "wine": return c.getString(R.string.bg_wine);
            case "teal": return c.getString(R.string.bg_teal);
            case "gold": return c.getString(R.string.bg_gold);
            case "black": return c.getString(R.string.bg_black);
            case WALLPAPER: return c.getString(R.string.bg_wallpaper);
            case PHOTO: return c.getString(R.string.bg_photo);
            case THEME_ART: return c.getString(R.string.bg_theme_art);
            default: return c.getString(R.string.bg_blue);
        }
    }

    /** Fond du menu tant qu'on n'a rien choisi d'autre : celui du thème. */
    static final String DEFAULT = "blue";

    /** Couleurs des cases posées sur le fond du menu : celles du thème, ou de la nuit sur un autre fond. */
    static Ui.Palette menuPalette(Context c) {
        return DEFAULT.equals(menuKey(c)) ? Ui.palette() : Ui.NIGHT;
    }

    static Drawable drawable(String key) {
        if (DEFAULT.equals(key)) return Ui.pageBg();
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradient(key));
    }

    // ------------------------------------------------------------ menu

    static String menuKey(Context c) {
        String k = Policy.prefs(c).getString("menu_bg", "blue");
        if (PHOTO.equals(k) && !menuPhoto(c).exists()) return "blue";
        if (isUserWallpaper(k) && !new File(userDir(c), new File(k.substring(FILE.length())).getName()).exists()) {
            return "blue";
        }
        return k == null ? "blue" : k;
    }

    static void setMenuKey(Context c, String key) {
        Policy.prefs(c).edit().putString("menu_bg", key).apply();
    }

    static File menuPhoto(Context c) {
        return new File(c.getFilesDir(), "menu_bg.jpg");
    }

    /** Fond des écrans en grille (מתקדם…) : la couleur choisie pour le menu, sinon le bleu. */
    static Drawable menuDrawable(Context c) {
        String k = menuKey(c);
        if (isPicture(k)) {
            int[] s = screen(c);
            Bitmap b = render(c, k, s[0], s[1]);
            if (b != null) return new android.graphics.drawable.BitmapDrawable(c.getResources(), b);
        }
        return drawable(isColor(k) ? k : "blue");
    }

    static Bitmap loadMenuPhoto(Context c) {
        File f = menuPhoto(c);
        return f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
    }

    /** Photo choisie → copie à la taille de l'écran, pour le menu. */
    static boolean saveMenuPhoto(Context c, Uri uri) {
        Bitmap b = decode(c, uri);
        if (b == null) return false;
        File tmp = new File(c.getFilesDir(), "menu_bg.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            b.compress(Bitmap.CompressFormat.JPEG, 88, out);
        } catch (Exception e) {
            return false;
        }
        return tmp.renameTo(menuPhoto(c));
    }

    // ------------------------------------------------------------ écran d'accueil (vrai fond d'écran)

    /** Taille réelle de l'écran (barres comprises). */
    static int[] screen(Context c) {
        DisplayMetrics dm = new DisplayMetrics();
        try {
            c.getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
        } catch (RuntimeException e) {
            dm = c.getResources().getDisplayMetrics();
        }
        int w = Math.max(dm.widthPixels, 320), h = Math.max(dm.heightPixels, 480);
        return new int[]{Math.min(w, h), Math.max(w, h)};
    }

    /** Le fond de l'accueil est-il le dessin du thème ? (oui tant qu'on n'a rien choisi) */
    static boolean homeIsThemeArt(Context c) {
        String k = Policy.prefs(c).getString("home_bg", "");
        return k == null || k.isEmpty() || THEME_ART.equals(k);
    }

    static boolean setHomeColor(Context c, String key) {
        int[] s = screen(c);
        int w = s[0], h = s[1];
        if (THEME_ART.equals(key)) return setWallpaper(c, WallpaperArt.theme(w, h, Ui.isDay(c)));
        if (isPicture(key)) {
            Bitmap pic = render(c, key, w, h);
            return pic != null && setWallpaper(c, pic);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, gradient(key));
        g.setBounds(0, 0, w, h);
        g.draw(new Canvas(b));
        return setWallpaper(c, b);
    }

    static boolean setHomePhoto(Context c, Uri uri) {
        Bitmap b = decode(c, uri);
        return b != null && setWallpaper(c, b);
    }

    private static boolean setWallpaper(Context c, Bitmap b) {
        try {
            WallpaperManager.getInstance(c).setBitmap(b, null, true,
                    WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Photo réduite à environ deux fois l'écran (assez net, sans saturer la mémoire). */
    static Bitmap decode(Context c, Uri uri) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int target = Math.max(dm.widthPixels, dm.heightPixels) * 2;
        try {
            ImageDecoder.Source src = ImageDecoder.createSource(c.getContentResolver(), uri);
            return ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
                int big = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                int sample = 1;
                while (big / (sample * 2) >= target) sample *= 2;
                decoder.setTargetSampleSize(sample);
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Exception e) {
            return null;
        }
    }

    private Backgrounds() {}
}
