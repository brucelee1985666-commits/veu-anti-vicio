package com.veu.antivicio;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/**
 * Monitors supported social/video apps via AccessibilityService to detect
 * Status/Stories, Reels/Shorts/"Para Você", Explore/Suggested feeds, and Trending modules,
 * placing a quiet translucent veil ONLY over the addictive region while keeping
 * original app colors and followed content untouched.
 */
public final class VeuAccessibilityService extends AccessibilityService {
    private static VeuAccessibilityService activeInstance;
    private VeuPrefs prefs;
    private OverlayManager overlay;
    private String lastPkg = "";

    public static void hideOverlayIfRunning() {
        VeuAccessibilityService s = activeInstance;
        if (s != null && s.overlay != null) {
            s.overlay.hide();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeInstance = this;
        prefs = new VeuPrefs(this);
        overlay = new OverlayManager(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null || overlay == null) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        // Hide overlay immediately on non-monitored apps (home, WhatsApp, Véu, Settings, etc.)
        if (!UsageHelper.MONITORED_PACKAGES.contains(pkg)) {
            if (!pkg.equals("com.veu.antivicio") && !pkg.equals("com.android.systemui")) {
                overlay.hide();
                lastPkg = pkg;
            }
            return;
        }
        lastPkg = pkg;

        if (!prefs.isFilterEnabled() || !overlay.canDrawOverlays()) {
            overlay.hide();
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int sw = dm.widthPixels;
            int sh = dm.heightPixels;

            if ("com.instagram.android".equals(pkg)) {
                handleInstagram(root, sw, sh);
            } else if ("com.google.android.youtube".equals(pkg)) {
                handleYouTube(root, sw, sh);
            } else if ("com.zhiliaoapp.musically".equals(pkg)
                    || "com.ss.android.ugc.trill".equals(pkg)
                    || "com.kwai.video".equals(pkg)) {
                handleShortVideoApp(root, pkg, sw, sh);
            } else if ("com.twitter.android".equals(pkg)) {
                handleTwitter(root, sw, sh);
            } else if ("com.facebook.katana".equals(pkg)) {
                handleFacebook(root, sw, sh);
            } else {
                overlay.hide();
            }
        } catch (Throwable ignored) {
            overlay.hide();
        }
    }

    private void handleInstagram(AccessibilityNodeInfo root, int sw, int sh) {
        // 1. Reels full-screen viewer
        if (prefs.shouldBlockNow(VeuPrefs.CAT_SHORTS)) {
            Rect reelsBounds = findFirstBoundsById(root,
                    "com.instagram.android:id/clips_viewer_view_pager",
                    "com.instagram.android:id/clips_viewer_container");
            if (reelsBounds != null && reelsBounds.height() > sh * 0.45f) {
                Rect safe = new Rect(0, (int) (sh * 0.11f), sw, (int) (sh * 0.87f));
                overlay.showOrUpdate(VeuPrefs.CAT_SHORTS, "Instagram", safe, true);
                return;
            }
        }

        // 2. Status / Stories tray at the top of home feed (leaves followed posts below visible!)
        if (prefs.shouldBlockNow(VeuPrefs.CAT_STATUS)) {
            Rect stories = findFirstBoundsById(root,
                    "com.instagram.android:id/reels_tray_container",
                    "com.instagram.android:id/story_ring");
            if (stories != null && stories.height() > 60 && stories.top < sh * 0.35f) {
                Rect tray = new Rect(0, Math.max(0, stories.top), sw, Math.min(sh, stories.bottom + 8));
                overlay.showOrUpdate(VeuPrefs.CAT_STATUS, "Instagram", tray, false);
                return;
            }
        }

        // 3. Explore grid / Suggested posts
        if (prefs.shouldBlockNow(VeuPrefs.CAT_DISCOVER)) {
            Rect explore = findFirstBoundsById(root,
                    "com.instagram.android:id/explore_grid",
                    "com.instagram.android:id/discovery_grid");
            if (explore != null && explore.height() > sh * 0.30f) {
                Rect safe = new Rect(0, Math.max((int) (sh * 0.12f), explore.top), sw, (int) (sh * 0.87f));
                overlay.showOrUpdate(VeuPrefs.CAT_DISCOVER, "Instagram", safe, false);
                return;
            }
            if (containsText(root, "sugerido para você", "suggested for you", "sugestões para você")) {
                Rect sug = findTextBounds(root, "sugerido para você", "suggested for you", "sugestões para você");
                if (sug != null && sug.top > sh * 0.12f && sug.top < sh * 0.80f) {
                    Rect card = new Rect(18, sug.top, sw - 18, Math.min((int) (sh * 0.85f), sug.top + (int) (sh * 0.42f)));
                    overlay.showOrUpdate(VeuPrefs.CAT_DISCOVER, "Instagram", card, false);
                    return;
                }
            }
        }

        overlay.hide();
    }

    private void handleYouTube(AccessibilityNodeInfo root, int sw, int sh) {
        if (prefs.shouldBlockNow(VeuPrefs.CAT_SHORTS)) {
            Rect shortsPlayer = findFirstBoundsById(root,
                    "com.google.android.youtube:id/reel_player_page_container",
                    "com.google.android.youtube:id/reel_recycler");
            if (shortsPlayer != null && shortsPlayer.height() > sh * 0.45f) {
                Rect safe = new Rect(0, (int) (sh * 0.10f), sw, (int) (sh * 0.88f));
                overlay.showOrUpdate(VeuPrefs.CAT_SHORTS, "YouTube", safe, true);
                return;
            }
            Rect shelf = findFirstBoundsById(root, "com.google.android.youtube:id/reel_shelf_root");
            if (shelf != null && shelf.height() > 120) {
                overlay.showOrUpdate(VeuPrefs.CAT_SHORTS, "YouTube", shelf, false);
                return;
            }
            Rect textShorts = findTextBounds(root, "shorts");
            if (textShorts != null && textShorts.top > sh * 0.16f && textShorts.top < sh * 0.65f) {
                Rect box = new Rect(16, textShorts.top, sw - 16, Math.min((int) (sh * 0.85f), textShorts.top + (int) (sh * 0.30f)));
                overlay.showOrUpdate(VeuPrefs.CAT_SHORTS, "YouTube", box, false);
                return;
            }
        }

        if (prefs.shouldBlockNow(VeuPrefs.CAT_TRENDS)) {
            Rect rec = findTextBounds(root, "a seguir", "up next");
            if (rec != null && rec.top > sh * 0.35f && rec.top < sh * 0.80f) {
                Rect box = new Rect(16, rec.top, sw - 16, Math.min((int) (sh * 0.88f), rec.top + (int) (sh * 0.28f)));
                overlay.showOrUpdate(VeuPrefs.CAT_TRENDS, "YouTube", box, false);
                return;
            }
        }

        overlay.hide();
    }

    private void handleShortVideoApp(AccessibilityNodeInfo root, String pkg, int sw, int sh) {
        String label = "com.kwai.video".equals(pkg) ? "Kwai" : "TikTok";
        if (prefs.shouldBlockNow(VeuPrefs.CAT_SHORTS)) {
            // Keep top bar (Seguindo / Search) & bottom bar (Inbox / Profile) accessible!
            boolean onInboxOrProfile = containsText(root, "caixa de entrada", "inbox", "mensagens", "perfil", "profile");
            boolean onForYou = containsText(root, "para você", "for you");
            if (onForYou || !onInboxOrProfile) {
                Rect safe = new Rect(0, (int) (sh * 0.13f), sw, (int) (sh * 0.86f));
                overlay.showOrUpdate(VeuPrefs.CAT_SHORTS, label, safe, true);
                return;
            }
        }
        overlay.hide();
    }

    private void handleTwitter(AccessibilityNodeInfo root, int sw, int sh) {
        if (prefs.shouldBlockNow(VeuPrefs.CAT_TRENDS)) {
            Rect trends = findTextBounds(root, "assuntos do momento", "trending", "o que está acontecendo");
            if (trends != null && trends.top > sh * 0.10f && trends.top < sh * 0.72f) {
                Rect box = new Rect(16, trends.top, sw - 16, Math.min((int) (sh * 0.85f), trends.top + (int) (sh * 0.35f)));
                overlay.showOrUpdate(VeuPrefs.CAT_TRENDS, "X", box, false);
                return;
            }
        }
        overlay.hide();
    }

    private void handleFacebook(AccessibilityNodeInfo root, int sw, int sh) {
        if (prefs.shouldBlockNow(VeuPrefs.CAT_STATUS)) {
            Rect stories = findTextBounds(root, "criar story", "create story", "stories");
            if (stories != null && stories.top > sh * 0.08f && stories.top < sh * 0.38f) {
                Rect box = new Rect(0, stories.top, sw, Math.min((int) (sh * 0.55f), stories.top + (int) (sh * 0.22f)));
                overlay.showOrUpdate(VeuPrefs.CAT_STATUS, "Facebook", box, false);
                return;
            }
        }
        overlay.hide();
    }

    private Rect findFirstBoundsById(AccessibilityNodeInfo root, String... ids) {
        for (String id : ids) {
            try {
                List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(id);
                if (list != null && !list.isEmpty()) {
                    for (AccessibilityNodeInfo n : list) {
                        if (n == null || !n.isVisibleToUser()) continue;
                        Rect r = new Rect();
                        n.getBoundsInScreen(r);
                        if (!r.isEmpty()) return r;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private boolean containsText(AccessibilityNodeInfo root, String... terms) {
        return findTextBounds(root, terms) != null;
    }

    private Rect findTextBounds(AccessibilityNodeInfo root, String... terms) {
        for (String t : terms) {
            try {
                List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(t);
                if (list != null && !list.isEmpty()) {
                    for (AccessibilityNodeInfo n : list) {
                        if (n == null || !n.isVisibleToUser()) continue;
                        CharSequence txt = n.getText();
                        CharSequence desc = n.getContentDescription();
                        String combined = ((txt == null ? "" : txt.toString()) + " " + (desc == null ? "" : desc.toString()))
                                .toLowerCase(Locale.ROOT);
                        if (combined.contains(t.toLowerCase(Locale.ROOT))) {
                            Rect r = new Rect();
                            n.getBoundsInScreen(r);
                            if (!r.isEmpty()) return r;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Override
    public void onInterrupt() {
        if (overlay != null) overlay.hide();
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) activeInstance = null;
        if (overlay != null) overlay.hide();
        super.onDestroy();
    }
}
