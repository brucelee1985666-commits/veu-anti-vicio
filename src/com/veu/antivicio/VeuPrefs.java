package com.veu.antivicio;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * Local-only persistence for per-app anti-addiction rules, solid anti-craving mode,
 * occasional unlock timers, and adaptive click-level impulse counter.
 */
public final class VeuPrefs {
    private static final String PREF_NAME = "veu_prefs_v2";

    public static final String KEY_FILTER_ENABLED = "filter_enabled";
    public static final String KEY_SILENT_MODE = "silent_mode";
    public static final String KEY_ALLOW_OCCASIONAL = "allow_occasional";
    public static final String KEY_AUTO_CONFIGURED = "auto_configured";
    public static final String KEY_SELECTED_PACKAGES = "selected_packages";

    public static final String KEY_CLICK_COUNT = "click_count";
    public static final String KEY_KEPT_COUNT = "kept_count";
    public static final String KEY_BLOCKED_EVENTS = "blocked_events";
    public static final String KEY_LAST_CLICK_MS = "last_click_ms";
    public static final String KEY_LAST_LOG = "last_log";

    public static final String CAT_STATUS = "status";
    public static final String CAT_DISCOVER = "discover";
    public static final String CAT_SHORTS = "shorts";
    public static final String CAT_TRENDS = "trends";

    // Per-app blocking strategies
    public static final String ACTION_BACK = "back";   // Solid cover + instant BACK (zero craving)
    public static final String ACTION_SOLID = "solid"; // 100% opaque solid cover (edge-to-edge)
    public static final String ACTION_CLOSE = "close"; // Solid cover + instant HOME

    private static final long CLICK_DECAY_MS = 20L * 60L * 1000L;

    public static final class AppRule {
        public final String packageName;
        public boolean enabled;
        public String actionMode;
        public boolean blockStatus;
        public boolean blockDiscover;
        public boolean blockShorts;
        public boolean blockTrends;
        public boolean darkSurface;

        public AppRule(String packageName, boolean enabled, String actionMode,
                       boolean blockStatus, boolean blockDiscover, boolean blockShorts,
                       boolean blockTrends, boolean darkSurface) {
            this.packageName = packageName;
            this.enabled = enabled;
            this.actionMode = actionMode;
            this.blockStatus = blockStatus;
            this.blockDiscover = blockDiscover;
            this.blockShorts = blockShorts;
            this.blockTrends = blockTrends;
            this.darkSurface = darkSurface;
        }

        public boolean blocksCategory(String category) {
            if (!enabled) return false;
            switch (category) {
                case CAT_STATUS:
                    return blockStatus;
                case CAT_DISCOVER:
                    return blockDiscover;
                case CAT_SHORTS:
                    return blockShorts;
                case CAT_TRENDS:
                    return blockTrends;
                default:
                    return false;
            }
        }
    }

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

    // Default ON: completely clean solid surface with no craving-inducing text
    public boolean isSilentMode() {
        return sp.getBoolean(KEY_SILENT_MODE, true);
    }

    public void setSilentMode(boolean silent) {
        sp.edit().putBoolean(KEY_SILENT_MODE, silent).apply();
    }

    // Default OFF: prevents constant temptation; user can enable occasional unlock if desired
    public boolean isOccasionalAllowed() {
        return sp.getBoolean(KEY_ALLOW_OCCASIONAL, false);
    }

    public void setOccasionalAllowed(boolean allow) {
        sp.edit().putBoolean(KEY_ALLOW_OCCASIONAL, allow).apply();
    }

    public boolean isAutoConfigured() {
        return sp.getBoolean(KEY_AUTO_CONFIGURED, false);
    }

    public void setAutoConfigured(boolean configured) {
        sp.edit().putBoolean(KEY_AUTO_CONFIGURED, configured).apply();
    }

    public Set<String> getSelectedPackages() {
        Set<String> stored = sp.getStringSet(KEY_SELECTED_PACKAGES, null);
        if (stored == null) {
            return new HashSet<>(UsageHelper.DEFAULT_SOCIAL_PACKAGES);
        }
        return new HashSet<>(stored);
    }

    public boolean isPackageSelected(String pkg) {
        return getSelectedPackages().contains(pkg);
    }

    public AppRule getRule(String pkg) {
        String p = "rule_" + pkg + "_";
        boolean defaultEnabled = getSelectedPackages().contains(pkg);
        String defaultAction = defaultActionFor(pkg);
        boolean defaultDark = defaultDarkFor(pkg);

        boolean defStatus = !"com.google.android.youtube".equals(pkg) && !"com.twitter.android".equals(pkg);
        boolean defDiscover = true;
        boolean defShorts = true;
        boolean defTrends = "com.google.android.youtube".equals(pkg) || "com.twitter.android".equals(pkg) || "com.facebook.katana".equals(pkg);

        return new AppRule(
                pkg,
                sp.getBoolean(p + "enabled", defaultEnabled),
                sp.getString(p + "action", defaultAction),
                sp.getBoolean(p + "status", defStatus),
                sp.getBoolean(p + "discover", defDiscover),
                sp.getBoolean(p + "shorts", defShorts),
                sp.getBoolean(p + "trends", defTrends),
                sp.getBoolean(p + "dark", defaultDark)
        );
    }

    public void saveRule(AppRule rule) {
        String p = "rule_" + rule.packageName + "_";
        Set<String> pkgs = getSelectedPackages();
        if (rule.enabled) pkgs.add(rule.packageName);
        else pkgs.remove(rule.packageName);

        sp.edit()
                .putStringSet(KEY_SELECTED_PACKAGES, pkgs)
                .putBoolean(p + "enabled", rule.enabled)
                .putString(p + "action", rule.actionMode)
                .putBoolean(p + "status", rule.blockStatus)
                .putBoolean(p + "discover", rule.blockDiscover)
                .putBoolean(p + "shorts", rule.blockShorts)
                .putBoolean(p + "trends", rule.blockTrends)
                .putBoolean(p + "dark", rule.darkSurface)
                .apply();
    }

    public void togglePackage(String pkg, boolean enable) {
        AppRule r = getRule(pkg);
        r.enabled = enable;
        saveRule(r);
    }

    public boolean isTemporarilyUnlocked(String pkg, String category) {
        long until = sp.getLong("unlock_" + pkg + "_" + category, 0L);
        return until > System.currentTimeMillis();
    }

    public void unlockTemporarily(String pkg, String category, int minutes) {
        long until = System.currentTimeMillis() + (minutes * 60L * 1000L);
        sp.edit().putLong("unlock_" + pkg + "_" + category, until).apply();
    }

    public void clearUnlocksForPackage(String pkg) {
        SharedPreferences.Editor ed = sp.edit();
        ed.remove("unlock_" + pkg + "_" + CAT_STATUS);
        ed.remove("unlock_" + pkg + "_" + CAT_DISCOVER);
        ed.remove("unlock_" + pkg + "_" + CAT_SHORTS);
        ed.remove("unlock_" + pkg + "_" + CAT_TRENDS);
        ed.apply();
    }

    public boolean shouldBlockNow(String pkg, String category) {
        if (!isFilterEnabled()) return false;
        AppRule rule = getRule(pkg);
        if (!rule.blocksCategory(category)) return false;
        return !isTemporarilyUnlocked(pkg, category);
    }

    public int recordBlockedEvent() {
        int n = sp.getInt(KEY_BLOCKED_EVENTS, 0) + 1;
        sp.edit().putInt(KEY_BLOCKED_EVENTS, n).apply();
        return n;
    }

    public int getBlockedEvents() {
        return sp.getInt(KEY_BLOCKED_EVENTS, 0);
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

    public void resetStats() {
        sp.edit()
                .putInt(KEY_CLICK_COUNT, 0)
                .putInt(KEY_KEPT_COUNT, 0)
                .putInt(KEY_BLOCKED_EVENTS, 0)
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

    public String getDebugPkg() {
        return sp.getString("debug_pkg", "—");
    }

    public void setDebugPkg(String pkg) {
        sp.edit().putString("debug_pkg", pkg == null ? "—" : pkg).apply();
    }

    public String getDebugStatus() {
        return sp.getString("debug_status", "Aguardando primeiro evento...");
    }

    public void setDebugStatus(String status) {
        sp.edit().putString("debug_status", status == null ? "" : status).apply();
    }

    public static String defaultActionFor(String pkg) {
        if ("com.zhiliaoapp.musically".equals(pkg)
                || "com.ss.android.ugc.trill".equals(pkg)
                || "com.kwai.video".equals(pkg)) {
            return ACTION_BACK;
        }
        return ACTION_BACK;
    }

    public static boolean defaultDarkFor(String pkg) {
        return "com.zhiliaoapp.musically".equals(pkg)
                || "com.ss.android.ugc.trill".equals(pkg)
                || "com.kwai.video".equals(pkg);
    }

    public static String getActionLabel(String actionMode) {
        if (ACTION_CLOSE.equals(actionMode)) return "Fechar app";
        if (ACTION_SOLID.equals(actionMode)) return "Cobrir sólido";
        return "Bloquear e voltar";
    }

    public static String getCategoryLabel(String category) {
        switch (category) {
            case CAT_STATUS:
                return "Status / Stories";
            case CAT_DISCOVER:
                return "Explorar / Sugeridos";
            case CAT_SHORTS:
                return "Vídeos curtos";
            case CAT_TRENDS:
                return "Em alta / Autoplay";
            default:
                return "Área bloqueada";
        }
    }

    public static String getImpulseLabel(int clicks) {
        if (clicks >= 5) return "Alto";
        if (clicks >= 3) return "Moderado";
        return "Baixo";
    }
}
