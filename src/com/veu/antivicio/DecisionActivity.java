package com.veu.antivicio;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Calm bottom-sheet prompt that adapts its message and friction level
 * based on how many times the user has clicked to widen the filter.
 */
public final class DecisionActivity extends Activity {
    public static final String EXTRA_CATEGORY = "extra_category";
    public static final String EXTRA_APP_LABEL = "extra_app_label";

    private CountDownTimer timer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final String category = getIntent().getStringExtra(EXTRA_CATEGORY) != null
                ? getIntent().getStringExtra(EXTRA_CATEGORY)
                : VeuPrefs.CAT_DISCOVER;
        final String appLabel = getIntent().getStringExtra(EXTRA_APP_LABEL) != null
                ? getIntent().getStringExtra(EXTRA_APP_LABEL)
                : "este app";

        final VeuPrefs prefs = new VeuPrefs(this);
        final int clicks = prefs.recordAttemptClick();
        final String catLabel = VeuPrefs.getCategoryLabel(category);

        // Full-screen dim wrapper aligned to bottom
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.BOTTOM);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(22), dp(22), dp(18));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.WHITE);
        cardBg.setCornerRadius(dp(26));
        card.setBackground(cardBg);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Consume tap inside sheet
            }
        });

        // Badge
        TextView badge = new TextView(this);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));

        TextView title = new TextView(this);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#18181B"));
        LinearLayout.LayoutParams tLp = matchWrap();
        tLp.topMargin = dp(10);

        TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        body.setTextColor(Color.parseColor("#52525B"));
        body.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams bLp = matchWrap();
        bLp.topMargin = dp(6);

        final TextView countdownView = new TextView(this);
        countdownView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        countdownView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        countdownView.setTextColor(Color.parseColor("#18181B"));
        countdownView.setGravity(Gravity.CENTER);
        countdownView.setVisibility(View.GONE);
        LinearLayout.LayoutParams cLp = matchWrap();
        cLp.topMargin = dp(14);

        final int unlockMinutes;
        if (clicks <= 2) {
            badge.setText("Aviso ocasional · Clique " + clicks);
            badge.setTextColor(Color.parseColor("#065F46"));
            badgeBg.setColor(Color.parseColor("#D1FAE5"));
            title.setText("Quer abrir " + catLabel + " rapidinho?");
            body.setText("Por padrão o Véu mantém as cores originais e só quem você acompanha em " + appLabel + ". Se precisar olhar algo novo, você pode abrir por 3 minutos.");
            unlockMinutes = 3;
        } else if (clicks <= 4) {
            badge.setText("Tentativa " + clicks + " · Hábito detectado");
            badge.setTextColor(Color.parseColor("#92400E"));
            badgeBg.setColor(Color.parseColor("#FEF3C7"));
            title.setText("Você clicou " + clicks + " vezes buscando novidades");
            body.setText("Esse tipo de conteúdo costuma prender mais tempo do que parece. Quer mesmo abrir " + catLabel + " agora?");
            unlockMinutes = 2;
        } else {
            badge.setText("Clique " + clicks + " · Impulso alto");
            badge.setTextColor(Color.parseColor("#9F1239"));
            badgeBg.setColor(Color.parseColor("#FFE4E6"));
            title.setText("Pausa rápida de 5 segundos");
            body.setText("Percebemos " + clicks + " cliques seguidos tentando sair do seu filtro. Respire fundo antes de decidir.");
            countdownView.setVisibility(View.VISIBLE);
            countdownView.setText("5");
            unlockMinutes = 2;
        }
        badge.setBackground(badgeBg);

        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );

        // Primary button: keep filter closed
        Button keepBtn = makeButton("Continuar só com quem eu sigo", true);
        LinearLayout.LayoutParams kLp = matchWrap();
        kLp.topMargin = dp(18);
        keepBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.incrementKeptCount();
                prefs.setLastLog("Manteve " + catLabel + " fechado em " + appLabel + ".");
                finish();
            }
        });

        // Secondary button: temporary unlock
        final Button openBtn = makeButton("Abrir por " + unlockMinutes + " min", false);
        LinearLayout.LayoutParams oLp = matchWrap();
        oLp.topMargin = dp(8);
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.unlockTemporarily(category, unlockMinutes);
                prefs.setLastLog("Abriu " + catLabel + " por " + unlockMinutes + " min em " + appLabel + ".");
                VeuAccessibilityService.hideOverlayIfRunning();
                finish();
            }
        });

        card.addView(badge, badgeLp);
        card.addView(title, tLp);
        card.addView(body, bLp);
        card.addView(countdownView, cLp);
        card.addView(keepBtn, kLp);
        card.addView(openBtn, oLp);
        root.addView(card, matchWrap());

        setContentView(root);

        if (clicks >= 5) {
            openBtn.setEnabled(false);
            openBtn.setAlpha(0.45f);
            openBtn.setText("Aguarde 5s...");
            timer = new CountDownTimer(5000, 1000) {
                @Override
                public void onTick(long ms) {
                    int s = (int) Math.ceil(ms / 1000.0);
                    countdownView.setText(String.valueOf(s));
                    openBtn.setText("Aguarde " + s + "s...");
                }

                @Override
                public void onFinish() {
                    countdownView.setText("✓");
                    openBtn.setEnabled(true);
                    openBtn.setAlpha(1f);
                    openBtn.setText("Abrir por " + unlockMinutes + " min");
                }
            }.start();
        }
    }

    private Button makeButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (primary) {
            bg.setColor(Color.parseColor("#18181B"));
            b.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.parseColor("#F4F4F5"));
            bg.setStroke(dp(1), Color.parseColor("#E4E4E7"));
            b.setTextColor(Color.parseColor("#18181B"));
        }
        b.setBackground(bg);
        return b;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                v,
                getResources().getDisplayMetrics()
        );
    }

    @Override
    protected void onDestroy() {
        if (timer != null) timer.cancel();
        super.onDestroy();
    }
}
