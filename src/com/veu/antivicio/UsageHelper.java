package com.veu.antivicio;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads real foreground usage statistics from Android UsageStatsManager
 * to identify where the user spends the most time and auto-enable matching rules.
 */
public final class UsageHelper {

    public static final class AppUsageRow {
        public final String packageName;
        public final String label;
        public final long foregroundMs;
        public final boolean monitored;
        public final String culprit;

        public AppUsageRow(String packageName, String label, long foregroundMs, boolean monitored, String culprit) {
            this.packageName = packageName;
            this.label = label;
            this.foregroundMs = foregroundMs;
            this.monitored = monitored;
            this.culprit = culprit;
        }
    }

    public static final Set<String> MONITORED_PACKAGES = new HashSet<>(Arrays.asList(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.kwai.video",
            "com.twitter.android",
            "com.facebook.katana",
            "com.instagram.barcelona",
            "com.snapchat.android",
            "com.reddit.frontpage"
    ));

    private static final Set<String> IGNORED_SYSTEM_PREFIXES = new HashSet<>(Arrays.asList(
            "com.android.settings",
            "com.android.systemui",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.veu.antivicio"
    ));

    public static boolean hasUsageAccess(Context ctx) {
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) return false;
            int mode = appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    ctx.getPackageName()
            );
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<AppUsageRow> getTopUsage(Context ctx, int limit) {
        List<AppUsageRow> result = new ArrayList<>();
        if (!hasUsageAccess(ctx)) return result;

        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return result;

        long end = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long startToday = cal.getTimeInMillis();

        Map<String, Long> totals = aggregate(usm, startToday, end);
        // Fallback to last 24h if early in the day and today is sparse
        if (totals.isEmpty()) {
            totals = aggregate(usm, end - (24L * 60L * 60L * 1000L), end);
        }

        PackageManager pm = ctx.getPackageManager();
        for (Map.Entry<String, Long> e : totals.entrySet()) {
            String pkg = e.getKey();
            long ms = e.getValue();
            if (ms < 60_000L) continue;
            if (IGNORED_SYSTEM_PREFIXES.contains(pkg)) continue;

            boolean monitored = MONITORED_PACKAGES.contains(pkg);
            String label = resolveLabel(pm, pkg);
            result.add(new AppUsageRow(pkg, label, ms, monitored, culpritForPackage(pkg)));
        }

        Collections.sort(result, new Comparator<AppUsageRow>() {
            @Override
            public int compare(AppUsageRow a, AppUsageRow b) {
                return Long.compare(b.foregroundMs, a.foregroundMs);
            }
        });

        if (result.size() > limit) {
            return new ArrayList<>(result.subList(0, limit));
        }
        return result;
    }

    private static Map<String, Long> aggregate(UsageStatsManager usm, long start, long end) {
        Map<String, Long> map = new HashMap<>();
        try {
            List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
            if (stats == null) return map;
            for (UsageStats s : stats) {
                if (s == null || s.getPackageName() == null) continue;
                long time = s.getTotalTimeInForeground();
                if (time <= 0) continue;
                Long prev = map.get(s.getPackageName());
                map.put(s.getPackageName(), (prev == null ? 0L : prev) + time);
            }
        } catch (Throwable ignored) {
        }
        return map;
    }

    private static String resolveLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(info);
            if (cs != null && cs.length() > 0) return cs.toString();
        } catch (Throwable ignored) {
        }
        if ("com.instagram.android".equals(pkg)) return "Instagram";
        if ("com.google.android.youtube".equals(pkg)) return "YouTube";
        if ("com.zhiliaoapp.musically".equals(pkg) || "com.ss.android.ugc.trill".equals(pkg)) return "TikTok";
        if ("com.twitter.android".equals(pkg)) return "X / Twitter";
        if ("com.facebook.katana".equals(pkg)) return "Facebook";
        if ("com.kwai.video".equals(pkg)) return "Kwai";
        return pkg;
    }

    public static String culpritForPackage(String pkg) {
        if ("com.instagram.android".equals(pkg)) return "Status, Reels e Explorar";
        if ("com.google.android.youtube".equals(pkg)) return "Shorts e autoplay";
        if ("com.zhiliaoapp.musically".equals(pkg) || "com.ss.android.ugc.trill".equals(pkg)) return "Rolagem Para Você";
        if ("com.kwai.video".equals(pkg)) return "Vídeos curtos";
        if ("com.twitter.android".equals(pkg)) return "Em alta e feed Para você";
        if ("com.facebook.katana".equals(pkg)) return "Stories e Reels";
        if ("com.instagram.barcelona".equals(pkg)) return "Feed sugerido";
        return "Uso frequente";
    }

    public static String formatDuration(long ms) {
        long totalMin = Math.max(1L, ms / 60_000L);
        long h = totalMin / 60L;
        long m = totalMin % 60L;
        if (h > 0 && m > 0) return h + "h " + m + "min";
        if (h > 0) return h + "h";
        return m + "min";
    }

    public static void autoConfigureFromUsage(Context ctx, VeuPrefs prefs) {
        if (prefs.isAutoConfigured()) return;
        List<AppUsageRow> top = getTopUsage(ctx, 6);
        if (top.isEmpty()) return;

        boolean hasInstaOrFb = false;
        boolean hasShortVideo = false;
        boolean hasNewsOrYt = false;

        for (AppUsageRow row : top) {
            if ("com.instagram.android".equals(row.packageName) || "com.facebook.katana".equals(row.packageName)) {
                hasInstaOrFb = true;
                hasShortVideo = true;
            }
            if ("com.zhiliaoapp.musically".equals(row.packageName)
                    || "com.ss.android.ugc.trill".equals(row.packageName)
                    || "com.kwai.video".equals(row.packageName)) {
                hasShortVideo = true;
            }
            if ("com.google.android.youtube".equals(row.packageName) || "com.twitter.android".equals(row.packageName)) {
                hasNewsOrYt = true;
                hasShortVideo = true;
            }
        }

        prefs.setCategoryBlocked(VeuPrefs.CAT_STATUS, hasInstaOrFb || true);
        prefs.setCategoryBlocked(VeuPrefs.CAT_DISCOVER, true);
        prefs.setCategoryBlocked(VeuPrefs.CAT_SHORTS, hasShortVideo || true);
        prefs.setCategoryBlocked(VeuPrefs.CAT_TRENDS, hasNewsOrYt || true);
        prefs.setAutoConfigured(true);
        prefs.setLastLog("Filtro criado automaticamente com base no seu uso.");
    }
}
