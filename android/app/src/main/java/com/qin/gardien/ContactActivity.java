package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Fiche d'un contact : boutons ronds « חיוג », « עריכה », « מחיקה », puis chaque numéro (OK = appeler).
 * La touche verte appelle le premier numéro.
 */
public class ContactActivity extends KeyActivity {

    static final String EXTRA_ID = "contact_id";

    private long id;
    private ContactsStore.Contact contact;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getLongExtra(EXTRA_ID, 0);
        if (id == 0) id = ContactsStore.idFromUri(this, getIntent().getData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        contact = id == 0 ? null : ContactsStore.get(this, id);
        if (contact == null) {
            finish();
            return;
        }
        build();
    }

    private void build() {
        LinearLayout col = Ui.page(this, "", null);
        col.removeViewAt(0);                       // pas de titre : le grand rond + le nom

        // En-tête : grand rond, nom, premier numéro
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(0, dp(10), 0, dp(16));
        head.addView(Ui.avatar(this, contact.name, 88));
        TextView name = new TextView(this);
        name.setText(contact.name.isEmpty() ? contact.firstNumber() : contact.name);
        name.setTextColor(Ui.TEXT);
        name.setTextSize(26);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        head.addView(name);
        if (!contact.name.isEmpty() && !contact.numbers.isEmpty()) {
            TextView num = new TextView(this);
            num.setText(contact.firstNumber());
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            num.setTextColor(Ui.SUB);
            num.setTextSize(15);
            num.setGravity(Gravity.CENTER);
            head.addView(num);
        }
        col.addView(head);

        // Boutons ronds : חיוג · עריכה · מחיקה
        LinearLayout call = Ui.action(this, R.drawable.ic_call, Ui.GREEN, getString(R.string.contact_call_short),
                v -> { if (!contact.numbers.isEmpty()) Calls.placeCall(this, contact.firstNumber()); });
        LinearLayout edit = Ui.action(this, R.drawable.ic_edit, Ui.BLUE, getString(R.string.contact_edit),
                v -> startActivity(new Intent(this, ContactEditActivity.class)
                        .putExtra(ContactEditActivity.EXTRA_ID, contact.id)));
        LinearLayout delete = Ui.action(this, R.drawable.ic_delete, Ui.RED, getString(R.string.contact_delete),
                v -> Ui.confirm(this, getString(R.string.contact_delete_q, contact.name),
                        getString(R.string.contact_delete), Ui.RED, () -> {
                            ContactsStore.delete(this, contact.id);
                            finish();
                        }));
        if (contact.numbers.isEmpty()) Ui.actions(col, edit, delete);
        else Ui.actions(col, call, edit, delete);

        // Les numéros (OK = appeler)
        View first = null;
        if (!contact.numbers.isEmpty()) {
            Ui.section(col, getString(R.string.contact_phone));
            LinearLayout card = Ui.card(col);
            for (String n : contact.numbers) {
                Ui.Row r = Ui.cardRow(card, Ui.roundIcon(this, R.drawable.ic_call, Ui.GREEN), n,
                        getString(R.string.contact_call), null);
                r.title.setTextDirection(View.TEXT_DIRECTION_LTR);
                r.title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                r.title.setTextSize(18);
                r.onClick(v -> Calls.placeCall(this, n));
                if (first == null) first = r.view;
            }
        }
        // חיוג מהיר : la touche 1 à 9 de ce contact
        if (!contact.numbers.isEmpty()) {
            String key = SpeedDial.keyOf(this, contact.id);
            LinearLayout card = Ui.card(col);
            Ui.cardRow(card, Ui.roundIcon(this, R.drawable.ic_dialpad, Ui.BLUE), getString(R.string.speed_dial),
                    key == null ? getString(R.string.speed_hint) : getString(R.string.speed_hold, key), null)
                    .onClick(v -> SpeedDial.chooseKey(this, contact, this::build));
        }
        View start = first != null ? first : edit;
        start.setFocusedByDefault(true);           // même après un toucher, la 1re flèche va là
        start.requestFocus();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL && contact != null && !contact.numbers.isEmpty()) {
            Calls.placeCall(this, contact.firstNumber());
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
