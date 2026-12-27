package com.veu.antivicio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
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
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Set;

/**
 * Véu v2.0 native UI:
 * - Zero craving: 100% opaque solid cover + instant Back/Home blocking
 * - Tailored per app: user picks installed apps and chooses exact action & triggers per app
 * - Low latency: single-pass AccessibilityService with notificationTimeout = 0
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
        contentContainer.setPadding(dp(16), dp(20), dp(16), dp(36));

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
        title.setText("Véu 2.1");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#18181B"));

        TextView subtitle = new TextView(this);
        subtitle.setText("Bloqueio sólido instantâneo · Por app");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(Color.parseColor("#71717A"));

        titleCol.addView(title);
        titleCol.addView(subtitle);
        header.addView(titleCol, tcLp);

        Switch master = new Switch(this);
        master.setChecked(prefs.isFilterEnabled());
        master.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.setFilterEnabled(isChecked);
                if (!isChecked) VeuAccessibilityService.hideOverlayIfRunning();
                Toast.makeText(MainActivity.this, isChecked ? "Véu ativo" : "Véu pausado", Toast.LENGTH_SHORT).show();
            }
        });
        header.addView(master);
        contentContainer.addView(header, matchWrap());

        // 1. Permissions Card
        LinearLayout permCard = makeCard();
        addCardHeader(permCard, "1. Permissões no Android", "Necessárias para o bloqueio sólido sem atraso.");

        boolean hasUsage = UsageHelper.hasUsageAccess(this);
        boolean hasOverlay = Settings.canDrawOverlays(this);
        boolean accSettingOn = isAccessibilityEnabled();
        boolean accRunning = VeuAccessibilityService.isRunning();
        boolean hasAcc = accSettingOn && accRunning;

        permCard.addView(makePermRow("Acesso ao uso", "Detecta onde você mais passa tempo", hasUsage, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            }
        }), topMargin(10));

        permCard.addView(makePermRow("Sobreposição sólida", "Cobre 100% opaco (sem vazar atrás)", hasOverlay, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            }
        }), topMargin(8));

        String accDesc = accRunning
                ? "Rodando agora em tempo real"
                : accSettingOn
                    ? "Ativada nas Configs, mas parada — desligue e ligue novamente!"
                    : "Fecha Reels/Shorts antes de aparecerem";
        permCard.addView(makePermRow("Acessibilidade em tempo real", accDesc, hasAcc, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        }), topMargin(8));

        if (!hasAcc) {
            TextView tip = new TextView(this);
            tip.setText(accSettingOn
                    ? "Após atualizar o app, o Android às vezes pausa o serviço: toque acima, DESLIGUE e LIGUE o Véu novamente."
                    : "Android 13+: se Acessibilidade estiver bloqueada, abra Configurações → Apps → Véu → ⋮ → Permitir configurações restritas.");
            tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tip.setTextColor(Color.parseColor("#52525B"));
            tip.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable tipBg = new GradientDrawable();
            tipBg.setColor(Color.parseColor(accSettingOn ? "#FEF3C7" : "#F4F4F5"));
            tipBg.setCornerRadius(dp(12));
            tip.setBackground(tipBg);
            permCard.addView(tip, topMargin(10));
        }

        // Live Diagnostic Line + Real Overlay Test Button
        LinearLayout diagBox = new LinearLayout(this);
        diagBox.setOrientation(LinearLayout.VERTICAL);
        diagBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable diagBg = new GradientDrawable();
        diagBg.setColor(Color.parseColor("#F8FAFC"));
        diagBg.setCornerRadius(dp(12));
        diagBg.setStroke(dp(1), Color.parseColor("#E2E8F0"));
        diagBox.setBackground(diagBg);

        TextView diagTxt = new TextView(this);
        diagTxt.setText("Diagnóstico ao vivo\n"
                + "• Serviço rodando: " + (accRunning ? "SIM" : "NÃO") + "\n"
                + "• Último app visto: " + prefs.getDebugPkg() + "\n"
                + "• Status: " + prefs.getDebugStatus());
        diagTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        diagTxt.setTextColor(Color.parseColor("#334155"));
        diagTxt.setLineSpacing(0, 1.25f);
        diagBox.addView(diagTxt);

        Button testOverlayBtn = makeSecondaryButton("Testar cobertura sólida (1,6s)");
        testOverlayBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "Ative \"Sobreposição sólida\" primeiro!", Toast.LENGTH_LONG).show();
                    return;
                }
                int w = getResources().getDisplayMetrics().widthPixels;
                int h = getResources().getDisplayMetrics().heightPixels;
                new OverlayManager(MainActivity.this, prefs).testSolidBanner(w, h / 3);
                Toast.makeText(MainActivity.this, "Cobertura sólida exibida no topo!", Toast.LENGTH_SHORT).show();
            }
        });
        diagBox.addView(testOverlayBtn, topMargin(8));
        permCard.addView(diagBox, topMargin(10));

        contentContainer.addView(permCard, topMargin(14));

        // 2. Anti-craving Mode Card
        LinearLayout antiCard = makeCard();
        addCardHeader(antiCard, "2. Modo sem abstinência", "Remove o efeito de ver atrás do véu e a tentação de clicar.");

        antiCard.addView(makeBoolRow(
                "Superfície 100% lisa (sem texto)",
                "Mostra só cor sólida do próprio app, sem lembrar o que está escondido.",
                prefs.isSilentMode(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setSilentMode(checked);
                    }
                }
        ), topMargin(8));

        antiCard.addView(makeBoolRow(
                "Permitir abertura ocasional",
                "Desligado = bloqueio firme. Ligado = segurar por 1s no véu abre a pergunta.",
                prefs.isOccasionalAllowed(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setOccasionalAllowed(checked);
                    }
                }
        ), topMargin(6));
        contentContainer.addView(antiCard, topMargin(14));

        // 3. Per-App Adapted Filter Card
        LinearLayout appsCard = makeCard();
        addCardHeader(appsCard, "3. Apps escolhidos por você", "Toque em qualquer app para adaptar o que bloquear e como agir.");

        Set<String> selected = prefs.getSelectedPackages();
        if (selected.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("Nenhum app selecionado ainda. Toque em \"Escolher apps\" abaixo.");
            none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            none.setTextColor(Color.parseColor("#71717A"));
            appsCard.addView(none, topMargin(10));
        } else {
            for (final String pkg : selected) {
                final VeuPrefs.AppRule rule = prefs.getRule(pkg);
                if (!rule.enabled) continue;
                final String appLabel = UsageHelper.resolveAppLabel(this, pkg);
                appsCard.addView(makeSelectedAppRow(appLabel, rule, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openAppConfigDialog(pkg, appLabel);
                    }
                }), topMargin(8));
            }
        }

        Button pickAppsBtn = makePrimaryButton("+ Escolher ou adicionar apps");
        pickAppsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAppPickerDialog();
            }
        });
        appsCard.addView(pickAppsBtn, topMargin(12));
        contentContainer.addView(appsCard, topMargin(14));

        // 4. Real Usage Diagnosis Card
        LinearLayout usageCard = makeCard();
        addCardHeader(usageCard, "4. Onde você mais passa tempo", "Leitura local de hoje (UsageStatsManager).");
        if (!hasUsage) {
            TextView empty = new TextView(this);
            empty.setText("Ative \"Acesso ao uso\" acima para ver seus apps mais usados.");
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(Color.parseColor("#71717A"));
            usageCard.addView(empty, topMargin(8));
        } else {
            List<UsageHelper.AppUsageRow> rows = UsageHelper.getTopUsage(this, 5);
            if (rows.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("Sem dados suficientes hoje ainda.");
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                empty.setTextColor(Color.parseColor("#71717A"));
                usageCard.addView(empty, topMargin(8));
            } else {
                long maxMs = rows.get(0).foregroundMs;
                for (final UsageHelper.AppUsageRow row : rows) {
                    LinearLayout r = new LinearLayout(this);
                    r.setOrientation(LinearLayout.VERTICAL);

                    LinearLayout line = new LinearLayout(this);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    TextView name = new TextView(this);
                    name.setText(row.label);
                    name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    name.setTextColor(Color.parseColor("#18181B"));
                    name.setSingleLine(true);
                    name.setEllipsize(TextUtils.TruncateAt.END);
                    line.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                    TextView dur = new TextView(this);
                    dur.setText(UsageHelper.formatDuration(row.foregroundMs));
                    dur.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    dur.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                    dur.setTextColor(Color.parseColor("#18181B"));
                    line.addView(dur);

                    ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    pb.setMax(100);
                    pb.setProgress(Math.max(4, (int) ((row.foregroundMs * 100L) / Math.max(1L, maxMs))));

                    r.addView(line);
                    r.addView(pb, topMargin(3));
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openAppConfigDialog(row.packageName, row.label);
                        }
                    });
                    usageCard.addView(r, topMargin(10));
                }
            }
        }
        contentContainer.addView(usageCard, topMargin(14));

        // 5. Real-Time Interception Stats
        LinearLayout statsCard = makeCard();
        addCardHeader(statsCard, "Resumo da proteção", "Bloqueios rápidos evitam que o cérebro veja a tela viciante.");

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(makeStatBox(String.valueOf(prefs.getBlockedEvents()), "Bloqueios"), weightCol(1, 0, 4));
        statsRow.addView(makeStatBox(VeuPrefs.getImpulseLabel(prefs.getClickCount()), "Impulso"), weightCol(1, 4, 4));
        statsRow.addView(makeStatBox(String.valueOf(prefs.getKeptCount()), "Mantidos"), weightCol(1, 4, 0));
        statsCard.addView(statsRow, topMargin(10));

        String lastLog = prefs.getLastLog();
        if (!TextUtils.isEmpty(lastLog)) {
            TextView log = new TextView(this);
            log.setText("Última ação: " + lastLog);
            log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            log.setTextColor(Color.parseColor("#52525B"));
            statsCard.addView(log, topMargin(8));
        }

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button testBtn = makeSecondaryButton("Testar pausa");
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, DecisionActivity.class);
                i.putExtra(DecisionActivity.EXTRA_PACKAGE, "com.instagram.android");
                i.putExtra(DecisionActivity.EXTRA_CATEGORY, VeuPrefs.CAT_SHORTS);
                i.putExtra(DecisionActivity.EXTRA_APP_LABEL, "Instagram");
                startActivity(i);
            }
        });
        btnRow.addView(testBtn, weightCol(1, 0, 4));

        Button resetBtn = makeSecondaryButton("Zerar");
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.resetStats();
                renderUI();
                Toast.makeText(MainActivity.this, "Estatísticas zeradas", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(resetBtn, weightCol(1, 4, 0));

        statsCard.addView(btnRow, topMargin(10));
        contentContainer.addView(statsCard, topMargin(14));
    }

    private void openAppPickerDialog() {
        final List<UsageHelper.InstalledApp> apps = UsageHelper.getInstalledApps(this);
        if (apps.isEmpty()) {
            Toast.makeText(this, "Não foi possível listar apps instalados.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        Set<String> selected = prefs.getSelectedPackages();

        for (int i = 0; i < apps.size(); i++) {
            UsageHelper.InstalledApp a = apps.get(i);
            labels[i] = a.label + (a.recommended ? " (recomendado)" : "");
            checked[i] = selected.contains(a.packageName) && prefs.getRule(a.packageName).enabled;
        }

        new AlertDialog.Builder(this)
                .setTitle("Escolher apps para filtrar")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        for (int i = 0; i < apps.size(); i++) {
                            prefs.togglePackage(apps.get(i).packageName, checked[i]);
                        }
                        renderUI();
                        Toast.makeText(MainActivity.this, "Lista de apps atualizada", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openAppConfigDialog(final String pkg, final String appLabel) {
        final VeuPrefs.AppRule rule = prefs.getRule(pkg);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(14), dp(20), dp(6));

        final CheckBox cbEnabled = new CheckBox(this);
        cbEnabled.setText("Ativar filtro em " + appLabel);
        cbEnabled.setChecked(rule.enabled);
        form.addView(cbEnabled);

        TextView actTitle = new TextView(this);
        actTitle.setText("Como agir ao detectar conteúdo viciante:");
        actTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        actTitle.setTypeface(Typeface.DEFAULT_BOLD);
        actTitle.setTextColor(Color.parseColor("#18181B"));
        form.addView(actTitle, topMargin(12));

        final RadioGroup rg = new RadioGroup(this);
        final RadioButton rbBack = new RadioButton(this);
        rbBack.setText("Bloquear e voltar (mais rápido, zero abstinência)");
        rbBack.setId(View.generateViewId());
        final RadioButton rbSolid = new RadioButton(this);
        rbSolid.setText("Cobrir 100% opaco (sem vazar nada)");
        rbSolid.setId(View.generateViewId());
        final RadioButton rbClose = new RadioButton(this);
        rbClose.setText("Fechar o app imediatamente");
        rbClose.setId(View.generateViewId());
        rg.addView(rbBack);
        rg.addView(rbSolid);
        rg.addView(rbClose);

        if (VeuPrefs.ACTION_CLOSE.equals(rule.actionMode)) rg.check(rbClose.getId());
        else if (VeuPrefs.ACTION_SOLID.equals(rule.actionMode)) rg.check(rbSolid.getId());
        else rg.check(rbBack.getId());
        form.addView(rg, topMargin(4));

        TextView secTitle = new TextView(this);
        secTitle.setText("O que bloquear neste app:");
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        secTitle.setTypeface(Typeface.DEFAULT_BOLD);
        secTitle.setTextColor(Color.parseColor("#18181B"));
        form.addView(secTitle, topMargin(12));

        final CheckBox cbStatus = new CheckBox(this);
        cbStatus.setText("Status / Stories");
        cbStatus.setChecked(rule.blockStatus);
        final CheckBox cbDiscover = new CheckBox(this);
        cbDiscover.setText("Explorar / Sugeridos");
        cbDiscover.setChecked(rule.blockDiscover);
        final CheckBox cbShorts = new CheckBox(this);
        cbShorts.setText("Vídeos curtos (Reels / Shorts / Para Você)");
        cbShorts.setChecked(rule.blockShorts);
        final CheckBox cbTrends = new CheckBox(this);
        cbTrends.setText("Em alta / Autoplay");
        cbTrends.setChecked(rule.blockTrends);
        final CheckBox cbDark = new CheckBox(this);
        cbDark.setText("Usar cobertura preta (combina com modo escuro)");
        cbDark.setChecked(rule.darkSurface);

        form.addView(cbStatus);
        form.addView(cbDiscover);
        form.addView(cbShorts);
        form.addView(cbTrends);
        form.addView(cbDark, topMargin(6));

        new AlertDialog.Builder(this)
                .setTitle("Filtro: " + appLabel)
                .setView(form)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        rule.enabled = cbEnabled.isChecked();
                        int checkedId = rg.getCheckedRadioButtonId();
                        if (checkedId == rbClose.getId()) rule.actionMode = VeuPrefs.ACTION_CLOSE;
                        else if (checkedId == rbSolid.getId()) rule.actionMode = VeuPrefs.ACTION_SOLID;
                        else rule.actionMode = VeuPrefs.ACTION_BACK;
                        rule.blockStatus = cbStatus.isChecked();
                        rule.blockDiscover = cbDiscover.isChecked();
                        rule.blockShorts = cbShorts.isChecked();
                        rule.blockTrends = cbTrends.isChecked();
                        rule.darkSurface = cbDark.isChecked();
                        prefs.saveRule(rule);
                        prefs.clearUnlocksForPackage(pkg);
                        renderUI();
                        Toast.makeText(MainActivity.this, "Filtro de " + appLabel + " salvo", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private View makeSelectedAppRow(String label, VeuPrefs.AppRule rule, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F8FAFC"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#E2E8F0"));
        row.setBackground(bg);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#18181B"));

        StringBuilder summary = new StringBuilder();
        summary.append(VeuPrefs.getActionLabel(rule.actionMode));
        if (rule.blockShorts) summary.append(" · Shorts/Reels");
        if (rule.blockStatus) summary.append(" · Status");
        if (rule.blockDiscover) summary.append(" · Explorar");
        if (rule.blockTrends) summary.append(" · Em alta");

        TextView d = new TextView(this);
        d.setText(summary.toString());
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        d.setTextColor(Color.parseColor("#71717A"));
        d.setSingleLine(true);
        d.setEllipsize(TextUtils.TruncateAt.END);

        col.addView(t);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView edit = new TextView(this);
        edit.setText("Ajustar");
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        edit.setTypeface(Typeface.DEFAULT_BOLD);
        edit.setTextColor(Color.parseColor("#18181B"));
        edit.setPadding(dp(8), dp(4), dp(4), dp(4));
        row.addView(edit);

        row.setOnClickListener(click);
        return row;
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
        pillBg.setColor(Color.parseColor(granted ? "#10B981" : "#18181B"));
        pill.setTextColor(Color.WHITE);
        pill.setBackground(pillBg);
        row.addView(pill);

        row.setOnClickListener(click);
        return row;
    }

    private View makeBoolRow(String titleText, String descText, boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));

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
        d.setTextColor(Color.parseColor("#71717A"));
        col.addView(t);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        return row;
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
            return enabled.contains(target.flattenToString()) || enabled.contains(target.flattenToShortString());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void safeStart(Intent intent) {
        try {
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "Abra as Configurações manualmente.", Toast.LENGTH_LONG).show();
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
