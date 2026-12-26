package com.veu.antivicio;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Clean, calm native UI for Véu Android:
 * - Guides the 3 Android permissions (Usage Access, Overlay, Accessibility)
 * - Displays REAL daily screen time from UsageStatsManager
 * - Preserves original colors of all apps
 * - Provides 4 simple toggles + live click-level sensor + minimized app examples
 */
public final class MainActivity extends Activity {
    private VeuPrefs prefs;
    private LinearLayout contentContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new VeuPrefs(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F5F6F8"));
        scroll.setFillViewport(true);

        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(dp(18), dp(22), dp(18), dp(36));

        scroll.addView(contentContainer, matchWrap());
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (UsageHelper.hasUsageAccess(this)) {
            UsageHelper.autoConfigureFromUsage(this, prefs);
        }
        renderUI();
    }

    private void renderUI() {
        contentContainer.removeAllViews();

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = new TextView(this);
        logo.setText("V");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setTextColor(Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(Color.parseColor("#18181B"));
        logoBg.setCornerRadius(dp(12));
        logo.setBackground(logoBg);
        header.addView(logo, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.leftMargin = dp(12);

        TextView title = new TextView(this);
        title.setText("Véu");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#18181B"));

        TextView subtitle = new TextView(this);
        subtitle.setText("Cores originais · Só quem você segue");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(Color.parseColor("#71717A"));

        titleCol.addView(title);
        titleCol.addView(subtitle);
        header.addView(titleCol, tcLp);

        // Master Switch
        Switch master = new Switch(this);
        master.setChecked(prefs.isFilterEnabled());
        master.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.setFilterEnabled(isChecked);
                Toast.makeText(MainActivity.this, isChecked ? "Véu ativo" : "Véu pausado", Toast.LENGTH_SHORT).show();
            }
        });
        header.addView(master);
        contentContainer.addView(header, matchWrap());

        // 1. Permissions Card
        LinearLayout permCard = makeCard();
        addCardHeader(permCard, "1. Ativar proteção no Android", "Toque nos itens abaixo para liberar o filtro real.");

        boolean hasUsage = UsageHelper.hasUsageAccess(this);
        boolean hasOverlay = Settings.canDrawOverlays(this);
        boolean hasAcc = isAccessibilityEnabled();

        permCard.addView(makePermRow("Acesso ao uso do aparelho", "Descobre onde você passa mais tempo", hasUsage, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            }
        }), topMargin(10));

        permCard.addView(makePermRow("Sobreposição na tela", "Permite tampar só o bloco viciante", hasOverlay, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            }
        }), topMargin(8));

        permCard.addView(makePermRow("Filtro automático (Acessibilidade)", "Detecta Status, Reels, Shorts e Em alta", hasAcc, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        }), topMargin(8));

        if (!hasAcc) {
            TextView tip = new TextView(this);
            tip.setText("Dica Android 13+: se Acessibilidade aparecer bloqueada, abra Configurações do App → menu ⋮ → Permitir configurações restritas.");
            tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tip.setTextColor(Color.parseColor("#52525B"));
            tip.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable tipBg = new GradientDrawable();
            tipBg.setColor(Color.parseColor("#F4F4F5"));
            tipBg.setCornerRadius(dp(12));
            tip.setBackground(tipBg);
            permCard.addView(tip, topMargin(12));
        }

        contentContainer.addView(permCard, topMargin(16));

        // 2. Real Usage Diagnosis Card
        LinearLayout usageCard = makeCard();
        addCardHeader(usageCard, "2. Onde você mais passa tempo", "Leitura real do aparelho (mantida apenas localmente).");

        if (!hasUsage) {
            TextView empty = new TextView(this);
            empty.setText("Libere o \"Acesso ao uso do aparelho\" acima para gerar o diagnóstico real dos seus apps.");
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(Color.parseColor("#71717A"));
            usageCard.addView(empty, topMargin(10));
        } else {
            List<UsageHelper.AppUsageRow> rows = UsageHelper.getTopUsage(this, 5);
            if (rows.isEmpty()) {
                TextView none = new TextView(this);
                none.setText("Ainda não há dados suficientes hoje. Use seus apps normalmente e volte aqui.");
                none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                none.setTextColor(Color.parseColor("#71717A"));
                usageCard.addView(none, topMargin(10));
            } else {
                long maxMs = rows.get(0).foregroundMs;
                for (UsageHelper.AppUsageRow row : rows) {
                    LinearLayout r = new LinearLayout(this);
                    r.setOrientation(LinearLayout.VERTICAL);

                    LinearLayout topLine = new LinearLayout(this);
                    topLine.setOrientation(LinearLayout.HORIZONTAL);
                    TextView name = new TextView(this);
                    name.setText(row.label + (row.monitored ? " · " + row.culprit : ""));
                    name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    name.setTextColor(Color.parseColor("#18181B"));
                    name.setSingleLine(true);
                    name.setEllipsize(TextUtils.TruncateAt.END);
                    topLine.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                    TextView dur = new TextView(this);
                    dur.setText(UsageHelper.formatDuration(row.foregroundMs));
                    dur.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    dur.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                    dur.setTextColor(Color.parseColor("#18181B"));
                    topLine.addView(dur);

                    ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    pb.setMax(100);
                    pb.setProgress(Math.max(4, (int) ((row.foregroundMs * 100L) / Math.max(1L, maxMs))));

                    r.addView(topLine);
                    r.addView(pb, topMargin(4));
                    usageCard.addView(r, topMargin(10));
                }
            }
        }
        contentContainer.addView(usageCard, topMargin(14));

        // 3. Simple 4-Toggle Filter Card
        LinearLayout filterCard = makeCard();
        addCardHeader(filterCard, "3. O que tampar (cores originais intactas)", "Os apps continuam com as cores normais. Só o excesso recebe véu.");

        filterCard.addView(makeRuleToggle(VeuPrefs.CAT_STATUS, "Status / Stories", "Tampa a fileira de atualizações rápidas no topo."), topMargin(8));
        filterCard.addView(makeRuleToggle(VeuPrefs.CAT_DISCOVER, "Feed sugerido / Explorar", "Mantém posts de amigos que você acompanha."), topMargin(6));
        filterCard.addView(makeRuleToggle(VeuPrefs.CAT_SHORTS, "Vídeos curtos (Reels / Shorts / TikTok)", "Bloqueia a rolagem vertical infinita."), topMargin(6));
        filterCard.addView(makeRuleToggle(VeuPrefs.CAT_TRENDS, "Em alta e Autoplay", "Evita recomendações ansiosas em cadeia."), topMargin(6));
        contentContainer.addView(filterCard, topMargin(14));

        // 4. Visual Examples Card (Original vs Sem Status vs Sem Shorts vs Sem Feed)
        LinearLayout exCard = makeCard();
        addCardHeader(exCard, "Exemplos: como fica minimizado", "Ideia visual mantendo sempre as cores originais do app.");
        LinearLayout exGrid = new LinearLayout(this);
        exGrid.setOrientation(LinearLayout.HORIZONTAL);
        exGrid.addView(makeMiniConcept("Sem Status", "#0EA5E9", "Feed sobe limpo"), weightCol(1, 0, 4));
        exGrid.addView(makeMiniConcept("Sem Reels", "#10B981", "Só fotos e DMs"), weightCol(1, 4, 4));
        exGrid.addView(makeMiniConcept("Sem Feed", "#18181B", "Busca e amigos"), weightCol(1, 4, 0));
        exCard.addView(exGrid, topMargin(12));
        contentContainer.addView(exCard, topMargin(14));

        // 5. Adaptive Click-Level Sensor Card
        LinearLayout sensorCard = makeCard();
        int clicks = prefs.getClickCount();
        addCardHeader(sensorCard, "Pergunta inteligente (nível de clique)", "A opção de abrir mais só aparece ocasionalmente e fica mais firme se houver muitos cliques.");

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.addView(makeStatBox(String.valueOf(clicks), "Cliques"), weightCol(1, 0, 4));
        stats.addView(makeStatBox(VeuPrefs.getImpulseLabel(clicks), "Nível"), weightCol(1, 4, 4));
        stats.addView(makeStatBox(String.valueOf(prefs.getKeptCount()), "Mantidos"), weightCol(1, 4, 0));
        sensorCard.addView(stats, topMargin(10));

        String lastLog = prefs.getLastLog();
        if (!TextUtils.isEmpty(lastLog)) {
            TextView log = new TextView(this);
            log.setText("Última ação: " + lastLog);
            log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            log.setTextColor(Color.parseColor("#52525B"));
            sensorCard.addView(log, topMargin(10));
        }

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        Button testBtn = makePrimaryButton("Testar pergunta agora");
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, DecisionActivity.class);
                i.putExtra(DecisionActivity.EXTRA_CATEGORY, VeuPrefs.CAT_SHORTS);
                i.putExtra(DecisionActivity.EXTRA_APP_LABEL, "Instagram");
                startActivity(i);
            }
        });
        btnRow.addView(testBtn, weightCol(2, 0, 6));

        Button resetBtn = makeSecondaryButton("Zerar");
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.resetClicks();
                renderUI();
                Toast.makeText(MainActivity.this, "Sensor zerado", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(resetBtn, weightCol(1, 6, 0));

        sensorCard.addView(btnRow, topMargin(12));
        contentContainer.addView(sensorCard, topMargin(14));
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), Color.parseColor("#E4E4E7"));
        card.setBackground(bg);
        return card;
    }

    private void addCardHeader(LinearLayout card, String titleText, String descText) {
        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#18181B"));
        card.addView(t);

        TextView d = new TextView(this);
        d.setText(descText);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        d.setTextColor(Color.parseColor("#71717A"));
        card.addView(d, topMargin(2));
    }

    private View makePermRow(String titleText, String descText, boolean granted, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(granted ? "#ECFDF5" : "#F8FAFC"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor(granted ? "#A7F3D0" : "#E2E8F0"));
        row.setBackground(bg);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#18181B"));
        TextView d = new TextView(this);
        d.setText(descText);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        d.setTextColor(Color.parseColor("#52525B"));
        col.addView(t);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(this);
        pill.setText(granted ? "Ativo" : "Ativar");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(999));
        if (granted) {
            pillBg.setColor(Color.parseColor("#10B981"));
            pill.setTextColor(Color.WHITE);
        } else {
            pillBg.setColor(Color.parseColor("#18181B"));
            pill.setTextColor(Color.WHITE);
        }
        pill.setBackground(pillBg);
        row.addView(pill);

        row.setOnClickListener(click);
        return row;
    }

    private View makeRuleToggle(final String category, String titleText, String descText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(8), dp(4), dp(8));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#18181B"));
        TextView d = new TextView(this);
        d.setText(descText);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        d.setTextColor(Color.parseColor("#71717A"));
        col.addView(t);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(prefs.isCategoryBlocked(category));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.setCategoryBlocked(category, isChecked);
            }
        });
        row.addView(sw);
        return row;
    }

    private View makeMiniConcept(String label, String colorHex, String note) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F8FAFC"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#E2E8F0"));
        box.setBackground(bg);

        View bar = new View(this);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(Color.parseColor(colorHex));
        barBg.setCornerRadius(dp(8));
        bar.setBackground(barBg);
        box.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#18181B"));
        box.addView(t, topMargin(8));

        TextView n = new TextView(this);
        n.setText(note);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        n.setTextColor(Color.parseColor("#71717A"));
        box.addView(n, topMargin(2));
        return box;
    }

    private View makeStatBox(String value, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(8), dp(10), dp(8), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F4F4F5"));
        bg.setCornerRadius(dp(12));
        box.setBackground(bg);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setTextColor(Color.parseColor("#18181B"));
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        l.setTextColor(Color.parseColor("#71717A"));
        box.addView(v);
        box.addView(l);
        return box;
    }

    private Button makePrimaryButton(String text) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#18181B"));
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        return b;
    }

    private Button makeSecondaryButton(String text) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(Color.parseColor("#18181B"));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F4F4F5"));
        bg.setStroke(dp(1), Color.parseColor("#E4E4E7"));
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        return b;
    }

    private boolean isAccessibilityEnabled() {
        try {
            String enabled = Settings.Secure.getString(
                    getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (TextUtils.isEmpty(enabled)) return false;
            ComponentName target = new ComponentName(this, VeuAccessibilityService.class);
            String flat = target.flattenToString();
            String shortFlat = target.flattenToShortString();
            return enabled.contains(flat) || enabled.contains(shortFlat);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void safeStart(Intent intent) {
        try {
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "Abra as Configurações do Android manualmente.", Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams topMargin(int marginDp) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(marginDp);
        return lp;
    }

    private LinearLayout.LayoutParams weightCol(float weight, int leftDp, int rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight);
        lp.leftMargin = dp(leftDp);
        lp.rightMargin = dp(rightDp);
        return lp;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                v,
                getResources().getDisplayMetrics()
        );
    }
}
