package com.qin.gardien;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * « Claude » : une seule page, claude.ai. Ce n'est pas un navigateur : pas d'adresse à taper, et
 * tout lien vers un autre site est refusé (le filtre le bloquerait de toute façon).
 *
 * Aux touches : les flèches déplacent un pointeur (au bord, la page défile), OK = toucher,
 * * et # = monter / descendre, Retour = page d'avant. Un champ de texte s'écrit dans notre
 * fenêtre de saisie, avec les touches du Qin, tactile bloqué ou non.
 * ContentGuardService surveille cette page comme une appli extérieure (voir « front »).
 * ChatGptActivity reprend tout cela pour chatgpt.com.
 */
public class ClaudeActivity extends KeyActivity {

    static final String HOME = "https://claude.ai/new";
    /** Seules pages affichées, sous-domaines compris. */
    static final Set<String> SITES = new HashSet<>(Arrays.asList("claude.ai", "claude.com", "anthropic.com"));

    /** La page (Claude ou ChatGPT) qui est devant : son texte est surveillé, bien qu'elle soit dans notre appli. */
    static volatile ClaudeActivity front;
    /** Contenu bloqué : ne pas rouvrir la même conversation. */
    volatile boolean startOver;

    // ---- ce qui change d'un site à l'autre
    String home() { return HOME; }
    Set<String> sites() { return SITES; }
    String micHost() { return "claude.ai"; }
    int loadingText() { return R.string.claude_loading; }
    int onlyText() { return R.string.claude_only; }
    int writeText() { return R.string.claude_write; }
    /** La page est ouverte ou quittée (pour le lien de connexion reçu par e-mail). */
    void seen() { Policy.claudeSeen(this); }

    /** Le champ actif, s'il est sous le point touché (ou n'importe où si x < 0). */
    private static final String JS_FIELD = "(function(x,y){var e=document.activeElement;"
            + "if(!e)return null;var t=(e.tagName||'').toLowerCase(),k=(e.type||'').toLowerCase();"
            + "var ok=e.isContentEditable||t=='textarea'||(t=='input'&&/^(text|email|search|tel|url|number|password|)$/.test(k));"
            + "if(!ok||e.disabled||e.readOnly)return null;"
            + "if(x>=0){var r=e.getBoundingClientRect(),a=x*innerWidth,b=y*innerHeight;"
            + "if(a<r.left||a>r.right||b<r.top||b>r.bottom)return null;}"
            + "return {text:e.isContentEditable?e.innerText.trim():e.value,latin:k=='email'||k=='url'||k=='password',"
            + "digits:k=='tel'||k=='number'||e.inputMode=='numeric'||e.autocomplete=='one-time-code'};})";

    /** Remplace le texte du champ comme une vraie frappe, puis donne la place du bouton d'envoi. */
    private static final String JS_WRITE = "(function(s){var e=document.activeElement;if(!e)return null;"
            + "if(e.isContentEditable){var g=getSelection(),r=document.createRange();r.selectNodeContents(e);"
            + "g.removeAllRanges();g.addRange(r);}else if(e.select)e.select();"
            + "if(s)document.execCommand('insertText',false,s);else document.execCommand('delete');"
            + "return true;})";
    private static final String JS_BUTTON = "(function(){var e=document.activeElement,p=e;if(!e)return null;"
            + "for(var i=0;i<8&&p;i++,p=p.parentElement){"
            + "var l=[].filter.call(p.querySelectorAll('button'),function(b){var r=b.getBoundingClientRect();"
            + "return !b.disabled&&r.width>0&&r.bottom>0&&r.bottom<=innerHeight+1;});"
            + "var s=l.filter(function(b){return b.type=='submit'&&b.form||/send|envoyer|submit/i.test((b.getAttribute('aria-label')||'')+' '+(b.getAttribute('data-testid')||''));});"
            + "if(s.length){var q=s[s.length-1].getBoundingClientRect();"
            + "return {x:(q.left+q.width/2)/innerWidth,y:(q.top+q.height/2)/innerHeight};}}return null;})()";

    /** Retient les micros ouverts par la page, pour pouvoir les fermer quand on la quitte. */
    private static final String JS_MIC = "(function(){var m=navigator.mediaDevices;if(!m||window.__qinMic)return;"
            + "var l=window.__qinMic=[],g=m.getUserMedia.bind(m);"
            + "m.getUserMedia=function(c){return g(c).then(function(s){l.push(s);return s;});};})()";
    private static final String JS_MIC_STOP = "(function(){var l=window.__qinMic;if(!l)return false;"
            + "l.splice(0).forEach(function(s){s.getTracks().forEach(function(t){t.stop();});});return true;})()";

    /** La page a reçu le micro depuis son ouverture. */
    private boolean micGiven;

    private WebView web;
    private Pointer pointer;
    private TextView status;
    private boolean failed;
    private boolean writing;

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (linkRefused(getIntent())) {
            finish();
            return;
        }
        FrameLayout root = new FrameLayout(this);
        try {
            web = new PageView(this);
        } catch (RuntimeException e) {                 // composant WebView absent ou en mise à jour
            Toast.makeText(this, R.string.claude_offline, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        web.setBackgroundColor(Ui.BG);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);  // réponses vocales
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Mic());
        GestureDetector taps = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                tapped(e.getX(), e.getY());
                return false;
            }
        });
        web.setOnTouchListener((v, e) -> {
            taps.onTouchEvent(e);
            return false;
        });
        root.addView(web, match());

        status = Ui.text(this, getString(loadingText()), 15, Ui.TEXT);
        status.setGravity(Gravity.CENTER);
        status.setBackgroundColor(Ui.BG);
        status.setPadding(dp(24), 0, dp(24), 0);
        status.setOnClickListener(v -> retry());
        root.addView(status, match());

        pointer = new Pointer(this);
        root.addView(pointer, match());
        setContentView(root);
        web.requestFocus();
        load(getIntent());
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Claude rangé dans מתקדם : un lien ne doit pas l'ouvrir sans le code (sauf connexion en cours). */
    boolean linkRefused(Intent i) {
        if (i.getData() == null) return false;
        if (Policy.usable(this, PlayStoreActivity.CLAUDE)) {      // la vraie appli est là : le lien est pour elle
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, i.getData()).setPackage(PlayStoreActivity.CLAUDE));
                return true;
            } catch (RuntimeException ignored) {
            }
        }
        if (Policy.claudeLinkAllowed(this)) return false;
        startActivity(new Intent(this, PinActivity.class)
                .putExtra(PinActivity.EXTRA_TARGET, PinActivity.TARGET_VAULT));
        return true;
    }

    /** Ouvre le lien reçu (lien de connexion dans un e-mail), sinon l'accueil de Claude. */
    private void load(Intent i) {
        startOver = false;      // une nouvelle page remplace déjà celle qui a été bloquée
        String html = BuildConfig.DEBUG ? i.getStringExtra("html") : null;      // tests sur émulateur
        if (html != null) {
            web.loadDataWithBaseURL("https://" + micHost() + "/", html, "text/html", "utf-8", null);
            return;
        }
        String url = i.getDataString();
        web.loadUrl(allowedPage(url, sites()) ? url : home());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (linkRefused(i)) {
            finish();
            return;
        }
        setIntent(i);
        if (web != null && (i.getData() != null || i.hasExtra("html"))) load(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web == null || isFinishing()) return;
        front = this;
        seen();
        web.onResume();
        if (startOver) {
            startOver = false;
            web.loadUrl(home());
        }
    }

    @Override
    protected void onPause() {
        if (front == this) {
            seen();
            front = null;
        }
        if (web != null) {
            stopMic();
            web.onPause();
            CookieManager.getInstance().flush();       // rester connecté après un redémarrage
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Une page de Claude, et rien d'autre (pur, testable). */
    static boolean allowedPage(String url) {
        return allowedPage(url, SITES);
    }

    static boolean allowedPage(String url, Set<String> sites) {
        if (url == null) return false;
        try {
            URI u = new URI(url);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                    && u.getUserInfo() == null
                    && FilterVpnService.matches(u.getHost().toLowerCase(Locale.ROOT), sites);
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ la page

    /** Le clavier du système ne s'y branche pas : on écrit dans notre fenêtre de saisie. */
    private static final class PageView extends WebView {
        PageView(Context c) {
            super(c);
        }

        @Override
        public android.view.inputmethod.InputConnection onCreateInputConnection(
                android.view.inputmethod.EditorInfo out) {
            return null;
        }

        @Override
        public boolean onCheckIsTextEditor() {
            return false;
        }
    }

    private final class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            if (!r.isForMainFrame() || allowedPage(r.getUrl().toString(), sites())) return false;
            Toast.makeText(ClaudeActivity.this, onlyText(), Toast.LENGTH_SHORT).show();
            return true;
        }

        @Override
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
            failed = false;
            v.evaluateJavascript(JS_MIC, null);
        }

        @Override
        public void onPageCommitVisible(WebView v, String url) {
            if (!failed) status.setVisibility(View.GONE);
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame()) return;
            failed = true;
            status.setText(R.string.claude_offline);
            status.setVisibility(View.VISIBLE);
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            finish();                                  // mémoire pleine : on ferme la page, pas l'appli
            return true;
        }
    }

    /** Le micro, et rien d'autre (pas de caméra), pour claude.ai (ou chatgpt.com, dans sa page) seulement. */
    private final class Mic extends WebChromeClient {
        @Override
        public void onPermissionRequest(PermissionRequest r) {
            boolean wanted = Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
            if (!wanted || front != ClaudeActivity.this || !micSite(r.getOrigin().toString(), micHost())) {
                r.deny();
                return;
            }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                Policy.grantPhonePermissions(ClaudeActivity.this);
            }
            micGiven = true;
            r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        }
    }

    /** Site qui a droit au micro (pur, testable). */
    static boolean micSite(String origin, String host) {
        return allowedPage(origin, java.util.Collections.singleton(host)) && host.equalsIgnoreCase(URI.create(origin).getHost());
    }

    /** On quitte la page : elle ne doit plus écouter. */
    private void stopMic() {
        if (!micGiven) return;
        micGiven = false;
        web.evaluateJavascript(JS_MIC_STOP, r -> {
            if (web != null && !"true".equals(r)) web.reload();      // au doute, on ferme tout
        });
    }

    private void retry() {
        if (!failed) return;
        failed = false;
        status.setText(loadingText());
        web.reload();
    }

    // ------------------------------------------------------------------ les touches

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (web == null) return super.dispatchKeyEvent(e);
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_STAR: if (down) scroll(3); return true;
            case KeyEvent.KEYCODE_POUND: if (down) scroll(-3); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (down && e.getRepeatCount() == 0) press();
                return true;
            default:
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            if (down && e.getRepeatCount() == 0) write(-1, -1);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private void move(int dx, int dy, int repeat) {
        float step = dp(Math.min(10 + repeat * 2, 30));
        float x = pointer.x + dx * step, y = pointer.y + dy * step;
        if (y < 0 || y > web.getHeight() - 1) scroll(-dy);
        pointer.to(x, y);
    }

    /** Molette à la place du pointeur : fait défiler la zone qui est dessous (positif = vers le haut). */
    private void scroll(float notches) {
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
        p.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
        c.x = pointer.x;
        c.y = pointer.y;
        c.setAxisValue(MotionEvent.AXIS_VSCROLL, notches);
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1,
                new MotionEvent.PointerProperties[]{p}, new MotionEvent.PointerCoords[]{c},
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(e);
        e.recycle();
    }

    /** OK : un vrai toucher à la place du pointeur (marche aussi quand le tactile est bloqué). */
    private void press() {
        if (failed) {
            retry();
            return;
        }
        long now = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, pointer.x, pointer.y, 0);
        MotionEvent u = MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, pointer.x, pointer.y, 0);
        d.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        u.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(d);
        web.dispatchTouchEvent(u);
        d.recycle();
        u.recycle();
    }

    // ------------------------------------------------------------------ écrire

    private void tapped(float x, float y) {
        float fx = x / Math.max(1, web.getWidth()), fy = y / Math.max(1, web.getHeight());
        web.postDelayed(() -> write(fx, fy), 350);     // le temps que la page donne la main au champ
    }

    /** Si un champ de texte est choisi, ouvre notre fenêtre de saisie avec ce qu'il contient. */
    private void write(float x, float y) {
        if (web == null || writing || isFinishing()) return;
        web.evaluateJavascript(JS_FIELD + "(" + x + "," + y + ")", r -> {
            JSONObject field = json(r);
            if (field == null || web == null || writing || isFinishing()) return;
            writing = true;
            Ui.prompt(this, getString(writeText()), field.optString("text"),
                    field.optBoolean("digits") ? MultiTap.DIGITS : field.optBoolean("latin") ? MultiTap.LATIN : MultiTap.HEBREW, this::written)
                    .setOnDismissListener(d -> {
                        writing = false;
                        MultiTap.hideKeyboardMode(this);
                    });
        });
    }

    private void written(String text) {
        web.requestFocus();
        web.postDelayed(() -> {
            if (web == null) return;
            web.evaluateJavascript(JS_WRITE + "(" + JSONObject.quote(text) + ")", r ->
                    // Le bouton d'envoi s'allume juste après : le pointeur y va, il reste à faire OK.
                    pointer.postDelayed(this::pointAtSend, 400));
        }, 200);
    }

    private void pointAtSend() {
        if (web == null) return;
        web.evaluateJavascript(JS_BUTTON, r -> {
            JSONObject at = json(r);
            if (at == null || web == null) return;
            pointer.to((float) at.optDouble("x") * web.getWidth(), (float) at.optDouble("y") * web.getHeight());
        });
    }

    private static JSONObject json(String r) {
        try {
            return r == null || !r.startsWith("{") ? null : new JSONObject(r);
        } catch (JSONException e) {
            return null;
        }
    }

    /** La flèche dorée. Elle ne prend jamais les doigts : tout passe à la page dessous. */
    private static final class Pointer extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        float x, y;

        Pointer(Context c) {
            super(c);
            float u = AppGrid.dp(c, 1);
            arrow.moveTo(0, 0);
            arrow.lineTo(0, 19 * u);
            arrow.lineTo(5 * u, 14.5f * u);
            arrow.lineTo(12.5f * u, 14 * u);
            arrow.close();
            fill.setColor(0xFFF5C451);
            edge.setColor(0xFF10162A);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(1.5f * u);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (ow == 0) to(w / 2f, h / 2f);
            else to(x, y);
        }

        void to(float nx, float ny) {
            x = Math.max(0, Math.min(nx, getWidth() - 1));
            y = Math.max(0, Math.min(ny, getHeight() - 1));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            c.translate(x, y);
            c.drawPath(arrow, fill);
            c.drawPath(arrow, edge);
        }
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
