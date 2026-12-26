package com.qin.gardien;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
 * D'abord « + הוספת תמונה » (ajouter une photo à la collection), puis les fonds ajoutés,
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
            cell.setLayoutParams(new AbsListView.LayoutParams(w, gallery ? w : Math.round(w * 1.6f)));
            cell.setPadding(dp(3), dp(3), dp(3), dp(3));
            Object id = ids.get(pos);
            if (id.equals(current)) {                         // le fond actuel : cadre jaune
                GradientDrawable frame = new GradientDrawable();
                frame.setCornerRadius(dp(14));
                frame.setStroke(dp(4), Ui.ACCENT);
                cell.setForeground(frame);
            }
            ImageView iv = new ImageView(PhotoPickerActivity.this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(dp(12));
            clip.setColor(0x33FFFFFF);
            iv.setBackground(clip);
            cell.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            boolean special = ADD.equals(id) || Backgrounds.WALLPAPER.equals(id);
            if (special) {
                iv.setImageResource(ADD.equals(id) ? R.drawable.ic_add : R.drawable.ic_wallpaper);
                iv.setScaleType(ImageView.ScaleType.CENTER);
                iv.setColorFilter(Color.WHITE);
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
                TextView t = new TextView(PhotoPickerActivity.this);
                t.setText(label);
                t.setTextColor(Color.WHITE);
                t.setTextSize(13);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setGravity(Gravity.CENTER);
                t.setShadowLayer(6, 0, 1, 0xCC000000);
                t.setPadding(dp(4), dp(4), dp(4), dp(10));
                cell.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            }
            return cell;
        }
    };

    private String labelFor(Object id) {
        if (!(id instanceof String)) return null;
        String k = (String) id;
        if (ADD.equals(k)) return getString(R.string.bg_add);
        if (Backgrounds.WALLPAPER.equals(k)) return getString(R.string.bg_wallpaper);
        if (Backgrounds.isColor(k)) return Backgrounds.colorName(this, k);
        return null;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        gallery = getIntent().getBooleanExtra(EXTRA_GALLERY, false);
        current = getIntent().getStringExtra(EXTRA_CURRENT);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(8), dp(26), dp(8), dp(8));
        TextView title = new TextView(this);
        title.setText(gallery ? R.string.bg_photo : R.string.bg_pictures);
        title.setTextColor(Ui.WHITE);
        title.setTextSize(24);
        title.setPadding(dp(6), 0, dp(6), dp(10));
        root.addView(title);
        empty = new TextView(this);
        empty.setText(R.string.photo_none);
        empty.setTextColor(Ui.SUB);
        empty.setTextSize(17);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setVerticalSpacing(dp(6));
        grid.setSelector(AppGrid.selector(this));
        grid.setDrawSelectorOnTop(true);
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
            ids.add(ADD);
            ids.addAll(Backgrounds.userWallpapers(this));                     // ajoutés par toi
            for (String k : Backgrounds.builtInPhotos(this)) ids.add(k);      // les 14 photos de fond
            for (String k : WallpaperArt.KEYS) ids.add(k);                    // fonds dessinés
            for (String k : Backgrounds.COLORS) ids.add(k);                   // couleurs
            if (getIntent().getBooleanExtra(EXTRA_FOR_MENU, false)) ids.add(Backgrounds.WALLPAPER);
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
