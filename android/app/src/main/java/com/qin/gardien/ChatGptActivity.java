package com.qin.gardien;

import android.content.Intent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * « ChatGPT » : la même page que Claude (pointeur, touches, texte surveillé), pour chatgpt.com et sa
 * connexion. L'appli ChatGPT, elle, exige le Play Store pour se connecter, et il est caché.
 * Seulement dans מתקדם, derrière le code : l'activité n'est pas ouverte aux autres applis.
 */
public class ChatGptActivity extends ClaudeActivity {

    static final String HOME = "https://chatgpt.com/";
    /** Pas tout openai.com : seulement ChatGPT et la page de connexion. */
    static final Set<String> SITES = new HashSet<>(Arrays.asList("chatgpt.com", "auth.openai.com"));

    @Override String home() { return HOME; }
    @Override Set<String> sites() { return SITES; }
    @Override String micHost() { return "chatgpt.com"; }
    @Override int loadingText() { return R.string.chatgpt_loading; }
    @Override int onlyText() { return R.string.chatgpt_only; }
    @Override int writeText() { return R.string.chatgpt_write; }
    @Override void seen() { }
    /** Aucun lien extérieur n'arrive ici : ChatGPT envoie un code par e-mail, pas un lien. */
    @Override boolean linkRefused(Intent i) { return false; }
}
