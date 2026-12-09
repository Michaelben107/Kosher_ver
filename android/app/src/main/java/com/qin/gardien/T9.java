package com.qin.gardien;

import java.util.Locale;

/**
 * Recherche « comme les vieux téléphones » : chaque lettre = sa touche.
 * Clavier du Qin : 2 דהו ABC, 3 אבג DEF, 4 מנ GHI, 5 יכל JKL, 6 זחט MNO, 7 רשת PQRS, 8 צק TUV, 9 סעפ WXYZ.
 * Exemple : « דוד » = 2 2 2, « David » = 3 2 8 4 3.
 */
final class T9 {

    /** Touche d'une lettre, ou 0 si ce n'est pas une lettre connue (pur, testable). */
    static char key(char c) {
        c = Character.toLowerCase(c);
        if (c >= '0' && c <= '9') return c;
        switch (c) {
            case 'a': case 'b': case 'c': case 'ד': case 'ה': case 'ו': return '2';
            case 'd': case 'e': case 'f': case 'א': case 'ב': case 'ג': return '3';
            case 'g': case 'h': case 'i': case 'מ': case 'ם': case 'נ': case 'ן': return '4';
            case 'j': case 'k': case 'l': case 'י': case 'כ': case 'ך': case 'ל': return '5';
            case 'm': case 'n': case 'o': case 'ז': case 'ח': case 'ט': return '6';
            case 'p': case 'q': case 'r': case 's': case 'ר': case 'ש': case 'ת': return '7';
            case 't': case 'u': case 'v': case 'צ': case 'ץ': case 'ק': return '8';
            case 'w': case 'x': case 'y': case 'z': case 'ס': case 'ע': case 'פ': case 'ף': return '9';
            default: return 0;
        }
    }

    /** Le mot tapé en touches (les autres signes sont ignorés). */
    static String digits(String word) {
        StringBuilder sb = new StringBuilder();
        for (char c : word.toCharArray()) {
            char k = key(c);
            if (k != 0) sb.append(k);
        }
        return sb.toString();
    }

    /** 0 = pas trouvé ; 3 = début du nom ; 2 = début d'un mot du nom ; 1 = dans le numéro (pur, testable). */
    static int score(String name, String number, String typed) {
        if (typed == null || typed.isEmpty()) return 0;
        for (char c : typed.toCharArray()) if (c < '0' || c > '9') return 0;   // * ou # : pas de recherche
        if (name != null && !name.isEmpty()) {
            if (digits(name.replace(" ", "")).startsWith(typed)) return 3;
            for (String w : name.toLowerCase(Locale.ROOT).split("[\\s\\-]+")) {
                if (!w.isEmpty() && digits(w).startsWith(typed)) return 2;
            }
        }
        if (number != null && typed.length() >= 2) {
            String n = number.replaceAll("[^0-9]", "");
            if (n.startsWith("972")) n = "0" + n.substring(3);
            if (n.contains(typed)) return 1;
        }
        return 0;
    }

    private T9() {}
}
