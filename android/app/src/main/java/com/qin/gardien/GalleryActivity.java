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
 * Grille : flèches + OK pour ouvrir. Photo : ◀ ▶ = suivante, OK ou touche menu = effacer (on redemande avant).
 */
public class GalleryActivity extends KeyActivity {

    private static final int REQ_DELETE = 41;

    /** Photos de l'appareil (DCIM), plus les GIF où qu'ils soient : l'appareil photo n'en fait jamais. */
    static final String WHERE = MediaStore.Images.Media.RELATIVE_PATH + " LIKE ? OR "
            + MediaStore.Images.Media.MIME_TYPE + " = ?";
    static final String[] WHERE_ARGS = {"DCIM/%", "image/gif"};

    private final List<Long> ids = new ArrayList<>();
    private final List<Long> dates = new ArrayList<>();
    private final List<Boolean> gifs = new ArrayList<>();
    private final LruCache<Long, Bitmap> thumbs = new LruCache<>(80);
    private final ExecutorService loader = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());

    private GridView grid;
    private TextView count;
    private TextView empty;
    private LinearLayout info;
    private TextView infoDate;
    private TextView infoPlace;
    private LinearLayout viewer;
    private ImageView photo;
    private TextView photoDate;
    private TextView photoPlace;
    private Button delete;
    private int current = -1;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return ids.size(); }
        @Override public Object getItem(int i) { return ids.get(i); }
        @Override public long getItemId(int i) { return ids.get(i); }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            FrameLayout v = convert instanceof FrameLayout ? (FrameLayout) convert : cell();
            int width = grid.getWidth() > 0 ? grid.getWidth() : getResources().getDisplayMetrics().widthPixels;
            int size = (width - dp(16)) / 3;
            v.setLayoutParams(new GridView.LayoutParams(size, size));
            ImageView iv = (ImageView) v.getChildAt(0);
            v.getChildAt(1).setVisibility(gifs.get(pos) ? View.VISIBLE : View.GONE);
            long id = ids.get(pos);
            iv.setTag(id);
            Bitmap b = thumbs.get(id);
            iv.setImageBitmap(b);
            if (b == null) {
                loader.execute(() -> {
                    Bitmap t = thumbnail(id);
                    if (t == null) return;
                    main.post(() -> {
                        thumbs.put(id, t);
                        if (Long.valueOf(id).equals(iv.getTag())) iv.setImageBitmap(t);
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
        LinearLayout root = Ui.column(this);

        LinearLayout head = Ui.header(this, getString(R.string.gallery_app), "");
        head.removeViewAt(1);
        count = Ui.pill(this, "", Ui.SURFACE, Ui.SUB);
        head.addView(count);
        root.addView(head);

        empty = Ui.text(this, getString(R.string.gallery_empty), 14.5f, Ui.SUB);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(40), 0, 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);

        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(2));
        grid.setVerticalSpacing(dp(2));
        grid.setPadding(dp(6), 0, dp(6), 0);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(Ui.photoSelector(this));
        grid.setDrawSelectorOnTop(true);
        Ui.scrollBar(grid);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> show(pos));
        grid.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) { describe(pos); }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Date et numéro de la photo choisie
        info = new LinearLayout(this);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setBackground(Ui.shape(this, Ui.SURFACE, 11));
        info.setPadding(dp(11), 0, dp(11), 0);
        infoDate = Ui.text(this, "", 12.5f, Ui.TEXT);
        info.addView(infoDate, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        infoPlace = Ui.text(this, "", 12.5f, Ui.SUB);
        info.addView(infoPlace);
        info.setVisibility(View.GONE);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(37));
        fl.setMargins(dp(8), dp(4), dp(8), dp(8));
        root.addView(info, fl);
        frame.addView(root);

        viewer = photoPage();
        frame.addView(viewer);
        setContentView(frame);
    }

    /** Une case : la photo, un petit vide autour pour le cadre doré, « GIF » en bas. */
    private FrameLayout cell() {
        FrameLayout v = new FrameLayout(this);
        v.setPadding(dp(4), dp(4), dp(4), dp(4));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.shape(this, Ui.SURFACE, 6));
        iv.setClipToOutline(true);
        v.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        TextView gif = Ui.text(this, "GIF", 10, Ui.NIGHT.text);
        gif.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        gif.setGravity(Gravity.CENTER);
        gif.setBackground(Ui.shape(this, Ui.alpha(Ui.NIGHT.bar, 0xD9), 4));
        gif.setPadding(dp(5), 0, dp(5), 0);
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(17),
                Gravity.BOTTOM | Gravity.START);
        gl.setMargins(dp(4), 0, dp(4), dp(4));
        v.addView(gif, gl);
        return v;
    }

    /** Une photo en grand, sur fond noir : la date en haut, « מחיקה » en bas, rien sur la photo. */
    private LinearLayout photoPage() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(Color.BLACK);
        v.setVisibility(View.GONE);
        v.setClickable(true);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.NIGHT.bar);
        top.setPadding(dp(11), 0, dp(11), 0);
        photoDate = Ui.text(this, "", 12.5f, Ui.NIGHT.text);
        top.addView(photoDate, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        photoPlace = Ui.text(this, "", 12, Ui.NIGHT.sub);
        top.addView(photoPlace);
        v.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(31)));
        photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.addView(photo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(Ui.NIGHT.bar);
        bottom.setPadding(dp(11), 0, dp(6), 0);
        TextView hint = Ui.text(this, "◀ ▶ " + getString(R.string.photo_word), 12, Ui.NIGHT.sub);
        bottom.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        delete = Ui.button(this, getString(R.string.photo_delete), Ui.RED);
        delete.setBackground(Ui.dangerBg(this, 999));
        delete.setTextColor(Ui.NIGHT.redText);
        Ui.iconText(delete, R.drawable.ic_delete, Ui.NIGHT.redText, 14);
        delete.setPadding(dp(18), 0, dp(18), 0);
        delete.setOnClickListener(x -> askDelete());
        bottom.addView(delete, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
        v.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        return v;
    }

    private void describe(int pos) {
        if (pos < 0 || pos >= ids.size()) return;
        infoDate.setText(dateText(pos));
        infoPlace.setText(placeText(pos));
    }

    private String dateText(int pos) {
        return new SimpleDateFormat("d MMMM yyyy · H:mm", Locale.getDefault()).format(new Date(dates.get(pos)));
    }

    private String placeText(int pos) {
        return "\u200E" + (pos + 1) + " / " + ids.size();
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
            List<Boolean> moving = new ArrayList<>();
            try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN,
                            MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.MIME_TYPE},
                    WHERE, WHERE_ARGS,
                    MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext()) {
                    got.add(c.getLong(0));
                    long t = c.getLong(1);
                    when.add(t > 0 ? t : c.getLong(2) * 1000L);
                    moving.add("image/gif".equals(c.getString(3)));
                }
            } catch (RuntimeException ignored) {
            }
            main.post(() -> {
                ids.clear();
                ids.addAll(got);
                dates.clear();
                dates.addAll(when);
                gifs.clear();
                gifs.addAll(moving);
                adapter.notifyDataSetChanged();
                count.setText(String.valueOf(ids.size()));
                empty.setVisibility(ids.isEmpty() ? View.VISIBLE : View.GONE);
                info.setVisibility(ids.isEmpty() ? View.GONE : View.VISIBLE);
                describe(Math.max(0, grid.getSelectedItemPosition()));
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
        photoDate.setText(dateText(pos));
        photoPlace.setText(placeText(pos));
        viewer.setVisibility(View.VISIBLE);
        delete.requestFocus();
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
        Ui.confirm(this, getString(R.string.photo_delete_q), getString(R.string.photo_delete_detail),
                getString(R.string.photo_delete), Ui.RED, () -> delete(id));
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
