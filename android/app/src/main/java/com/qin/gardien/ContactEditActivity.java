package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Ajouter ou modifier un contact : le nom, puis les numéros. Gros champs, flèches pour passer
 * de l'un à l'autre, « שמירה » en bas. Ouvert aussi par les autres applis (WhatsApp, messages…)
 * pour « ajouter aux contacts ».
 */
public class ContactEditActivity extends KeyActivity {

    static final String EXTRA_ID = "contact_id";
    static final String EXTRA_NUMBER = "number";

    private ContactsStore.Contact old;
    private EditText name;
    private android.widget.TextView avatar;
    private final List<EditText> numbers = new ArrayList<>();
    private LinearLayout numberBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        long id = in.getLongExtra(EXTRA_ID, 0);
        if (id == 0 && Intent.ACTION_EDIT.equals(in.getAction())) id = ContactsStore.idFromUri(this, in.getData());
        old = id == 0 ? null : ContactsStore.get(this, id);

        LinearLayout col = Ui.page(this, getString(old == null ? R.string.contact_new : R.string.contact_edit), null);
        // Le rond d'initiale suit le nom qu'on écrit
        avatar = Ui.avatar(this, old == null ? "" : old.name, 72);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(AppGrid.dp(this, 72), AppGrid.dp(this, 72));
        al.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        al.topMargin = AppGrid.dp(this, 4);
        col.addView(avatar, al);
        Ui.label(col, getString(R.string.contact_name));
        Ui.TextInput nameIn = Ui.textInput(this, getString(R.string.contact_name),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                MultiTap.HEBREW);
        name = nameIn.edit;
        col.addView(nameIn.view, matchWrap());
        name.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                String n = e.toString().trim();
                if (n.isEmpty()) Ui.setUnknownAvatar(ContactEditActivity.this, avatar);
                else Ui.setAvatar(avatar, n);
            }
        });

        Ui.label(col, getString(R.string.contact_phone));
        numberBox = new LinearLayout(this);
        numberBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(numberBox, matchWrap());

        String presetName = in.getStringExtra(ContactsContract.Intents.Insert.NAME);
        String presetNumber = in.getStringExtra(ContactsContract.Intents.Insert.PHONE);
        if (presetNumber == null) presetNumber = in.getStringExtra(EXTRA_NUMBER);
        if (old != null) {
            name.setText(old.name);
            for (String n : old.numbers) addNumber(n);
        } else {
            if (presetName != null) name.setText(presetName);
            if (presetNumber != null) addNumber(presetNumber);
        }
        addNumber("");                              // toujours une case vide pour un numéro de plus

        if (name.length() == 0) Ui.setUnknownAvatar(this, avatar);
        Button save = Ui.addButton(col, getString(R.string.adv_save), Ui.ACCENT);
        save.setOnClickListener(v -> save());
        name.requestFocus();
    }

    private void addNumber(String n) {
        EditText e = Ui.field(this, getString(R.string.contact_phone), InputType.TYPE_CLASS_PHONE);
        e.setText(n);
        e.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = AppGrid.dp(this, 8);
        numberBox.addView(e, lp);
        numbers.add(e);
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected void onPause() {
        super.onPause();
        MultiTap.hideKeyboardMode(this);
    }

    private void save() {
        String n = name.getText().toString().trim();
        List<String> nums = new ArrayList<>();
        for (EditText e : numbers) {
            String s = e.getText().toString().trim();
            if (!s.isEmpty() && !ContactsStore.containsNumber(nums, s)) nums.add(s);
        }
        if (n.isEmpty() && nums.isEmpty()) {
            finish();
            return;
        }
        if (n.isEmpty()) n = nums.get(0);
        boolean ok;
        if (old == null) ok = ContactsStore.insert(this, n, nums) != 0;
        else ok = ContactsStore.update(this, old, n, nums);
        Toast.makeText(this, ok ? R.string.adv_saved : R.string.contact_save_failed, Toast.LENGTH_SHORT).show();
        if (ok) {
            setResult(RESULT_OK);
            finish();
        }
    }
}
