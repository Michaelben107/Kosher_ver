package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Composer un numéro : grand affichage, grand clavier tactile, gros bouton vert « חייג ».
 * Touches du téléphone : chiffres = taper, verte ou OK = appeler, Retour = effacer puis sortir.
 */
public class DialerActivity extends KeyActivity {

    private final StringBuilder number = new StringBuilder();
    private TextView display;
    private TextView nameLine;

    /** Contacts du téléphone (nom + numéro), pour la recherche par touches (T9). */
    private final java.util.List<String[]> contacts = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.List<String[]> results = new java.util.ArrayList<>();
    private android.widget.ListView resultList;
    private final android.widget.BaseAdapter resultAdapter = new android.widget.BaseAdapter() {
        @Override public int getCount() { return results.size(); }
        @Override public Object getItem(int i) { return results.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row = convert instanceof LinearLayout ? (LinearLayout) convert
                    : Ui.bigRow(Ui.personRow(DialerActivity.this, 42));
            String[] c = results.get(pos);
            Ui.setAvatar((TextView) row.getChildAt(0), c[0]);
            Ui.rowTitle(row).setText(c[0]);
            Ui.rowUnder(row).setText(Ui.markDigits(c[1], number.toString()));
            Ui.rowUnder(row).setTextDirection(View.TEXT_DIRECTION_LTR);
            return row;
        }
    };

    /** Page pleine, déjà écrite en grand : au-delà, les boutons du bas sortiraient de l'écran. */
    @Override
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[1];
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setPadding(dp(8), dp(6), dp(8), dp(4));

        // Appel en cours : « חזרה לשיחה » tout en haut
        CallBanner back = new CallBanner(this);     // ▲ depuis les boutons du haut, puis OK = retour à l'appel
        root.addView(back, bannerParams());
        // Appel manqué : bien visible dès qu'on ouvre le téléphone (OK ou toucher = journal d'appels)
        missedBanner = new MissedBanner(this);
        root.addView(missedBanner, bannerParams());

        // En haut : יומן שיחות / אנשי קשר
        LinearLayout top = new LinearLayout(this);
        logButton = chip(R.string.call_log, R.drawable.ic_clock);
        logButton.setOnClickListener(v -> startActivity(new Intent(this, CallLogActivity.class)));
        Button contacts = chip(R.string.soft_contacts, R.drawable.ic_person);
        contacts.setOnClickListener(v -> openContacts());
        // Avec les flèches : ▲ = ces deux boutons, ◀ ▶ entre eux, OK = ouvrir ; ▼ = revenir sur « חייג ».
        top.addView(logButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        second.setMarginStart(dp(6));
        top.addView(contacts, second);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        // Le numéro, en grand, avec ⌫
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(4), 0, dp(4), 0);
        display = Ui.text(this, "", 25, Ui.TEXT);
        display.setGravity(Gravity.CENTER);
        display.setSingleLine(true);
        display.setTypeface(Ui.medium());
        display.setEllipsize(android.text.TextUtils.TruncateAt.START);   // très long : on voit la fin
        display.setIncludeFontPadding(false);
        line.addView(display, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.ImageView del = new android.widget.ImageView(this);
        del.setImageResource(R.drawable.ic_backspace);
        del.setColorFilter(Ui.SUB);
        del.setPadding(dp(8), dp(6), dp(8), dp(6));
        del.setBackground(Ui.flatBg(this, 8));
        del.setContentDescription("⌫");
        del.setFocusable(false);
        del.setOnClickListener(v -> erase());
        del.setOnLongClickListener(v -> {
            number.setLength(0);
            refresh();
            return true;
        });
        line.addView(del, new LinearLayout.LayoutParams(dp(46), dp(40)));
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        // « 3 תוצאות », ou le nom du numéro tapé
        nameLine = Ui.sectionText(this, "");
        nameLine.setTextSize(16);
        root.addView(nameLine);

        // Contacts trouvés par les touches (ex. 2-2-2 = דוד) : flèche bas pour choisir, OK / verte pour appeler.
        // La liste prend la place libre : « חייג » reste toujours visible en bas.
        resultList = new android.widget.ListView(this);
        Ui.styleList(resultList);
        resultList.setPadding(0, 0, 0, dp(4));
        resultList.setAdapter(resultAdapter);
        resultList.setVisibility(View.GONE);
        resultList.setOnItemClickListener((p, v, pos, id) -> {
            if (Calls.placeCall(this, results.get(pos)[1])) finish();
        });
        root.addView(resultList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        new Thread(this::loadContacts, "contacts").start();

        space = new View(this);
        root.addView(space, new LinearLayout.LayoutParams(0, 0, 1f));
        pad = Keypad.build(this, 44, 6, this::type);
        for (int r = 0; r < pad.getChildCount(); r++) {          // au doigt aussi : appui long = חיוג מהיר
            LinearLayout keys = (LinearLayout) pad.getChildAt(r);
            for (int k = 0; k < keys.getChildCount(); k++) {
                String key = ((Button) keys.getChildAt(k)).getText().toString();
                if (!SpeedDial.isKey(key)) continue;
                keys.getChildAt(k).setOnLongClickListener(v -> {
                    if (number.length() > 0 || Calls.ongoing() != null) return false;
                    type(key.charAt(0));
                    speedDial();
                    return true;
                });
            }
        }
        root.addView(pad);

        Button call = Ui.button(this, getString(R.string.call_dial), Ui.GREEN);
        call.setTextSize(19);
        Ui.iconText(call, R.drawable.ic_call, Ui.WHITE, 28);
        call.setOnClickListener(v -> call());
        callButton = call;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42 + 2 * Ui.RING));
        cl.topMargin = dp(4);
        cl.setMarginStart(-dp(Ui.RING));
        cl.setMarginEnd(-dp(Ui.RING));
        root.addView(call, cl);
        root.setClipToPadding(false);

        setContentView(root);
        fromIntent(getIntent());
    }

    private Button chip(int text, int icon) {
        Button b = Ui.button(this, getString(text), Ui.SURFACE);
        b.setTextSize(15);
        Ui.iconText(b, icon, Ui.TEXT, 22);
        return b;
    }

    private LinearLayout.LayoutParams bannerParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38 + 2 * Ui.RING));
        lp.setMargins(-dp(Ui.RING), -dp(Ui.RING), -dp(Ui.RING), dp(2));
        return lp;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        fromIntent(intent);
    }

    private void fromIntent(Intent i) {
        Uri data = i == null ? null : i.getData();
        if (data != null && "tel".equals(data.getScheme())) {
            number.setLength(0);
            String n = data.getSchemeSpecificPart();
            if (n != null) number.append(n.replaceAll("[^0-9*#+]", ""));
        }
        refresh();
        // Rien de tapé : « יומן שיחות » est choisi ; un numéro : OK = appeler.
        (number.length() == 0 ? logButton : callButton).requestFocus();
    }

    private void type(char c) {
        if (number.length() >= 30) return;
        number.append(c);
        if (c == '#' && secret()) return;
        refresh();
    }

    /** Codes secrets : *#code# = montrer / cacher מתקדם ; *#code*# = bloquer / débloquer le tactile. */
    private boolean secret() {
        String s = number.toString();
        int kind = Policy.secretKind(s);
        if (kind == Policy.SECRET_NONE) return false;
        String digits = Policy.secretDigits(s);
        boolean pin = Policy.checkPin(this, digits);
        if (kind == Policy.SECRET_ADVANCED && pin) {          // *#code# : ouvre מתקדם (caché du menu)
            number.setLength(0);
            refresh();
            Policy.authorizeSettings(this);
            startActivity(new Intent(this, VaultActivity.class));
            finish();
            return true;
        }
        boolean touch = (kind == Policy.SECRET_ADVANCED && digits.equals(Policy.touchCode(this)))
                || (kind == Policy.SECRET_TOUCH && pin);
        if (!touch) return false;
        number.setLength(0);
        refresh();
        // Code du tactile : bloque (ou rend) le tactile et le volet du haut ensemble.
        boolean lock = !Policy.lockedMode(this);
        Policy.setPref(this, "locked_mode", lock);
        android.widget.Toast.makeText(this, lock ? R.string.secret_locked_on : R.string.secret_locked_off,
                android.widget.Toast.LENGTH_LONG).show();
        return true;
    }

    private void erase() {
        if (number.length() > 0) number.setLength(number.length() - 1);
        refresh();
    }

    private void refresh() {
        boolean none = number.length() == 0;
        display.setText(none ? getString(R.string.dial_hint) : Ui.phone(number.toString()));
        int len = display.length();                 // aussi grand que la ligne le permet
        if (none || len > 16) display.setTextSize(none ? 22 : 20);
        else Ui.fit(display, len <= 12 ? 34 : 26, getResources().getDisplayMetrics().widthPixels - dp(2 * 8 + 2 * 4 + 46));
        display.setTextColor(none ? Ui.SUB : Ui.TEXT);
        display.setTextDirection(none ? View.TEXT_DIRECTION_LOCALE : View.TEXT_DIRECTION_LTR);
        String name = number.length() >= 7 ? Calls.contactName(this, number.toString()) : null;
        typedName = name == null ? "" : name;
        search();
    }

    private void loadContacts() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (android.database.Cursor c = getContentResolver().query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(0), num = c.getString(1);
                if (num == null) continue;
                if (seen.add((name == null ? "" : name) + "|" + num.replaceAll("[^0-9+]", ""))) {
                    contacts.add(new String[]{name == null ? num : name, num});
                }
            }
        } catch (RuntimeException ignored) {
            // pas encore la permission
        }
        runOnUiThread(this::search);
    }

    /** Recherche par touches : nom (T9) ou numéro. */
    private void search() {
        results.clear();
        String typed = number.toString();
        if (!typed.isEmpty()) {
            java.util.List<Object[]> scored = new java.util.ArrayList<>();
            for (String[] c : contacts) {
                int sc = T9.score(c[0], c[1], typed);
                if (sc > 0) scored.add(new Object[]{sc, c});
            }
            scored.sort((a, b) -> Integer.compare((Integer) b[0], (Integer) a[0]));
            for (int i = 0; i < scored.size() && i < 20; i++) results.add((String[]) scored.get(i)[1]);
        }
        resultAdapter.notifyDataSetChanged();
        resultList.setVisibility(results.isEmpty() ? View.GONE : View.VISIBLE);
        nameLine.setText(results.isEmpty() ? typedName : results.size() == 1 ? getString(R.string.dial_result_one)
                : getString(R.string.dial_results, results.size()));
        nameLine.setVisibility(nameLine.length() == 0 ? View.GONE : View.VISIBLE);
        layoutPad();
    }

    /** Clavier à l'écran : caché s'il y a des contacts proposés, ou si le tactile est bloqué. */
    private void layoutPad() {
        if (pad == null) return;
        pad.setVisibility(Policy.touchLocked(this) || !results.isEmpty() ? View.GONE : View.VISIBLE);
        space.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
        boolean banner = missedBanner.getVisibility() == View.VISIBLE || Calls.ongoing() != null;
        Keypad.setKeyHeight(pad, banner ? 36 : 44, banner ? 4 : 6);
    }

    private void call() {
        if (number.length() == 0 && Calls.ongoing() != null) {
            Calls.openCallScreen(this);          // un appel en cours : on y retourne
            return;
        }
        if (number.length() == 0) {
            startActivity(new Intent(this, CallLogActivity.class));   // vide : le journal, comme un Nokia
            return;
        }
        if (Calls.placeCall(this, number.toString())) {
            number.setLength(0);
            refresh();
            finish();
        }
    }

    private void openContacts() {
        startActivity(new Intent(this, ContactsActivity.class));
    }

    private MissedBanner missedBanner;
    private String typedName = "";

    @Override
    protected void onResume() {
        super.onResume();
        new Thread(() -> {
            Calls.Missed m = Calls.missed(getApplicationContext());
            runOnUiThread(() -> showMissed(m));
        }, "missed").start();
    }

    private void showMissed(Calls.Missed m) {
        missedBanner.show(m);
        layoutPad();
    }

    private LinearLayout pad;
    private View space;
    private Button logButton;
    private Button callButton;

    private final android.os.Handler holdHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable holdTimer = this::speedDial;

    private void speedDial() {
        holdHandler.removeCallbacks(holdTimer);
        String key = number.toString();
        if (!SpeedDial.isKey(key)) return;
        number.setLength(0);
        refresh();
        SpeedDial.run(this, key);
        finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        holdHandler.removeCallbacks(holdTimer);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (CallKeysService.digitFor(keyCode) != null) holdHandler.removeCallbacks(holdTimer);
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        String d = CallKeysService.digitFor(keyCode);
        if (d != null) {
            if (event.getRepeatCount() == 0) {
                holdHandler.removeCallbacks(holdTimer);
                type(d.charAt(0));
                // Premier chiffre gardé appuyé (1 à 9) : חיוג מהיר.
                if (SpeedDial.isKey(number.toString()) && Calls.ongoing() == null) {
                    holdHandler.postDelayed(holdTimer, SpeedDial.HOLD_MS);
                }
            } else if (event.isLongPress() && holdHandler.hasCallbacks(holdTimer)) {
                speedDial();
            }
            View f = getCurrentFocus();
            if (f != callButton) callButton.requestFocus();   // on retape : OK = appeler
            return true;
        }
        View f = getCurrentFocus();
        if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                && f instanceof Button && f != callButton) {
            f.performClick();                 // « יומן שיחות » ou « אנשי קשר » choisi avec les flèches
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !results.isEmpty() && !resultList.hasFocus()) {
            resultList.requestFocus();
            resultList.setSelection(0);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CALL && resultList.hasFocus()) {
            int pos = resultList.getSelectedItemPosition();
            if (pos >= 0 && pos < results.size() && Calls.placeCall(this, results.get(pos)[1])) finish();
            return true;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_CALL:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                call();
                return true;
            case KeyEvent.KEYCODE_DEL:
                erase();
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (number.length() > 0) {
                    erase();
                    return true;
                }
                break;
            default:
                break;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
