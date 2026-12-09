package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * « אנשי קשר » : tout se fait avec les touches.
 * Flèches haut / bas = choisir, OK = ouvrir la fiche, touche verte = appeler tout de suite.
 * Taper des chiffres = chercher par les lettres des touches (2 2 2 → « דוד ») ou par numéro.
 * La première ligne « איש קשר חדש » ajoute un contact.
 */
public class ContactsActivity extends Activity {

    private final List<ContactsStore.Contact> all = new ArrayList<>();
    private final List<ContactsStore.Contact> shown = new ArrayList<>();
    private final StringBuilder typed = new StringBuilder();
    private ListView list;
    private TextView search;
    private TextView count;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return shown.size() + 1; }
        @Override public Object getItem(int i) { return i == 0 ? null : shown.get(i - 1); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row = new LinearLayout(ContactsActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(64));
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            View icon;
            String title, sub;
            if (pos == 0) {
                ImageView iv = new ImageView(ContactsActivity.this);
                iv.setImageDrawable(Ui.roundIcon(ContactsActivity.this, R.drawable.ic_add, Ui.GREEN));
                icon = iv;
                title = getString(R.string.contact_new);
                sub = looksLikeNumber() ? typed.toString() : null;
            } else {
                ContactsStore.Contact ct = shown.get(pos - 1);
                icon = Ui.avatar(ContactsActivity.this, ct.name, 46);
                title = ct.name.isEmpty() ? ct.firstNumber() : ct.name;
                sub = ct.numbers.size() > 1 ? ct.firstNumber() + "  +" + (ct.numbers.size() - 1) : ct.firstNumber();
            }
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(46), dp(46));
            ip.setMarginEnd(dp(14));
            row.addView(icon, ip);
            LinearLayout texts = new LinearLayout(ContactsActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(ContactsActivity.this);
            t.setText(title);
            t.setTextColor(Ui.WHITE);
            t.setTextSize(19);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(t);
            if (sub != null && !sub.isEmpty()) {
                TextView s = new TextView(ContactsActivity.this);
                s.setText(sub);
                s.setTextColor(Ui.SUB);
                s.setTextSize(15);
                s.setTextDirection(View.TEXT_DIRECTION_LTR);
                s.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                texts.addView(s);
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(10), dp(26), dp(10), dp(8));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.soft_contacts);
        title.setTextColor(Ui.WHITE);
        title.setTextSize(25);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        count = new TextView(this);
        count.setTextColor(Ui.SUB);
        count.setTextSize(15);
        head.addView(count);
        head.setPadding(dp(6), 0, dp(6), dp(8));
        root.addView(head);

        // Barre de recherche : ce qu'on a tapé avec les touches
        search = new TextView(this);
        search.setTextColor(Ui.WHITE);
        search.setTextSize(19);
        search.setSingleLine(true);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setCompoundDrawablePadding(dp(10));
        android.graphics.drawable.Drawable ic = getDrawable(R.drawable.ic_search).mutate();
        ic.setTint(Ui.SUB);
        ic.setBounds(0, 0, dp(22), dp(22));
        search.setCompoundDrawablesRelative(ic, null, null, null);
        android.graphics.drawable.GradientDrawable sb = new android.graphics.drawable.GradientDrawable();
        sb.setColor(0x26FFFFFF);
        sb.setCornerRadius(dp(24));
        search.setBackground(sb);
        search.setPadding(dp(14), 0, dp(14), 0);
        search.setOnClickListener(v -> {           // au doigt : effacer la recherche
            typed.setLength(0);
            filter();
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        sp.bottomMargin = dp(8);
        root.addView(search, sp);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(Ui.stateBg(this, 0x00000000, 18));
        list.setDrawSelectorOnTop(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(pos));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (pos > 0) Calls.placeCall(this, shown.get(pos - 1).firstNumber());
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        new Thread(() -> {
            List<ContactsStore.Contact> got = ContactsStore.all(this);
            runOnUiThread(() -> {
                all.clear();
                all.addAll(got);
                filter();
            });
        }, "contacts").start();
    }

    private boolean looksLikeNumber() {
        return typed.length() >= 3;
    }

    private void filter() {
        shown.clear();
        String q = typed.toString();
        if (q.isEmpty()) {
            shown.addAll(all);
        } else {
            List<Object[]> scored = new ArrayList<>();
            for (ContactsStore.Contact c : all) {
                int best = T9.score(c.name, "", q);
                for (String n : c.numbers) best = Math.max(best, T9.score("", n, q));
                if (best > 0) scored.add(new Object[]{best, c});
            }
            scored.sort((a, b) -> Integer.compare((Integer) b[0], (Integer) a[0]));
            for (Object[] o : scored) shown.add((ContactsStore.Contact) o[1]);
        }
        search.setText(q.isEmpty() ? getString(R.string.contact_search_hint) : q);
        search.setTextColor(q.isEmpty() ? Ui.SUB : Ui.WHITE);
        count.setText(String.valueOf(all.size()));
        adapter.notifyDataSetChanged();
        list.requestFocus();
        list.setSelection(shown.isEmpty() ? 0 : 1);
    }

    private void open(int pos) {
        if (pos == 0) {
            Intent i = new Intent(this, ContactEditActivity.class);
            if (looksLikeNumber()) i.putExtra(ContactEditActivity.EXTRA_NUMBER, typed.toString());
            startActivity(i);
            return;
        }
        startActivity(new Intent(this, ContactActivity.class)
                .putExtra(ContactActivity.EXTRA_ID, shown.get(pos - 1).id));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        String d = CallKeysService.digitFor(keyCode);
        if (d != null && Character.isDigit(d.charAt(0))) {
            if (event.getRepeatCount() == 0 && typed.length() < 20) {
                typed.append(d);
                filter();
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            int pos = list.getSelectedItemPosition();
            if (pos >= 1 && pos - 1 < shown.size()) Calls.placeCall(this, shown.get(pos - 1).firstNumber());
            else if (looksLikeNumber()) Calls.placeCall(this, typed.toString());
            return true;
        }
        if ((keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_BACK) && typed.length() > 0) {
            typed.setLength(typed.length() - 1);
            filter();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
