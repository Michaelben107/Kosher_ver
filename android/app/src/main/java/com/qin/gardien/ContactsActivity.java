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
public class ContactsActivity extends KeyActivity {

    /** Ouvert pour choisir le contact d'une touche de חיוג מהיר (« 1 » à « 9 »). */
    static final String EXTRA_SPEED_KEY = "speed_key";
    private String speedKey;

    private final List<ContactsStore.Contact> all = new ArrayList<>();
    private final List<ContactsStore.Contact> shown = new ArrayList<>();
    private ListView list;
    private Ui.TextInput searchIn;
    private android.widget.EditText search;
    private TextView count;

    /** Une ligne : « איש קשר חדש », une lettre (א, ב…), ou un contact. */
    private static final int NEW = 0, LETTER = 1, CONTACT = 2;

    private static final class Item {
        final int type;
        final String letter;
        final ContactsStore.Contact contact;

        Item(int type, String letter, ContactsStore.Contact contact) {
            this.type = type;
            this.letter = letter;
            this.contact = contact;
        }
    }

    private final List<Item> items = new ArrayList<>();

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 3; }
        @Override public int getItemViewType(int i) { return items.get(i).type; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return items.get(i).type != LETTER; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Item it = items.get(pos);
            if (it.type == LETTER) {
                TextView h = convert instanceof TextView ? (TextView) convert : letterView();
                h.setText(it.letter);
                return h;
            }
            LinearLayout row = convert instanceof LinearLayout ? (LinearLayout) convert : rowView();
            TextView avatar = (TextView) row.getChildAt(0);
            LinearLayout texts = (LinearLayout) row.getChildAt(1);
            TextView t = (TextView) texts.getChildAt(0);
            TextView sub = (TextView) texts.getChildAt(1);
            String title, number;
            if (it.type == NEW) {
                avatar.setText("");
                avatar.setBackground(Ui.roundIcon(ContactsActivity.this, R.drawable.ic_add, Ui.ACCENT));
                title = getString(R.string.contact_new);
                number = looksLikeNumber() ? query() : null;
                t.setTextColor(Ui.ACCENT);
            } else {
                ContactsStore.Contact ct = it.contact;
                Ui.setAvatar(avatar, ct.name);
                title = ct.name.isEmpty() ? ct.firstNumber() : ct.name;
                number = ct.numbers.size() > 1 ? ct.firstNumber() + "  +" + (ct.numbers.size() - 1) : ct.firstNumber();
                t.setTextColor(Ui.TEXT);
            }
            t.setText(title);
            sub.setText(number);
            sub.setVisibility(number == null || number.isEmpty() ? View.GONE : View.VISIBLE);
            return row;
        }
    };

    private TextView letterView() {
        TextView h = new TextView(this);
        h.setTextColor(Ui.ACCENT);
        h.setTextSize(14);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        h.setPadding(dp(16), dp(10), dp(16), dp(2));
        h.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return h;
    }

    /** Rond d'initiale, nom, numéro (au doigt : toute la ligne). */
    private LinearLayout rowView() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(12), dp(7), dp(12), dp(7));
        TextView avatar = new TextView(this);
        avatar.setTextSize(17);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(42), dp(42));
        ap.setMarginEnd(dp(14));
        row.addView(avatar, ap);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setTextSize(17);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setTextColor(Ui.SUB);
        s.setTextSize(13.5f);
        s.setSingleLine(true);
        s.setTextDirection(View.TEXT_DIRECTION_LTR);
        s.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String key = getIntent().getStringExtra(EXTRA_SPEED_KEY);
        speedKey = SpeedDial.isKey(key) ? key : null;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.pageBg());
        root.setPadding(dp(10), dp(22), dp(10), dp(4));

        // « אנשי קשר »  (nombre dans une pastille)
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(this, speedKey == null ? getString(R.string.soft_contacts)
                        : getString(R.string.speed_key, speedKey)),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        count = Ui.pill(this, "", Ui.SURFACE, Ui.SUB);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMarginStart(dp(10));
        head.addView(count, cl);
        head.setPadding(dp(6), 0, dp(6), dp(12));
        root.addView(head);

        // Recherche : lettres avec les touches (# = אבג / abc / 123), ou clavier tactile (bouton ou *)
        searchIn = Ui.textInput(this, getString(R.string.contact_search_hint),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                MultiTap.HEBREW, R.drawable.ic_search, 999);
        search = searchIn.edit;
        search.setFocusable(true);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) { filter(); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.bottomMargin = dp(8);
        root.addView(searchIn.view, sp);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(Ui.listSelector(this));
        list.setDrawSelectorOnTop(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(pos));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Item it = items.get(pos);
            if (it.type == CONTACT) Calls.placeCall(this, it.contact.firstNumber());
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
                if (speedKey != null) all.removeIf(c -> c.numbers.isEmpty());
                filter();
            });
        }, "contacts").start();
    }

    /** Lettre de la rubrique d'un nom : « א », « D », « # » (pur, testable). */
    static String letterOf(String name) {
        String n = norm(name == null ? "" : name.trim());
        if (n.isEmpty()) return "#";
        int cp = n.codePointAt(0);
        return Character.isLetter(cp) ? new String(Character.toChars(Character.toUpperCase(cp))) : "#";
    }

    private String query() {
        return search == null ? "" : search.getText().toString().trim();
    }

    private boolean looksLikeNumber() {
        String q = query();
        return q.length() >= 3 && q.matches("[0-9+*#]+");
    }

    /** Lettres comparables : minuscules, lettres finales hébraïques → normales (pur, testable). */
    static String norm(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toLowerCase().toCharArray()) {
            switch (ch) {
                case 'ם': ch = 'מ'; break;
                case 'ן': ch = 'נ'; break;
                case 'ך': ch = 'כ'; break;
                case 'ף': ch = 'פ'; break;
                case 'ץ': ch = 'צ'; break;
                default:
            }
            sb.append(ch);
        }
        return sb.toString();
    }

    /** Recherche par lettres : 3 = début du nom, 2 = début d'un mot, 1 = au milieu, 0 = non (pur). */
    static int letterScore(String name, String q) {
        String n = norm(name), k = norm(q);
        if (k.isEmpty()) return 0;
        if (n.startsWith(k)) return 3;
        if (n.contains(" " + k)) return 2;
        return n.contains(k) ? 1 : 0;
    }

    private void filter() {
        shown.clear();
        String q = query();
        boolean digitsOnly = q.matches("[0-9]+");
        if (q.isEmpty()) {
            shown.addAll(all);
        } else {
            List<Object[]> scored = new ArrayList<>();
            for (ContactsStore.Contact c : all) {
                int best;
                if (digitsOnly) {                         // chiffres : touches (2 2 2 = דוד) ou numéro
                    best = T9.score(c.name, "", q);
                    for (String n : c.numbers) best = Math.max(best, T9.score("", n, q));
                } else {
                    best = letterScore(c.name, q);
                }
                if (best > 0) scored.add(new Object[]{best, c});
            }
            scored.sort((a, b) -> Integer.compare((Integer) b[0], (Integer) a[0]));
            for (Object[] o : scored) shown.add((ContactsStore.Contact) o[1]);
        }
        count.setText(String.valueOf(all.size()));
        items.clear();
        items.add(new Item(NEW, null, null));
        int first = -1;
        String letter = null;
        for (ContactsStore.Contact c : shown) {
            if (q.isEmpty()) {                       // liste complète : rubriques א, ב, ג…
                String l = letterOf(c.name);
                if (!l.equals(letter)) {
                    letter = l;
                    items.add(new Item(LETTER, l, null));
                }
            }
            if (first < 0) first = items.size();
            items.add(new Item(CONTACT, null, c));
        }
        adapter.notifyDataSetChanged();
        if (!search.hasFocus()) list.requestFocus();
        // Le premier contact est choisi, mais « איש קשר חדש » et la lettre restent visibles au-dessus.
        if (first < 0) list.setSelection(0);
        else list.setSelectionFromTop(first, first == 1 ? dp(62) : dp(62) + dp(34) * (first - 1));
    }

    private ContactsStore.Contact selectedContact() {
        int pos = list.getSelectedItemPosition();
        return pos >= 0 && pos < items.size() && items.get(pos).type == CONTACT ? items.get(pos).contact : null;
    }

    private void open(int pos) {
        if (pos < 0 || pos >= items.size()) return;
        Item it = items.get(pos);
        if (it.type == NEW) {
            Intent i = new Intent(this, ContactEditActivity.class);
            if (looksLikeNumber()) i.putExtra(ContactEditActivity.EXTRA_NUMBER, query());
            startActivity(i);
            return;
        }
        if (it.type == CONTACT && speedKey != null) {
            SpeedDial.assign(this, speedKey, it.contact, this::finish);
            return;
        }
        if (it.type == CONTACT) {
            startActivity(new Intent(this, ContactActivity.class).putExtra(ContactActivity.EXTRA_ID, it.contact.id));
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode != KeyEvent.KEYCODE_CALL && keyCode != KeyEvent.KEYCODE_BACK && search.hasFocus()) {
            return super.onKeyDown(keyCode, event);                           // on écrit dans la case
        }
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            MultiTap.showKeyboard(search);
            return true;
        }
        String d = CallKeysService.digitFor(keyCode);
        if (keyCode == KeyEvent.KEYCODE_POUND || (d != null && Character.isDigit(d.charAt(0)))) {
            if (event.getRepeatCount() == 0) {
                // On passe dans la case de recherche : le petit trait | clignote là où on écrit.
                search.requestFocus();
                search.setSelection(search.length());
                int[] cur = new int[1];
                if (searchIn.tap.onKey(keyCode, search.getText(), search.length(), System.currentTimeMillis(), cur)) {
                    search.setSelection(Math.min(cur[0], search.length()));
                }
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            ContactsStore.Contact sel = selectedContact();
            if (sel != null) Calls.placeCall(this, sel.firstNumber());
            else if (looksLikeNumber()) Calls.placeCall(this, query());
            return true;
        }
        if ((keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_BACK) && search.length() > 0) {
            search.getText().delete(search.length() - 1, search.length());
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onPause() {
        super.onPause();
        MultiTap.hideKeyboardMode(this);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
