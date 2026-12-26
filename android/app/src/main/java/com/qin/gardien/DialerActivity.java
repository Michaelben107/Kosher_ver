package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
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
            LinearLayout row = convert instanceof LinearLayout ? (LinearLayout) convert : null;
            if (row == null) {
                row = new LinearLayout(DialerActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                TextView n = new TextView(DialerActivity.this);
                n.setTextColor(Color.WHITE);
                n.setTextSize(17);
                n.setSingleLine(true);
                row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView num = new TextView(DialerActivity.this);
                num.setTextColor(Color.parseColor("#B9C4E0"));
                num.setTextSize(14);
                num.setTextDirection(View.TEXT_DIRECTION_LTR);
                row.addView(num);
            }
            ((TextView) row.getChildAt(0)).setText(results.get(pos)[0]);
            ((TextView) row.getChildAt(1)).setText(results.get(pos)[1]);
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(14), dp(30), dp(14), dp(12));

        // Appel en cours : « חזרה לשיחה » tout en haut
        CallBanner back = new CallBanner(this);     // ▲ depuis les boutons du haut, puis OK = retour à l'appel
        LinearLayout.LayoutParams bb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bb.bottomMargin = dp(6);
        root.addView(back, bb);

        // Appel manqué : bien visible dès qu'on ouvre le téléphone (toucher = journal d'appels)
        missedBanner = new TextView(this);
        missedBanner.setTextColor(Color.WHITE);
        missedBanner.setTextSize(17);
        missedBanner.setGravity(Gravity.CENTER_VERTICAL);
        missedBanner.setCompoundDrawablePadding(dp(10));
        android.graphics.drawable.GradientDrawable red = new android.graphics.drawable.GradientDrawable();
        red.setColor(Color.parseColor("#D64545"));
        red.setCornerRadius(dp(16));
        missedBanner.setBackground(red);
        missedBanner.setPadding(dp(14), dp(10), dp(14), dp(10));
        missedBanner.setVisibility(View.GONE);
        missedBanner.setOnClickListener(v -> startActivity(new Intent(this, CallLogActivity.class)));
        LinearLayout.LayoutParams mb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        mb.bottomMargin = dp(6);
        root.addView(missedBanner, mb);

        // En haut : יומן שיחות / אנשי קשר
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        Button log = Keypad.button(this, getString(R.string.call_log), "#26FFFFFF", 16);
        log.setOnClickListener(v -> startActivity(new Intent(this, CallLogActivity.class)));
        Button contacts = Keypad.button(this, getString(R.string.soft_contacts), "#26FFFFFF", 16);
        contacts.setOnClickListener(v -> openContacts());
        // Avec les flèches : ▲ = ces deux boutons, ◀ ▶ entre eux, OK = ouvrir ; ▼ = revenir sur « חייג ».
        top.addView(log, Keypad.cell(this));
        top.addView(contacts, Keypad.cell(this));
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        // Le numéro, en grand, avec ⌫
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        display = new TextView(this);
        display.setTextColor(Color.WHITE);
        display.setTextSize(32);
        display.setGravity(Gravity.CENTER);
        display.setSingleLine(true);
        display.setTextDirection(View.TEXT_DIRECTION_LTR);
        line.addView(display, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button del = Keypad.button(this, "⌫", "#00000000", 26);
        del.setFocusable(false);
        del.setOnClickListener(v -> erase());
        del.setOnLongClickListener(v -> {
            number.setLength(0);
            refresh();
            return true;
        });
        line.addView(del, new LinearLayout.LayoutParams(dp(64), dp(56)));
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66)));

        nameLine = new TextView(this);
        nameLine.setTextColor(Color.parseColor("#B9C4E0"));
        nameLine.setTextSize(15);
        nameLine.setGravity(Gravity.CENTER);
        root.addView(nameLine);

        // Contacts trouvés par les touches (ex. 2-2-2 = דוד) : flèche bas pour choisir, OK / verte pour appeler.
        resultList = new android.widget.ListView(this);
        resultList.setSelector(AppGrid.selector(this));
        resultList.setDivider(null);
        resultList.setAdapter(resultAdapter);
        resultList.setVisibility(View.GONE);
        resultList.setOnItemClickListener((p, v, pos, id) -> {
            if (Calls.placeCall(this, results.get(pos)[1])) finish();
        });
        root.addView(resultList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(132)));
        new Thread(this::loadContacts, "contacts").start();

        pad = Keypad.build(this, this::type);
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
        root.addView(pad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        padSpace = new View(this);                     // tactile bloqué : pas de clavier à l'écran, juste de l'espace
        padSpace.setVisibility(View.GONE);
        root.addView(padSpace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button call = Keypad.button(this, "📞  " + getString(R.string.call_dial), "#2E9E62", 22);
        call.setOnClickListener(v -> call());
        call.setFocusedByDefault(true);     // au départ : OK = appeler
        callButton = call;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62));
        cl.topMargin = dp(6);
        root.addView(call, cl);

        setContentView(root);
        fromIntent(getIntent());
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
        display.setText(number.length() == 0 ? "" : number.toString());
        String name = number.length() >= 7 ? Calls.contactName(this, number.toString()) : null;
        nameLine.setText(name == null ? "" : name);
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
        // Clavier à l'écran : caché s'il y a des contacts proposés, ou si le tactile est bloqué.
        if (pad != null) {
            boolean locked = Policy.touchLocked(this);
            pad.setVisibility(locked ? View.GONE : results.isEmpty() ? View.VISIBLE : View.INVISIBLE);
            padSpace.setVisibility(locked ? View.VISIBLE : View.GONE);
        }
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

    private TextView missedBanner;

    @Override
    protected void onResume() {
        super.onResume();
        new Thread(() -> {
            Calls.Missed m = Calls.missed(getApplicationContext());
            runOnUiThread(() -> showMissed(m));
        }, "missed").start();
    }

    private void showMissed(Calls.Missed m) {
        if (m.count <= 0) {
            missedBanner.setVisibility(View.GONE);
            return;
        }
        android.graphics.drawable.Drawable ic = getDrawable(R.drawable.ic_missed).mutate();
        ic.setTint(Color.WHITE);
        ic.setBounds(0, 0, dp(24), dp(24));
        missedBanner.setCompoundDrawablesRelative(ic, null, null, null);
        String time = new java.text.SimpleDateFormat("H:mm", java.util.Locale.ROOT).format(new java.util.Date(m.when));
        missedBanner.setText(m.count == 1 ? getString(R.string.missed_one, m.who) + "  ·  " + time
                : getString(R.string.missed_many, m.count));
        missedBanner.setVisibility(View.VISIBLE);
    }

    private LinearLayout pad;
    private View padSpace;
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
            if (f instanceof Button && f != callButton) callButton.requestFocus();   // on retape : OK = appeler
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
