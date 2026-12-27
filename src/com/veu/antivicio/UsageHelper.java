package com.veu.antivicio;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
 * Reads real usage stats AND lists installed launchable apps so the user
 * can choose exactly which apps Véu adapts to.
 */
public final class UsageHelper {

    public static final class AppUsageRow {
        public final String packageName;
        public final String label;
        public final long foregroundMs;
        public final String culprit;

        public AppUsageRow(String packageName, String label, long foregroundMs, String culprit) {
            this.packageName = packageName;
            this.label = label;
            this.foregroundMs = foregroundMs;
            this.culprit = culprit;
        }
    }

    public static final class InstalledApp {
        public final String packageName;
        public final String label;
        public final boolean recommended;

        public InstalledApp(String packageName, String label, boolean recommended) {
            this.packageName = packageName;
            this.label = label;
            this.recommended = recommended;
        }
    }

    public static final Set<String> DEFAULT_SOCIAL_PACKAGES = new HashSet<>(Arrays.asList(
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
        if (totals.isEmpty()) {
            totals = aggregate(usm, end - (24L * 60L * 60L * 1000L), end);
        }

        PackageManager pm = ctx.getPackageManager();
        for (Map.Entry<String, Long> e : totals.entrySet()) {
            String pkg = e.getKey();
            long ms = e.getValue();
            if (ms < 60_000L || IGNORED_SYSTEM_PREFIXES.contains(pkg)) continue;
            result.add(new AppUsageRow(pkg, resolveLabel(pm, pkg), ms, culpritForPackage(pkg)));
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

    public static List<InstalledApp> getInstalledApps(Context ctx) {
        List<InstalledApp> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        PackageManager pm = ctx.getPackageManager();

        // Always put popular social apps that exist on the device or commonly targeted at the top
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        try {
            List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    if (ri == null || ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || seen.contains(pkg) || IGNORED_SYSTEM_PREFIXES.contains(pkg)) continue;
                    seen.add(pkg);
                    String label = resolveLabel(pm, pkg);
                    apps.add(new InstalledApp(pkg, label, DEFAULT_SOCIAL_PACKAGES.contains(pkg)));
                }
            }
        } catch (Throwable ignored) {
        }

        // Sort: recommended social apps first, then alphabetically
        Collections.sort(apps, new Comparator<InstalledApp>() {
            @Override
            public int compare(InstalledApp a, InstalledApp b) {
                if (a.recommended != b.recommended) return a.recommended ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return apps;
    }

    public static String resolveAppLabel(Context ctx, String pkg) {
        return resolveLabel(ctx.getPackageManager(), pkg);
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
        if ("com.instagram.barcelona".equals(pkg)) return "Threads";
        if ("com.kwai.video".equals(pkg)) return "Kwai";
        if ("com.snapchat.android".equals(pkg)) return "Snapchat";
        if ("com.reddit.frontpage".equals(pkg)) return "Reddit";
        return pkg;
    }

    public static String culpritForPackage(String pkg) {
        if ("com.instagram.android".equals(pkg)) return "Status, Reels e Explorar";
        if ("com.google.android.youtube".equals(pkg)) return "Shorts e autoplay";
        if ("com.zhiliaoapp.musically".equals(pkg) || "com.ss.android.ugc.trill".equals(pkg)) return "Para Você infinito";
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
        List<AppUsageRow> top = getTopUsage(ctx, 8);
        if (top.isEmpty()) return;

        for (AppUsageRow row : top) {
            if (DEFAULT_SOCIAL_PACKAGES.contains(row.packageName)) {
                VeuPrefs.AppRule rule = prefs.getRule(row.packageName);
                rule.enabled = true;
                prefs.saveRule(rule);
            }
        }
        prefs.setAutoConfigured(true);
        prefs.setLastLog("Apps mais usados protegidos automaticamente.");
    }
}
