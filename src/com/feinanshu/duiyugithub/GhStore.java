package com.feinanshu.duiyugithub;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 本地存储：令牌、接口地址、登录用户、浏览状态。
 */
public class GhStore {

    private static final String PREF = "duiyu_github";

    private static final String K_TOKEN = "token";
    private static final String K_API = "api_base";
    private static final String K_LOGIN = "login";
    private static final String K_NAME = "user_name";
    private static final String K_AVATAR = "avatar";
    private static final String K_SEEN_TIP = "seen_tip";

    private final SharedPreferences sp;

    public GhStore(Context c) {
        sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public String token() {
        return sp.getString(K_TOKEN, "");
    }

    public void setToken(String v) {
        sp.edit().putString(K_TOKEN, v).apply();
    }

    public String apiBase() {
        return sp.getString(K_API, "https://api.github.com");
    }

    public void setApiBase(String v) {
        sp.edit().putString(K_API, v).apply();
    }

    public String login() {
        return sp.getString(K_LOGIN, "");
    }

    public String userName() {
        return sp.getString(K_NAME, "");
    }

    public void setUser(String login, String name, String avatar) {
        sp.edit().putString(K_LOGIN, login == null ? "" : login)
                .putString(K_NAME, name == null ? "" : name)
                .putString(K_AVATAR, avatar == null ? "" : avatar)
                .apply();
    }

    public String avatar() {
        return sp.getString(K_AVATAR, "");
    }

    public boolean seenTip() {
        return sp.getBoolean(K_SEEN_TIP, false);
    }

    public void markTip() {
        sp.edit().putBoolean(K_SEEN_TIP, true).apply();
    }

    public void clearLogin() {
        sp.edit().remove(K_TOKEN).remove(K_LOGIN).remove(K_NAME).remove(K_AVATAR).apply();
    }
}
