package com.veu.antivicio;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Low-latency AccessibilityService tailored to the exact apps chosen by the user.
 *
 * Speed & anti-craving design:
 * 1. Single-pass bounded BFS traversal (no repeated full-tree queries).
 * 2. Instant click/tab interception BEFORE addictive screens even finish rendering.
 * 3. 100% opaque solid shield + optional instant BACK / HOME action to prevent peeking.
 */
public final class VeuAccessibilityService extends AccessibilityService {
    private static VeuAccessibilityService activeInstance;

    private VeuPrefs prefs;
    private OverlayManager overlay;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastActionMs = 0L;
    private static final long ACTION_COOLDOWN_MS = 450L;

    public static void hideOverlayIfRunning() {
        VeuAccessibilityService s = activeInstance;
        if (s != null && s.overlay != null) {
            s.overlay.hideImmediate();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeInstance = this;
        prefs = new VeuPrefs(this);
        overlay = new OverlayManager(this, prefs);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null || overlay == null) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        // Always hide immediately when moving to any non-selected app or system home
        if ("com.veu.antivicio".equals(pkg)) {
            overlay.hideImmediate();
            return;
        }
        if ("com.android.systemui".equals(pkg)) {
            return;
        }

        if (!prefs.isFilterEnabled() || !overlay.canDrawOverlays()) {
            overlay.hideImmediate();
            return;
        }

        VeuPrefs.AppRule rule = prefs.getRule(pkg);
        if (!rule.enabled) {
            overlay.hideImmediate();
            return;
        }

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int sw = dm.widthPixels;
        int sh = dm.heightPixels;
        String appLabel = UsageHelper.resolveAppLabel(this, pkg);

        // If user explicitly chose "Fechar app" for this specific app:
        if (VeuPrefs.ACTION_CLOSE.equals(rule.actionMode)) {
            if (!prefs.isTemporarilyUnlocked(pkg, VeuPrefs.CAT_DISCOVER)) {
                overlay.showSolidImmediate(pkg, VeuPrefs.CAT_DISCOVER, appLabel, new Rect(0, 0, sw, sh), rule.darkSurface);
                executeGlobalActionWithCooldown(GLOBAL_ACTION_HOME);
                return;
            }
        }

        int type = event.getEventType();

        // Fast path 1: intercept tab/button CLICKS immediately (before Reels/Shorts/Explore renders!)
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED || type == AccessibilityEvent.TYPE_VIEW_SELECTED) {
            String clickedCat = classifyClickedEvent(event, rule);
            if (clickedCat != null && prefs.shouldBlockNow(pkg, clickedCat)) {
                Rect flashRect = new Rect(0, 0, sw, sh);
                overlay.showSolidImmediate(pkg, clickedCat, appLabel, flashRect, rule.darkSurface);
                prefs.recordBlockedEvent();
                if (VeuPrefs.ACTION_BACK.equals(rule.actionMode)) {
                    executeGlobalActionWithCooldown(GLOBAL_ACTION_BACK);
                    scheduleHideAfter(220);
                }
                return;
            }
        }

        // Fast path 2: single-pass bounded BFS scan of the active screen
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        try {
            ScanResult found = scanWindowFast(root, pkg, rule, sw, sh);
            if (found != null && prefs.shouldBlockNow(pkg, found.category)) {
                if (found.fullScreen && VeuPrefs.ACTION_BACK.equals(rule.actionMode)) {
                    // Instant solid shield + BACK so the user never even sits staring at Reels/Shorts!
                    overlay.showSolidImmediate(pkg, found.category, appLabel, found.bounds, rule.darkSurface);
                    prefs.recordBlockedEvent();
                    executeGlobalActionWithCooldown(GLOBAL_ACTION_BACK);
                    scheduleHideAfter(240);
                } else {
                    overlay.showSolidImmediate(pkg, found.category, appLabel, found.bounds, rule.darkSurface);
                }
            } else {
                overlay.hideImmediate();
            }
        } catch (Throwable ignored) {
            overlay.hideImmediate();
        }
    }

    private String classifyClickedEvent(AccessibilityEvent event, VeuPrefs.AppRule rule) {
        StringBuilder sb = new StringBuilder();
        if (event.getContentDescription() != null) sb.append(event.getContentDescription()).append(' ');
        if (event.getText() != null) {
            for (CharSequence cs : event.getText()) {
                if (cs != null) sb.append(cs).append(' ');
            }
        }
        String text = sb.toString().toLowerCase(Locale.ROOT);
        if (rule.blockShorts && (containsAny(text, "reels", "shorts", "para você", "for you", "clipe"))) {
            return VeuPrefs.CAT_SHORTS;
        }
        if (rule.blockDiscover && (containsAny(text, "explorar", "explore", "descobrir", "discover"))) {
            return VeuPrefs.CAT_DISCOVER;
        }
        if (rule.blockStatus && (containsAny(text, "story", "stories", "status"))) {
            return VeuPrefs.CAT_STATUS;
        }
        if (rule.blockTrends && (containsAny(text, "em alta", "trending", "assuntos do momento"))) {
            return VeuPrefs.CAT_TRENDS;
        }
        return null;
    }

    private static final class ScanResult {
        final String category;
        final Rect bounds;
        final boolean fullScreen;

        ScanResult(String category, Rect bounds, boolean fullScreen) {
            this.category = category;
            this.bounds = bounds;
            this.fullScreen = fullScreen;
        }
    }

    /**
     * Single-pass bounded BFS traversal (max 95 nodes) — orders of magnitude faster than
     * calling findAccessibilityNodeInfosByText/ByViewId repeatedly on every scroll event.
     */
    private ScanResult scanWindowFast(AccessibilityNodeInfo root, String pkg, VeuPrefs.AppRule rule, int sw, int sh) {
        Deque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int visited = 0;
        final int MAX_NODES = 95;

        Rect statusRect = null;
        Rect discoverRect = null;
        Rect shortsRect = null;
        Rect trendsRect = null;
        boolean onFullShorts = false;
        boolean onFullExplore = false;

        boolean isInstagram = "com.instagram.android".equals(pkg);
        boolean isYouTube = "com.google.android.youtube".equals(pkg);
        boolean isTikTokLike = "com.zhiliaoapp.musically".equals(pkg)
                || "com.ss.android.ugc.trill".equals(pkg)
                || "com.kwai.video".equals(pkg);

        boolean seesInboxOrProfile = false;
        boolean seesForYou = false;

        while (!queue.isEmpty() && visited < MAX_NODES) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            visited++;

            if (!node.isVisibleToUser()) continue;

            String id = node.getViewIdResourceName();
            CharSequence txtCs = node.getText();
            CharSequence descCs = node.getContentDescription();
            String idLow = id == null ? "" : id.toLowerCase(Locale.ROOT);
            String txtLow = txtCs == null ? "" : txtCs.toString().toLowerCase(Locale.ROOT);
            String descLow = descCs == null ? "" : descCs.toString().toLowerCase(Locale.ROOT);

            // Track full-screen short-video apps (TikTok / Kwai)
            if (isTikTokLike) {
                if (containsAny(txtLow, "caixa de entrada", "inbox", "mensagens", "perfil", "profile")
                        || containsAny(descLow, "inbox", "profile", "perfil")) {
                    seesInboxOrProfile = true;
                }
                if (containsAny(txtLow, "para você", "for you")) {
                    seesForYou = true;
                }
            }

            // 1. Short-form videos (highest priority)
            if (rule.blockShorts && shortsRect == null) {
                if (isInstagram && (idLow.contains("clips_viewer_view_pager") || idLow.contains("clips_viewer_container"))) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.40f) {
                        shortsRect = new Rect(0, 0, sw, sh);
                        onFullShorts = true;
                        break;
                    }
                }
                if (isYouTube && (idLow.contains("reel_player_page_container") || idLow.contains("reel_recycler"))) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.40f) {
                        shortsRect = new Rect(0, 0, sw, sh);
                        onFullShorts = true;
                        break;
                    }
                }
                if (isYouTube && (idLow.contains("reel_shelf") || txtLow.equals("shorts"))) {
                    Rect r = boundsOf(node);
                    if (r.top > sh * 0.14f && r.top < sh * 0.72f) {
                        shortsRect = new Rect(0, Math.max(0, r.top - 8), sw, Math.min(sh, Math.max(r.bottom, r.top + (int) (sh * 0.30f))));
                    }
                }
                // Generic Reels/Shorts viewer detection for any user-selected app
                if (!isInstagram && !isYouTube && (idLow.contains("reels_viewer") || idLow.contains("shorts_player") || idLow.contains("clips_viewer"))) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.45f) {
                        shortsRect = new Rect(0, 0, sw, sh);
                        onFullShorts = true;
                        break;
                    }
                }
            }

            // 2. Status / Stories tray (cover strictly edge-to-edge so zero peek!)
            if (rule.blockStatus && statusRect == null) {
                if (idLow.contains("reels_tray_container")
                        || idLow.contains("story_ring")
                        || idLow.contains("stories_tray")
                        || (isInstagram && idLow.contains("row_profile_header") && descLow.contains("story"))
                        || containsAny(txtLow, "criar story", "create story", "atualizações de status", "status updates")) {
                    Rect r = boundsOf(node);
                    if (r.top < sh * 0.40f && r.height() > 50) {
                        int bottom = Math.max(r.bottom + 12, r.top + (int) (sh * 0.155f));
                        statusRect = new Rect(0, Math.max(0, r.top - 4), sw, Math.min(sh, bottom));
                    }
                }
            }

            // 3. Explore / Suggested / Algorithmic feed
            if (rule.blockDiscover && discoverRect == null) {
                if (idLow.contains("explore_grid") || idLow.contains("discovery_grid")) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.25f) {
                        discoverRect = new Rect(0, 0, sw, sh);
                        onFullExplore = true;
                    }
                } else if (containsAny(txtLow, "sugerido para você", "suggested for you", "sugestões para você", "recomendados para você")) {
                    Rect r = boundsOf(node);
                    if (r.top > sh * 0.10f && r.top < sh * 0.82f) {
                        discoverRect = new Rect(0, Math.max(0, r.top - 10), sw, Math.min(sh, r.top + (int) (sh * 0.46f)));
                    }
                }
            }

            // 4. Trending / Autoplay
            if (rule.blockTrends && trendsRect == null) {
                if (containsAny(txtLow, "assuntos do momento", "trending", "o que está acontecendo", "a seguir", "up next")
                        || idLow.contains("trends_module")) {
                    Rect r = boundsOf(node);
                    if (r.top > sh * 0.10f && r.top < sh * 0.82f) {
                        trendsRect = new Rect(0, Math.max(0, r.top - 8), sw, Math.min(sh, r.top + (int) (sh * 0.34f)));
                    }
                }
            }

            // Enqueue children (bounded depth implicitly by MAX_NODES)
            int childCount = node.getChildCount();
            for (int i = 0; i < childCount && queue.size() + visited < MAX_NODES + 24; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }

        if (isTikTokLike && rule.blockShorts && (seesForYou || !seesInboxOrProfile)) {
            return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
        }
        if (shortsRect != null) return new ScanResult(VeuPrefs.CAT_SHORTS, shortsRect, onFullShorts);
        if (discoverRect != null) return new ScanResult(VeuPrefs.CAT_DISCOVER, discoverRect, onFullExplore);
        if (statusRect != null) return new ScanResult(VeuPrefs.CAT_STATUS, statusRect, false);
        if (trendsRect != null) return new ScanResult(VeuPrefs.CAT_TRENDS, trendsRect, false);
        return null;
    }

    private Rect boundsOf(AccessibilityNodeInfo node) {
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        return r;
    }

    private boolean containsAny(String haystack, String... needles) {
        if (haystack == null || haystack.isEmpty()) return false;
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private void executeGlobalActionWithCooldown(int action) {
        long now = System.currentTimeMillis();
        if (now - lastActionMs < ACTION_COOLDOWN_MS) return;
        lastActionMs = now;
        try {
            performGlobalAction(action);
        } catch (Throwable ignored) {
        }
    }

    private void scheduleHideAfter(long ms) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (overlay != null) overlay.hideImmediate();
            }
        }, ms);
    }

    @Override
    public void onInterrupt() {
        if (overlay != null) overlay.hideImmediate();
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) activeInstance = null;
        if (overlay != null) overlay.hideImmediate();
        super.onDestroy();
    }
}
