package com.qin.gardien;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * « רקעים » : la collection de fonds d'écran, en images (pas les photos de la galerie).
 * D'abord le fond du thème et « + הוספת תמונה » (ajouter une photo à la collection), puis les fonds ajoutés,
 * les 14 photos de fond livrées, les fonds dessinés et les couleurs.
 * Toucher ou flèches + OK = choisir. Appui long sur un fond ajouté = le retirer.
 * Avec EXTRA_GALLERY : simple choix d'une photo de la galerie (pour l'ajouter à la collection).
 */
public class PhotoPickerActivity extends KeyActivity {

    static final String EXTRA_KEY = "bg_key";
    static final String EXTRA_FOR_MENU = "for_menu";
    static final String EXTRA_CURRENT = "current";
    static final String EXTRA_GALLERY = "gallery";
    private static final String ADD = "@add";
    private static final int REQ_ADD = 5;

    /** Une case : clé d'un fond (String) ou photo de la galerie (Long). */
    private final List<Object> ids = new ArrayList<>();
    private final LruCache<Object, Bitmap> cache = new LruCache<>(60);
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private GridView grid;
    private TextView empty;
    private boolean gallery;
    private String current;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return ids.size(); }
        @Override public Object getItem(int i) { return ids.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            FrameLayout cell = new FrameLayout(PhotoPickerActivity.this);
            int w = (grid.getWidth() > 0 ? grid.getWidth() : getResources().getDisplayMetrics().widthPixels) / 3 - dp(6);
            cell.setLayoutParams(new AbsListView.LayoutParams(w, gallery ? w : dp(100)));
            cell.setPadding(dp(4), dp(4), dp(4), dp(4));
            Object id = ids.get(pos);
            FrameLayout card = new FrameLayout(PhotoPickerActivity.this);
            card.setBackground(Ui.shape(PhotoPickerActivity.this, Ui.SURFACE, 6));
            card.setClipToOutline(true);
            cell.addView(card);
            ImageView iv = new ImageView(PhotoPickerActivity.this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            boolean special = ADD.equals(id) || Backgrounds.WALLPAPER.equals(id);
            if (special) {
                iv.setImageResource(ADD.equals(id) ? R.drawable.ic_add : R.drawable.ic_wallpaper);
                iv.setScaleType(ImageView.ScaleType.CENTER);
                iv.setColorFilter(Ui.TEXT);
                iv.setPadding(0, 0, 0, dp(18));
            } else {
                iv.setTag(id);
                Bitmap b = cache.get(id);
                iv.setImageBitmap(b);
                if (b == null) {
                    pool.execute(() -> {
                        Bitmap t = thumb(id);
                        if (t == null) return;
                        runOnUiThread(() -> {
                            cache.put(id, t);
                            if (id.equals(iv.getTag())) iv.setImageBitmap(t);
                        });
                    });
                }
            }
            String label = labelFor(id);
            if (label != null) {
                TextView t = Ui.text(PhotoPickerActivity.this, label, 11.5f, special ? Ui.TEXT : Color.WHITE);
                t.setTypeface(Ui.medium());
                t.setGravity(Gravity.CENTER);
                t.setMaxLines(2);
                t.setPadding(dp(3), dp(3), dp(3), dp(4));
                if (!special) t.setBackgroundColor(0x99000000);      // bande : le nom se lit sur toute image
                card.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            }
            if (id.equals(current)) {                         // le fond actuel : ✓ vert
                ImageView on = new ImageView(PhotoPickerActivity.this);
                on.setImageDrawable(Ui.solidIcon(PhotoPickerActivity.this, R.drawable.ic_check, Ui.GREEN));
                FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.TOP | Gravity.START);
                ol.setMargins(dp(4), dp(4), dp(4), 0);
                card.addView(on, ol);
            }
            return cell;
        }
    };

    private String labelFor(Object id) {
        if (!(id instanceof String)) return null;
        String k = (String) id;
        if (ADD.equals(k)) return getString(R.string.bg_add);
        if (Backgrounds.WALLPAPER.equals(k)) return getString(R.string.bg_wallpaper);
        if (Backgrounds.THEME_ART.equals(k) || Backgrounds.isColor(k) || WallpaperArt.isArt(k)) return Backgrounds.colorName(this, k);
        return null;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        gallery = getIntent().getBooleanExtra(EXTRA_GALLERY, false);
        current = getIntent().getStringExtra(EXTRA_CURRENT);
        boolean menu = getIntent().getBooleanExtra(EXTRA_FOR_MENU, false);
        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, getString(gallery ? R.string.bg_photo : R.string.bg_pictures),
                gallery ? null : getString(menu ? R.string.set_menu : R.string.set_home)));
        empty = Ui.text(this, getString(R.string.photo_none), 14.5f, Ui.SUB);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(2));
        grid.setVerticalSpacing(dp(2));
        grid.setPadding(dp(8), 0, dp(8), dp(8));
        grid.setClipToPadding(false);
        grid.setSelector(Ui.photoSelector(this));
        grid.setDrawSelectorOnTop(true);
        Ui.scrollBar(grid);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> pick(ids.get(pos)));
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            Object o = ids.get(pos);
            if (o instanceof String && Backgrounds.isUserWallpaper((String) o)) {
                Ui.confirm(this, getString(R.string.bg_remove_q), getString(R.string.contact_delete), Ui.RED, () -> {
                    Backgrounds.removeUserWallpaper(this, (String) o);
                    cache.remove(o);
                    load();
                });
                return true;
            }
            return false;
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (gallery) {
            String perm = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                    : "android.permission.READ_EXTERNAL_STORAGE";
            if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                Policy.grantPhonePermissions(getApplicationContext());
            }
            if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{perm}, 1);
                return;
            }
        }
        load();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        load();
    }

    private void pick(Object o) {
        if (ADD.equals(o)) {
            startActivityForResult(new Intent(this, PhotoPickerActivity.class).putExtra(EXTRA_GALLERY, true), REQ_ADD);
            return;
        }
        if (o instanceof String) {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_KEY, (String) o));
        } else {
            Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, (Long) o);
            setResult(RESULT_OK, new Intent().setData(uri));
        }
        finish();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ADD || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Toast.makeText(this, R.string.set_working, Toast.LENGTH_SHORT).show();
        pool.execute(() -> {
            String key = Backgrounds.addUserWallpaper(getApplicationContext(), uri);
            runOnUiThread(() -> {
                Toast.makeText(this, key == null ? R.string.set_failed : R.string.bg_added, Toast.LENGTH_SHORT).show();
                if (key != null) load();
            });
        });
    }

    private void load() {
        ids.clear();
        if (gallery) {
            try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media._ID}, null, null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext() && ids.size() < 600) ids.add(Long.valueOf(c.getLong(0)));
            } catch (RuntimeException ignored) {
            }
        } else {
            boolean menu = getIntent().getBooleanExtra(EXTRA_FOR_MENU, false);
            ids.add(menu ? Backgrounds.DEFAULT : Backgrounds.THEME_ART);      // le fond du thème
            ids.add(ADD);
            ids.addAll(Backgrounds.userWallpapers(this));                     // ajoutés par la personne
            for (String k : Backgrounds.builtInPhotos(this)) ids.add(k);      // les photos de fond livrées
            for (String k : WallpaperArt.KEYS) ids.add(k);                    // fonds dessinés
            for (String k : Backgrounds.COLORS) if (!ids.contains(k)) ids.add(k);
            if (menu) ids.add(Backgrounds.WALLPAPER);
        }
        empty.setVisibility(ids.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
        grid.requestFocus();
        int sel = current == null ? -1 : ids.indexOf(current);
        if (sel >= 0) grid.setSelection(sel);
    }

    private Bitmap thumb(Object o) {
        if (o instanceof String) return Backgrounds.thumbnail(this, (String) o, 240, 384);
        Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, (Long) o);
        try {
            return getContentResolver().loadThumbnail(uri, new Size(240, 240), null);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        super.onDestroy();
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
