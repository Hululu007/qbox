package com.fongmi.android.tv.setting;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.utils.Prefers;

import java.util.Locale;

public class Setting {

    private static final int MIN_SITE_MODE = 0;
    private static final int MAX_SITE_MODE = 1;
    private static final int MIN_SYNC_MODE = 0;
    private static final int MAX_SYNC_MODE = 2;

    public static String getSwitch(boolean value) {
        return ResUtil.getString(value ? R.string.setting_on : R.string.setting_off);
    }

    public static String getDoh() {
        return Prefers.getString("doh");
    }

    public static void putDoh(String doh) {
        Prefers.put("doh", doh);
    }

    public static String getUa() {
        return Prefers.getString("ua");
    }

    public static void putUa(String ua) {
        Prefers.put("ua", ua);
    }

    public static String getKeyword() {
        return Prefers.getString("keyword");
    }

    public static void putKeyword(String keyword) {
        Prefers.put("keyword", keyword);
    }

    public static String getHot() {
        return Prefers.getString("hot");
    }

    public static void putHot(String hot) {
        Prefers.put("hot", hot);
    }

    public static int getThemeColor() {
        int color = Prefers.getInt("theme_color", -1);
        return color == 0 ? -1 : color;
    }

    public static void putThemeColor(int color) {
        Prefers.put("theme_color", color);
    }

    public static int getDynamicColor() {
        int color = getThemeColor();
        return color > 0 ? color : 0;
    }

    public static int getSiteMode() {
        return Math.clamp(Prefers.getInt("site_mode"), MIN_SITE_MODE, MAX_SITE_MODE);
    }

    public static void putSiteMode(int mode) {
        Prefers.put("site_mode", Math.clamp(mode, MIN_SITE_MODE, MAX_SITE_MODE));
    }

    public static int getSyncMode() {
        return Math.clamp(Prefers.getInt("sync_mode"), MIN_SYNC_MODE, MAX_SYNC_MODE);
    }

    public static void putSyncMode(int mode) {
        Prefers.put("sync_mode", Math.clamp(mode, MIN_SYNC_MODE, MAX_SYNC_MODE));
    }

    public static boolean isIncognito() {
        return Prefers.getBoolean("incognito");
    }

    public static void putIncognito(boolean incognito) {
        Prefers.put("incognito", incognito);
    }

    public static boolean getUpdate() {
        return Prefers.getBoolean("update", true);
    }

    public static void putUpdate(boolean update) {
        Prefers.put("update", update);
    }

    public static boolean isAdblock() {
        return Prefers.getBoolean("adblock", true);
    }

    public static void putAdblock(boolean adblock) {
        Prefers.put("adblock", adblock);
    }

    public static boolean isZhuyin() {
        return Prefers.getBoolean("zhuyin");
    }

    public static void putZhuyin(boolean zhuyin) {
        Prefers.put("zhuyin", zhuyin);
    }

    // 循环开关持久化：重进播放页/重启应用后恢复上次选择（N-28）。
    public static boolean isRepeatOne() {
        return Prefers.getBoolean("repeat_one");
    }

    public static void putRepeatOne(boolean repeat) {
        Prefers.put("repeat_one", repeat);
    }

    public static boolean isConfigCache() {
        return Prefers.getBoolean("config_cache", true);
    }

    public static void putConfigCache(boolean cache) {
        Prefers.put("config_cache", cache);
    }

    public static int getLanguage() {
        return Math.clamp(Prefers.getInt("qbox_language", 0), 0, 1);
    }

    public static void putLanguage(int language) {
        Prefers.put("qbox_language", Math.clamp(language, 0, 1));
    }

    public static String getLanguageTag() {
        return getLanguage() == 1 ? "en" : "zh-CN";
    }

    public static Locale getLocale() {
        return getLanguage() == 1 ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE;
    }

    public static void applyLanguage() {
        Locale locale = getLocale();
        Locale.setDefault(locale);
        ResUtil.updateLocale(locale);
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(getLanguageTag()));
    }
}
