package com.qin.gardien;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/**
 * « מצלמה » : une caméra toute simple. OK = photo (gardée dans DCIM/Camera), * = caméra de
 * devant / de derrière, # = notre galerie. Pas d'aperçu de la dernière photo, pas de partage,
 * pas de réglages. Sert aussi aux applis qui demandent une photo (Clalit, WhatsApp…).
 */
public class CameraActivity extends KeyActivity implements TextureView.SurfaceTextureListener {

    private static final int REQ_CAMERA = 31;

    private TextureView view;
    private FrameLayout frame;
    private View flash;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler bg;
    private Size preview;
    private int sensorOrientation;
    private boolean front;
    private boolean hasFront;
    private boolean busy;

    /** Appelée par une autre appli pour une photo : on rend la photo au lieu de la garder. */
    private boolean forResult() {
        return MediaStore.ACTION_IMAGE_CAPTURE.equals(getIntent().getAction());
    }

    /** Page pleine, déjà écrite en grand : au-delà, les boutons du bas sortiraient de l'écran. */
    @Override
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[1];
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        // L'aperçu tout seul : rien n'est posé dessus.
        frame = new FrameLayout(this);
        view = new TextureView(this);
        frame.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        flash = new View(this);
        flash.setBackgroundColor(Color.WHITE);
        flash.setAlpha(0f);
        frame.addView(flash, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Les boutons, avec leur touche : # galerie, OK photo, * caméra de devant
        LinearLayout bar = new LinearLayout(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.NIGHT.bar);
        LinearLayout other = button(R.drawable.ic_camera_front, "*", R.string.camera_front, v -> switchCamera());
        LinearLayout photos = button(R.drawable.ic_gallery_app, "#", R.string.gallery_app, v -> openGallery());
        if (forResult()) photos.setVisibility(View.INVISIBLE);
        bar.addView(photos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        View shutter = new View(this);
        shutter.setBackground(shutterRing());
        shutter.setOnClickListener(v -> take());
        shutter.setFocusable(false);
        middle.addView(shutter, new LinearLayout.LayoutParams(dp(58), dp(58)));
        middle.addView(caption("OK", R.string.camera_take, Ui.NIGHT.gold));
        bar.addView(middle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(other, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(88)));
        setContentView(root);
    }

    /** Déclencheur : anneau doré, puis anneau blanc autour d'un rond gris. */
    private Drawable shutterRing() {
        GradientDrawable gold = Ui.circle(Color.TRANSPARENT);
        gold.setStroke(dp(2), Ui.NIGHT.gold);
        GradientDrawable white = Ui.circle(0x33FFFFFF);
        white.setStroke(dp(3), Color.WHITE);
        LayerDrawable d = new LayerDrawable(new Drawable[]{gold, white});
        d.setLayerInset(1, dp(4), dp(4), dp(4), dp(4));
        return d;
    }

    private LinearLayout button(int icon, String key, int label, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setOnClickListener(click);
        // Bouton pour le doigt seulement : sélectionné, il prendrait la touche OK à la photo.
        v.setFocusable(false);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.tintedIcon(this, icon, Ui.NIGHT.cardOn, Ui.NIGHT.text));
        v.addView(iv, new LinearLayout.LayoutParams(dp(37), dp(37)));
        v.addView(caption(key, label, Ui.NIGHT.text));
        return v;
    }

    /** [touche] nom du bouton. */
    private LinearLayout caption(String key, int label, int color) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, dp(4), 0, 0);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(17));
        kl.setMarginEnd(dp(4));
        h.addView(Ui.keyCap(this, key, Ui.NIGHT), kl);
        TextView t = Ui.text(this, getString(label), 12, color);
        t.setSingleLine(true);
        h.addView(t);
        return h;
    }

    private void switchCamera() {
        if (!hasFront) return;
        front = !front;
        close();
        open();
    }

    private void openGallery() {
        if (!forResult()) startActivity(new Intent(this, GalleryActivity.class));
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Policy.grantPhonePermissions(this);
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        super.onRequestPermissionsResult(code, p, results);
        if (code == REQ_CAMERA && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) start();
    }

    private void start() {
        if (thread == null) {
            thread = new HandlerThread("camera");
            thread.start();
            bg = new Handler(thread.getLooper());
        }
        if (view.isAvailable()) open();
        else view.setSurfaceTextureListener(this);
    }

    @Override
    protected void onPause() {
        close();
        if (thread != null) {
            thread.quitSafely();
            thread = null;
            bg = null;
        }
        super.onPause();
    }

    // ------------------------------------------------------------ caméra

    private void open() {
        if (bg == null) return;
        CameraManager m = getSystemService(CameraManager.class);
        try {
            String id = null;
            hasFront = false;
            for (String c : m.getCameraIdList()) {
                Integer f = m.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                boolean isFront = f != null && f == CameraCharacteristics.LENS_FACING_FRONT;
                if (isFront) hasFront = true;
                if (id == null && isFront == front) id = c;
            }
            if (id == null) {
                front = false;
                id = m.getCameraIdList()[0];
            }
            CameraCharacteristics ch = m.getCameraCharacteristics(id);
            Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = so == null ? 90 : so;
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size jpeg = largest(map.getOutputSizes(ImageFormat.JPEG), 4000);
            preview = choosePreview(map.getOutputSizes(SurfaceTexture.class), jpeg);
            reader = ImageReader.newInstance(jpeg.getWidth(), jpeg.getHeight(), ImageFormat.JPEG, 2);
            reader.setOnImageAvailableListener(this::onJpeg, bg);
            fitPreview();
            m.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice c) { camera = c; startPreview(); }
                @Override public void onDisconnected(CameraDevice c) { c.close(); camera = null; }
                @Override public void onError(CameraDevice c, int error) {
                    c.close();
                    camera = null;
                    runOnUiThread(() -> Toast.makeText(CameraActivity.this, R.string.camera_unavailable,
                            Toast.LENGTH_LONG).show());
                }
            }, bg);
        } catch (CameraAccessException | RuntimeException e) {
            Toast.makeText(this, R.string.camera_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void close() {
        try {
            if (session != null) session.close();
        } catch (RuntimeException ignored) {
        }
        session = null;
        if (camera != null) camera.close();
        camera = null;
        if (reader != null) reader.close();
        reader = null;
    }

    /** La plus grande taille dont le grand côté ne dépasse pas max (pur, testable). */
    static Size largest(Size[] sizes, int max) {
        Size best = null;
        for (Size s : sizes) {
            if (Math.max(s.getWidth(), s.getHeight()) > max) continue;
            if (best == null || (long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight()) best = s;
        }
        return best != null ? best : sizes[0];
    }

    /** Aperçu : même forme que la photo, au plus 1280 de large (pur, testable). */
    static Size choosePreview(Size[] sizes, Size jpeg) {
        Size best = null;
        for (Size s : sizes) {
            if (s.getWidth() > 1280 || s.getHeight() > 1280) continue;
            if ((long) s.getWidth() * jpeg.getHeight() != (long) s.getHeight() * jpeg.getWidth()) continue;
            if (best == null || s.getWidth() > best.getWidth()) best = s;
        }
        if (best != null) return best;
        for (Size s : sizes) {
            if (s.getWidth() <= 1280 && s.getHeight() <= 1280 && (best == null || s.getWidth() > best.getWidth())) best = s;
        }
        return best != null ? best : sizes[0];
    }

    /** Écran en hauteur : l'aperçu (en largeur pour le capteur) est tourné, on garde ses proportions. */
    private void fitPreview() {
        runOnUiThread(() -> {
            // Toute la photo est visible, au-dessus de la barre.
            float shape = (float) Math.max(preview.getWidth(), preview.getHeight())
                    / Math.min(preview.getWidth(), preview.getHeight());
            int maxW = frame.getWidth() > 0 ? frame.getWidth() : getResources().getDisplayMetrics().widthPixels;
            int maxH = frame.getHeight() > 0 ? frame.getHeight() : Math.round(maxW * shape);
            int w = Math.min(maxW, Math.round(maxH / shape));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, Math.round(w * shape), Gravity.CENTER);
            view.setLayoutParams(lp);
        });
    }

    private void startPreview() {
        try {
            SurfaceTexture st = view.getSurfaceTexture();
            if (st == null || camera == null) return;
            st.setDefaultBufferSize(preview.getWidth(), preview.getHeight());
            Surface s = new Surface(st);
            CaptureRequest.Builder pb = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            pb.addTarget(s);
            pb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Arrays.asList(s, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession ss) {
                    session = ss;
                    try {
                        ss.setRepeatingRequest(pb.build(), null, bg);
                    } catch (CameraAccessException | RuntimeException ignored) {
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession ss) {
                    runOnUiThread(() -> Toast.makeText(CameraActivity.this, R.string.camera_unavailable,
                            Toast.LENGTH_LONG).show());
                }
            }, bg);
        } catch (CameraAccessException | RuntimeException e) {
            runOnUiThread(() -> Toast.makeText(this, R.string.camera_unavailable, Toast.LENGTH_LONG).show());
        }
    }

    private void take() {
        if (session == null || camera == null || busy) return;
        busy = true;
        try {
            CaptureRequest.Builder b = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(reader.getSurface());
            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            b.set(CaptureRequest.JPEG_ORIENTATION, sensorOrientation);   // téléphone toujours en hauteur
            b.set(CaptureRequest.JPEG_QUALITY, (byte) 92);
            session.capture(b.build(), null, bg);
            flash.setAlpha(0.8f);
            flash.animate().alpha(0f).setDuration(250).start();
        } catch (CameraAccessException | RuntimeException e) {
            busy = false;
        }
    }

    private void onJpeg(ImageReader r) {
        byte[] bytes;
        try (Image img = r.acquireLatestImage()) {
            if (img == null) {
                busy = false;
                return;
            }
            ByteBuffer buf = img.getPlanes()[0].getBuffer();
            bytes = new byte[buf.remaining()];
            buf.get(bytes);
        }
        if (forResult()) {
            deliver(bytes);
            return;
        }
        boolean ok = save(bytes);
        busy = false;
        runOnUiThread(() -> Toast.makeText(this, ok ? R.string.photo_saved : R.string.camera_unavailable,
                Toast.LENGTH_SHORT).show());
    }

    /** Dans DCIM/Camera, comme l'appareil photo d'origine. */
    private boolean save(byte[] jpeg) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME,
                "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return false;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                out.write(jpeg);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, done, null, null);
            return true;
        } catch (Exception e) {
            if (uri != null) {
                try {
                    getContentResolver().delete(uri, null, null);
                } catch (RuntimeException ignored) {
                }
            }
            return false;
        }
    }

    /** Une autre appli a demandé une photo : on la lui donne, et c'est tout. */
    private void deliver(byte[] jpeg) {
        Uri out = getIntent().getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        Intent data = new Intent();
        try {
            if (out != null) {
                try (OutputStream o = getContentResolver().openOutputStream(out)) {
                    o.write(jpeg);
                }
            } else {
                BitmapFactory.Options opt = new BitmapFactory.Options();
                opt.inSampleSize = 8;
                Bitmap small = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, opt);
                data.putExtra("data", small);
            }
            setResult(RESULT_OK, data);
        } catch (Exception e) {
            setResult(RESULT_CANCELED);
        }
        runOnUiThread(this::finish);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (event.getRepeatCount() > 0) return super.onKeyDown(keyCode, event);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_CAMERA:
            case KeyEvent.KEYCODE_5:
                take();
                return true;
            case KeyEvent.KEYCODE_STAR:
                switchCamera();
                return true;
            case KeyEvent.KEYCODE_POUND:
                openGallery();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    // ------------------------------------------------------------ TextureView

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { open(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
}
