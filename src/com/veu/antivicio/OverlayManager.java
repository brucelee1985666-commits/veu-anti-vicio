package com.veu.antivicio;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * High-speed, 100% OPAQUE solid overlay manager.
 * Zero transparency, zero blur peeking, zero fade animations — so covered
 * addictive sections NEVER leak through and trigger craving.
 * Runs synchronously on the main thread for minimum latency.
 */
public final class OverlayManager {
    private final Context ctx;
    private final WindowManager wm;
    private final VeuPrefs prefs;

    private LinearLayout veilView;
    private TextView labelView;
    private String currentPkg;
    private String currentCategory;
    private String currentAppLabel;
    private Rect currentBounds;
    private boolean currentDark;
    private boolean currentSilent;
    private boolean isShowing = false;

    public OverlayManager(Context ctx, VeuPrefs prefs) {
        this.ctx = ctx.getApplicationContext();
        this.wm = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
        this.prefs = prefs;
    }

    public boolean canDrawOverlays() {
        return Settings.canDrawOverlays(ctx);
    }

    /**
     * Immediately covers the target region with a 100% solid, edge-to-edge surface.
     * No animation, no Handler delay, no corner gaps.
     */
    public void showSolidImmediate(String pkg, String category, String appLabel, Rect bounds, boolean darkSurface) {
        if (!canDrawOverlays() || wm == null || bounds == null || bounds.width() < 40 || bounds.height() < 40) {
            hideImmediate();
            return;
        }
        try {
            boolean silent = prefs.isSilentMode();
            currentPkg = pkg;
            currentCategory = category;
            currentAppLabel = appLabel;

            if (veilView == null) {
                buildSolidView();
            }
            if (darkSurface != currentDark || silent != currentSilent || !isShowing) {
                applyStyle(darkSurface, silent, category);
            }

            // Use OPAQUE pixel format — guarantees ZERO bleed-through from the app underneath
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    bounds.width(),
                    bounds.height(),
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.OPAQUE
            );
            lp.windowAnimations = 0; // Zero enter/exit animation
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = bounds.left;
            lp.y = bounds.top;

            if (!isShowing) {
                wm.addView(veilView, lp);
                isShowing = true;
                currentBounds = new Rect(bounds);
            } else if (currentBounds == null || !sameRect(currentBounds, bounds)) {
                wm.updateViewLayout(veilView, lp);
                currentBounds = new Rect(bounds);
            }
        } catch (Throwable ignored) {
            isShowing = false;
        }
    }

    public void hideImmediate() {
        try {
            if (veilView != null && isShowing && wm != null) {
                wm.removeViewImmediate(veilView);
            }
        } catch (Throwable ignored) {
        } finally {
            isShowing = false;
            currentBounds = null;
            currentCategory = null;
            currentPkg = null;
        }
    }

    private void buildSolidView() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(12), dp(6), dp(12), dp(6));

        labelView = new TextView(ctx);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        labelView.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        labelView.setGravity(Gravity.CENTER);
        box.addView(labelView);

        // Long-press (only if user explicitly enabled occasional unlock) avoids accidental craving taps
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!prefs.isOccasionalAllowed() || currentCategory == null || currentPkg == null) {
                    return true;
                }
                Intent intent = new Intent(ctx, DecisionActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                intent.putExtra(DecisionActivity.EXTRA_PACKAGE, currentPkg);
                intent.putExtra(DecisionActivity.EXTRA_CATEGORY, currentCategory);
                intent.putExtra(DecisionActivity.EXTRA_APP_LABEL, currentAppLabel == null ? "App" : currentAppLabel);
                try {
                    ctx.startActivity(intent);
                } catch (Throwable ignored) {
                }
                return true;
            }
        });

        veilView = box;
    }

    private void applyStyle(boolean darkSurface, boolean silent, String category) {
        currentDark = darkSurface;
        currentSilent = silent;
        // 100% solid opaque flat color matching native app background — looks seamless, ZERO leak!
        int bgColor = darkSurface ? Color.rgb(0, 0, 0) : Color.rgb(255, 255, 255);
        veilView.setBackgroundColor(bgColor);

        if (silent) {
            // Completely clean surface — does NOT remind the brain what is hidden!
            labelView.setVisibility(View.GONE);
        } else {
            labelView.setVisibility(View.VISIBLE);
            labelView.setTextColor(darkSurface ? Color.parseColor("#6E717A") : Color.parseColor("#9CA3AF"));
            labelView.setText(VeuPrefs.getCategoryLabel(category));
        }
    }

    private boolean sameRect(Rect a, Rect b) {
        return Math.abs(a.left - b.left) < 4
                && Math.abs(a.top - b.top) < 4
                && Math.abs(a.width() - b.width()) < 4
                && Math.abs(a.height() - b.height()) < 4;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                ctx.getResources().getDisplayMetrics()
        );
    }
}
