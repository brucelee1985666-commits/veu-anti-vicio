package com.veu.antivicio;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Draws a quiet, calm translucent veil over specific addictive screen bounds
 * WITHOUT altering the colors of the underlying app.
 * Tapping the veil launches the adaptive click-level DecisionActivity.
 */
public final class OverlayManager {
    private final Context ctx;
    private final WindowManager wm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private View veilView;
    private TextView titleView;
    private TextView subtitleView;
    private String currentCategory = null;
    private String currentAppLabel = null;
    private Rect currentBounds = null;
    private boolean isShowing = false;

    public OverlayManager(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.wm = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean canDrawOverlays() {
        return Settings.canDrawOverlays(ctx);
    }

    public void showOrUpdate(final String category, final String appLabel, final Rect bounds, final boolean darkTheme) {
        if (!canDrawOverlays() || wm == null || bounds == null || bounds.width() < 80 || bounds.height() < 60) {
            hide();
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    currentCategory = category;
                    currentAppLabel = appLabel;

                    if (veilView == null) {
                        buildView(darkTheme);
                    } else {
                        styleView(darkTheme);
                    }

                    String label = VeuPrefs.getCategoryLabel(category);
                    titleView.setText(label + " oculto");
                    subtitleView.setText("Mantendo só quem você segue · toque se precisar");

                    WindowManager.LayoutParams params = buildLayoutParams(bounds);
                    if (!isShowing) {
                        wm.addView(veilView, params);
                        isShowing = true;
                        currentBounds = new Rect(bounds);
                    } else if (currentBounds == null || !nearlyEqual(currentBounds, bounds)) {
                        wm.updateViewLayout(veilView, params);
                        currentBounds = new Rect(bounds);
                    }
                } catch (Throwable ignored) {
                    isShowing = false;
                }
            }
        });
    }

    public void hide() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (veilView != null && isShowing && wm != null) {
                        wm.removeView(veilView);
                    }
                } catch (Throwable ignored) {
                } finally {
                    isShowing = false;
                    currentBounds = null;
                    currentCategory = null;
                }
            }
        });
    }

    private void buildView(boolean darkTheme) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int padH = dp(16);
        int padV = dp(10);
        box.setPadding(padH, padV, padH, padV);

        titleView = new TextView(ctx);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setGravity(Gravity.CENTER);

        subtitleView = new TextView(ctx);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitleView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(3);

        box.addView(titleView);
        box.addView(subtitleView, subLp);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentCategory == null) return;
                Intent intent = new Intent(ctx, DecisionActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                intent.putExtra(DecisionActivity.EXTRA_CATEGORY, currentCategory);
                intent.putExtra(DecisionActivity.EXTRA_APP_LABEL, currentAppLabel == null ? "App" : currentAppLabel);
                try {
                    ctx.startActivity(intent);
                } catch (Throwable ignored) {
                }
            }
        });

        veilView = box;
        styleView(darkTheme);
    }

    private void styleView(boolean darkTheme) {
        if (veilView == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        if (darkTheme) {
            bg.setColor(Color.parseColor("#E614161A"));
            bg.setStroke(dp(1), Color.parseColor("#33FFFFFF"));
            titleView.setTextColor(Color.parseColor("#F4F4F5"));
            subtitleView.setTextColor(Color.parseColor("#B4B8C2"));
        } else {
            bg.setColor(Color.parseColor("#EEF4F6F9"));
            bg.setStroke(dp(1), Color.parseColor("#1A111827"));
            titleView.setTextColor(Color.parseColor("#18181B"));
            subtitleView.setTextColor(Color.parseColor("#52525B"));
        }
        veilView.setBackground(bg);
    }

    private WindowManager.LayoutParams buildLayoutParams(Rect bounds) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                bounds.width(),
                bounds.height(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = bounds.left;
        lp.y = bounds.top;
        return lp;
    }

    private boolean nearlyEqual(Rect a, Rect b) {
        return Math.abs(a.left - b.left) < 10
                && Math.abs(a.top - b.top) < 10
                && Math.abs(a.width() - b.width()) < 10
                && Math.abs(a.height() - b.height()) < 10;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                ctx.getResources().getDisplayMetrics()
        );
    }
}
