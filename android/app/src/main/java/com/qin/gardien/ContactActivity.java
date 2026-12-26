package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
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
        LinearLayout col = Ui.page(this, "", null);      // pas de titre : le grand rond et le nom

        // En-tête : grand rond, nom, premier numéro
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(0, dp(10), 0, dp(8));
        head.addView(Ui.avatar(this, contact.name, 58));
        TextView name = Ui.text(this, contact.name.isEmpty() ? Ui.phone(contact.firstNumber()) : contact.name, 27, Ui.TEXT);
        name.setTypeface(Ui.medium());
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(4), 0, 0);
        head.addView(name);
        if (!contact.name.isEmpty() && !contact.numbers.isEmpty()) {
            TextView num = Ui.text(this, Ui.phone(contact.firstNumber()), 21, Ui.TEXT);
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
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
        for (String n : contact.numbers) {
            Ui.Row r = Ui.row(col, R.drawable.ic_call, Ui.GREEN, Ui.phone(n), getString(R.string.contact_call));
            r.title.setTextDirection(View.TEXT_DIRECTION_LTR);
            r.title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            r.title.setTextSize(20);
            r.summary.setTextSize(15);
            r.view.setMinimumHeight(dp(58));
            r.onClick(v -> Calls.placeCall(this, n));
        }
        // חיוג מהיר : la touche 1 à 9 de ce contact
        if (!contact.numbers.isEmpty()) {
            String key = SpeedDial.keyOf(this, contact.id);
            Ui.Row speed = Ui.row(col, R.drawable.ic_dialpad, Ui.BLUE, getString(R.string.speed_dial),
                    key == null ? getString(R.string.speed_hint) : getString(R.string.speed_hold, key)).chevron()
                    .onClick(v -> SpeedDial.chooseKey(this, contact, this::build));
            speed.title.setTextSize(18);
            speed.summary.setTextSize(15);
            speed.view.setMinimumHeight(dp(58));
        }
        View start = contact.numbers.isEmpty() ? edit : call;     // OK = appeler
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
