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

        root.addView(Keypad.build(this, this::type),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button call = Keypad.button(this, "📞  " + getString(R.string.call_dial), "#2E9E62", 22);
        call.setOnClickListener(v -> call());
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
