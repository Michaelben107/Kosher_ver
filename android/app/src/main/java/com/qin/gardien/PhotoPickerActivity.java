package com.qin.gardien;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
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
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Choisir un fond : d'abord les belles photos livrées avec le téléphone et les fonds dessinés,
 * puis les photos de la galerie. Grille d'images, flèches + OK ou au doigt.
 */
public class PhotoPickerActivity extends Activity {

    static final String EXTRA_KEY = "bg_key";
    /** Une case : un fond intégré (String) ou une photo de la galerie (Long). */
    private final List<Object> ids = new ArrayList<>();
    private final LruCache<Object, Bitmap> cache = new LruCache<>(60);
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private GridView grid;
    private TextView empty;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return ids.size(); }
        @Override public Object getItem(int i) { return ids.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            ImageView iv = convert instanceof ImageView ? (ImageView) convert : new ImageView(PhotoPickerActivity.this);
            int size = (grid.getWidth() > 0 ? grid.getWidth() : getResources().getDisplayMetrics().widthPixels) / 3;
            iv.setLayoutParams(new AbsListView.LayoutParams(size - dp(6), Math.round((size - dp(6)) * 1.6f)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setPadding(dp(3), dp(3), dp(3), dp(3));
            Object id = ids.get(pos);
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
            return iv;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(8), dp(26), dp(8), dp(8));
        TextView title = new TextView(this);
        title.setText(R.string.bg_pictures);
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
        grid.setSelector(AppGrid.selector(this));
        grid.setDrawSelectorOnTop(true);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            Object o = ids.get(pos);
            if (o instanceof String) {
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_KEY, (String) o));
            } else {
                Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, (Long) o);
                setResult(RESULT_OK, new Intent().setData(uri));
            }
            finish();
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        String perm = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : "android.permission.READ_EXTERNAL_STORAGE";
        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            Policy.grantPhonePermissions(getApplicationContext());
        }
        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{perm}, 1);
        else load();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        load();
    }

    private void load() {
        ids.clear();
        for (String k : Backgrounds.builtInPhotos(this)) ids.add(k);     // les photos livrées
        for (String k : WallpaperArt.KEYS) ids.add(k);                  // les fonds dessinés
        try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Images.Media._ID}, null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext() && ids.size() < 600) ids.add(Long.valueOf(c.getLong(0)));
        } catch (RuntimeException ignored) {
        }
        empty.setVisibility(ids.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
        grid.requestFocus();
    }

    private Bitmap thumb(Object o) {
        if (o instanceof String) return Backgrounds.render(this, (String) o, 240, 384);
        long id = (Long) o;
        Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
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
