package com.qin.gardien;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * « גלריה » : les photos de l'appareil photo (DCIM) et les GIF du téléphone, qui bougent en grand.
 * On les regarde, et on peut les effacer.
 * Rien d'autre : pas d'envoi, pas de partage, pas de réglages.
 * Grille : flèches + OK pour ouvrir. Photo : ◀ ▶ = suivante, touche menu ou bouton = effacer.
 */
public class GalleryActivity extends KeyActivity {

    private static final int REQ_DELETE = 41;

    /** Photos de l'appareil (DCIM), plus les GIF où qu'ils soient : l'appareil photo n'en fait jamais. */
    static final String WHERE = MediaStore.Images.Media.RELATIVE_PATH + " LIKE ? OR "
            + MediaStore.Images.Media.MIME_TYPE + " = ?";
    static final String[] WHERE_ARGS = {"DCIM/%", "image/gif"};

    private final List<Long> ids = new ArrayList<>();
    private final List<Long> dates = new ArrayList<>();
    private final LruCache<Long, Bitmap> thumbs = new LruCache<>(80);
    private final ExecutorService loader = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());

    private GridView grid;
    private TextView count;
    private TextView empty;
    private FrameLayout viewer;
    private ImageView photo;
    private TextView photoDate;
    private int current = -1;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return ids.size(); }
        @Override public Object getItem(int i) { return ids.get(i); }
        @Override public long getItemId(int i) { return ids.get(i); }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            ImageView v = convert instanceof ImageView ? (ImageView) convert : new ImageView(GalleryActivity.this);
            int size = (grid.getWidth() - dp(4) * 4) / 3;
            v.setLayoutParams(new GridView.LayoutParams(Math.max(size, dp(60)), Math.max(size, dp(60))));
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setBackgroundColor(Ui.SURFACE);
            long id = ids.get(pos);
            v.setTag(id);
            Bitmap b = thumbs.get(id);
            v.setImageBitmap(b);
            if (b == null) {
                loader.execute(() -> {
                    Bitmap t = thumbnail(id);
                    if (t == null) return;
                    main.post(() -> {
                        thumbs.put(id, t);
                        if (Long.valueOf(id).equals(v.getTag())) v.setImageBitmap(t);
                    });
                });
            }
            return v;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout frame = new FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.pageBg());
        root.setPadding(dp(8), dp(22), dp(8), dp(4));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(this, getString(R.string.gallery_app)));
        count = Ui.pill(this, "", Ui.SURFACE, Ui.SUB);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMarginStart(dp(10));
        head.addView(count, cl);
        head.setPadding(dp(6), 0, dp(6), dp(10));
        root.addView(head);

        empty = new TextView(this);
        empty.setText(R.string.gallery_empty);
        empty.setTextColor(Ui.SUB);
        empty.setTextSize(17);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);

        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(4));
        grid.setVerticalSpacing(dp(4));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(Ui.photoSelector(this));
        grid.setDrawSelectorOnTop(true);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> show(pos));
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        frame.addView(root);

        // Une photo en grand, avec seulement « מחיקה »
        viewer = new FrameLayout(this);
        viewer.setBackgroundColor(Color.BLACK);
        viewer.setVisibility(View.GONE);
        viewer.setClickable(true);
        photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        viewer.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        photoDate = new TextView(this);
        photoDate.setTextColor(0xDDFFFFFF);
        photoDate.setTextSize(14);
        photoDate.setGravity(Gravity.CENTER);
        photoDate.setShadowLayer(4, 0, 1, Color.BLACK);
        photoDate.setPadding(0, dp(10), 0, 0);
        viewer.addView(photoDate, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        Button del = Ui.button(this, getString(R.string.photo_delete), Ui.container(Ui.RED));
        del.setTextSize(15);
        del.setMinHeight(0);
        del.setMinimumHeight(0);
        del.setPadding(dp(22), 0, dp(22), 0);
        del.setFocusable(false);
        del.setOnClickListener(v -> askDelete());
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dl.bottomMargin = dp(16);
        viewer.addView(del, dl);
        frame.addView(viewer);
        setContentView(frame);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(permission()) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Policy.grantPhonePermissions(this);
        }
        if (checkSelfPermission(permission()) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{permission()}, 42);
            return;
        }
        reload();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (r.length > 0 && r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) reload();
    }

    private static String permission() {
        return android.os.Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : "android.permission.READ_EXTERNAL_STORAGE";
    }

    @Override
    protected void onDestroy() {
        loader.shutdownNow();
        super.onDestroy();
    }

    /** Photos (dossier DCIM) et GIF, du plus récent au plus ancien. */
    private void reload() {
        loader.execute(() -> {
            List<Long> got = new ArrayList<>();
            List<Long> when = new ArrayList<>();
            try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN,
                            MediaStore.Images.Media.DATE_ADDED},
                    WHERE, WHERE_ARGS,
                    MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext()) {
                    got.add(c.getLong(0));
                    long t = c.getLong(1);
                    when.add(t > 0 ? t : c.getLong(2) * 1000L);
                }
            } catch (RuntimeException ignored) {
            }
            main.post(() -> {
                ids.clear();
                ids.addAll(got);
                dates.clear();
                dates.addAll(when);
                adapter.notifyDataSetChanged();
                count.setText(String.valueOf(ids.size()));
                empty.setVisibility(ids.isEmpty() ? View.VISIBLE : View.GONE);
                if (viewer.getVisibility() == View.VISIBLE) {
                    if (ids.isEmpty()) hideViewer();
                    else show(Math.min(current, ids.size() - 1));
                } else {
                    grid.requestFocus();
                }
            });
        });
    }

    private Uri uri(long id) {
        return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
    }

    private Bitmap thumbnail(long id) {
        try {
            return getContentResolver().loadThumbnail(uri(id), new Size(240, 240), null);
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------ une photo

    private void show(int pos) {
        if (pos < 0 || pos >= ids.size()) return;
        current = pos;
        long id = ids.get(pos);
        photo.setImageBitmap(thumbs.get(id));
        photoDate.setText(new SimpleDateFormat("d MMMM yyyy, H:mm", Locale.getDefault()).format(new Date(dates.get(pos)))
                + "   ·   " + (pos + 1) + "/" + ids.size());
        viewer.setVisibility(View.VISIBLE);
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        loader.execute(() -> {
            try {
                Drawable big = ImageDecoder.decodeDrawable(ImageDecoder.createSource(getContentResolver(), uri(id)),
                        (dec, info, src) -> {
                            Size s = info.getSize();
                            int sample = 1;
                            while (s.getWidth() / (sample * 2) >= w && s.getHeight() / (sample * 2) >= h) sample *= 2;
                            dec.setTargetSampleSize(sample);
                        });
                main.post(() -> {
                    if (current != pos || viewer.getVisibility() != View.VISIBLE) return;
                    photo.setImageDrawable(big);
                    if (big instanceof AnimatedImageDrawable) {   // GIF : il bouge, en boucle
                        AnimatedImageDrawable gif = (AnimatedImageDrawable) big;
                        gif.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                        gif.start();
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void hideViewer() {
        viewer.setVisibility(View.GONE);
        photo.setImageDrawable(new ColorDrawable(Color.BLACK));
        if (current >= 0 && current < ids.size()) grid.setSelection(current);
        grid.requestFocus();
    }

    private void askDelete() {
        if (current < 0 || current >= ids.size()) return;
        long id = ids.get(current);
        Ui.confirm(this, getString(R.string.photo_delete_q), getString(R.string.photo_delete), Ui.RED, () -> delete(id));
    }

    private void delete(long id) {
        try {
            getContentResolver().delete(uri(id), null, null);
            reload();
        } catch (SecurityException e) {
            // Photo prise par l'ancien appareil photo : Android demande une confirmation.
            try {
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(),
                        Collections.singletonList(uri(id)));
                startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_DELETE) reload();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (viewer.getVisibility() == View.VISIBLE) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_BACK:
                    hideViewer();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:          // en hébreu : la suivante est à gauche
                    show(current + 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    show(current - 1);
                    return true;
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_SOFT_LEFT:
                case KeyEvent.KEYCODE_DEL:
                    askDelete();
                    return true;
                default:
                    return super.onKeyDown(keyCode, event);
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
