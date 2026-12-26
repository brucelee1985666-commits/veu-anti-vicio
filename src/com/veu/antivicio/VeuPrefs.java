package com.veu.antivicio;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Local-only persistence for Véu anti-addiction rules, temporary unlocks,
 * and adaptive click-level impulse counter.
 */
public final class VeuPrefs {
    private static final String PREF_NAME = "veu_prefs_v1";

    public static final String KEY_FILTER_ENABLED = "filter_enabled";
    public static final String KEY_BLOCK_STATUS = "block_status";
    public static final String KEY_BLOCK_DISCOVER = "block_discover";
    public static final String KEY_BLOCK_SHORTS = "block_shorts";
    public static final String KEY_BLOCK_TRENDS = "block_trends";
    public static final String KEY_AUTO_CONFIGURED = "auto_configured";

    public static final String KEY_CLICK_COUNT = "click_count";
    public static final String KEY_KEPT_COUNT = "kept_count";
    public static final String KEY_LAST_CLICK_MS = "last_click_ms";
    public static final String KEY_LAST_OCCASIONAL_MS = "last_occasional_ms";
    public static final String KEY_LAST_LOG = "last_log";

    public static final String CAT_STATUS = "status";
    public static final String CAT_DISCOVER = "discover";
    public static final String CAT_SHORTS = "shorts";
    public static final String CAT_TRENDS = "trends";

    // Reset impulse count automatically after 20 minutes of calm behavior
    private static final long CLICK_DECAY_MS = 20L * 60L * 1000L;

    private final SharedPreferences sp;

    public VeuPrefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isFilterEnabled() {
        return sp.getBoolean(KEY_FILTER_ENABLED, true);
    }

    public void setFilterEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_FILTER_ENABLED, enabled).apply();
    }

    public boolean isAutoConfigured() {
        return sp.getBoolean(KEY_AUTO_CONFIGURED, false);
    }

    public void setAutoConfigured(boolean configured) {
        sp.edit().putBoolean(KEY_AUTO_CONFIGURED, configured).apply();
    }

    public boolean isCategoryBlocked(String category) {
        switch (category) {
            case CAT_STATUS:
                return sp.getBoolean(KEY_BLOCK_STATUS, true);
            case CAT_DISCOVER:
                return sp.getBoolean(KEY_BLOCK_DISCOVER, true);
            case CAT_SHORTS:
                return sp.getBoolean(KEY_BLOCK_SHORTS, true);
            case CAT_TRENDS:
                return sp.getBoolean(KEY_BLOCK_TRENDS, true);
            default:
                return false;
        }
    }

    public void setCategoryBlocked(String category, boolean blocked) {
        String key;
        switch (category) {
            case CAT_STATUS:
                key = KEY_BLOCK_STATUS;
                break;
            case CAT_DISCOVER:
                key = KEY_BLOCK_DISCOVER;
                break;
            case CAT_SHORTS:
                key = KEY_BLOCK_SHORTS;
                break;
            case CAT_TRENDS:
                key = KEY_BLOCK_TRENDS;
                break;
            default:
                return;
        }
        SharedPreferences.Editor ed = sp.edit().putBoolean(key, blocked);
        if (blocked) {
            ed.remove("unlock_until_" + category);
        }
        ed.apply();
    }

    public boolean isTemporarilyUnlocked(String category) {
        long until = sp.getLong("unlock_until_" + category, 0L);
        return until > System.currentTimeMillis();
    }

    public long getRemainingUnlockMs(String category) {
        long until = sp.getLong("unlock_until_" + category, 0L);
        return Math.max(0L, until - System.currentTimeMillis());
    }

    public void unlockTemporarily(String category, int minutes) {
        long until = System.currentTimeMillis() + (minutes * 60L * 1000L);
        sp.edit()
                .putLong("unlock_until_" + category, until)
                .putLong(KEY_LAST_OCCASIONAL_MS, System.currentTimeMillis())
                .apply();
    }

    public boolean shouldBlockNow(String category) {
        return isFilterEnabled() && isCategoryBlocked(category) && !isTemporarilyUnlocked(category);
    }

    public int recordAttemptClick() {
        long now = System.currentTimeMillis();
        long last = sp.getLong(KEY_LAST_CLICK_MS, 0L);
        int current = (now - last > CLICK_DECAY_MS) ? 0 : sp.getInt(KEY_CLICK_COUNT, 0);
        int updated = current + 1;
        sp.edit()
                .putInt(KEY_CLICK_COUNT, updated)
                .putLong(KEY_LAST_CLICK_MS, now)
                .apply();
        return updated;
    }

    public int getClickCount() {
        long now = System.currentTimeMillis();
        long last = sp.getLong(KEY_LAST_CLICK_MS, 0L);
        if (now - last > CLICK_DECAY_MS) return 0;
        return sp.getInt(KEY_CLICK_COUNT, 0);
    }

    public int getKeptCount() {
        return sp.getInt(KEY_KEPT_COUNT, 0);
    }

    public void incrementKeptCount() {
        sp.edit().putInt(KEY_KEPT_COUNT, getKeptCount() + 1).apply();
    }

    public void resetClicks() {
        sp.edit()
                .putInt(KEY_CLICK_COUNT, 0)
                .putInt(KEY_KEPT_COUNT, 0)
                .putLong(KEY_LAST_CLICK_MS, 0L)
                .putString(KEY_LAST_LOG, "")
                .apply();
    }

    public String getLastLog() {
        return sp.getString(KEY_LAST_LOG, "");
    }

    public void setLastLog(String text) {
        sp.edit().putString(KEY_LAST_LOG, text).apply();
    }

    public static String getCategoryLabel(String category) {
        switch (category) {
            case CAT_STATUS:
                return "Status / Stories";
            case CAT_DISCOVER:
                return "Feed sugerido / Explorar";
            case CAT_SHORTS:
                return "Vídeos curtos";
            case CAT_TRENDS:
                return "Em alta / Autoplay";
            default:
                return "Área protegida";
        }
    }

    public static String getImpulseLabel(int clicks) {
        if (clicks >= 5) return "Alto";
        if (clicks >= 3) return "Moderado";
        return "Baixo";
    }
}
