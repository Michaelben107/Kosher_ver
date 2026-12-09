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
public class DialerActivity extends Activity {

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

        // En haut : יומן שיחות / אנשי קשר
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        Button log = Keypad.button(this, getString(R.string.call_log), "#26FFFFFF", 16);
        log.setOnClickListener(v -> startActivity(new Intent(this, CallLogActivity.class)));
        Button contacts = Keypad.button(this, getString(R.string.soft_contacts), "#26FFFFFF", 16);
        contacts.setOnClickListener(v -> openContacts());
        log.setFocusable(false);
        contacts.setFocusable(false);       // OK sur le téléphone = appeler, jamais ces boutons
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

        root.addView(Keypad.build(this, this::type),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button call = Keypad.button(this, "📞  " + getString(R.string.call_dial), "#2E9E62", 22);
        call.setOnClickListener(v -> call());
        call.setFocusable(false);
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
        refresh();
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
    }

    private void call() {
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
        Intent f = getPackageManager().getLaunchIntentForPackage(Launcher.CONTACTS_APP);
        try {
            startActivity(f != null ? f : new Intent(Intent.ACTION_VIEW,
                    android.provider.ContactsContract.Contacts.CONTENT_URI));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        String d = CallKeysService.digitFor(keyCode);
        if (d != null) {
            if (event.getRepeatCount() == 0) type(d.charAt(0));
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
