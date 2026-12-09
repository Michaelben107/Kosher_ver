package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Fiche d'un contact : chaque numéro (OK = appeler), « הודעה », « עריכה », « מחיקה ».
 * La touche verte appelle le premier numéro.
 */
public class ContactActivity extends Activity {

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

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(0, dp(6), 0, dp(14));
        head.addView(Ui.avatar(this, contact.name, 92));
        TextView name = new TextView(this);
        name.setText(contact.name.isEmpty() ? contact.firstNumber() : contact.name);
        name.setTextColor(Ui.WHITE);
        name.setTextSize(26);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(10), 0, 0);
        head.addView(name);
        col.addView(head);

        LinearLayout first = null;
        for (String n : contact.numbers) {
            Ui.Row r = Ui.row(col, R.drawable.ic_call, Ui.GREEN, n, getString(R.string.contact_call));
            r.title.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
            r.title.setTextAlignment(android.view.View.TEXT_ALIGNMENT_VIEW_START);
            r.onClick(v -> Calls.placeCall(this, n));
            if (first == null) first = r.view;
        }
        if (!contact.numbers.isEmpty()) {
            Ui.row(col, R.drawable.ic_message, Ui.BLUE, getString(R.string.contact_message), null)
                    .onClick(v -> sms(contact.firstNumber()));
        }
        Ui.Row edit = Ui.row(col, R.drawable.ic_edit, Ui.PURPLE, getString(R.string.contact_edit), null)
                .onClick(v -> startActivity(new Intent(this, ContactEditActivity.class)
                        .putExtra(ContactEditActivity.EXTRA_ID, contact.id)));
        Ui.row(col, R.drawable.ic_delete, Ui.RED, getString(R.string.contact_delete), null)
                .onClick(v -> Ui.confirm(this, getString(R.string.contact_delete_q, contact.name),
                        getString(R.string.contact_delete), Ui.RED, () -> {
                            ContactsStore.delete(this, contact.id);
                            finish();
                        }));
        (first != null ? first : edit.view).requestFocus();
    }

    private void sms(String number) {
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)));
        } catch (RuntimeException ignored) {
        }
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
