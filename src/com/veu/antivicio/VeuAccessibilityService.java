package com.veu.antivicio;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Véu v2.1 AccessibilityService:
 * - Real-time detection with 450-node single-pass BFS (fixes v2.0 95-node early cutoff!).
 * - Inspects event.getSource() + parent/children on tab clicks/selections.
 * - Detects selected bottom nav tabs (works even when Instagram/YouTube obfuscate view IDs!).
 * - Supports WhatsApp Updates/Status, Instagram, YouTube, TikTok, Kwai, X, Facebook, AND any custom app!
 * - Records live diagnostic status so issues are never invisible.
 */
public final class VeuAccessibilityService extends AccessibilityService {
    private static VeuAccessibilityService activeInstance;

    private VeuPrefs prefs;
    private OverlayManager overlay;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastActionMs = 0L;
    private String lastForegroundPkg = "";
    private static final long ACTION_COOLDOWN_MS = 450L;

    public static boolean isRunning() {
        return activeInstance != null;
    }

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
        prefs.setDebugStatus("Serviço conectado e pronto.");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null || overlay == null) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        // Ignore keyboard / system UI transients so overlays don't flicker
        if ("com.android.systemui".equals(pkg) || pkg.contains("inputmethod") || pkg.contains("honeyboard")) {
            return;
        }

        // Ignore Véu's own UI and DecisionActivity
        if ("com.veu.antivicio".equals(pkg)) {
            overlay.hideImmediate();
            return;
        }

        int eventType = event.getEventType();
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            lastForegroundPkg = pkg;
            prefs.setDebugPkg(UsageHelper.resolveAppLabel(this, pkg));
        }

        if (!prefs.isFilterEnabled()) {
            overlay.hideImmediate();
            prefs.setDebugStatus("Filtro pausado pelo interruptor principal.");
            return;
        }
        if (!overlay.canDrawOverlays()) {
            overlay.hideImmediate();
            prefs.setDebugStatus("Falta permissão: Sobreposição na tela.");
            return;
        }

        VeuPrefs.AppRule rule = prefs.getRule(pkg);
        if (!rule.enabled) {
            overlay.hideImmediate();
            return;
        }

        Point size = getRealScreenSize();
        int sw = size.x;
        int sh = size.y;
        String appLabel = UsageHelper.resolveAppLabel(this, pkg);

        // If user chose "Fechar o app imediatamente" OR it's a non-social custom app
        boolean isKnownSocial = UsageHelper.DEFAULT_SOCIAL_PACKAGES.contains(pkg)
                || "com.whatsapp".equals(pkg)
                || "com.whatsapp.w4b".equals(pkg);

        if (VeuPrefs.ACTION_CLOSE.equals(rule.actionMode) || !isKnownSocial) {
            if (!prefs.isTemporarilyUnlocked(pkg, VeuPrefs.CAT_DISCOVER)) {
                overlay.showSolidImmediate(pkg, VeuPrefs.CAT_DISCOVER, appLabel, new Rect(0, 0, sw, sh), rule.darkSurface);
                prefs.recordBlockedEvent();
                prefs.setDebugStatus("Bloqueado: " + appLabel + " (app fechado)");
                executeGlobalActionWithCooldown(GLOBAL_ACTION_HOME);
                scheduleRecheck(450, pkg);
                return;
            }
            overlay.hideImmediate();
            return;
        }

        // Fast Path 1: intercept tab/button CLICKS & SELECTIONS using event + event.getSource()!
        if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED || eventType == AccessibilityEvent.TYPE_VIEW_SELECTED) {
            String clickedCat = classifyEventAndSource(event, rule);
            if (clickedCat != null && prefs.shouldBlockNow(pkg, clickedCat)) {
                overlay.showSolidImmediate(pkg, clickedCat, appLabel, new Rect(0, 0, sw, sh), rule.darkSurface);
                prefs.recordBlockedEvent();
                prefs.setDebugStatus("Bloqueado clique: " + VeuPrefs.getCategoryLabel(clickedCat) + " em " + appLabel);
                if (VeuPrefs.ACTION_BACK.equals(rule.actionMode)) {
                    executeGlobalActionWithCooldown(GLOBAL_ACTION_BACK);
                    scheduleRecheck(420, pkg);
                }
                return;
            }
        }

        // Fast Path 2: bounded single-pass BFS scan (450 nodes — fast & complete!)
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        evaluateRoot(root, pkg, appLabel, rule, sw, sh);
    }

    private void evaluateRoot(AccessibilityNodeInfo root, String pkg, String appLabel,
                              VeuPrefs.AppRule rule, int sw, int sh) {
        try {
            ScanResult found = scanWindow(root, pkg, rule, sw, sh);
            if (found != null && prefs.shouldBlockNow(pkg, found.category)) {
                overlay.showSolidImmediate(pkg, found.category, appLabel, found.bounds, rule.darkSurface);
                prefs.setDebugStatus("Bloqueado: " + VeuPrefs.getCategoryLabel(found.category) + " em " + appLabel);
                if (found.fullScreen && VeuPrefs.ACTION_BACK.equals(rule.actionMode)) {
                    prefs.recordBlockedEvent();
                    executeGlobalActionWithCooldown(GLOBAL_ACTION_BACK);
                    scheduleRecheck(450, pkg);
                }
            } else {
                overlay.hideImmediate();
            }
        } catch (Throwable err) {
            overlay.hideImmediate();
            prefs.setDebugStatus("ERRO scan: " + err.getClass().getSimpleName());
        }
    }

    private String classifyEventAndSource(AccessibilityEvent event, VeuPrefs.AppRule rule) {
        StringBuilder sb = new StringBuilder();
        appendEventText(sb, event);

        AccessibilityNodeInfo src = event.getSource();
        if (src != null) {
            appendNodeTextRecursive(sb, src, 0, 2);
            AccessibilityNodeInfo parent = src.getParent();
            if (parent != null) {
                appendNodeLabel(sb, parent);
            }
        }

        String text = sb.toString().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) return null;

        if (rule.blockShorts && containsAny(text, "reels", "shorts", "para você", "for you", "clips_tab")) {
            return VeuPrefs.CAT_SHORTS;
        }
        if (rule.blockDiscover && containsAny(text, "explorar", "explore", "descobrir", "discover", "search_tab")) {
            return VeuPrefs.CAT_DISCOVER;
        }
        if (rule.blockStatus && containsAny(text, "atualizações", "updates", "story", "stories", "status")) {
            return VeuPrefs.CAT_STATUS;
        }
        if (rule.blockTrends && containsAny(text, "em alta", "trending", "assuntos do momento")) {
            return VeuPrefs.CAT_TRENDS;
        }
        return null;
    }

    private void appendEventText(StringBuilder sb, AccessibilityEvent event) {
        if (event.getContentDescription() != null) sb.append(event.getContentDescription()).append(' ');
        if (event.getText() != null) {
            for (CharSequence cs : event.getText()) {
                if (cs != null) sb.append(cs).append(' ');
            }
        }
    }

    private void appendNodeLabel(StringBuilder sb, AccessibilityNodeInfo n) {
        if (n.getViewIdResourceName() != null) sb.append(n.getViewIdResourceName()).append(' ');
        if (n.getContentDescription() != null) sb.append(n.getContentDescription()).append(' ');
        if (n.getText() != null) sb.append(n.getText()).append(' ');
    }

    private void appendNodeTextRecursive(StringBuilder sb, AccessibilityNodeInfo n, int depth, int maxDepth) {
        appendNodeLabel(sb, n);
        if (depth >= maxDepth) return;
        int c = Math.min(n.getChildCount(), 6);
        for (int i = 0; i < c; i++) {
            AccessibilityNodeInfo child = n.getChild(i);
            if (child != null) appendNodeTextRecursive(sb, child, depth + 1, maxDepth);
        }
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

    private ScanResult scanWindow(AccessibilityNodeInfo root, String pkg, VeuPrefs.AppRule rule, int sw, int sh) {
        Deque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int visited = 0;
        final int MAX_NODES = 450;

        boolean isInstagram = "com.instagram.android".equals(pkg);
        boolean isYouTube = "com.google.android.youtube".equals(pkg);
        boolean isWhatsApp = "com.whatsapp".equals(pkg) || "com.whatsapp.w4b".equals(pkg);
        boolean isTwitter = "com.twitter.android".equals(pkg);
        boolean isFacebook = "com.facebook.katana".equals(pkg);
        boolean isTikTokLike = "com.zhiliaoapp.musically".equals(pkg)
                || "com.ss.android.ugc.trill".equals(pkg)
                || "com.kwai.video".equals(pkg);

        Rect statusRect = null;
        Rect discoverRect = null;
        Rect shortsRect = null;
        Rect trendsRect = null;
        boolean onFullShorts = false;
        boolean onFullExplore = false;

        boolean seesInboxOrProfile = false;
        boolean seesForYou = false;
        boolean seesSearchInput = false;
        int shortsClues = 0;

        while (!queue.isEmpty() && visited < MAX_NODES) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            visited++;

            if (!node.isVisibleToUser()) continue;

            String id = node.getViewIdResourceName();
            String cls = node.getClassName() == null ? "" : node.getClassName().toString();
            CharSequence txtCs = node.getText();
            CharSequence descCs = node.getContentDescription();
            String idLow = id == null ? "" : id.toLowerCase(Locale.ROOT);
            String txtLow = txtCs == null ? "" : txtCs.toString().toLowerCase(Locale.ROOT).trim();
            String descLow = descCs == null ? "" : descCs.toString().toLowerCase(Locale.ROOT).trim();
            String label = (txtLow + " " + descLow).trim();
            boolean selected = node.isSelected();

            if (cls.contains("EditText")) {
                seesSearchInput = true;
            }

            // TikTok / Kwai signals
            if (isTikTokLike) {
                if (containsAny(label, "caixa de entrada", "inbox", "mensagens", "perfil", "profile", "seguindo", "following")) {
                    seesInboxOrProfile = true;
                }
                if (containsAny(label, "para você", "for you")) {
                    seesForYou = true;
                }
            }

            // Selected bottom tab detection (immune to obfuscated view IDs!)
            if (selected) {
                if (rule.blockShorts && (isInstagram || isYouTube || isFacebook)
                        && containsAny(label, "reels", "shorts")) {
                    return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
                }
                if (rule.blockDiscover && isInstagram && !seesSearchInput
                        && containsAny(label, "explorar", "explore", "pesquisar", "search")) {
                    discoverRect = new Rect(0, 0, sw, sh);
                    onFullExplore = true;
                }
                if (rule.blockStatus && isWhatsApp && containsAny(label, "atualizações", "updates", "status")) {
                    return new ScanResult(VeuPrefs.CAT_STATUS, new Rect(0, (int) (sh * 0.08f), sw, (int) (sh * 0.88f)), true);
                }
                if (rule.blockTrends && isTwitter && containsAny(label, "para você", "for you")) {
                    return new ScanResult(VeuPrefs.CAT_TRENDS, new Rect(0, (int) (sh * 0.12f), sw, (int) (sh * 0.90f)), true);
                }
            }

            // View ID + Text signals
            if (rule.blockShorts && shortsRect == null) {
                if (isInstagram && (idLow.contains("clips_viewer") || idLow.contains("reels_viewer")
                        || containsAny(label, "áudio original", "original audio", "usar áudio", "use audio"))) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.35f || containsAny(label, "áudio original", "original audio", "usar áudio", "use audio")) {
                        return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
                    }
                }
                if (isYouTube && (idLow.contains("reel_player") || idLow.contains("reel_recycler"))) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.35f) {
                        return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
                    }
                }
                if (isYouTube) {
                    if (containsAny(label, "remixar", "remix", "não gostei", "dislike")) shortsClues++;
                    if (shortsClues >= 2) {
                        return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
                    }
                    if (idLow.contains("reel_shelf") || (txtLow.equals("shorts") && boundsOf(node).top > sh * 0.12f && boundsOf(node).top < sh * 0.78f)) {
                        Rect r = boundsOf(node);
                        shortsRect = new Rect(0, Math.max(0, r.top - 10), sw, Math.min(sh, Math.max(r.bottom, r.top + (int) (sh * 0.32f))));
                    }
                }
            }

            if (rule.blockStatus && statusRect == null) {
                if (isInstagram && (idLow.contains("reels_tray") || idLow.contains("story_ring")
                        || containsAny(label, "seu story", "your story", "story de"))) {
                    Rect r = boundsOf(node);
                    if (r.top < sh * 0.38f && r.bottom > 40) {
                        int bottom = Math.max(r.bottom + 14, r.top + (int) (sh * 0.165f));
                        statusRect = new Rect(0, Math.max(0, r.top - 6), sw, Math.min(sh, bottom));
                    }
                } else if (isFacebook && containsAny(label, "criar story", "create story", "stories")) {
                    Rect r = boundsOf(node);
                    if (r.top < sh * 0.42f && r.bottom > 40) {
                        statusRect = new Rect(0, Math.max(0, r.top - 8), sw, Math.min(sh, r.top + (int) (sh * 0.26f)));
                    }
                } else if (isWhatsApp && containsAny(txtLow, "canais", "channels", "meu status", "my status")) {
                    statusRect = new Rect(0, (int) (sh * 0.10f), sw, (int) (sh * 0.88f));
                }
            }

            if (rule.blockDiscover && discoverRect == null) {
                if (idLow.contains("explore_grid") || idLow.contains("discovery_grid")) {
                    Rect r = boundsOf(node);
                    if (r.height() > sh * 0.25f) {
                        discoverRect = new Rect(0, 0, sw, sh);
                        onFullExplore = true;
                    }
                } else if (containsAny(txtLow, "sugerido para você", "suggested for you", "sugestões para você", "porque você viu", "because you watched")) {
                    Rect r = boundsOf(node);
                    if (r.top > sh * 0.08f && r.top < sh * 0.84f) {
                        discoverRect = new Rect(0, Math.max(0, r.top - 12), sw, Math.min(sh, r.top + (int) (sh * 0.48f)));
                    }
                }
            }

            if (rule.blockTrends && trendsRect == null) {
                if (containsAny(label, "assuntos do momento", "trending", "o que está acontecendo", "a seguir", "up next")
                        || idLow.contains("trends_module")) {
                    Rect r = boundsOf(node);
                    if (r.top > sh * 0.08f && r.top < sh * 0.84f) {
                        trendsRect = new Rect(0, Math.max(0, r.top - 10), sw, Math.min(sh, r.top + (int) (sh * 0.34f)));
                    }
                }
            }

            int childCount = node.getChildCount();
            for (int i = 0; i < childCount && queue.size() + visited < MAX_NODES + 40; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }

        if (isTikTokLike && rule.blockShorts && (seesForYou || !seesInboxOrProfile)) {
            return new ScanResult(VeuPrefs.CAT_SHORTS, new Rect(0, 0, sw, sh), true);
        }
        if (shortsRect != null) return new ScanResult(VeuPrefs.CAT_SHORTS, shortsRect, onFullShorts);
        if (discoverRect != null && !seesSearchInput) return new ScanResult(VeuPrefs.CAT_DISCOVER, discoverRect, onFullExplore);
        if (statusRect != null) return new ScanResult(VeuPrefs.CAT_STATUS, statusRect, false);
        if (trendsRect != null) return new ScanResult(VeuPrefs.CAT_TRENDS, trendsRect, false);
        return null;
    }

    private void scheduleRecheck(long delayMs, final String expectedPkg) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (overlay == null || prefs == null) return;
                if (!expectedPkg.equals(lastForegroundPkg)) {
                    overlay.hideImmediate();
                    return;
                }
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root == null) {
                    overlay.hideImmediate();
                    return;
                }
                Point size = getRealScreenSize();
                VeuPrefs.AppRule rule = prefs.getRule(expectedPkg);
                evaluateRoot(root, expectedPkg, UsageHelper.resolveAppLabel(VeuAccessibilityService.this, expectedPkg), rule, size.x, size.y);
            }
        }, delayMs);
    }

    private Point getRealScreenSize() {
        Point p = new Point(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (wm != null) {
                Display d = wm.getDefaultDisplay();
                if (d != null) d.getRealSize(p);
            }
        } catch (Throwable ignored) {
        }
        return p;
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
