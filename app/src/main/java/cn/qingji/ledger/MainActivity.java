package cn.qingji.ledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 轻记账主界面：支持按月/全部总账单切换、必要/非必要分类统计与组合筛选。
 */
public class MainActivity extends Activity {

    private static final int BG = Color.rgb(250, 248, 245);
    private static final int INK = Color.rgb(47, 43, 39);
    private static final int MUTED = Color.rgb(118, 110, 102);
    private static final int ACCENT = Color.rgb(181, 73, 43);
    private static final int LINE = Color.rgb(235, 229, 222);

    private static final int[] SOFT = {0xFFFFEADD, 0xFFEDEAF8, 0xFFE5EFEA, 0xFFE7EDF7};
    private static final int[] TINT = {0xFFB9502A, 0xFF71608E, 0xFF42735C, 0xFF4F698D};

    private static final int NECESSARY_TINT = 0xFF42735C;
    private static final int NECESSARY_SOFT = 0xFFE5EFEA;
    private static final int UNNECESSARY_TINT = 0xFFB5492B;
    private static final int UNNECESSARY_SOFT = 0xFFFFEADD;

    private static final int REQUEST_EXPORT_BACKUP = 3001;
    private static final int REQUEST_IMPORT_BACKUP = 3002;
    private static final int REQUEST_EXPORT_CSV = 3003;
    private static final int REQUEST_PICK_BG_IMAGE = 3004;
    private static final int MAX_IMPORT_BYTES = 20 * 1024 * 1024;
    private static final String PREFS_SETTINGS = "app_settings";
    private static final String KEY_BG_ENABLED = "bg_enabled";
    private static final String KEY_BG_OPACITY = "bg_opacity";
    private static final String CUSTOM_BG_FILE = "custom_bg.jpg";
    private static final int DEFAULT_BG_OPACITY = 35;

    private LedgerStore store;
    private LinearLayout root;
    private ImageView homeBgImage;
    private Bitmap cachedBgBitmap;
    private TextView reminderStatus;

    private YearMonth month = YearMonth.now();
    private boolean showAllTime = false;
    private int filter = -1;
    private int necessityFilter = -1;
    private int activeTab = 0;
    private int chartDonutMode = 0;
    private int selectedDonutIndex = -1;
    private int selectedBarIndex = -1;
    private LocalDate dateFilter = null;

    private Dialog editor;
    private Dialog budgetDialog;
    private Dialog petDialog;
    private Dialog wardrobeDialog;
    private Dialog settingsDialog;
    private Runnable settingsRefreshCallback;
    private long editingId;
    private long editingOriginalCents;
    private LocalDate editingOriginalDate;
    private int editingOriginalNecessity = LedgerEntry.NECESSITY_UNSET;
    private NecessityLogic.EditorState editorState;
    private LocalDate editorDate;
    private EditText amountInput;
    private EditText noteInput;
    private TextView noteLabel;
    private TextView dateText;
    private TextView budgetPreviewText;
    private TextView necessityHint;
    private TextView necessaryBtn;
    private TextView unnecessaryBtn;
    private LinearLayout[] categoryButtons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new LedgerStore(this);
        if (savedInstanceState != null) {
            month = YearMonth.parse(savedInstanceState.getString("month", YearMonth.now().toString()));
            showAllTime = savedInstanceState.getBoolean("all_time", false);
            filter = savedInstanceState.getInt("filter", -1);
            necessityFilter = savedInstanceState.getInt("necessity_filter", -1);
            activeTab = savedInstanceState.getInt("active_tab", 0);
            chartDonutMode = savedInstanceState.getInt("chart_donut_mode", 0);
            selectedDonutIndex = savedInstanceState.getInt("selected_donut", -1);
            selectedBarIndex = savedInstanceState.getInt("selected_bar", -1);
            String df = savedInstanceState.getString("date_filter", null);
            dateFilter = (df != null && !df.isEmpty()) ? LocalDate.parse(df) : null;
        }
        renderHome();
        if (savedInstanceState != null && savedInstanceState.containsKey("draft")) {
            openEditor(null, savedInstanceState.getBundle("draft"));
        } else {
            openNotificationEditor();
        }
        if (Build.VERSION.SDK_INT >= 33
                && DailyReminder.isEnabled(this)
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            SharedPreferences prefs = getSharedPreferences("daily_reminder", MODE_PRIVATE);
            if (!prefs.getBoolean("permission_asked", false)) {
                requestNotificationPermission();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        DailyReminder.schedule(this);
        updateReminderStatus();
        PetLogic.ResetResult reset = store.ensurePetMonth(YearMonth.now());
        if (reset.didReset) {
            renderHome();
            toast("新的一月到来，小猫等级已重置为 Lv.1，继续守住每日必要额度~");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openNotificationEditor();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("month", month.toString());
        outState.putBoolean("all_time", showAllTime);
        outState.putInt("filter", filter);
        outState.putInt("necessity_filter", necessityFilter);
        outState.putInt("active_tab", activeTab);
        outState.putInt("chart_donut_mode", chartDonutMode);
        outState.putInt("selected_donut", selectedDonutIndex);
        outState.putInt("selected_bar", selectedBarIndex);
        if (dateFilter != null) {
            outState.putString("date_filter", dateFilter.toString());
        }
        if (editor != null && editor.isShowing()) {
            Bundle draft = new Bundle();
            draft.putLong("id", editingId);
            draft.putLong("orig_cents", editingOriginalCents);
            if (editingOriginalDate != null) {
                draft.putString("orig_date", editingOriginalDate.toString());
            }
            draft.putInt("orig_nec", editingOriginalNecessity);
            draft.putString("amount", amountInput.getText().toString());
            draft.putString("note", noteInput.getText().toString());
            draft.putString("date", editorDate.toString());
            draft.putInt("category", editorState.category);
            draft.putInt("necessity", editorState.necessity);
            draft.putBoolean("necessity_manual", editorState.manual);
            outState.putBundle("draft", draft);
        }
    }

    @Override
    protected void onDestroy() {
        if (editor != null) {
            editor.dismiss();
        }
        if (budgetDialog != null) {
            budgetDialog.dismiss();
        }
        if (petDialog != null) {
            petDialog.dismiss();
        }
        if (wardrobeDialog != null) {
            wardrobeDialog.dismiss();
        }
        if (settingsDialog != null) {
            settingsDialog.dismiss();
        }
        if (cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) {
            cachedBgBitmap.recycle();
            cachedBgBitmap = null;
        }
        store.close();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 2323) {
            DailyReminder.schedule(this);
            updateReminderStatus();
        }
    }

    private void openNotificationEditor() {
        if (getIntent().getBooleanExtra("open_editor", false)) {
            getIntent().removeExtra("open_editor");
            activeTab = 0;
            showAllTime = false;
            month = YearMonth.now();
            filter = -1;
            necessityFilter = -1;
            dateFilter = null;
            selectedDonutIndex = -1;
            selectedBarIndex = -1;
            renderHome();
            openEditor(null, null);
        }
    }

    private SharedPreferences settingsPrefs() {
        return getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE);
    }

    private File customBgFile() {
        return new File(getFilesDir(), CUSTOM_BG_FILE);
    }

    private boolean isCustomBgActive() {
        File f = customBgFile();
        return settingsPrefs().getBoolean(KEY_BG_ENABLED, false)
                && f.exists()
                && f.length() > 0L;
    }

    private int getBgOpacity() {
        int val = settingsPrefs().getInt(KEY_BG_OPACITY, DEFAULT_BG_OPACITY);
        return Math.max(0, Math.min(100, val));
    }

    private void setBgOpacity(int opacity) {
        settingsPrefs().edit()
                .putInt(KEY_BG_OPACITY, Math.max(0, Math.min(100, opacity)))
                .apply();
    }

    private int cardBgColor() {
        return isCustomBgActive() ? 0xE0FFFFFF : Color.WHITE;
    }

    private int navBgColor() {
        return isCustomBgActive() ? 0xECFAF8F5 : BG;
    }

    private Bitmap loadBackgroundBitmapIfNeeded() {
        if (!isCustomBgActive()) {
            return null;
        }
        if (cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) {
            return cachedBgBitmap;
        }
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            cachedBgBitmap = BitmapFactory.decodeFile(customBgFile().getAbsolutePath(), opts);
            return cachedBgBitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void saveCustomBackgroundFromUri(Uri uri) throws IOException {
        Bitmap decoded;
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.Source src = ImageDecoder.createSource(getContentResolver(), uri);
            decoded = ImageDecoder.decodeBitmap(src, (decoder, info, source) -> {
                int w = info.getSize().getWidth();
                int h = info.getSize().getHeight();
                int maxDim = Math.max(w, h);
                if (maxDim > 1440) {
                    float scale = 1440f / maxDim;
                    decoder.setTargetSize(
                            Math.max(1, Math.round(w * scale)),
                            Math.max(1, Math.round(h * scale)));
                }
            });
        } else {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("无法读取所选图片");
                }
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > 1440) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("无法读取所选图片");
                }
                decoded = BitmapFactory.decodeStream(in, null, opts);
            }
        }
        if (decoded == null) {
            throw new IOException("无法解析所选图片，请换一张图片重试");
        }
        File target = customBgFile();
        File tmp = new File(getFilesDir(), CUSTOM_BG_FILE + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos);
            fos.flush();
        }
        decoded.recycle();
        if (target.exists()) {
            target.delete();
        }
        if (!tmp.renameTo(target)) {
            throw new IOException("保存背景图片失败");
        }
        if (cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) {
            cachedBgBitmap.recycle();
        }
        cachedBgBitmap = null;
        settingsPrefs().edit().putBoolean(KEY_BG_ENABLED, true).apply();
    }

    private void clearCustomBackground() {
        settingsPrefs().edit().putBoolean(KEY_BG_ENABLED, false).apply();
        if (homeBgImage != null) {
            homeBgImage.setImageDrawable(null);
            homeBgImage = null;
        }
        if (cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) {
            cachedBgBitmap.recycle();
        }
        cachedBgBitmap = null;
        File f = customBgFile();
        if (f.exists()) {
            f.delete();
        }
    }

    private void renderHome() {
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(BG);

        Bitmap bgBitmap = loadBackgroundBitmapIfNeeded();
        if (bgBitmap != null) {
            homeBgImage = new ImageView(this);
            homeBgImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
            homeBgImage.setImageBitmap(bgBitmap);
            homeBgImage.setAlpha(getBgOpacity() / 100f);
            shell.addView(homeBgImage, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            homeBgImage = null;
        }

        root = column();
        root.setBackgroundColor(Color.TRANSPARENT);
        shell.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(shell);
        applyInsets(root, 0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = column();
        content.setPadding(dp(22f), dp(20f), dp(22f), dp(24f));
        scroll.addView(content);

        // 顶部品牌栏
        LinearLayout header = row();
        IconView walletIcon = new IconView(this, "wallet", Color.WHITE);
        walletIcon.setPadding(dp(10f), dp(10f), dp(10f), dp(10f));
        walletIcon.setBackground(shape(0xFFC36141, 16, 0));
        header.addView(walletIcon, sized(46, 46));

        LinearLayout titleCol = column();
        titleCol.setPadding(dp(12f), 0, 0, 0);
        titleCol.addView(text("轻记账", 24f, INK, true));
        titleCol.addView(text("把日子，记得清楚一点", 11f, MUTED, false));
        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout settingsBtn = row();
        settingsBtn.setPadding(dp(11f), dp(7f), dp(12f), dp(7f));
        settingsBtn.setBackground(ripple(shape(isCustomBgActive() ? 0xDDF0EDE7 : 0xFFF0EDE7, 20, LINE)));
        settingsBtn.setContentDescription("打开软件设置");
        settingsBtn.setFocusable(true);
        settingsBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        IconView gearIcon = new IconView(this, "settings", INK);
        LinearLayout.LayoutParams giLp = sized(15, 15);
        giLp.rightMargin = dp(5f);
        settingsBtn.addView(gearIcon, giLp);
        settingsBtn.addView(text("设置", 12f, INK, true));
        settingsBtn.setOnClickListener(v -> openSettingsDialog());
        header.addView(settingsBtn);
        content.addView(header);

        space(content, 16);

        // 统计范围切换：按月查看 / 全部总账单
        content.addView(scopeSwitcher());
        space(content, 14);

        // 月份或全历史标题行
        LinearLayout navRow = row();
        String navTitle = showAllTime
                ? "全部历史总账单"
                : month.getYear() + " 年 " + month.getMonthValue() + " 月";
        TextView navText = text(navTitle, 21f, INK, true);
        if (Build.VERSION.SDK_INT >= 28) {
            navText.setAccessibilityHeading(true);
        }
        navRow.addView(navText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (showAllTime) {
            TextView scopeTip = text("跨月累计统计", 12f, MUTED, false);
            navRow.addView(scopeTip);
        } else {
            if (!month.equals(YearMonth.now())) {
                TextView currentBtn = button("本月", false);
                currentBtn.setTextSize(12f);
                currentBtn.setPadding(dp(10f), 0, dp(10f), 0);
                currentBtn.setOnClickListener(v -> {
                    month = YearMonth.now();
                    dateFilter = null;
                    selectedDonutIndex = -1;
                    selectedBarIndex = -1;
                    renderHome();
                });
                navRow.addView(currentBtn, sized(ViewGroup.LayoutParams.WRAP_CONTENT, 48));
            }
            navRow.addView(iconButton("left", "上个月", () -> changeMonth(-1)));
            navRow.addView(iconButton("right", "下个月", () -> changeMonth(1)));
        }
        content.addView(navRow);
        space(content, 12);

        List<LedgerEntry> entries;
        try {
            entries = showAllTime ? store.all() : store.month(month);
        } catch (Throwable e) {
            TextView err = text("账本暂时无法读取\n请确认手机存储空间充足，然后重试。", 15f, ACCENT, false);
            err.setPadding(0, dp(30f), 0, dp(17f));
            content.addView(err);
            TextView retry = button("重新读取", true);
            retry.setOnClickListener(v -> renderHome());
            content.addView(retry, sized(ViewGroup.LayoutParams.MATCH_PARENT, 52));
            root.addView(bottomNavBar());
            return;
        }

        if (activeTab == 1) {
            renderChartContent(content, entries);
        } else {
            renderBillsContent(content, entries);
        }

        root.addView(bottomNavBar());
    }

    private void renderBillsContent(LinearLayout content, List<LedgerEntry> entries) {

        NecessityLogic.Summary summary = NecessityLogic.summarize(entries, LocalDate.now());
        BudgetLogic.SplitLimit splitLimit = showAllTime
                ? BudgetLogic.SplitLimit.ofLegacyTotal(0L)
                : store.getMonthlySplitBudget(month);
        BudgetLogic.SplitBudgetStatus splitStatus = BudgetLogic.evaluateSplit(
                splitLimit,
                summary.totalCents,
                summary.necessaryCents,
                summary.unnecessaryCents,
                month,
                LocalDate.now());
        BudgetLogic.BudgetStatus budget = splitStatus.totalStatus;

        // 主概览卡（按月设置限额后自动切换为“反记账”剩余可用模式）
        LinearLayout heroCard = column();
        int[] heroColors = budget.overspent
                ? new int[]{0xFFB83B28, 0xFF8C2518}
                : new int[]{0xFFC26645, 0xFFA7482E};
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, heroColors);
        heroBg.setCornerRadius(dp(24f));
        heroCard.setBackground(heroBg);
        heroCard.setPadding(dp(22f), dp(20f), dp(22f), dp(20f));

        LinearLayout heroTop = row();
        String heroLabel;
        if (showAllTime) {
            heroLabel = "累计总支出（元）";
        } else if (!budget.enabled) {
            heroLabel = "本月支出（元）";
        } else {
            heroLabel = budget.overspent ? "本月已超支（元）" : "本月剩余可用（元）";
        }
        heroTop.addView(text(heroLabel, 13f, 0xFFFFE9DE, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (showAllTime) {
            IconView cardWallet = new IconView(this, "wallet", 0xFFF9C4AC);
            heroTop.addView(cardWallet, sized(25, 25));
        } else {
            String budgetPillLabel = budget.enabled
                    ? (splitLimit.hasSplit() ? "总限额 ¥" : "限额 ¥") + money(budget.limitCents) + " ✎"
                    : "设置月度限额";
            TextView budgetPill = text(budgetPillLabel, 11f, Color.WHITE, true);
            budgetPill.setPadding(dp(10f), dp(6f), dp(10f), dp(6f));
            budgetPill.setBackground(ripple(shape(0x2EFFFFFF, 20, 0)));
            budgetPill.setFocusable(true);
            budgetPill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            budgetPill.setOnClickListener(v -> openBudgetDialog());
            heroTop.addView(budgetPill);
        }
        heroCard.addView(heroTop);

        String heroAmountStr;
        if (!showAllTime && budget.enabled) {
            heroAmountStr = budget.overspent
                    ? "− ¥ " + money(-budget.remainingCents)
                    : "¥ " + money(budget.remainingCents);
        } else {
            heroAmountStr = "¥ " + money(summary.totalCents);
        }
        TextView totalTv = text(heroAmountStr, 39f, Color.WHITE, true);
        totalTv.setSingleLine(true);
        totalTv.setAutoSizeTextTypeUniformWithConfiguration(22, 39, 1, 2);
        totalTv.setPadding(0, dp(8f), 0, (!showAllTime && budget.enabled) ? dp(10f) : dp(21f));
        heroCard.addView(totalTv, sized(ViewGroup.LayoutParams.MATCH_PARENT,
                (!showAllTime && budget.enabled) ? 58 : 70));

        if (!showAllTime && budget.enabled) {
            LinearLayout progressTrack = row();
            progressTrack.setWeightSum(100f);
            progressTrack.setBackground(shape(0x38FFFFFF, 4, 0));
            float fillWeight = Math.max(0f, Math.min(100f, budget.progressRatio * 100f));
            if (fillWeight > 0f) {
                View fill = new View(this);
                int fillColor = budget.overspent
                        ? 0xFFFFB4A2
                        : (budget.usedPercent >= 85 ? 0xFFFFD166 : Color.WHITE);
                fill.setBackground(shape(fillColor, 4, 0));
                progressTrack.addView(fill, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, fillWeight));
            }
            if (fillWeight < 100f) {
                progressTrack.addView(new View(this), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 100f - fillWeight));
            }
            heroCard.addView(progressTrack, sized(ViewGroup.LayoutParams.MATCH_PARENT, 6));
            space(heroCard, 8);

            StringBuilder progressSub = new StringBuilder();
            progressSub.append("已用 ").append(budget.usedPercent).append("%");
            if (budget.overspent) {
                progressSub.append(" · 已超出本月限额");
            } else if (budget.dailyAllowanceCents > 0L) {
                progressSub.append(" · 剩余日均 ¥ ").append(money(budget.dailyAllowanceCents));
            }
            if (splitStatus.dailyNecLimitCents > 0L) {
                progressSub.append(" · 每日必要额度 ¥ ").append(money(splitStatus.dailyNecLimitCents));
            }
            heroCard.addView(text(progressSub.toString(), 11f, 0xFFFFE5D8, false));
            space(heroCard, 12);
        }

        View divider = new View(this);
        divider.setBackgroundColor(0x40FFFFFF);
        heroCard.addView(divider, sized(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        space(heroCard, 16);

        LinearLayout heroFoot = row();
        if (!showAllTime && budget.enabled) {
            LinearLayout spentCol = column();
            spentCol.addView(text("本月已花", 11f, 0xFFFFE5D8, false));
            spentCol.addView(text("¥ " + money(summary.totalCents), 15f, Color.WHITE, true));
            heroFoot.addView(spentCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout todayCol = column();
            todayCol.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView todayLabel = text("今日支出", 11f, 0xFFFFE5D8, false);
            todayLabel.setGravity(Gravity.CENTER);
            todayCol.addView(todayLabel);
            TextView todayVal = text("¥ " + money(summary.todayCents), 15f, Color.WHITE, true);
            todayVal.setGravity(Gravity.CENTER);
            todayCol.addView(todayVal);
            heroFoot.addView(todayCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout rightCol = column();
            rightCol.setGravity(Gravity.END);
            TextView countLabel = text("本月笔数", 11f, 0xFFFFE5D8, false);
            countLabel.setGravity(Gravity.END);
            rightCol.addView(countLabel);
            TextView countValue = text(summary.totalCount + " 笔", 15f, Color.WHITE, true);
            countValue.setGravity(Gravity.END);
            rightCol.addView(countValue);
            heroFoot.addView(rightCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            LinearLayout leftCol = column();
            if (showAllTime) {
                leftCol.addView(text("必要支出占比", 11f, 0xFFFFE5D8, false));
                String ratioText = summary.totalCents > 0L ? summary.necessaryPercent + "%" : "—";
                leftCol.addView(text(ratioText, 17f, Color.WHITE, true));
            } else {
                leftCol.addView(text("今日支出", 11f, 0xFFFFE5D8, false));
                leftCol.addView(text("¥ " + money(summary.todayCents), 17f, Color.WHITE, true));
            }
            heroFoot.addView(leftCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout rightCol = column();
            rightCol.setGravity(Gravity.END);
            TextView countLabel = text(showAllTime ? "累计笔数" : "本月笔数", 11f, 0xFFFFE5D8, false);
            countLabel.setGravity(Gravity.END);
            rightCol.addView(countLabel);
            TextView countValue = text(summary.totalCount + " 笔", 17f, Color.WHITE, true);
            countValue.setGravity(Gravity.END);
            rightCol.addView(countValue);
            heroFoot.addView(rightCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        heroCard.addView(heroFoot);
        content.addView(heroCard);
        space(content, 14);

        // 电子宠物伴侣条（在设置里开启时展示）
        PetLogic.PetState curPet = store.ensurePetMonth(YearMonth.now()).state;
        if (curPet.enabled) {
            content.addView(petCompanionCard(entries));
            space(content, 20);
        }

        // 必要 / 非必要总账单汇总区
        String necessitySub = showAllTime ? "历史累计总账单，点击筛选" : "点击筛选当月账单";
        content.addView(section("必要与非必要", necessitySub));
        space(content, 13);

        LinearLayout necessityRow = row();
        necessityRow.addView(
                necessitySummaryCard(
                        LedgerEntry.NECESSITY_NECESSARY,
                        "必要支出",
                        summary.necessaryCents,
                        summary.necessaryCount,
                        summary.necessaryPercent,
                        showAllTime ? null : splitStatus.necStatus,
                        showAllTime ? 0L : splitStatus.dailyNecLimitCents,
                        NECESSARY_SOFT,
                        NECESSARY_TINT),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams rightCardLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightCardLp.leftMargin = dp(10f);
        necessityRow.addView(
                necessitySummaryCard(
                        LedgerEntry.NECESSITY_UNNECESSARY,
                        "非必要支出",
                        summary.unnecessaryCents,
                        summary.unnecessaryCount,
                        summary.unnecessaryPercent,
                        showAllTime ? null : splitStatus.unnecStatus,
                        showAllTime ? 0L : splitStatus.dailyUnnecLimitCents,
                        UNNECESSARY_SOFT,
                        UNNECESSARY_TINT),
                rightCardLp);
        content.addView(necessityRow);
        space(content, 20);

        // 支出分布（大分类）
        content.addView(section("支出分布", "每一笔，都心中有数"));
        space(content, 13);

        LinearLayout distRow = row();
        for (int i = 0; i < LedgerEntry.CATEGORIES.length; i++) {
            final int catIdx = i;
            boolean selected = filter == catIdx;
            LinearLayout card = column();
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(7f), dp(16f), dp(7f), dp(15f));
            int cardBg = selected ? SOFT[i] : cardBgColor();
            int cardStroke = selected ? TINT[i] : LINE;
            card.setBackground(ripple(shape(cardBg, 18, cardStroke)));

            IconView catIcon = new IconView(this, iconFor(i), TINT[i]);
            catIcon.setPadding(dp(10f), dp(10f), dp(10f), dp(10f));
            catIcon.setBackground(shape(selected ? Color.WHITE : SOFT[i], 16, 0));
            card.addView(catIcon, sized(46, 46));

            TextView catName = text(LedgerEntry.CATEGORIES[i], 13f, selected ? TINT[i] : MUTED, selected);
            catName.setGravity(Gravity.CENTER);
            catName.setPadding(0, dp(10f), 0, dp(4f));
            card.addView(catName);

            TextView catAmt = text("¥ " + money(summary.categoryCents[i]), 15f, INK, true);
            catAmt.setSingleLine(true);
            catAmt.setGravity(Gravity.CENTER);
            catAmt.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, 2);
            card.addView(catAmt, sized(ViewGroup.LayoutParams.MATCH_PARENT, 24));

            card.setContentDescription(
                    LedgerEntry.CATEGORIES[i] + "支出 " + money(summary.categoryCents[i]) + " 元，点击筛选账单");
            card.setOnClickListener(v -> {
                filter = (filter == catIdx) ? -1 : catIdx;
                renderHome();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(10f);
            }
            distRow.addView(card, lp);
        }
        content.addView(distRow);
        space(content, 20);

        // 账单明细
        content.addView(section("账单明细", "点击账单可编辑"));
        space(content, 13);

        // 第一行筛选：大分类
        LinearLayout filterRow = row();
        for (int i = -1; i < LedgerEntry.CATEGORIES.length; i++) {
            final int catFilter = i;
            String label = (i == -1) ? "全部" : LedgerEntry.CATEGORIES[i];
            boolean selected = (filter == i);
            TextView pill = text(label, 13f, selected ? Color.WHITE : MUTED, selected);
            pill.setGravity(Gravity.CENTER);
            pill.setSelected(selected);
            pill.setBackground(ripple(shape(selected ? INK : 0xFFF0EDE8, 15, 0)));
            pill.setOnClickListener(v -> {
                filter = catFilter;
                renderHome();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48f), 1f);
            if (i > -1) {
                lp.leftMargin = dp(8f);
            }
            filterRow.addView(pill, lp);
        }
        content.addView(filterRow);
        space(content, 8);

        // 第二行筛选：必要 / 非必要
        LinearLayout necFilterRow = row();
        int[] necOptions = {-1, LedgerEntry.NECESSITY_NECESSARY, LedgerEntry.NECESSITY_UNNECESSARY};
        String[] necTitles = {"全部性质", "必要", "非必要"};
        for (int i = 0; i < necOptions.length; i++) {
            final int necVal = necOptions[i];
            boolean selected = (necessityFilter == necVal);
            int bgColor;
            int textColor;
            int strokeColor = 0;
            if (selected) {
                if (necVal == LedgerEntry.NECESSITY_NECESSARY) {
                    bgColor = NECESSARY_TINT;
                } else if (necVal == LedgerEntry.NECESSITY_UNNECESSARY) {
                    bgColor = UNNECESSARY_TINT;
                } else {
                    bgColor = INK;
                }
                textColor = Color.WHITE;
            } else {
                bgColor = 0xFFF0EDE8;
                textColor = MUTED;
            }
            TextView pill = text(necTitles[i], 13f, textColor, selected);
            pill.setGravity(Gravity.CENTER);
            pill.setSelected(selected);
            pill.setBackground(ripple(shape(bgColor, 14, strokeColor)));
            pill.setOnClickListener(v -> {
                necessityFilter = necVal;
                renderHome();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42f), 1f);
            if (i > 0) {
                lp.leftMargin = dp(8f);
            }
            necFilterRow.addView(pill, lp);
        }
        content.addView(necFilterRow);
        if (dateFilter != null) {
            space(content, 10);
            LinearLayout dateBanner = row();
            dateBanner.setPadding(dp(12f), dp(8f), dp(10f), dp(8f));
            dateBanner.setBackground(shape(UNNECESSARY_SOFT, 12, ACCENT));
            String dateTitle = dateFilter.getMonthValue() + " 月 " + dateFilter.getDayOfMonth() + " 日 账单";
            dateBanner.addView(text("仅看 " + dateTitle, 12f, ACCENT, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView clearDateBtn = text("清除 ×", 12f, ACCENT, true);
            clearDateBtn.setPadding(dp(8f), dp(4f), dp(6f), dp(4f));
            clearDateBtn.setOnClickListener(v -> {
                dateFilter = null;
                renderHome();
            });
            dateBanner.addView(clearDateBtn);
            content.addView(dateBanner);
        }
        space(content, 16);

        // 明细列表
        LocalDate lastDate = null;
        boolean hasItems = false;
        for (LedgerEntry entry : entries) {
            if (!NecessityLogic.matches(entry, filter, necessityFilter)) {
                continue;
            }
            if (dateFilter != null && !entry.date.equals(dateFilter)) {
                continue;
            }
            if (!entry.date.equals(lastDate)) {
                TextView dateTv = text(dateLabel(entry.date, showAllTime), 12f, MUTED, false);
                dateTv.setPadding(dp(2f), dp(12f), 0, dp(10f));
                content.addView(dateTv);
                lastDate = entry.date;
            }
            content.addView(entryRow(entry));
            space(content, 8);
            hasItems = true;
        }

        if (!hasItems) {
            LinearLayout empty = column();
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20f), dp(27f), dp(20f), dp(20f));

            IconView emptyIcon = new IconView(this, "receipt", 0xFFB7A89B);
            emptyIcon.setPadding(dp(13f), dp(13f), dp(13f), dp(13f));
            emptyIcon.setBackground(shape(0xFFF0EBE3, 22, 0));
            empty.addView(emptyIcon, sized(62, 62));
            space(empty, 13);

            empty.addView(text(emptyTitle(), 16f, INK, true));
            space(empty, 5);
            TextView emptySub = text("从一笔小支出开始，慢慢了解自己的生活", 11f, MUTED, false);
            emptySub.setGravity(Gravity.CENTER);
            empty.addView(emptySub);
            content.addView(empty);
        }
    }

    private void renderChartContent(LinearLayout content, List<LedgerEntry> entries) {
        NecessityLogic.Summary summary = NecessityLogic.summarize(entries, LocalDate.now());

        if (!showAllTime) {
            long budgetLimit = store.getMonthlyBudget(month);
            if (budgetLimit > 0L) {
                BudgetLogic.BudgetStatus budget = BudgetLogic.evaluate(
                        budgetLimit, summary.totalCents, month, LocalDate.now());
                LinearLayout budgetBar = row();
                budgetBar.setPadding(dp(14f), dp(11f), dp(12f), dp(11f));
                budgetBar.setBackground(ripple(shape(
                        budget.overspent ? UNNECESSARY_SOFT : NECESSARY_SOFT,
                        14,
                        budget.overspent ? ACCENT : NECESSARY_TINT)));
                View dot = new View(this);
                dot.setBackground(shape(budget.overspent ? ACCENT : NECESSARY_TINT, 4, 0));
                budgetBar.addView(dot, sized(8, 8));
                String statusStr = budget.overspent
                        ? "本月限额 ¥" + money(budget.limitCents) + " · 已超支 ¥" + money(-budget.remainingCents)
                        : "本月限额 ¥" + money(budget.limitCents) + " · 剩余 ¥" + money(budget.remainingCents);
                TextView statusTv = text(
                        statusStr, 12f, budget.overspent ? ACCENT : NECESSARY_TINT, true);
                statusTv.setPadding(dp(8f), 0, dp(6f), 0);
                budgetBar.addView(statusTv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                budgetBar.addView(text("调整", 11f, MUTED, true));
                budgetBar.setOnClickListener(v -> openBudgetDialog());
                content.addView(budgetBar);
                space(content, 12);
            }
        }

        // 图表 1：环形占比图卡片
        LinearLayout donutCard = column();
        donutCard.setPadding(dp(16f), dp(16f), dp(16f), dp(16f));
        donutCard.setBackground(shape(cardBgColor(), 18, LINE));

        LinearLayout donutHead = row();
        donutHead.addView(text("占比分布", 17f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout dimSwitch = row();
        dimSwitch.setPadding(dp(3f), dp(3f), dp(3f), dp(3f));
        dimSwitch.setBackground(shape(0xFFF0EDE8, 12, 0));
        String[] dimTitles = {"必要/非必要", "支出分类"};
        for (int i = 0; i < dimTitles.length; i++) {
            final int mode = i;
            boolean sel = (chartDonutMode == mode);
            TextView tab = text(dimTitles[i], 11f, sel ? INK : MUTED, sel);
            tab.setPadding(dp(9f), dp(6f), dp(9f), dp(6f));
            tab.setBackground(ripple(shape(sel ? Color.WHITE : Color.TRANSPARENT, 9, 0)));
            tab.setOnClickListener(v -> {
                if (chartDonutMode != mode) {
                    chartDonutMode = mode;
                    selectedDonutIndex = -1;
                    renderHome();
                }
            });
            dimSwitch.addView(tab);
        }
        donutHead.addView(dimSwitch);
        donutCard.addView(donutHead);
        space(donutCard, 8);

        List<ChartLogic.DonutSlice> slices = (chartDonutMode == 0)
                ? ChartLogic.buildNecessitySlices(entries)
                : ChartLogic.buildCategorySlices(entries);
        if (selectedDonutIndex >= slices.size()) {
            selectedDonutIndex = -1;
        }

        ChartViews.DonutChartView donutView = new ChartViews.DonutChartView(this);
        donutView.setData(slices, summary.totalCents, summary.totalCount, selectedDonutIndex);
        donutView.setOnSliceSelectedListener(idx -> {
            selectedDonutIndex = idx;
            renderHome();
        });
        donutCard.addView(donutView, sized(ViewGroup.LayoutParams.MATCH_PARENT, 220));

        if (!slices.isEmpty()) {
            space(donutCard, 10);
            for (int i = 0; i < slices.size(); i++) {
                final int idx = i;
                ChartLogic.DonutSlice slice = slices.get(i);
                boolean sel = (i == selectedDonutIndex);

                LinearLayout legend = row();
                legend.setPadding(dp(10f), dp(9f), dp(10f), dp(9f));
                legend.setBackground(ripple(shape(
                        sel ? slice.softColor : BG, 12, sel ? slice.color : 0)));

                View dot = new View(this);
                dot.setBackground(shape(slice.color, 5, 0));
                legend.addView(dot, sized(9, 9));

                TextView nameTv = text(slice.label, 13f, sel ? slice.color : INK, true);
                nameTv.setPadding(dp(8f), 0, dp(6f), 0);
                legend.addView(nameTv);

                TextView cntTv = text(slice.count + " 笔", 11f, MUTED, false);
                legend.addView(cntTv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView amtTv = text("¥ " + money(slice.cents), 13f, INK, true);
                amtTv.setPadding(0, 0, dp(8f), 0);
                legend.addView(amtTv);

                TextView pctTv = text(slice.percent + "%", 12f, slice.color, true);
                pctTv.setGravity(Gravity.END);
                legend.addView(pctTv, sized(36, ViewGroup.LayoutParams.WRAP_CONTENT));

                legend.setOnClickListener(v -> {
                    selectedDonutIndex = (selectedDonutIndex == idx) ? -1 : idx;
                    renderHome();
                });

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    lp.topMargin = dp(6f);
                }
                donutCard.addView(legend, lp);
            }

            if (selectedDonutIndex >= 0 && selectedDonutIndex < slices.size()) {
                ChartLogic.DonutSlice sel = slices.get(selectedDonutIndex);
                space(donutCard, 10);
                LinearLayout actionBar = row();
                actionBar.setPadding(dp(12f), dp(10f), dp(12f), dp(10f));
                actionBar.setBackground(shape(sel.softColor, 12, sel.color));
                actionBar.addView(text(
                                sel.label + " · ¥ " + money(sel.cents) + "（" + sel.percent + "%）",
                                12f,
                                sel.color,
                                true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView jumpBtn = text("查看对应账单 →", 12f, Color.WHITE, true);
                jumpBtn.setPadding(dp(10f), dp(6f), dp(10f), dp(6f));
                jumpBtn.setBackground(ripple(shape(sel.color, 10, 0)));
                jumpBtn.setOnClickListener(v -> {
                    if (chartDonutMode == 0) {
                        necessityFilter = sel.key;
                        filter = -1;
                    } else {
                        filter = sel.key;
                        necessityFilter = -1;
                    }
                    dateFilter = null;
                    activeTab = 0;
                    renderHome();
                });
                actionBar.addView(jumpBtn);
                donutCard.addView(actionBar);
            }
        }
        content.addView(donutCard);
        space(content, 16);

        // 图表 2：支出趋势堆叠双色柱状图卡片
        LinearLayout trendCard = column();
        trendCard.setPadding(dp(16f), dp(16f), dp(16f), dp(16f));
        trendCard.setBackground(shape(cardBgColor(), 18, LINE));

        LinearLayout trendHead = row();
        String trendTitle = showAllTime ? "月度支出趋势" : "每日支出趋势";
        trendHead.addView(text(trendTitle, 17f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout legendRow = row();
        View necDot = new View(this);
        necDot.setBackground(shape(NECESSARY_TINT, 4, 0));
        legendRow.addView(necDot, sized(8, 8));
        TextView necLeg = text("必要", 11f, MUTED, false);
        necLeg.setPadding(dp(4f), 0, dp(10f), 0);
        legendRow.addView(necLeg);

        View unnecDot = new View(this);
        unnecDot.setBackground(shape(UNNECESSARY_TINT, 4, 0));
        legendRow.addView(unnecDot, sized(8, 8));
        TextView unnecLeg = text("非必要", 11f, MUTED, false);
        unnecLeg.setPadding(dp(4f), 0, 0, 0);
        legendRow.addView(unnecLeg);
        trendHead.addView(legendRow);
        trendCard.addView(trendHead);
        space(trendCard, 10);

        boolean dailyMode = !showAllTime;
        ChartLogic.TrendStats stats = dailyMode
                ? ChartLogic.buildDailyTrend(month, entries)
                : ChartLogic.buildMonthlyTrend(entries);
        if (selectedBarIndex >= stats.buckets.size()) {
            selectedBarIndex = -1;
        }

        if (stats.peakBucket != null) {
            LinearLayout statsRow = row();
            statsRow.setPadding(dp(10f), dp(8f), dp(10f), dp(8f));
            statsRow.setBackground(shape(BG, 10, 0));
            String peakText = "峰值 ¥" + money(stats.peakBucket.totalCents)
                    + "（" + stats.peakBucket.fullLabel + "）";
            statsRow.addView(text(peakText, 11f, INK, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String avgLabel = dailyMode ? "日均" : "月均";
            statsRow.addView(text(
                    stats.activePeriods + (dailyMode ? " 天" : " 月") + " · " + avgLabel + " ¥" + money(stats.averageActiveCents),
                    11f, MUTED, false));
            trendCard.addView(statsRow);
            space(trendCard, 8);
        }

        ChartViews.TrendBarChartView barView = new ChartViews.TrendBarChartView(this);
        barView.setData(stats.buckets, stats.maxTotalCents, dailyMode, selectedBarIndex);
        barView.setOnBarSelectedListener(idx -> {
            selectedBarIndex = idx;
            renderHome();
        });

        if (dailyMode) {
            trendCard.addView(barView, sized(ViewGroup.LayoutParams.MATCH_PARENT, 210));
        } else {
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setFillViewport(true);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.addView(barView, sized(ViewGroup.LayoutParams.WRAP_CONTENT, 210));
            trendCard.addView(hsv, sized(ViewGroup.LayoutParams.MATCH_PARENT, 210));
        }
        space(trendCard, 10);

        if (selectedBarIndex >= 0 && selectedBarIndex < stats.buckets.size()) {
            ChartLogic.TrendBucket b = stats.buckets.get(selectedBarIndex);
            LinearLayout detail = column();
            detail.setPadding(dp(12f), dp(10f), dp(12f), dp(10f));
            detail.setBackground(shape(BG, 12, LINE));

            LinearLayout detailTop = row();
            detailTop.addView(text(b.fullLabel + " · " + b.count + " 笔", 13f, INK, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            detailTop.addView(text("¥ " + money(b.totalCents), 15f, INK, true));
            detail.addView(detailTop);
            space(detail, 6);

            LinearLayout detailFoot = row();
            LinearLayout splitCol = column();
            splitCol.addView(text("必要 ¥ " + money(b.necessaryCents), 11f, NECESSARY_TINT, true));
            splitCol.addView(text("非必要 ¥ " + money(b.unnecessaryCents), 11f, UNNECESSARY_TINT, true));
            detailFoot.addView(splitCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (b.count > 0) {
                TextView jumpBtn = text(dailyMode ? "查看当日账单 →" : "查看该月账单 →", 12f, Color.WHITE, true);
                jumpBtn.setPadding(dp(10f), dp(7f), dp(10f), dp(7f));
                jumpBtn.setBackground(ripple(shape(ACCENT, 10, 0)));
                jumpBtn.setOnClickListener(v -> {
                    if (dailyMode) {
                        dateFilter = b.day;
                    } else {
                        showAllTime = false;
                        month = b.yearMonth;
                        dateFilter = null;
                    }
                    filter = -1;
                    necessityFilter = -1;
                    activeTab = 0;
                    renderHome();
                });
                detailFoot.addView(jumpBtn);
            }
            detail.addView(detailFoot);
            trendCard.addView(detail);
        } else {
            TextView tip = text(
                    stats.buckets.isEmpty()
                            ? "暂无支出记录，点击底部“＋ 记一笔”开始记账"
                            : "点击任意柱子查看必要/非必要拆解，并可一键跳转明细",
                    11f, MUTED, false);
            tip.setGravity(Gravity.CENTER);
            trendCard.addView(tip);
        }
        content.addView(trendCard);
    }

    private View bottomNavBar() {
        LinearLayout wrapper = column();
        wrapper.setBackgroundColor(navBgColor());

        View topLine = new View(this);
        topLine.setBackgroundColor(LINE);
        wrapper.addView(topLine, sized(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout nav = row();
        nav.setPadding(dp(16f), dp(8f), dp(16f), dp(10f));

        nav.addView(navTabItem(0, "receipt", "账单"),
                new LinearLayout.LayoutParams(0, dp(48f), 1f));

        TextView addBtn = button("＋ 记一笔", true);
        addBtn.setTextSize(15f);
        addBtn.setBackground(ripple(shape(ACCENT, 24, 0)));
        addBtn.setOnClickListener(v -> openEditor(null, null));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(dp(136f), dp(46f));
        addLp.leftMargin = dp(8f);
        addLp.rightMargin = dp(8f);
        nav.addView(addBtn, addLp);

        nav.addView(navTabItem(1, "chart", "图表"),
                new LinearLayout.LayoutParams(0, dp(48f), 1f));

        wrapper.addView(nav);
        return wrapper;
    }

    private View navTabItem(final int tabIndex, String iconName, String title) {
        boolean selected = (activeTab == tabIndex);
        LinearLayout item = column();
        item.setGravity(Gravity.CENTER);
        item.setBackground(ripple(shape(selected ? 0xFFF0EDE8 : Color.TRANSPARENT, 14, 0)));
        item.setFocusable(true);
        item.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        item.setContentDescription(title + (selected ? "，当前页面" : ""));

        int color = selected ? ACCENT : MUTED;
        IconView iv = new IconView(this, iconName, color);
        item.addView(iv, sized(20, 20));
        space(item, 3);
        TextView tv = text(title, 11f, color, selected);
        tv.setGravity(Gravity.CENTER);
        item.addView(tv);

        item.setOnClickListener(v -> {
            if (activeTab != tabIndex) {
                activeTab = tabIndex;
                renderHome();
            }
        });
        return item;
    }

    private View scopeSwitcher() {
        LinearLayout container = row();
        container.setPadding(dp(4f), dp(4f), dp(4f), dp(4f));
        container.setBackground(shape(0xFFF0EDE8, 16, 0));

        TextView monthTab = text("按月查看", 13f, !showAllTime ? INK : MUTED, !showAllTime);
        monthTab.setGravity(Gravity.CENTER);
        monthTab.setBackground(ripple(shape(!showAllTime ? Color.WHITE : Color.TRANSPARENT, 13, 0)));
        monthTab.setOnClickListener(v -> {
            if (showAllTime) {
                showAllTime = false;
                dateFilter = null;
                selectedDonutIndex = -1;
                selectedBarIndex = -1;
                renderHome();
            }
        });
        container.addView(monthTab, new LinearLayout.LayoutParams(0, dp(42f), 1f));

        TextView allTab = text("全部总账单", 13f, showAllTime ? INK : MUTED, showAllTime);
        allTab.setGravity(Gravity.CENTER);
        allTab.setBackground(ripple(shape(showAllTime ? Color.WHITE : Color.TRANSPARENT, 13, 0)));
        allTab.setOnClickListener(v -> {
            if (!showAllTime) {
                showAllTime = true;
                dateFilter = null;
                selectedDonutIndex = -1;
                selectedBarIndex = -1;
                renderHome();
            }
        });
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, dp(42f), 1f);
        rightLp.leftMargin = dp(4f);
        container.addView(allTab, rightLp);
        return container;
    }

    private View necessitySummaryCard(
            final int necValue,
            String title,
            long cents,
            int count,
            int percent,
            BudgetLogic.BudgetStatus subLimitStatus,
            long dailyLimitCents,
            int softColor,
            int tintColor) {
        boolean selected = necessityFilter == necValue;
        LinearLayout card = column();
        card.setPadding(dp(14f), dp(14f), dp(14f), dp(14f));
        card.setBackground(ripple(shape(selected ? softColor : cardBgColor(), 18, selected ? tintColor : LINE)));

        LinearLayout topRow = row();
        TextView dot = new TextView(this);
        dot.setBackground(shape(tintColor, 5, 0));
        topRow.addView(dot, sized(8, 8));

        TextView titleTv = text(title, 13f, selected ? tintColor : MUTED, true);
        titleTv.setPadding(dp(6f), 0, 0, 0);
        topRow.addView(titleTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = text(selected ? "已筛选" : count + " 笔", 11f, tintColor, true);
        badge.setPadding(dp(7f), dp(3f), dp(7f), dp(3f));
        badge.setBackground(shape(selected ? Color.WHITE : softColor, 10, 0));
        topRow.addView(badge);
        card.addView(topRow);
        space(card, 10);

        TextView amountTv = text("¥ " + money(cents), 20f, INK, true);
        amountTv.setSingleLine(true);
        amountTv.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, 2);
        card.addView(amountTv, sized(ViewGroup.LayoutParams.MATCH_PARENT, 28));
        space(card, 4);

        if (subLimitStatus != null && subLimitStatus.enabled) {
            String limitLine = subLimitStatus.overspent
                    ? "限额 ¥" + money(subLimitStatus.limitCents) + " · 超支 ¥" + money(-subLimitStatus.remainingCents)
                    : "限额 ¥" + money(subLimitStatus.limitCents) + " · 剩 ¥" + money(subLimitStatus.remainingCents);
            card.addView(text(limitLine, 11f, subLimitStatus.overspent ? ACCENT : tintColor, true));
            if (dailyLimitCents > 0L) {
                card.addView(text("日额度 ¥" + money(dailyLimitCents) + " · 占 " + percent + "%", 10f, MUTED, false));
            }
        } else {
            String subText = selected
                    ? count + " 笔 · 占 " + percent + "% · 再次点击取消"
                    : "占总支出 " + percent + "%";
            card.addView(text(subText, 11f, MUTED, false));
        }

        card.setContentDescription(
                title + " " + money(cents) + " 元，共 " + count + " 笔，占比 " + percent + "%，点击筛选账单");
        card.setOnClickListener(v -> {
            necessityFilter = (necessityFilter == necValue) ? -1 : necValue;
            renderHome();
        });
        return card;
    }

    private String emptyTitle() {
        StringBuilder sb = new StringBuilder();
        if (dateFilter != null) {
            sb.append(dateFilter.getMonthValue()).append(" 月 ").append(dateFilter.getDayOfMonth()).append(" 日还没有");
        } else {
            sb.append(showAllTime ? "还没有" : "这个月，还没有");
        }
        if (filter == -1 && necessityFilter == -1) {
            if (dateFilter != null) {
                return dateFilter.getMonthValue() + " 月 " + dateFilter.getDayOfMonth() + " 日还没有账单";
            }
            return showAllTime ? "还没有记录任何账单" : "这个月，还没有账单";
        }
        sb.append("“");
        if (filter != -1) {
            sb.append(LedgerEntry.CATEGORIES[filter]);
        }
        if (filter != -1 && necessityFilter != -1) {
            sb.append(" · ");
        }
        if (necessityFilter != -1) {
            sb.append(LedgerEntry.NECESSITY_LABELS[necessityFilter]);
        }
        sb.append("”账单");
        return sb.toString();
    }

    private void openSettingsDialog() {
        if (settingsDialog != null && settingsDialog.isShowing()) {
            return;
        }
        int entryCount;
        try {
            entryCount = store.all().size();
        } catch (Throwable e) {
            entryCount = 0;
        }
        final PetLogic.PetState[] petRef = new PetLogic.PetState[]{
                store.ensurePetMonth(YearMonth.now()).state};

        Dialog dialog = new Dialog(this);
        settingsDialog = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = column();
        sheet.setBackground(shape(BG, 28, 0));
        applyInsets(sheet, 0);

        LinearLayout topBar = row();
        topBar.setPadding(dp(22f), dp(18f), dp(12f), dp(8f));
        LinearLayout titleCol = column();
        titleCol.addView(text("软件设置", 21f, INK, true));
        titleCol.addView(text("自定义桌面宠物、相册背景、账单数据与记账提醒", 11f, MUTED, false));
        topBar.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(iconButton("close", "关闭设置", dialog::dismiss));
        sheet.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout body = column();
        body.setPadding(dp(22f), dp(6f), dp(22f), dp(24f));
        scroll.addView(body);

        // ==================== 分区 1：电子宠物设置 ====================
        LinearLayout petCard = column();
        petCard.setPadding(dp(16f), dp(16f), dp(16f), dp(16f));
        petCard.setBackground(shape(Color.WHITE, 18, LINE));
        petCard.addView(text("电子宠物选择", 15f, INK, true));
        space(petCard, 12);

        LinearLayout enableRow = row();
        LinearLayout enableText = column();
        enableText.addView(text("在首页显示电子宠物", 14f, INK, true));
        TextView enableSub = text("关闭后首页将保持纯账本样式，已有成长与小鱼干保留", 11f, MUTED, false);
        enableSub.setPadding(0, dp(3f), dp(8f), 0);
        enableText.addView(enableSub);
        enableRow.addView(enableText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch petToggle = new Switch(this);
        petToggle.setContentDescription("显示或隐藏电子宠物开关");
        petToggle.setMinimumHeight(dp(48f));
        petToggle.setChecked(petRef[0].enabled);
        enableRow.addView(petToggle);
        petCard.addView(enableRow);
        space(petCard, 12);

        petCard.addView(text("选择宠物伙伴（共享 10 级成长与 49 套限定装扮）", 12f, MUTED, true));
        space(petCard, 10);

        HorizontalScrollView speciesScroll = new HorizontalScrollView(this);
        speciesScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout speciesRow = row();
        speciesScroll.addView(speciesRow);
        petCard.addView(speciesScroll);

        PetLogic.Species[] allSpecies = PetLogic.Species.values();
        LinearLayout[] speciesCards = new LinearLayout[allSpecies.length];
        PixelCatView[] speciesViews = new PixelCatView[allSpecies.length];
        TextView[] speciesLabels = new TextView[allSpecies.length];
        TextView[] speciesTags = new TextView[allSpecies.length];

        for (int i = 0; i < allSpecies.length; i++) {
            final PetLogic.Species sp = allSpecies[i];
            LinearLayout spCard = column();
            spCard.setGravity(Gravity.CENTER_HORIZONTAL);
            spCard.setPadding(dp(8f), dp(10f), dp(8f), dp(10f));

            PixelCatView pv = new PixelCatView(this);
            pv.setCompactMode(true);
            pv.setStaticPreview(true);
            pv.setPetAppearance(sp, 1, PetLogic.Mood.HAPPY, null);
            pv.setPadding(dp(4f), dp(4f), dp(4f), dp(4f));
            pv.setBackground(shape(BG, 12, LINE));
            spCard.addView(pv, sized(44, 44));
            space(spCard, 6);

            TextView nameLbl = text(sp.displayName, 12f, INK, true);
            nameLbl.setGravity(Gravity.CENTER);
            spCard.addView(nameLbl);

            TextView tagLbl = text("", 10f, NECESSARY_TINT, true);
            tagLbl.setGravity(Gravity.CENTER);
            tagLbl.setPadding(0, dp(2f), 0, 0);
            spCard.addView(tagLbl);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    dp(76f), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.leftMargin = dp(8f);
            }
            speciesRow.addView(spCard, lp);
            speciesCards[i] = spCard;
            speciesViews[i] = pv;
            speciesLabels[i] = nameLbl;
            speciesTags[i] = tagLbl;
        }

        space(petCard, 12);
        TextView openWardrobeBtn = text("节气与节日限定衣橱（49 套装扮试穿） ›", 13f, INK, true);
        openWardrobeBtn.setGravity(Gravity.CENTER);
        openWardrobeBtn.setBackground(ripple(shape(BG, 14, LINE)));
        openWardrobeBtn.setFocusable(true);
        petCard.addView(openWardrobeBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 44));
        body.addView(petCard);
        space(body, 14);

        // ==================== 分区 2：自定义背景 ====================
        LinearLayout bgCard = column();
        bgCard.setPadding(dp(16f), dp(16f), dp(16f), dp(16f));
        bgCard.setBackground(shape(Color.WHITE, 18, LINE));
        bgCard.addView(text("自定义背景", 15f, INK, true));
        space(bgCard, 4);
        bgCard.addView(text("从相册挑选照片作为记账主界面底图，开启后账单卡片自动转为柔和半透明", 11f, MUTED, false));
        space(bgCard, 12);

        FrameLayout bgPreviewFrame = new FrameLayout(this);
        bgPreviewFrame.setBackground(shape(BG, 14, LINE));
        ImageView previewImg = new ImageView(this);
        previewImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgPreviewFrame.addView(previewImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout mockOverlay = column();
        mockOverlay.setGravity(Gravity.CENTER);
        mockOverlay.setPadding(dp(16f), dp(10f), dp(16f), dp(10f));
        LinearLayout mockCard = row();
        mockCard.setPadding(dp(12f), dp(8f), dp(12f), dp(8f));
        mockCard.setBackground(shape(0xE0FFFFFF, 12, LINE));
        TextView previewStatusTv = text("", 12f, INK, true);
        mockCard.addView(previewStatusTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView previewSampleAmt = text("¥ 1,280.00", 12f, ACCENT, true);
        mockCard.addView(previewSampleAmt);
        mockOverlay.addView(mockCard, sized(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bgPreviewFrame.addView(mockOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bgCard.addView(bgPreviewFrame, sized(ViewGroup.LayoutParams.MATCH_PARENT, 90));
        space(bgCard, 12);

        LinearLayout bgBtnRow = row();
        TextView pickBgBtn = button("从相册选择图片", true);
        pickBgBtn.setTextSize(13f);
        bgBtnRow.addView(pickBgBtn, new LinearLayout.LayoutParams(0, dp(46f), 1f));

        TextView resetBgBtn = button("恢复默认背景", false);
        resetBgBtn.setTextSize(13f);
        resetBgBtn.setTextColor(ACCENT);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(0, dp(46f), 1f);
        rbLp.leftMargin = dp(10f);
        bgBtnRow.addView(resetBgBtn, rbLp);
        bgCard.addView(bgBtnRow);
        space(bgCard, 14);

        LinearLayout opacityHead = row();
        opacityHead.addView(text("背景图透明度", 13f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView opacityValTv = text("", 13f, ACCENT, true);
        opacityHead.addView(opacityValTv);
        bgCard.addView(opacityHead);
        space(bgCard, 6);

        SeekBar opacityBar = new SeekBar(this);
        opacityBar.setMax(100);
        opacityBar.setProgress(getBgOpacity());
        opacityBar.setContentDescription("背景图片透明度调节滑块");
        bgCard.addView(opacityBar, sized(ViewGroup.LayoutParams.MATCH_PARENT, 36));
        body.addView(bgCard);
        space(body, 14);

        // ==================== 分区 3：账单导入导出 ====================
        LinearLayout ioCard = column();
        ioCard.setPadding(dp(16f), dp(16f), dp(16f), dp(16f));
        ioCard.setBackground(shape(Color.WHITE, 18, LINE));
        ioCard.addView(text("账单导入与导出", 15f, INK, true));
        space(ioCard, 4);
        ioCard.addView(text("当前本机共 " + entryCount + " 笔账单 · 支持完整恢复与 Excel 对账", 11f, MUTED, false));
        space(ioCard, 12);

        TextView exportJsonBtn = button("导出完整备份（JSON）", true);
        exportJsonBtn.setTextSize(14f);
        ioCard.addView(exportJsonBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 46));
        space(ioCard, 8);

        LinearLayout ioSubRow = row();
        TextView exportCsvBtn = text("导出账单表格（CSV）", 13f, NECESSARY_TINT, true);
        exportCsvBtn.setGravity(Gravity.CENTER);
        exportCsvBtn.setBackground(ripple(shape(NECESSARY_SOFT, 14, NECESSARY_TINT)));
        exportCsvBtn.setFocusable(true);
        ioSubRow.addView(exportCsvBtn, new LinearLayout.LayoutParams(0, dp(44f), 1f));

        TextView importBtn = text("导入账本（JSON / .db）", 13f, INK, true);
        importBtn.setGravity(Gravity.CENTER);
        importBtn.setBackground(ripple(shape(BG, 14, LINE)));
        importBtn.setFocusable(true);
        LinearLayout.LayoutParams imLp = new LinearLayout.LayoutParams(0, dp(44f), 1f);
        imLp.leftMargin = dp(8f);
        ioSubRow.addView(importBtn, imLp);
        ioCard.addView(ioSubRow);
        body.addView(ioCard);
        space(body, 14);

        // ==================== 分区 4：每日记账提醒 ====================
        body.addView(reminderControl());

        final Runnable refreshSettings = () -> {
            petRef[0] = store.ensurePetMonth(YearMonth.now()).state;
            PetLogic.Species curSp = PetLogic.Species.fromId(petRef[0].species);
            FestivalLogic.ActiveCostume activeCos =
                    FestivalLogic.resolveActiveCostume(petRef[0].costumeOverride, LocalDate.now());

            petToggle.setChecked(petRef[0].enabled);
            for (int i = 0; i < allSpecies.length; i++) {
                PetLogic.Species sp = allSpecies[i];
                boolean sel = (sp == curSp);
                speciesCards[i].setBackground(ripple(shape(
                        sel ? NECESSARY_SOFT : BG, 14, sel ? NECESSARY_TINT : LINE)));
                speciesViews[i].setPetAppearance(sp, 1, PetLogic.Mood.HAPPY, activeCos.costume);
                speciesLabels[i].setTextColor(sel ? NECESSARY_TINT : INK);
                speciesTags[i].setText(sel ? "当前伙伴" : "点击切换");
                speciesTags[i].setTextColor(sel ? NECESSARY_TINT : MUTED);
            }
            openWardrobeBtn.setAlpha(petRef[0].enabled ? 1f : 0.45f);
            openWardrobeBtn.setEnabled(petRef[0].enabled);

            boolean hasBg = isCustomBgActive();
            int opacity = getBgOpacity();
            opacityValTv.setText(opacity + "%");
            opacityBar.setEnabled(hasBg);
            opacityBar.setAlpha(hasBg ? 1f : 0.4f);
            resetBgBtn.setVisibility(hasBg ? View.VISIBLE : View.GONE);

            Bitmap bmp = loadBackgroundBitmapIfNeeded();
            if (hasBg && bmp != null) {
                previewImg.setImageBitmap(bmp);
                previewImg.setAlpha(opacity / 100f);
                previewStatusTv.setText("背景图预览（透明度 " + opacity + "%）");
            } else {
                previewImg.setImageDrawable(null);
                previewStatusTv.setText("当前使用默认暖白纸底");
            }
        };
        settingsRefreshCallback = refreshSettings;

        petToggle.setOnCheckedChangeListener((btn, checked) -> {
            petRef[0] = store.setPetEnabled(checked);
            refreshSettings.run();
            renderHome();
            toast(checked ? "已开启首页电子宠物" : "已隐藏首页电子宠物，历史成长已保留");
        });

        for (int i = 0; i < allSpecies.length; i++) {
            final PetLogic.Species sp = allSpecies[i];
            speciesCards[i].setOnClickListener(v -> {
                petRef[0] = store.setPetSpecies(sp);
                refreshSettings.run();
                renderHome();
                toast("已切换为「" + sp.displayName + " · " + petRef[0].name + "」");
            });
        }

        openWardrobeBtn.setOnClickListener(v -> openWardrobeDialog(petRef, () -> {
            refreshSettings.run();
            renderHome();
        }));

        pickBgBtn.setOnClickListener(v -> launchPickBackgroundImage());
        resetBgBtn.setOnClickListener(v -> {
            clearCustomBackground();
            refreshSettings.run();
            renderHome();
            toast("已恢复默认暖白背景");
        });

        opacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                opacityValTv.setText(progress + "%");
                if (isCustomBgActive()) {
                    previewImg.setAlpha(progress / 100f);
                    previewStatusTv.setText("背景图预览（透明度 " + progress + "%）");
                    if (homeBgImage != null) {
                        homeBgImage.setAlpha(progress / 100f);
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                setBgOpacity(seekBar.getProgress());
            }
        });

        exportJsonBtn.setOnClickListener(v -> launchExportBackup());
        exportCsvBtn.setOnClickListener(v -> launchExportCsv());
        importBtn.setOnClickListener(v -> launchImportBackup());

        refreshSettings.run();

        sheet.setSaveFromParentEnabled(false);
        sheet.setFocusableInTouchMode(true);
        dialog.setContentView(sheet);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.32f);
            win.setGravity(Gravity.BOTTOM);
            dialog.setOnDismissListener(d -> {
                settingsDialog = null;
                settingsRefreshCallback = null;
                reminderStatus = null;
            });
            dialog.show();
            int maxHeight = Math.min(dp(740f),
                    getResources().getDisplayMetrics().heightPixels - dp(40f));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
        } else {
            dialog.show();
        }
    }

    private void launchExportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "轻记账备份-" + LocalDate.now() + ".json");
            startActivityForResult(intent, REQUEST_EXPORT_BACKUP);
        } catch (Throwable e) {
            toast("无法打开系统文件保存界面");
        }
    }

    private void launchExportCsv() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE, "轻记账账单-" + LocalDate.now() + ".csv");
            startActivityForResult(intent, REQUEST_EXPORT_CSV);
        } catch (Throwable e) {
            toast("无法打开系统文件保存界面");
        }
    }

    private void launchPickBackgroundImage() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQUEST_PICK_BG_IMAGE);
        } catch (Throwable e) {
            toast("无法打开相册选择界面");
        }
    }

    private void launchImportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQUEST_IMPORT_BACKUP);
        } catch (Throwable e) {
            toast("无法打开系统文件选择界面");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQUEST_EXPORT_BACKUP) {
            try {
                List<LedgerEntry> all = store.all();
                Map<String, Long> budgets = store.allBudgets();
                Map<String, BudgetLogic.SplitLimit> splits = store.allSplitBudgets();
                PetLogic.PetState pet = store.ensurePetMonth(YearMonth.now()).state;
                String json = LedgerBackup.toJson(all, budgets, splits, pet);
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) {
                        throw new IOException("无法写入目标文件");
                    }
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                toast("已导出 " + all.size() + " 笔账单完整备份");
            } catch (Throwable e) {
                toast("导出失败，请检查存储空间或重试");
            }
        } else if (requestCode == REQUEST_EXPORT_CSV) {
            try {
                List<LedgerEntry> all = store.all();
                String csv = LedgerBackup.toCsv(all);
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) {
                        throw new IOException("无法写入目标文件");
                    }
                    out.write(csv.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                toast("已导出 " + all.size() + " 笔账单 CSV 表格");
            } catch (Throwable e) {
                toast("导出 CSV 失败，请检查存储空间或重试");
            }
        } else if (requestCode == REQUEST_PICK_BG_IMAGE) {
            try {
                saveCustomBackgroundFromUri(uri);
                renderHome();
                if (settingsRefreshCallback != null) {
                    settingsRefreshCallback.run();
                }
                toast("已更换自定义背景图片");
            } catch (Throwable e) {
                toast("设置背景图片失败，请换一张图片重试");
            }
        } else if (requestCode == REQUEST_IMPORT_BACKUP) {
            File tmpDb = null;
            try {
                byte[] bytes;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) {
                        throw new IOException("无法读取所选文件");
                    }
                    bytes = readAllBytes(in, MAX_IMPORT_BYTES);
                }
                List<LedgerEntry> imported;
                Map<String, Long> importedBudgets;
                Map<String, BudgetLogic.SplitLimit> importedSplits;
                PetLogic.PetState importedPet;
                if (LedgerBackup.isSqliteHeader(bytes)) {
                    tmpDb = new File(getCacheDir(), "import_tmp.db");
                    try (FileOutputStream fos = new FileOutputStream(tmpDb)) {
                        fos.write(bytes);
                    }
                    imported = store.readExternalSqlite(tmpDb);
                    importedBudgets = Collections.emptyMap();
                    importedSplits = Collections.emptyMap();
                    importedPet = null;
                } else {
                    String json = new String(bytes, StandardCharsets.UTF_8);
                    LedgerBackup.BackupData dataObj = LedgerBackup.fromJsonFull(json);
                    imported = dataObj.entries;
                    importedBudgets = dataObj.budgets;
                    importedSplits = dataObj.budgetSplits;
                    importedPet = dataObj.pet;
                }
                if (imported.isEmpty() && importedBudgets.isEmpty()
                        && importedSplits.isEmpty() && importedPet == null) {
                    toast("所选文件中没有可导入的数据");
                    return;
                }
                confirmImport(imported, importedBudgets, importedSplits, importedPet);
            } catch (IllegalArgumentException e) {
                toast(e.getMessage());
            } catch (Throwable e) {
                toast("读取备份失败，请确认选择的是有效的轻记账 JSON 或 .db 文件");
            } finally {
                if (tmpDb != null && tmpDb.exists()) {
                    tmpDb.delete();
                }
            }
        }
    }

    private static byte[] readAllBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) {
                throw new IllegalArgumentException("备份文件过大（超过 20 MB）");
            }
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private void confirmImport(
            List<LedgerEntry> imported,
            Map<String, Long> importedBudgets,
            Map<String, BudgetLogic.SplitLimit> importedSplits,
            PetLogic.PetState importedPet) {
        StringBuilder msg = new StringBuilder();
        if (!imported.isEmpty()) {
            LocalDate minDate = imported.get(0).date;
            LocalDate maxDate = imported.get(0).date;
            for (LedgerEntry entry : imported) {
                if (entry.date.isBefore(minDate)) {
                    minDate = entry.date;
                }
                if (entry.date.isAfter(maxDate)) {
                    maxDate = entry.date;
                }
            }
            msg.append("共读取到 ").append(imported.size()).append(" 笔账单（")
                    .append(minDate).append(" ～ ").append(maxDate).append("）。\n")
                    .append("旧版未标记消费性质的账单已按“饮食→必要，其余→非必要”自动归类。");
        } else {
            msg.append("共读取到配置数据。");
        }
        int budgetItemCount = Math.max(importedBudgets.size(), importedSplits.size());
        if (budgetItemCount > 0) {
            msg.append("\n包含 ").append(budgetItemCount).append(" 项月度限额配置。");
        }
        if (importedPet != null) {
            msg.append("\n包含电子宠物「").append(importedPet.name).append("」档案（")
                    .append(importedPet.exp).append(" EXP）。");
        }
        new AlertDialog.Builder(this)
                .setTitle("确认导入账单？")
                .setMessage(msg.toString())
                .setPositiveButton("合并导入", (d, w) -> {
                    try {
                        LedgerStore.ImportResult res = store.importEntries(imported, false);
                        store.importSplitBudgets(importedBudgets, importedSplits, false);
                        if (importedPet != null) {
                            PetLogic.PetState curPet = store.ensurePetMonth(YearMonth.now()).state;
                            if (importedPet.exp > curPet.exp) {
                                store.savePetState(PetLogic.resetIfNewMonth(importedPet, YearMonth.now()).state);
                            }
                        }
                        renderHome();
                        if (settingsRefreshCallback != null) {
                            settingsRefreshCallback.run();
                        }
                        toast("已导入 " + res.added + " 笔，跳过重复 " + res.skipped + " 笔");
                    } catch (Throwable e) {
                        toast("导入失败，请重试");
                    }
                })
                .setNeutralButton("覆盖当前账本", (d, w) -> {
                    try {
                        LedgerStore.ImportResult res = store.importEntries(imported, true);
                        store.importSplitBudgets(importedBudgets, importedSplits, true);
                        if (importedPet != null) {
                            store.savePetState(PetLogic.resetIfNewMonth(importedPet, YearMonth.now()).state);
                        }
                        renderHome();
                        if (settingsRefreshCallback != null) {
                            settingsRefreshCallback.run();
                        }
                        toast("已恢复 " + res.added + " 笔账单");
                    } catch (Throwable e) {
                        toast("恢复失败，请重试");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void openBudgetDialog() {
        if (budgetDialog != null && budgetDialog.isShowing()) {
            return;
        }
        BudgetLogic.SplitLimit currentSplit = store.getMonthlySplitBudget(month);
        long currentTotal = currentSplit.effectiveTotal();
        Map<String, BudgetLogic.SplitLimit> allSplits = store.allSplitBudgets();
        BudgetLogic.SplitLimit defSplit = allSplits.get(BudgetLogic.DEFAULT_KEY);
        boolean hasDefault = defSplit != null && defSplit.isEnabled();

        Dialog dialog = new Dialog(this);
        budgetDialog = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = column();
        sheet.setBackground(shape(BG, 28, 0));
        applyInsets(sheet, 0);

        LinearLayout topBar = row();
        topBar.setPadding(dp(22f), dp(18f), dp(12f), dp(6f));
        String titleStr = "设置 " + month.getYear() + " 年 " + month.getMonthValue() + " 月额度";
        topBar.addView(text(titleStr, 20f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(iconButton("close", "关闭额度设置", dialog::dismiss));
        sheet.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout body = column();
        body.setPadding(dp(22f), dp(6f), dp(22f), dp(20f));
        scroll.addView(body);

        body.addView(text("可分别设定必要与非必要额度；每天必要消费严格低于「每日必要额度」且有记账时，小猫可得 +1 小鱼干。",
                12f, MUTED, false));
        space(body, 14);

        // 必要额度输入框
        body.addView(text("本月必要额度（元 · 吃饭/房租/刚需）", 12f, NECESSARY_TINT, true));
        LinearLayout necRow = row();
        TextView necYuan = text("¥", 26f, NECESSARY_TINT, true);
        necYuan.setGravity(Gravity.CENTER_VERTICAL);
        necRow.addView(necYuan, sized(32, 56));

        EditText necInput = new EditText(this);
        necInput.setTextSize(28f);
        necInput.setTextColor(INK);
        necInput.setHintTextColor(0xFFC5BFB7);
        necInput.setHint("0.00");
        necInput.setContentDescription("本月必要额度，单位元");
        necInput.setSingleLine(true);
        necInput.setPadding(0, 0, 0, 0);
        necInput.setBackgroundColor(0);
        necInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        necInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        if (currentSplit.hasSplit()) {
            if (currentSplit.necCents > 0L) {
                necInput.setText(LedgerEntry.amount(currentSplit.necCents));
            }
        } else if (currentSplit.totalCents > 0L) {
            necInput.setText(LedgerEntry.amount(currentSplit.totalCents));
        }
        necInput.setSelectAllOnFocus(true);
        necRow.addView(necInput, new LinearLayout.LayoutParams(0, dp(56f), 1f));
        body.addView(necRow);

        View necLine = new View(this);
        necLine.setBackgroundColor(LINE);
        body.addView(necLine, sized(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        space(body, 14);

        // 非必要额度输入框
        body.addView(text("本月非必要额度（元 · 零食/娱乐/种草）", 12f, UNNECESSARY_TINT, true));
        LinearLayout unnecRow = row();
        TextView unnecYuan = text("¥", 26f, UNNECESSARY_TINT, true);
        unnecYuan.setGravity(Gravity.CENTER_VERTICAL);
        unnecRow.addView(unnecYuan, sized(32, 56));

        EditText unnecInput = new EditText(this);
        unnecInput.setTextSize(28f);
        unnecInput.setTextColor(INK);
        unnecInput.setHintTextColor(0xFFC5BFB7);
        unnecInput.setHint("0.00");
        unnecInput.setContentDescription("本月非必要额度，单位元");
        unnecInput.setSingleLine(true);
        unnecInput.setPadding(0, 0, 0, 0);
        unnecInput.setBackgroundColor(0);
        unnecInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        unnecInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        if (currentSplit.hasSplit() && currentSplit.unnecCents > 0L) {
            unnecInput.setText(LedgerEntry.amount(currentSplit.unnecCents));
        }
        unnecInput.setSelectAllOnFocus(true);
        unnecRow.addView(unnecInput, new LinearLayout.LayoutParams(0, dp(56f), 1f));
        body.addView(unnecRow);

        View unnecLine = new View(this);
        unnecLine.setBackgroundColor(LINE);
        body.addView(unnecLine, sized(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        space(body, 12);

        TextView splitSummaryTv = text("", 12f, INK, true);
        splitSummaryTv.setPadding(dp(12f), dp(10f), dp(12f), dp(10f));
        splitSummaryTv.setBackground(shape(Color.WHITE, 12, LINE));
        body.addView(splitSummaryTv);
        space(body, 12);

        Runnable refreshSummary = () -> {
            long n = parseOptionalCents(necInput.getText().toString());
            long u = parseOptionalCents(unnecInput.getText().toString());
            if (n < 0L || u < 0L) {
                splitSummaryTv.setText("请输入有效的金额（最多两位小数）");
                splitSummaryTv.setTextColor(ACCENT);
                return;
            }
            long total = n + u;
            long dNec = BudgetLogic.dailyLimitCents(n, month);
            long dUnnec = BudgetLogic.dailyLimitCents(u, month);
            if (total == 0L) {
                splitSummaryTv.setText("本月总限额：未设置（填写任意一项后自动合计）");
                splitSummaryTv.setTextColor(MUTED);
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("本月总限额 ¥ ").append(money(total));
                if (dNec > 0L) {
                    sb.append(" · 每日必要额度 ¥ ").append(money(dNec)).append("/天");
                }
                if (dUnnec > 0L) {
                    sb.append(" · 非必要日额 ¥ ").append(money(dUnnec));
                }
                splitSummaryTv.setText(sb.toString());
                splitSummaryTv.setTextColor(NECESSARY_TINT);
            }
        };
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshSummary.run();
            }
        };
        necInput.addTextChangedListener(watcher);
        unnecInput.addTextChangedListener(watcher);
        refreshSummary.run();

        // 快捷组合方案
        LinearLayout presetRow = row();
        int[][] presets = {{1000, 300}, {1500, 500}, {2000, 800}, {3000, 1200}};
        for (int i = 0; i < presets.length; i++) {
            final int nVal = presets[i][0];
            final int uVal = presets[i][1];
            TextView pill = text(nVal + "+" + uVal, 11f, INK, true);
            pill.setGravity(Gravity.CENTER);
            pill.setBackground(ripple(shape(Color.WHITE, 12, LINE)));
            pill.setOnClickListener(v -> {
                necInput.setText(Integer.toString(nVal));
                unnecInput.setText(Integer.toString(uVal));
                necInput.setError(null);
                unnecInput.setError(null);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38f), 1f);
            if (i > 0) {
                lp.leftMargin = dp(8f);
            }
            presetRow.addView(pill, lp);
        }
        body.addView(presetRow);
        space(body, 14);

        CheckBox defaultBox = new CheckBox(this);
        defaultBox.setText("同时设为以后每月的默认额度");
        defaultBox.setTextSize(14f);
        defaultBox.setTextColor(INK);
        defaultBox.setChecked(true);
        body.addView(defaultBox);
        space(body, 16);

        TextView saveBudgetBtn = button("保存拆分额度", true);
        saveBudgetBtn.setOnClickListener(v -> {
            long necCents = parseOptionalCents(necInput.getText().toString());
            if (necCents < 0L) {
                necInput.setError("请输入有效金额");
                necInput.requestFocus();
                return;
            }
            long unnecCents = parseOptionalCents(unnecInput.getText().toString());
            if (unnecCents < 0L) {
                unnecInput.setError("请输入有效金额");
                unnecInput.requestFocus();
                return;
            }
            if (necCents + unnecCents <= 0L) {
                necInput.setError("请至少输入必要或非必要额度之一");
                necInput.requestFocus();
                return;
            }
            if (necCents + unnecCents > LedgerEntry.MAX_CENTS) {
                necInput.setError("合计总额不能超过 99,999,999.99 元");
                necInput.requestFocus();
                return;
            }
            try {
                store.setMonthlySplitBudget(month, necCents, unnecCents, defaultBox.isChecked());
                PetLogic.RewardResult reward = reconcilePetForToday();
                hideInputFrom(necInput);
                hideInputFrom(unnecInput);
                dialog.dismiss();
                renderHome();
                StringBuilder msg = new StringBuilder();
                msg.append("已保存：必要 ¥").append(money(necCents))
                        .append(" + 非必要 ¥").append(money(unnecCents));
                if (reward.updatedState.enabled && reward.fishEarned > 0) {
                    msg.append(" · 今日达标小鱼干 +1");
                } else if (reward.updatedState.enabled && reward.fishEarned < 0) {
                    msg.append(" · 今日必要超出新额度，收回 1 条小鱼干");
                }
                toast(msg.toString());
            } catch (IllegalArgumentException e) {
                toast(e.getMessage());
            } catch (Throwable e) {
                toast("保存额度失败，请重试");
            }
        });
        body.addView(saveBudgetBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 52));

        if (currentTotal > 0L) {
            space(body, 10);
            TextView clearBtn = button("取消限额", false);
            clearBtn.setTextColor(ACCENT);
            clearBtn.setOnClickListener(v -> {
                hideInputFrom(necInput);
                hideInputFrom(unnecInput);
                if (hasDefault) {
                    new AlertDialog.Builder(this)
                            .setTitle("取消月度限额？")
                            .setMessage("你之前设置过每月默认额度，请选择要取消的范围：")
                            .setPositiveButton("仅取消本月", (d, w) -> {
                                store.clearMonthlyBudget(month, false);
                                reconcilePetForToday();
                                dialog.dismiss();
                                renderHome();
                                toast("已取消本月限额");
                            })
                            .setNeutralButton("取消本月及默认", (d, w) -> {
                                store.clearMonthlyBudget(month, true);
                                reconcilePetForToday();
                                dialog.dismiss();
                                renderHome();
                                toast("已取消全部默认额度");
                            })
                            .setNegativeButton("保留", null)
                            .show();
                } else {
                    store.clearMonthlyBudget(month, false);
                    reconcilePetForToday();
                    dialog.dismiss();
                    renderHome();
                    toast("已取消本月限额");
                }
            });
            body.addView(clearBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 46));
        }

        sheet.setSaveFromParentEnabled(false);
        sheet.setFocusableInTouchMode(true);
        dialog.setContentView(sheet);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.32f);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            win.setGravity(Gravity.BOTTOM);
            dialog.setOnDismissListener(d -> budgetDialog = null);
            dialog.show();
            int maxHeight = Math.min(dp(720f),
                    getResources().getDisplayMetrics().heightPixels - dp(40f));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
        } else {
            dialog.show();
        }
        necInput.requestFocus();
    }

    private long parseOptionalCents(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0L;
        }
        String trimmed = raw.trim();
        if ("0".equals(trimmed) || "0.0".equals(trimmed) || "0.00".equals(trimmed)) {
            return 0L;
        }
        try {
            return LedgerEntry.parseCents(trimmed);
        } catch (IllegalArgumentException e) {
            return -1L;
        }
    }

    private PetLogic.RewardResult reconcilePetForToday() {
        LocalDate today = LocalDate.now();
        YearMonth todayYm = YearMonth.from(today);
        PetLogic.PetState curPet = store.ensurePetMonth(todayYm).state;
        BudgetLogic.SplitLimit split = store.getMonthlySplitBudget(todayYm);
        long dailyNecLimit = BudgetLogic.dailyNecessaryLimitCents(split, todayYm);
        long todayNecSpent = store.dayNecessaryCents(today);
        int todayCount = store.dayEntryCount(today);
        PetLogic.RewardResult result = PetLogic.reconcileDailyNecessaryReward(
                curPet, dailyNecLimit, todayNecSpent, todayCount, today);
        if (result.fishEarned != 0
                || !result.updatedState.activeMonth.equals(curPet.activeMonth)
                || !result.updatedState.dailyEntriesDate.equals(curPet.dailyEntriesDate)
                || result.updatedState.dailyEntriesCount != curPet.dailyEntriesCount) {
            store.savePetState(result.updatedState);
        }
        return result;
    }

    private static final class PetMoodContext {
        final BudgetLogic.BudgetStatus budget;
        final long dailyNecLimitCents;
        final long todayNecSpentCents;
        final int todayCount;

        PetMoodContext(
                BudgetLogic.BudgetStatus budget,
                long dailyNecLimitCents,
                long todayNecSpentCents,
                int todayCount) {
            this.budget = budget;
            this.dailyNecLimitCents = dailyNecLimitCents;
            this.todayNecSpentCents = todayNecSpentCents;
            this.todayCount = todayCount;
        }
    }

    private PetMoodContext loadCurrentPetContext(List<LedgerEntry> currentScreenEntries) {
        LocalDate today = LocalDate.now();
        YearMonth curYm = YearMonth.from(today);
        List<LedgerEntry> curMonthEntries = (currentScreenEntries != null && !showAllTime && month.equals(curYm))
                ? currentScreenEntries
                : store.month(curYm);
        long spent = 0L;
        long necSpent = 0L;
        long unnecSpent = 0L;
        long todayNecSpent = 0L;
        int todayCount = 0;
        for (LedgerEntry e : curMonthEntries) {
            spent += e.cents;
            if (e.isNecessary()) {
                necSpent += e.cents;
            } else {
                unnecSpent += e.cents;
            }
            if (e.date.equals(today)) {
                todayCount++;
                if (e.isNecessary()) {
                    todayNecSpent += e.cents;
                }
            }
        }
        BudgetLogic.SplitLimit splitLimit = store.getMonthlySplitBudget(curYm);
        BudgetLogic.SplitBudgetStatus splitStatus = BudgetLogic.evaluateSplit(
                splitLimit, spent, necSpent, unnecSpent, curYm, today);
        return new PetMoodContext(
                splitStatus.totalStatus,
                splitStatus.dailyNecLimitCents,
                todayNecSpent,
                todayCount);
    }

    private View petCompanionCard(List<LedgerEntry> currentScreenEntries) {
        LocalDate today = LocalDate.now();
        PetLogic.PetState pet = store.ensurePetMonth(YearMonth.from(today)).state;
        PetLogic.Species species = PetLogic.Species.fromId(pet.species);
        PetMoodContext ctx = loadCurrentPetContext(currentScreenEntries);
        PetLogic.Stage stage = PetLogic.stageForExp(pet.exp);
        PetLogic.Mood mood = PetLogic.evaluateMood(ctx.budget, ctx.todayCount, false);
        FestivalLogic.ActiveCostume active = FestivalLogic.resolveActiveCostume(pet.costumeOverride, today);
        String remStr = money(Math.max(0L, ctx.budget.remainingCents));
        String overStr = money(Math.max(0L, -ctx.budget.remainingCents));
        String stageTitle = stage.titleFor(species);
        String dialogue = (active.costume != null
                && mood != PetLogic.Mood.DIZZY
                && mood != PetLogic.Mood.NERVOUS)
                ? active.costume.greeting
                : PetLogic.pickDialogue(
                        pet, mood, ctx.budget, ctx.todayCount, remStr, overStr,
                        ctx.todayCount + pet.fedCount + pet.petCount);

        LinearLayout card = row();
        card.setPadding(dp(12f), dp(12f), dp(14f), dp(12f));
        card.setBackground(ripple(shape(cardBgColor(), 18, LINE)));

        PixelCatView catView = new PixelCatView(this);
        catView.setCompactMode(true);
        catView.setPetAppearance(species, stage.level, mood, active.costume);
        catView.setPadding(dp(6f), dp(6f), dp(6f), dp(6f));
        catView.setBackground(shape(BG, 14, LINE));
        card.addView(catView, sized(56, 56));

        LinearLayout mid = column();
        mid.setPadding(dp(12f), 0, dp(8f), 0);

        LinearLayout titleRow = row();
        TextView nameStageTv = text(pet.name + " · Lv." + stage.level + " " + stageTitle, 14f, INK, true);
        nameStageTv.setSingleLine(true);
        nameStageTv.setEllipsize(TextUtils.TruncateAt.END);
        if (active.costume != null) {
            titleRow.addView(nameStageTv, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView festTag = text(
                    (active.isOverride ? "试穿 " : "") + active.costume.occasionName,
                    10f, NECESSARY_TINT, true);
            festTag.setPadding(dp(6f), dp(2f), dp(6f), dp(2f));
            festTag.setBackground(shape(NECESSARY_SOFT, 8, 0));
            LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ftLp.leftMargin = dp(6f);
            titleRow.addView(festTag, ftLp);
        } else {
            titleRow.addView(nameStageTv);
        }
        mid.addView(titleRow);

        TextView lineTv = text(dialogue, 11f, MUTED, false);
        lineTv.setMaxLines(2);
        lineTv.setEllipsize(TextUtils.TruncateAt.END);
        lineTv.setPadding(0, dp(4f), 0, 0);
        mid.addView(lineTv);
        card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout rightCol = column();
        rightCol.setGravity(Gravity.END);
        TextView fishBadge = text("小鱼干 " + pet.fish, 11f, ACCENT, true);
        fishBadge.setPadding(dp(8f), dp(4f), dp(8f), dp(4f));
        fishBadge.setBackground(shape(UNNECESSARY_SOFT, 10, 0));
        rightCol.addView(fishBadge);

        TextView actionHint = text("去互动 ›", 11f, MUTED, false);
        actionHint.setPadding(0, dp(5f), 0, 0);
        rightCol.addView(actionHint);
        card.addView(rightCol);

        card.setContentDescription(pet.name + "，" + stageTitle + "，" + dialogue + "，点击打开互动乐园");
        card.setOnClickListener(v -> openPetDialog());
        return card;
    }

    private void openPetDialog() {
        if (petDialog != null && petDialog.isShowing()) {
            return;
        }
        LocalDate today = LocalDate.now();
        PetMoodContext ctx = loadCurrentPetContext(null);
        final PetLogic.PetState[] stateRef = new PetLogic.PetState[]{
                store.ensurePetMonth(YearMonth.from(today)).state};
        final boolean[] recentInteract = new boolean[]{false};
        final int[] dialogueSeed = new int[]{ctx.todayCount + stateRef[0].fedCount + stateRef[0].petCount};

        Dialog dialog = new Dialog(this);
        petDialog = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = column();
        sheet.setBackground(shape(BG, 28, 0));
        applyInsets(sheet, 0);

        // 顶栏：可改名名称 + 等级徽章 + 关闭
        LinearLayout topBar = row();
        topBar.setPadding(dp(22f), dp(18f), dp(12f), dp(6f));

        TextView nameTv = text("", 20f, INK, true);
        nameTv.setPadding(0, dp(4f), dp(8f), dp(4f));
        topBar.addView(nameTv);

        TextView stageBadge = text("", 11f, NECESSARY_TINT, true);
        stageBadge.setPadding(dp(8f), dp(4f), dp(8f), dp(4f));
        stageBadge.setBackground(shape(NECESSARY_SOFT, 10, 0));
        topBar.addView(stageBadge);

        topBar.addView(new View(this), new LinearLayout.LayoutParams(
                0, 1, 1f));
        topBar.addView(iconButton("close", "关闭宠物乐园", dialog::dismiss));
        sheet.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout body = column();
        body.setPadding(dp(22f), dp(8f), dp(22f), dp(22f));
        scroll.addView(body);

        // 中央像素大舞台
        LinearLayout stageBox = column();
        stageBox.setGravity(Gravity.CENTER);
        stageBox.setPadding(dp(16f), dp(14f), dp(16f), dp(14f));
        stageBox.setBackground(shape(Color.WHITE, 20, LINE));

        LinearLayout moodRow = row();
        TextView costumeTag = text("", 11f, MUTED, true);
        costumeTag.setSingleLine(true);
        costumeTag.setEllipsize(TextUtils.TruncateAt.END);
        costumeTag.setPadding(dp(9f), dp(4f), dp(9f), dp(4f));
        LinearLayout.LayoutParams ctLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ctLp.rightMargin = dp(8f);
        moodRow.addView(costumeTag, ctLp);

        TextView moodTag = text("", 11f, MUTED, true);
        moodTag.setPadding(dp(10f), dp(4f), dp(10f), dp(4f));
        moodTag.setBackground(shape(BG, 10, 0));
        moodRow.addView(moodTag);
        stageBox.addView(moodRow);

        PixelCatView catView = new PixelCatView(this);
        catView.setCompactMode(false);
        catView.setContentDescription("像素小猫，点击可摸摸头");
        stageBox.addView(catView, sized(180, 180));
        space(stageBox, 10);

        TextView dialogueTv = text("", 13f, INK, false);
        dialogueTv.setGravity(Gravity.CENTER);
        dialogueTv.setPadding(dp(12f), dp(10f), dp(12f), dp(10f));
        dialogueTv.setBackground(shape(BG, 14, LINE));
        stageBox.addView(dialogueTv, sized(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(stageBox);
        space(body, 14);

        // 经验进度、今日必要额度状态与小鱼干卡片
        LinearLayout expCard = column();
        expCard.setPadding(dp(14f), dp(14f), dp(14f), dp(14f));
        expCard.setBackground(shape(Color.WHITE, 16, LINE));

        LinearLayout expHead = row();
        expHead.addView(text("本月成长经验（月初重置）", 13f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView expValTv = text("", 12f, MUTED, true);
        expHead.addView(expValTv);
        expCard.addView(expHead);
        space(expCard, 8);

        LinearLayout expTrack = row();
        expTrack.setWeightSum(100f);
        expTrack.setBackground(shape(0xFFF0EDE8, 5, 0));
        View expFill = new View(this);
        expFill.setBackground(shape(NECESSARY_TINT, 5, 0));
        View expSpacer = new View(this);
        expTrack.addView(expFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f));
        expTrack.addView(expSpacer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100f));
        expCard.addView(expTrack, sized(ViewGroup.LayoutParams.MATCH_PARENT, 8));
        space(expCard, 10);

        LinearLayout fishRow = row();
        TextView fishCountTv = text("", 13f, ACCENT, true);
        fishRow.addView(fishCountTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView statsTv = text("", 11f, MUTED, false);
        fishRow.addView(statsTv);
        expCard.addView(fishRow);
        space(expCard, 8);

        TextView dailyRuleTv = text("", 11f, MUTED, true);
        dailyRuleTv.setPadding(dp(10f), dp(8f), dp(10f), dp(8f));
        expCard.addView(dailyRuleTv);

        body.addView(expCard);
        space(body, 14);

        // 互动按钮行
        LinearLayout actionRow = row();
        TextView feedBtn = button("喂小鱼干 (+20 EXP)", true);
        feedBtn.setTextSize(14f);
        actionRow.addView(feedBtn, new LinearLayout.LayoutParams(0, dp(50f), 1f));

        TextView petBtn = text("摸摸头", 14f, NECESSARY_TINT, true);
        petBtn.setGravity(Gravity.CENTER);
        petBtn.setBackground(ripple(shape(NECESSARY_SOFT, 17, NECESSARY_TINT)));
        petBtn.setFocusable(true);
        petBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LinearLayout.LayoutParams petLp = new LinearLayout.LayoutParams(0, dp(50f), 1f);
        petLp.leftMargin = dp(10f);
        actionRow.addView(petBtn, petLp);
        body.addView(actionRow);
        space(body, 10);

        // 节气与节日限定衣橱入口按钮
        TextView wardrobeBtn = text("节气与节日衣橱（49 套限定装扮） ›", 13f, INK, true);
        wardrobeBtn.setGravity(Gravity.CENTER);
        wardrobeBtn.setBackground(ripple(shape(Color.WHITE, 16, LINE)));
        wardrobeBtn.setFocusable(true);
        wardrobeBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        body.addView(wardrobeBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 46));
        space(body, 16);

        // 10 形态解锁图鉴（带静态 34dp 像素小缩略图）
        LinearLayout galleryCard = column();
        galleryCard.setPadding(dp(14f), dp(14f), dp(14f), dp(14f));
        galleryCard.setBackground(shape(Color.WHITE, 16, LINE));
        galleryCard.addView(text("成长图鉴 · 10 种像素造型", 14f, INK, true));
        space(galleryCard, 10);

        PetLogic.Stage[] stages = PetLogic.Stage.values();
        PixelCatView[] stageThumbs = new PixelCatView[stages.length];
        TextView[] stageTitleViews = new TextView[stages.length];
        TextView[] stageStateViews = new TextView[stages.length];
        PetLogic.Species initialSpecies = PetLogic.Species.fromId(stateRef[0].species);
        for (int i = 0; i < stages.length; i++) {
            PetLogic.Stage s = stages[i];
            LinearLayout item = row();
            item.setPadding(0, dp(6f), 0, dp(6f));

            PixelCatView thumb = new PixelCatView(this);
            thumb.setCompactMode(true);
            thumb.setStaticPreview(true);
            thumb.setPetAppearance(initialSpecies, s.level, PetLogic.Mood.HAPPY, null);
            thumb.setPadding(dp(3f), dp(3f), dp(3f), dp(3f));
            thumb.setBackground(shape(BG, 9, LINE));
            LinearLayout.LayoutParams thumbLp = sized(34, 34);
            thumbLp.rightMargin = dp(10f);
            item.addView(thumb, thumbLp);

            LinearLayout left = column();
            TextView stTitleTv = text("Lv." + s.level + " " + s.titleFor(initialSpecies), 13f, INK, true);
            left.addView(stTitleTv);
            left.addView(text(s.desc, 11f, MUTED, false));
            item.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView stBadge = text("", 11f, MUTED, true);
            stBadge.setPadding(dp(8f), dp(3f), dp(8f), dp(3f));
            item.addView(stBadge);
            stageThumbs[i] = thumb;
            stageTitleViews[i] = stTitleTv;
            stageStateViews[i] = stBadge;
            galleryCard.addView(item);
        }
        space(galleryCard, 6);
        galleryCard.addView(text(
                "获取规则：设置本月必要额度后，当天有记账且必要花销严格低于「每日必要额度」，每天最多获 1 条小鱼干；若后续新增或修改账单超出日额度则收回今日奖励。每月 1 日宠物等级与待喂鱼干重置为 Lv.1；若逢节气/节日则自动换上当日限定装扮。",
                11f, MUTED, false));
        body.addView(galleryCard);

        final String todayStr = today.toString();
        final Runnable refreshUi = () -> {
            PetLogic.PetState cur = stateRef[0];
            PetLogic.Species curSpecies = PetLogic.Species.fromId(cur.species);
            PetLogic.Stage stage = PetLogic.stageForExp(cur.exp);
            PetLogic.Mood mood = PetLogic.evaluateMood(ctx.budget, ctx.todayCount, recentInteract[0]);
            FestivalLogic.ActiveCostume active = FestivalLogic.resolveActiveCostume(cur.costumeOverride, today);
            String remStr = money(Math.max(0L, ctx.budget.remainingCents));
            String overStr = money(Math.max(0L, -ctx.budget.remainingCents));

            nameTv.setText(cur.name + " ✎");
            stageBadge.setText("Lv." + stage.level + " " + stage.titleFor(curSpecies));
            moodTag.setText("状态：" + mood.label);
            catView.setPetAppearance(curSpecies, stage.level, mood, active.costume);

            if (active.costume != null) {
                costumeTag.setText((active.isOverride ? "试穿 · " : "今日限定 · ")
                        + active.costume.occasionName + " · " + active.costume.costumeTitle);
                costumeTag.setTextColor(NECESSARY_TINT);
                costumeTag.setBackground(shape(NECESSARY_SOFT, 10, 0));
            } else {
                FestivalLogic.NextOccasion nextOcc = FestivalLogic.findNextOccasion(today);
                costumeTag.setText(nextOcc != null
                        ? "自动跟随 · 距「" + nextOcc.costume.occasionName + "」" + nextOcc.daysUntil + " 天"
                        : "自动跟随当日节气/节日");
                costumeTag.setTextColor(MUTED);
                costumeTag.setBackground(shape(BG, 10, 0));
            }

            boolean showGreeting = active.costume != null
                    && !recentInteract[0]
                    && mood != PetLogic.Mood.DIZZY
                    && mood != PetLogic.Mood.NERVOUS;
            dialogueTv.setText(showGreeting
                    ? active.costume.greeting
                    : PetLogic.pickDialogue(
                            cur, mood, ctx.budget, ctx.todayCount, remStr, overStr, dialogueSeed[0]));

            if (PetLogic.isMaxStage(stage)) {
                expValTv.setText(cur.exp + " EXP · 本月已满级");
            } else {
                int nextMin = PetLogic.nextStageMinExp(cur.exp);
                expValTv.setText(cur.exp + " / " + nextMin + " EXP");
            }
            float pct = Math.max(0f, Math.min(100f, PetLogic.stageProgressRatio(cur.exp) * 100f));
            expFill.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, pct));
            expSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 100f - pct));

            fishCountTv.setText("可用小鱼干：" + cur.fish + " 条");
            statsTv.setText("投喂 " + cur.fedCount + " 次 · 摸头 " + cur.petCount + " 次");
            feedBtn.setBackground(ripple(shape(cur.fish > 0 ? ACCENT : 0xFFD9D3CC, 17, 0)));

            boolean rewardedToday = todayStr.equals(cur.dailyEntriesDate) && cur.dailyEntriesCount > 0;
            if (ctx.dailyNecLimitCents <= 0L) {
                dailyRuleTv.setText("请先在首页设置「本月必要额度」，方可开启每日必要达标赚小鱼干。");
                dailyRuleTv.setTextColor(MUTED);
                dailyRuleTv.setBackground(shape(BG, 10, LINE));
            } else if (rewardedToday) {
                dailyRuleTv.setText("今日必要花销 ¥" + money(ctx.todayNecSpentCents)
                        + " < 日额度 ¥" + money(ctx.dailyNecLimitCents) + " · 今日 +1 小鱼干已入账");
                dailyRuleTv.setTextColor(NECESSARY_TINT);
                dailyRuleTv.setBackground(shape(NECESSARY_SOFT, 10, 0));
            } else if (ctx.todayCount == 0) {
                dailyRuleTv.setText("今日每日必要额度 ¥" + money(ctx.dailyNecLimitCents)
                        + " · 今日记满 1 笔且必要花销低于此额度即可拿 +1 鱼干");
                dailyRuleTv.setTextColor(MUTED);
                dailyRuleTv.setBackground(shape(BG, 10, LINE));
            } else {
                dailyRuleTv.setText("今日必要已花 ¥" + money(ctx.todayNecSpentCents)
                        + " ≥ 日额度 ¥" + money(ctx.dailyNecLimitCents) + " · 今日未能获得小鱼干");
                dailyRuleTv.setTextColor(ACCENT);
                dailyRuleTv.setBackground(shape(UNNECESSARY_SOFT, 10, 0));
            }

            for (int i = 0; i < stages.length; i++) {
                boolean unlocked = cur.exp >= stages[i].minExp;
                stageThumbs[i].setPetAppearance(curSpecies, stages[i].level, PetLogic.Mood.HAPPY, null);
                stageTitleViews[i].setText("Lv." + stages[i].level + " " + stages[i].titleFor(curSpecies));
                stageStateViews[i].setText(unlocked ? "已解锁" : stages[i].minExp + " EXP");
                stageStateViews[i].setTextColor(unlocked ? NECESSARY_TINT : MUTED);
                stageStateViews[i].setBackground(shape(unlocked ? NECESSARY_SOFT : BG, 8, 0));
            }
        };

        Runnable doPet = () -> {
            stateRef[0] = PetLogic.pet(stateRef[0]);
            store.savePetState(stateRef[0]);
            recentInteract[0] = true;
            dialogueSeed[0]++;
            catView.playPetAnimation();
            refreshUi.run();
        };

        catView.setOnClickListener(v -> doPet.run());
        petBtn.setOnClickListener(v -> doPet.run());
        wardrobeBtn.setOnClickListener(v -> openWardrobeDialog(stateRef, refreshUi));
        feedBtn.setOnClickListener(v -> {
            try {
                PetLogic.RewardResult res = PetLogic.feed(stateRef[0]);
                stateRef[0] = res.updatedState;
                store.savePetState(stateRef[0]);
                recentInteract[0] = true;
                dialogueSeed[0]++;
                catView.playFeedAnimation();
                refreshUi.run();
                if (res.leveledUp) {
                    PetLogic.Species curSp = PetLogic.Species.fromId(stateRef[0].species);
                    toast("恭喜！「" + stateRef[0].name + "」进化为「" + res.newStage.titleFor(curSp) + "」啦！");
                }
            } catch (IllegalArgumentException e) {
                toast(e.getMessage());
            }
        });
        nameTv.setOnClickListener(v -> openRenamePetDialog(stateRef, refreshUi));

        refreshUi.run();

        sheet.setSaveFromParentEnabled(false);
        sheet.setFocusableInTouchMode(true);
        dialog.setContentView(sheet);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.32f);
            win.setGravity(Gravity.BOTTOM);
            dialog.setOnDismissListener(d -> {
                petDialog = null;
                renderHome();
            });
            dialog.show();
            int maxHeight = Math.min(dp(740f),
                    getResources().getDisplayMetrics().heightPixels - dp(40f));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
        } else {
            dialog.show();
        }
    }

    private void openWardrobeDialog(PetLogic.PetState[] stateRef, Runnable refreshPetUi) {
        if (wardrobeDialog != null && wardrobeDialog.isShowing()) {
            return;
        }
        final LocalDate today = LocalDate.now();
        FestivalLogic.ActiveCostume initialActive = FestivalLogic.resolveActiveCostume(stateRef[0].costumeOverride, today);
        final FestivalLogic.Category[] currentCat = new FestivalLogic.Category[]{
                (initialActive.costume != null) ? initialActive.costume.category : FestivalLogic.Category.SOLAR_TERM
        };

        Dialog dialog = new Dialog(this);
        wardrobeDialog = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = column();
        sheet.setBackground(shape(BG, 28, 0));
        applyInsets(sheet, 0);

        LinearLayout topBar = row();
        topBar.setPadding(dp(22f), dp(18f), dp(12f), dp(8f));
        LinearLayout titleCol = column();
        titleCol.addView(text("节气与节日限定衣橱", 20f, INK, true));
        titleCol.addView(text("共 49 套限定装扮 · 节日/节气当天自动穿戴，也可随时试穿", 11f, MUTED, false));
        topBar.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(iconButton("close", "关闭限定衣橱", dialog::dismiss));
        sheet.addView(topBar);

        // 当前装扮模式状态条 + 一键恢复自动跟随
        LinearLayout statusCard = row();
        statusCard.setPadding(dp(14f), dp(10f), dp(12f), dp(10f));
        statusCard.setBackground(shape(Color.WHITE, 14, LINE));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.leftMargin = dp(22f);
        scLp.rightMargin = dp(22f);
        sheet.addView(statusCard, scLp);

        TextView statusTv = text("", 12f, INK, true);
        statusCard.addView(statusTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView autoBtn = text("恢复自动跟随", 11f, NECESSARY_TINT, true);
        autoBtn.setPadding(dp(10f), dp(6f), dp(10f), dp(6f));
        autoBtn.setBackground(ripple(shape(NECESSARY_SOFT, 10, NECESSARY_TINT)));
        autoBtn.setFocusable(true);
        statusCard.addView(autoBtn);
        space(sheet, 10);

        // 节日限定 / 二十四节气 页签切换
        LinearLayout tabRow = row();
        tabRow.setPadding(dp(4f), dp(4f), dp(4f), dp(4f));
        tabRow.setBackground(shape(0xFFF0EDE8, 14, 0));
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.leftMargin = dp(22f);
        trLp.rightMargin = dp(22f);
        sheet.addView(tabRow, trLp);

        TextView festTabBtn = text("节日限定 (25)", 13f, INK, true);
        festTabBtn.setGravity(Gravity.CENTER);
        festTabBtn.setPadding(0, dp(9f), 0, dp(9f));
        tabRow.addView(festTabBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView termTabBtn = text("二十四节气 (24)", 13f, INK, true);
        termTabBtn.setGravity(Gravity.CENTER);
        termTabBtn.setPadding(0, dp(9f), 0, dp(9f));
        tabRow.addView(termTabBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        space(sheet, 10);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout listContainer = column();
        listContainer.setPadding(dp(22f), dp(2f), dp(22f), dp(22f));
        scroll.addView(listContainer);

        final FestivalLogic.Costume autoToday = FestivalLogic.resolveForDate(today);
        final Runnable[] refreshWardrobeRef = new Runnable[1];
        refreshWardrobeRef[0] = () -> {
            PetLogic.PetState cur = stateRef[0];
            PetLogic.Species curSpecies = PetLogic.Species.fromId(cur.species);
            FestivalLogic.ActiveCostume active = FestivalLogic.resolveActiveCostume(cur.costumeOverride, today);
            if (active.isOverride && active.costume != null) {
                statusTv.setText("正在试穿：「" + active.costume.occasionName + " · "
                        + active.costume.costumeTitle + "」");
                statusTv.setTextColor(ACCENT);
                autoBtn.setVisibility(View.VISIBLE);
            } else if (autoToday != null) {
                statusTv.setText("自动跟随中 · 今日限定「" + autoToday.occasionName + "」已穿戴");
                statusTv.setTextColor(NECESSARY_TINT);
                autoBtn.setVisibility(View.GONE);
            } else {
                FestivalLogic.NextOccasion nextOcc = FestivalLogic.findNextOccasion(today);
                statusTv.setText(nextOcc != null
                        ? "自动跟随中 · 距下一个「" + nextOcc.costume.occasionName + "」还有 " + nextOcc.daysUntil + " 天"
                        : "自动跟随当日节气/节日");
                statusTv.setTextColor(INK);
                autoBtn.setVisibility(View.GONE);
            }

            boolean isFest = (currentCat[0] == FestivalLogic.Category.FESTIVAL);
            festTabBtn.setBackground(ripple(shape(isFest ? Color.WHITE : Color.TRANSPARENT, 11, 0)));
            festTabBtn.setTextColor(isFest ? INK : MUTED);
            termTabBtn.setBackground(ripple(shape(!isFest ? Color.WHITE : Color.TRANSPARENT, 11, 0)));
            termTabBtn.setTextColor(!isFest ? INK : MUTED);

            listContainer.removeAllViews();
            List<FestivalLogic.Costume> items = FestivalLogic.costumesByCategory(currentCat[0]);
            for (int i = 0; i < items.size(); i++) {
                final FestivalLogic.Costume c = items.get(i);
                boolean isOverridingThis = c.id.equals(cur.costumeOverride);
                boolean isAutoTodayThis = !active.isOverride && c == autoToday;
                LocalDate nextD = FestivalLogic.findNextDateFor(c, today);
                boolean isTodayMatch = nextD != null && nextD.equals(today);

                LinearLayout rowCard = row();
                rowCard.setPadding(dp(12f), dp(10f), dp(12f), dp(10f));
                rowCard.setBackground(ripple(shape(
                        (isOverridingThis || isAutoTodayThis) ? NECESSARY_SOFT : Color.WHITE,
                        15,
                        (isOverridingThis || isAutoTodayThis) ? NECESSARY_TINT : LINE)));

                PixelCatView preview = new PixelCatView(this);
                preview.setCompactMode(true);
                preview.setStaticPreview(true);
                preview.setPetAppearance(curSpecies, 1, PetLogic.Mood.HAPPY, c);
                preview.setPadding(dp(3f), dp(3f), dp(3f), dp(3f));
                preview.setBackground(shape(BG, 10, LINE));
                LinearLayout.LayoutParams pLp = sized(42, 42);
                pLp.rightMargin = dp(10f);
                rowCard.addView(preview, pLp);

                LinearLayout infoCol = column();
                infoCol.addView(text("【" + c.occasionName + "】" + c.costumeTitle, 13f, INK, true));
                String subRule = c.dateRule;
                if (nextD != null) {
                    subRule += isTodayMatch
                            ? " · 今日生效中"
                            : " · " + nextD.getMonthValue() + "月" + nextD.getDayOfMonth() + "日";
                }
                infoCol.addView(text(subRule, 11f, isTodayMatch ? ACCENT : MUTED, isTodayMatch));
                rowCard.addView(infoCol, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                String actionStr = isOverridingThis ? "试穿中" : (isAutoTodayThis ? "今日" : "试穿");
                TextView badge = text(actionStr, 11f,
                        (isOverridingThis || isAutoTodayThis) ? NECESSARY_TINT : MUTED, true);
                badge.setPadding(dp(9f), dp(5f), dp(9f), dp(5f));
                badge.setBackground(shape(
                        (isOverridingThis || isAutoTodayThis) ? Color.WHITE : BG, 9, 0));
                rowCard.addView(badge);

                rowCard.setOnClickListener(v -> {
                    stateRef[0] = store.setPetCostumeOverride(c.id);
                    if (refreshPetUi != null) {
                        refreshPetUi.run();
                    }
                    refreshWardrobeRef[0].run();
                    toast("已为宠物换上「" + c.occasionName + " · " + c.costumeTitle + "」");
                });

                LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    rcLp.topMargin = dp(8f);
                }
                listContainer.addView(rowCard, rcLp);
            }
        };

        autoBtn.setOnClickListener(v -> {
            stateRef[0] = store.setPetCostumeOverride("");
            if (refreshPetUi != null) {
                refreshPetUi.run();
            }
            refreshWardrobeRef[0].run();
            toast("已恢复自动跟随当日节气与节日");
        });
        festTabBtn.setOnClickListener(v -> {
            if (currentCat[0] != FestivalLogic.Category.FESTIVAL) {
                currentCat[0] = FestivalLogic.Category.FESTIVAL;
                scroll.scrollTo(0, 0);
                refreshWardrobeRef[0].run();
            }
        });
        termTabBtn.setOnClickListener(v -> {
            if (currentCat[0] != FestivalLogic.Category.SOLAR_TERM) {
                currentCat[0] = FestivalLogic.Category.SOLAR_TERM;
                scroll.scrollTo(0, 0);
                refreshWardrobeRef[0].run();
            }
        });

        refreshWardrobeRef[0].run();

        sheet.setSaveFromParentEnabled(false);
        sheet.setFocusableInTouchMode(true);
        dialog.setContentView(sheet);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.32f);
            win.setGravity(Gravity.BOTTOM);
            dialog.setOnDismissListener(d -> wardrobeDialog = null);
            dialog.show();
            int maxHeight = Math.min(dp(740f),
                    getResources().getDisplayMetrics().heightPixels - dp(40f));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
        } else {
            dialog.show();
        }
    }

    private void openRenamePetDialog(PetLogic.PetState[] stateRef, Runnable refreshUi) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        input.setText(stateRef[0].name);
        input.setSelectAllOnFocus(true);
        input.setPadding(dp(18f), dp(14f), dp(18f), dp(14f));
        new AlertDialog.Builder(this)
                .setTitle("给宠物起个名字")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> {
                    stateRef[0] = store.renamePet(input.getText().toString());
                    refreshUi.run();
                })
                .show();
    }

    private View entryRow(LedgerEntry entry) {
        LinearLayout rowLayout = row();
        rowLayout.setPadding(dp(14f), dp(15f), dp(14f), dp(15f));
        rowLayout.setBackground(ripple(shape(cardBgColor(), 17, LINE)));

        IconView icon = new IconView(this, iconFor(entry.category), TINT[entry.category]);
        icon.setBackground(shape(SOFT[entry.category], 14, 0));
        icon.setPadding(dp(10f), dp(10f), dp(10f), dp(10f));
        rowLayout.addView(icon, sized(44, 44));

        LinearLayout mid = column();
        mid.setPadding(dp(12f), 0, dp(8f), 0);

        LinearLayout titleRow = row();
        titleRow.addView(text(LedgerEntry.CATEGORIES[entry.category], 15f, INK, true));

        boolean necessary = entry.isNecessary();
        TextView necBadge = text(
                entry.necessityLabel(),
                10f,
                necessary ? NECESSARY_TINT : UNNECESSARY_TINT,
                true);
        necBadge.setPadding(dp(6f), dp(2f), dp(6f), dp(2f));
        necBadge.setBackground(shape(necessary ? NECESSARY_SOFT : UNNECESSARY_SOFT, 8, 0));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(7f);
        titleRow.addView(necBadge, badgeLp);
        mid.addView(titleRow);

        String sub = entry.note.isEmpty() ? "日常支出" : entry.note;
        TextView subTv = text(sub, 12f, MUTED, false);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        subTv.setPadding(0, dp(3f), 0, 0);
        mid.addView(subTv);

        rowLayout.addView(mid, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView amtTv = text("− " + money(entry.cents), 17f, INK, true);
        amtTv.setSingleLine(true);
        rowLayout.addView(amtTv);

        rowLayout.setContentDescription(
                LedgerEntry.CATEGORIES[entry.category]
                        + "，"
                        + entry.necessityLabel()
                        + "，"
                        + entry.note
                        + "，支出 "
                        + money(entry.cents)
                        + " 元，点击编辑");
        rowLayout.setOnClickListener(v -> openEditor(entry, null));
        return rowLayout;
    }

    private void openEditor(LedgerEntry existing, Bundle draft) {
        if (editor != null && editor.isShowing()) {
            return;
        }
        editingId = (draft != null)
                ? draft.getLong("id")
                : (existing == null ? 0L : existing.id);
        if (draft != null) {
            editingOriginalCents = draft.getLong("orig_cents", 0L);
            String od = draft.getString("orig_date", null);
            editingOriginalDate = (od != null && !od.isEmpty()) ? LocalDate.parse(od) : null;
            editingOriginalNecessity = draft.getInt("orig_nec", LedgerEntry.NECESSITY_UNSET);
        } else if (existing != null) {
            editingOriginalCents = existing.cents;
            editingOriginalDate = existing.date;
            editingOriginalNecessity = existing.necessity;
        } else {
            editingOriginalCents = 0L;
            editingOriginalDate = null;
            editingOriginalNecessity = LedgerEntry.NECESSITY_UNSET;
        }

        if (draft != null) {
            int cat = draft.getInt("category", Math.max(0, filter));
            int nec = draft.getInt("necessity",
                    cat == LedgerEntry.CATEGORY_FOOD
                            ? LedgerEntry.NECESSITY_NECESSARY
                            : LedgerEntry.NECESSITY_UNSET);
            boolean manual = draft.getBoolean("necessity_manual", false);
            editorState = new NecessityLogic.EditorState(cat, nec, manual, editingId != 0L);
        } else if (existing != null) {
            editorState = NecessityLogic.initForEdit(existing);
        } else {
            editorState = NecessityLogic.initForNew(Math.max(0, filter));
        }

        if (draft != null) {
            editorDate = LocalDate.parse(draft.getString("date"));
        } else if (existing == null) {
            LocalDate now = LocalDate.now();
            int day = Math.min(now.getDayOfMonth(), month.lengthOfMonth());
            editorDate = month.atDay(day);
        } else {
            editorDate = existing.date;
        }

        Dialog dialog = new Dialog(this);
        editor = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = column();
        sheet.setBackground(shape(BG, 28, 0));
        applyInsets(sheet, 0);

        LinearLayout topBar = row();
        topBar.setPadding(dp(22f), dp(18f), dp(12f), dp(6f));
        TextView sheetTitle = text(editingId == 0L ? "记一笔支出" : "编辑账单", 22f, INK, true);
        topBar.addView(sheetTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(iconButton("close", "关闭记账", dialog::dismiss));
        sheet.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout body = column();
        body.setPadding(dp(22f), dp(10f), dp(22f), dp(18f));
        scroll.addView(body);

        body.addView(text("支出金额", 12f, MUTED, false));
        LinearLayout amtRow = row();
        TextView yuan = text("¥", 30f, ACCENT, true);
        yuan.setGravity(Gravity.CENTER_VERTICAL);
        amtRow.addView(yuan, sized(37, 72));

        amountInput = new EditText(this);
        amountInput.setId(1001);
        amountInput.setTextSize(38f);
        amountInput.setTextColor(INK);
        amountInput.setHintTextColor(0xFFC5BFB7);
        amountInput.setHint("0.00");
        amountInput.setContentDescription("支出金额，单位元");
        amountInput.setSingleLine(true);
        amountInput.setPadding(0, 0, 0, 0);
        amountInput.setBackgroundColor(0);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        if (draft != null) {
            amountInput.setText(draft.getString("amount"));
        } else if (existing != null) {
            amountInput.setText(LedgerEntry.amount(existing.cents));
        } else {
            amountInput.setText("");
        }
        amountInput.setSelectAllOnFocus(true);
        amtRow.addView(amountInput, new LinearLayout.LayoutParams(0, dp(72f), 1f));
        body.addView(amtRow);

        View amtLine = new View(this);
        amtLine.setBackgroundColor(LINE);
        body.addView(amtLine, sized(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        budgetPreviewText = text("", 12f, MUTED, true);
        budgetPreviewText.setPadding(0, dp(8f), 0, 0);
        body.addView(budgetPreviewText);
        amountInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateBudgetPreview();
            }
        });
        updateBudgetPreview();
        space(body, 18);

        // 选择大分类
        body.addView(text("选择分类", 14f, INK, true));
        space(body, 12);

        LinearLayout catRow = row();
        categoryButtons = new LinearLayout[LedgerEntry.CATEGORIES.length];
        for (int i = 0; i < LedgerEntry.CATEGORIES.length; i++) {
            final int idx = i;
            LinearLayout catBtn = column();
            catBtn.setGravity(Gravity.CENTER);
            catBtn.setPadding(dp(8f), dp(14f), dp(8f), dp(12f));

            IconView catIcon = new IconView(this, iconFor(i), TINT[i]);
            catBtn.addView(catIcon, sized(30, 30));
            space(catBtn, 9);

            TextView catTv = text(LedgerEntry.CATEGORIES[i], 14f, INK, true);
            catTv.setGravity(Gravity.CENTER);
            catBtn.addView(catTv);
            catBtn.setContentDescription("选择" + LedgerEntry.CATEGORIES[i]);
            catBtn.setOnClickListener(v -> {
                NecessityLogic.selectCategory(editorState, idx);
                updateCategorySelection();
                updateNecessitySelection(false);
            });
            categoryButtons[i] = catBtn;

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.leftMargin = dp(10f);
            }
            catRow.addView(catBtn, lp);
        }
        body.addView(catRow);
        space(body, 18);

        // 消费性质（必要 / 非必要）
        LinearLayout necTitleRow = row();
        necTitleRow.addView(text("消费性质", 14f, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        necessityHint = text("", 12f, MUTED, false);
        necTitleRow.addView(necessityHint);
        body.addView(necTitleRow);
        space(body, 10);

        LinearLayout necRow = row();
        necessaryBtn = text("必要", 15f, INK, true);
        necessaryBtn.setGravity(Gravity.CENTER);
        necessaryBtn.setFocusable(true);
        necessaryBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        necessaryBtn.setOnClickListener(v -> {
            NecessityLogic.selectNecessity(editorState, LedgerEntry.NECESSITY_NECESSARY);
            updateNecessitySelection(false);
        });
        necRow.addView(necessaryBtn, new LinearLayout.LayoutParams(0, dp(48f), 1f));

        unnecessaryBtn = text("非必要", 15f, INK, true);
        unnecessaryBtn.setGravity(Gravity.CENTER);
        unnecessaryBtn.setFocusable(true);
        unnecessaryBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        unnecessaryBtn.setOnClickListener(v -> {
            NecessityLogic.selectNecessity(editorState, LedgerEntry.NECESSITY_UNNECESSARY);
            updateNecessitySelection(false);
        });
        LinearLayout.LayoutParams necRightLp = new LinearLayout.LayoutParams(0, dp(48f), 1f);
        necRightLp.leftMargin = dp(10f);
        necRow.addView(unnecessaryBtn, necRightLp);
        body.addView(necRow);
        space(body, 20);

        // 日期选择行
        LinearLayout dateRow = row();
        dateRow.setPadding(dp(14f), dp(2f), dp(10f), dp(2f));
        dateRow.setBackground(ripple(shape(Color.WHITE, 14, LINE)));
        dateRow.addView(new IconView(this, "calendar", MUTED), sized(21, 21));

        TextView dateTitle = text("日期", 14f, INK, false);
        dateTitle.setPadding(dp(10f), 0, 0, 0);
        dateRow.addView(dateTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        dateText = text("", 14f, MUTED, false);
        dateRow.addView(dateText);
        dateRow.addView(new IconView(this, "right", MUTED), sized(22, 22));
        dateRow.setMinimumHeight(dp(56f));
        dateRow.setContentDescription("选择记账日期");
        dateRow.setOnClickListener(v -> chooseDate());
        updateDateText();
        body.addView(dateRow);
        space(body, 20);

        // 备注 / 钱的去向
        noteLabel = text("备注  ·  选填", 14f, INK, true);
        body.addView(noteLabel);
        space(body, 10);

        noteInput = new EditText(this);
        noteInput.setId(1002);
        noteInput.setTextSize(14f);
        noteInput.setTextColor(INK);
        noteInput.setHintTextColor(MUTED);
        noteInput.setHint("写点什么，留住这笔支出的小细节");
        noteInput.setContentDescription("账单备注，选填，最多80字");
        noteInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteInput.setSingleLine(true);
        noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        noteInput.setPadding(dp(14f), dp(12f), dp(14f), dp(12f));
        noteInput.setBackground(shape(Color.WHITE, 14, LINE));
        if (draft != null) {
            noteInput.setText(draft.getString("note"));
        } else if (existing != null) {
            noteInput.setText(existing.note);
        }
        body.addView(noteInput, sized(ViewGroup.LayoutParams.MATCH_PARENT, 56));

        updateCategorySelection();
        updateNecessitySelection(false);

        if (editingId != 0L) {
            space(body, 12);
            TextView delBtn = button("删除这笔账单", false);
            delBtn.setTextColor(ACCENT);
            delBtn.setOnClickListener(v -> confirmDelete());
            body.addView(delBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 48));
        }

        LinearLayout footer = column();
        footer.setPadding(dp(22f), dp(12f), dp(22f), dp(18f));
        TextView saveBtn = button(editingId == 0L ? "保存账单" : "保存修改", true);
        saveBtn.setOnClickListener(v -> saveEditor());
        footer.addView(saveBtn, sized(ViewGroup.LayoutParams.MATCH_PARENT, 55));
        sheet.addView(footer);

        sheet.setSaveFromParentEnabled(false);
        sheet.setFocusableInTouchMode(true);
        dialog.setContentView(sheet);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.32f);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            win.setGravity(Gravity.BOTTOM);
            dialog.setOnDismissListener(d -> {
                editor = null;
                amountInput = null;
                noteInput = null;
                noteLabel = null;
                budgetPreviewText = null;
                necessityHint = null;
                necessaryBtn = null;
                unnecessaryBtn = null;
            });
            dialog.show();
            int maxHeight = Math.min(dp(740f),
                    getResources().getDisplayMetrics().heightPixels - dp(40f));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
        } else {
            dialog.show();
        }
        sheet.requestFocus();
    }

    private void updateCategorySelection() {
        for (int i = 0; i < categoryButtons.length; i++) {
            boolean selected = (i == editorState.category);
            LinearLayout btn = categoryButtons[i];
            btn.setSelected(selected);
            btn.setBackground(ripple(shape(
                    selected ? SOFT[i] : Color.WHITE, 16, selected ? TINT[i] : LINE)));
            btn.setContentDescription(
                    "选择" + LedgerEntry.CATEGORIES[i] + (selected ? "，已选中" : ""));
        }
        if (noteInput != null) {
            boolean isOther = (editorState.category == LedgerEntry.CATEGORY_OTHER);
            noteLabel.setText(isOther ? "钱的去向" : "备注  ·  选填");
            noteInput.setHint(isOther ? "如：交通、购物、房租，写下这笔钱的去向" : "写点什么，留住这笔支出的小细节");
            noteInput.setContentDescription(isOther ? "钱的去向，最多80字" : "账单备注，选填，最多80字");
            noteInput.setError(null);
        }
    }

    private void updateNecessitySelection(boolean showMissingError) {
        if (necessaryBtn == null || unnecessaryBtn == null || necessityHint == null) {
            return;
        }
        boolean isNecessary = editorState.necessity == LedgerEntry.NECESSITY_NECESSARY;
        boolean isUnnecessary = editorState.necessity == LedgerEntry.NECESSITY_UNNECESSARY;

        necessaryBtn.setSelected(isNecessary);
        necessaryBtn.setTextColor(isNecessary ? NECESSARY_TINT : MUTED);
        necessaryBtn.setBackground(ripple(shape(
                isNecessary ? NECESSARY_SOFT : Color.WHITE,
                14,
                isNecessary ? NECESSARY_TINT : LINE)));
        necessaryBtn.setContentDescription("选择必要" + (isNecessary ? "，已选中" : ""));

        unnecessaryBtn.setSelected(isUnnecessary);
        unnecessaryBtn.setTextColor(isUnnecessary ? UNNECESSARY_TINT : MUTED);
        unnecessaryBtn.setBackground(ripple(shape(
                isUnnecessary ? UNNECESSARY_SOFT : Color.WHITE,
                14,
                isUnnecessary ? UNNECESSARY_TINT : LINE)));
        unnecessaryBtn.setContentDescription("选择非必要" + (isUnnecessary ? "，已选中" : ""));

        if (showMissingError && editorState.necessity == LedgerEntry.NECESSITY_UNSET) {
            necessityHint.setText("请选择“必要”或“非必要”");
            necessityHint.setTextColor(ACCENT);
        } else if (editorState.category == LedgerEntry.CATEGORY_FOOD) {
            necessityHint.setText("饮食默认必要，可手动修改");
            necessityHint.setTextColor(isUnnecessary ? UNNECESSARY_TINT : MUTED);
        } else if (editorState.necessity == LedgerEntry.NECESSITY_UNSET) {
            necessityHint.setText("必选");
            necessityHint.setTextColor(MUTED);
        } else {
            necessityHint.setText("已选：" + LedgerEntry.NECESSITY_LABELS[editorState.necessity]);
            necessityHint.setTextColor(isNecessary ? NECESSARY_TINT : UNNECESSARY_TINT);
        }
        updateBudgetPreview();
    }

    private void saveEditor() {
        if (editor == null) {
            return;
        }
        long cents;
        try {
            cents = LedgerEntry.parseCents(amountInput.getText().toString());
        } catch (IllegalArgumentException e) {
            amountInput.setError(e.getMessage());
            amountInput.requestFocus();
            return;
        }

        if (editorState.necessity != LedgerEntry.NECESSITY_NECESSARY
                && editorState.necessity != LedgerEntry.NECESSITY_UNNECESSARY) {
            updateNecessitySelection(true);
            toast("请选择“必要”或“非必要”");
            return;
        }

        String rawNote = noteInput.getText().toString();
        if (editorState.category == LedgerEntry.CATEGORY_OTHER && rawNote.trim().isEmpty()) {
            noteInput.setError("请填写这笔钱的去向");
            noteInput.requestFocus();
            return;
        }

        try {
            LedgerEntry entry = new LedgerEntry(
                    editingId, cents, editorState.category, editorState.necessity, editorDate, rawNote);
            store.save(entry);
            month = YearMonth.from(entry.date);
            filter = -1;
            necessityFilter = -1;
            dateFilter = null;
            selectedDonutIndex = -1;
            selectedBarIndex = -1;

            PetLogic.RewardResult petReward = reconcilePetForToday();

            hideKeyboard();
            editor.dismiss();
            renderHome();

            StringBuilder toastMsg = new StringBuilder();
            BudgetLogic.SplitLimit savedSplit = store.getMonthlySplitBudget(month);
            long limitCents = savedSplit.effectiveTotal();
            if (limitCents > 0L) {
                long remaining = limitCents - store.monthTotalCents(month);
                toastMsg.append(remaining >= 0L
                        ? "已保存 · 本月总剩余 ¥ " + money(remaining)
                        : "已保存 · 本月总超支 ¥ " + money(-remaining));
            } else {
                toastMsg.append("已保存这笔支出");
            }
            if (petReward.updatedState.enabled && petReward.fishEarned > 0) {
                toastMsg.append(" · 今日达标，小鱼干+1！");
            } else if (petReward.updatedState.enabled && petReward.fishEarned < 0) {
                toastMsg.append(" · 今日必要超出日额度，已收回今日小鱼干");
            }
            toast(toastMsg.toString());
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        } catch (Throwable e) {
            toast("保存失败，请检查存储空间后重试。填写的内容已保留。");
        }
    }

    private void confirmDelete() {
        hideKeyboard();
        new AlertDialog.Builder(this)
                .setTitle("删除这笔账单？")
                .setMessage("删除后无法恢复。")
                .setNegativeButton("保留", null)
                .setPositiveButton("删除", (d, w) -> {
                    try {
                        store.delete(editingId);
                        PetLogic.RewardResult petReward = reconcilePetForToday();
                        if (editor != null) {
                            editor.dismiss();
                        }
                        renderHome();
                        if (petReward.updatedState.enabled && petReward.fishEarned > 0) {
                            toast("账单已删除 · 今日必要达标，小鱼干+1");
                        } else if (petReward.updatedState.enabled && petReward.fishEarned < 0) {
                            toast("账单已删除 · 今日记录为空，已收回今日小鱼干");
                        } else {
                            toast("账单已删除");
                        }
                    } catch (Throwable e) {
                        toast("删除失败，请返回后重试");
                    }
                })
                .show();
    }

    private void chooseDate() {
        hideKeyboard();
        DatePickerDialog picker = new DatePickerDialog(
                this,
                (view, y, m, d) -> {
                    editorDate = LocalDate.of(y, m + 1, d);
                    updateDateText();
                    updateBudgetPreview();
                },
                editorDate.getYear(),
                editorDate.getMonthValue() - 1,
                editorDate.getDayOfMonth());
        Calendar cal = Calendar.getInstance();
        cal.set(2000, Calendar.JANUARY, 1, 0, 0, 0);
        picker.getDatePicker().setMinDate(cal.getTimeInMillis());
        cal.set(2100, Calendar.DECEMBER, 31, 23, 59, 59);
        picker.getDatePicker().setMaxDate(cal.getTimeInMillis());
        picker.show();
    }

    private void updateBudgetPreview() {
        if (budgetPreviewText == null || editorDate == null || amountInput == null) {
            return;
        }
        YearMonth targetYm = YearMonth.from(editorDate);
        BudgetLogic.SplitLimit split = store.getMonthlySplitBudget(targetYm);
        if (!split.isEnabled()) {
            budgetPreviewText.setVisibility(View.GONE);
            return;
        }
        budgetPreviewText.setVisibility(View.VISIBLE);

        int selNec = (editorState != null) ? editorState.necessity : LedgerEntry.NECESSITY_UNSET;
        boolean useNecBucket = selNec == LedgerEntry.NECESSITY_NECESSARY && split.necCents > 0L;
        boolean useUnnecBucket = selNec == LedgerEntry.NECESSITY_UNNECESSARY && split.unnecCents > 0L;

        String bucketLabel;
        long bucketLimit;
        long bucketSpent;
        long oldInTarget;
        if (useNecBucket) {
            bucketLabel = "必要额度";
            bucketLimit = split.necCents;
            bucketSpent = store.monthNecessaryCents(targetYm);
            oldInTarget = (editingId != 0L && editingOriginalDate != null
                    && YearMonth.from(editingOriginalDate).equals(targetYm)
                    && editingOriginalNecessity == LedgerEntry.NECESSITY_NECESSARY)
                    ? editingOriginalCents
                    : 0L;
        } else if (useUnnecBucket) {
            bucketLabel = "非必要额度";
            bucketLimit = split.unnecCents;
            bucketSpent = store.monthUnnecessaryCents(targetYm);
            oldInTarget = (editingId != 0L && editingOriginalDate != null
                    && YearMonth.from(editingOriginalDate).equals(targetYm)
                    && editingOriginalNecessity == LedgerEntry.NECESSITY_UNNECESSARY)
                    ? editingOriginalCents
                    : 0L;
        } else {
            bucketLabel = "月度总限额";
            bucketLimit = split.effectiveTotal();
            bucketSpent = store.monthTotalCents(targetYm);
            oldInTarget = (editingId != 0L && editingOriginalDate != null
                    && YearMonth.from(editingOriginalDate).equals(targetYm))
                    ? editingOriginalCents
                    : 0L;
        }

        long dailyNecHint = useNecBucket ? BudgetLogic.dailyNecessaryLimitCents(split, targetYm) : 0L;
        String suffix = dailyNecHint > 0L ? " · 每日必要额度 ¥" + money(dailyNecHint) : "";

        String raw = amountInput.getText().toString().trim();
        if (raw.isEmpty()) {
            long currentRem = bucketLimit - bucketSpent;
            if (currentRem >= 0L) {
                budgetPreviewText.setText(
                        targetYm.getMonthValue() + " 月" + bucketLabel + " ¥ " + money(bucketLimit)
                                + " · 剩余 ¥ " + money(currentRem) + suffix);
                budgetPreviewText.setTextColor(MUTED);
            } else {
                budgetPreviewText.setText(
                        targetYm.getMonthValue() + " 月" + bucketLabel + " ¥ " + money(bucketLimit)
                                + " · 已超支 ¥ " + money(-currentRem) + suffix);
                budgetPreviewText.setTextColor(ACCENT);
            }
            return;
        }
        try {
            long inputCents = LedgerEntry.parseCents(raw);
            long projected = BudgetLogic.previewAfterEdit(
                    bucketLimit, bucketSpent, oldInTarget, inputCents);
            if (projected >= 0L) {
                budgetPreviewText.setText(
                        "扣减后 " + targetYm.getMonthValue() + " 月" + bucketLabel + "剩余：¥ "
                                + money(projected) + suffix);
                budgetPreviewText.setTextColor(useUnnecBucket ? UNNECESSARY_TINT : NECESSARY_TINT);
            } else {
                budgetPreviewText.setText(
                        "扣减后 " + targetYm.getMonthValue() + " 月" + bucketLabel + "将超支：¥ "
                                + money(-projected) + suffix);
                budgetPreviewText.setTextColor(ACCENT);
            }
        } catch (IllegalArgumentException e) {
            budgetPreviewText.setText("输入有效金额后将自动计算扣减后剩余" + bucketLabel);
            budgetPreviewText.setTextColor(MUTED);
        }
    }

    private void updateDateText() {
        String s = editorDate.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"));
        if (editorDate.equals(LocalDate.now())) {
            s += "  今天";
        }
        dateText.setText(s);
    }

    private void changeMonth(int delta) {
        YearMonth next = month.plusMonths(delta);
        if (next.getYear() >= 2000 && next.getYear() <= 2100) {
            month = next;
            dateFilter = null;
            selectedDonutIndex = -1;
            selectedBarIndex = -1;
            renderHome();
        }
    }

    private View reminderControl() {
        LinearLayout card = row();
        card.setPadding(dp(14f), dp(12f), dp(12f), dp(12f));
        card.setBackground(ripple(shape(Color.WHITE, 16, LINE)));

        LinearLayout textCol = column();
        textCol.addView(text("每日记账提醒", 14f, INK, true));
        reminderStatus = text("", 11f, MUTED, false);
        reminderStatus.setPadding(0, dp(5f), dp(5f), 0);
        textCol.addView(reminderStatus);
        card.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(this);
        toggle.setContentDescription("每天23:23记账提醒开关");
        toggle.setMinimumHeight(dp(48f));
        toggle.setChecked(DailyReminder.isEnabled(this));
        toggle.setOnCheckedChangeListener((btn, checked) -> {
            DailyReminder.setEnabled(this, checked);
            updateReminderStatus();
            if (checked && (!DailyReminder.canNotify(this) || !DailyReminder.canScheduleExact(this))) {
                configureReminder();
            }
        });
        card.addView(toggle);
        card.setOnClickListener(v -> configureReminder());
        updateReminderStatus();
        return card;
    }

    private void updateReminderStatus() {
        if (reminderStatus == null) {
            return;
        }
        String status;
        if (!DailyReminder.isEnabled(this)) {
            status = "已关闭 · 打开右侧开关即可开启";
        } else if (!DailyReminder.canNotify(this)) {
            status = "23:23 · 点击允许通知";
        } else if (!DailyReminder.canScheduleExact(this)) {
            status = "23:23 · 点击允许准时提醒，未允许可能延迟";
        } else {
            status = "每天 23:23 · 已开启";
        }
        reminderStatus.setText(status);
    }

    private void configureReminder() {
        if (!DailyReminder.isEnabled(this)) {
            toast("请先打开右侧的提醒开关");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            SharedPreferences prefs = getSharedPreferences("daily_reminder", MODE_PRIVATE);
            boolean asked = prefs.getBoolean("permission_asked", false);
            if (!asked || shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS")) {
                requestNotificationPermission();
                return;
            }
        }
        try {
            Intent intent;
            if (DailyReminder.canNotify(this)
                    && !DailyReminder.canScheduleExact(this)
                    && Build.VERSION.SDK_INT >= 31) {
                intent = new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                        Uri.parse("package:" + getPackageName()));
            } else {
                intent = new Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                        .putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
            }
            startActivity(intent);
        } catch (Throwable e) {
            toast("请在系统设置中允许轻记账发送通知及闹钟和提醒");
        }
    }

    private void requestNotificationPermission() {
        getSharedPreferences("daily_reminder", MODE_PRIVATE)
                .edit()
                .putBoolean("permission_asked", true)
                .apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2323);
    }

    private void applyInsets(View view, int extraHorizDp) {
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(
                        dp(extraHorizDp) + sys.left,
                        sys.top,
                        dp(extraHorizDp) + sys.right,
                        sys.bottom);
            } else {
                v.setPadding(
                        dp(extraHorizDp) + insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        dp(extraHorizDp) + insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
    }

    private void hideKeyboard() {
        hideInputFrom(amountInput);
    }

    private void hideInputFrom(View view) {
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    private String dateLabel(LocalDate date, boolean includeYear) {
        LocalDate today = LocalDate.now();
        String prefix = "";
        if (date.equals(today)) {
            prefix = "今天 · ";
        } else if (date.equals(today.minusDays(1))) {
            prefix = "昨天 · ";
        }
        String pattern = (includeYear && date.getYear() != today.getYear())
                ? "yyyy 年 M 月 d 日  EEEE"
                : "M 月 d 日  EEEE";
        return prefix + date.format(DateTimeFormatter.ofPattern(pattern, Locale.SIMPLIFIED_CHINESE));
    }

    private String money(long cents) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(BigDecimal.valueOf(cents, 2));
    }

    private String iconFor(int category) {
        if (category == 0) {
            return "food";
        }
        if (category == 1) {
            return "film";
        }
        if (category == 2) {
            return "game";
        }
        return "receipt";
    }

    private LinearLayout section(String title, String subtitle) {
        LinearLayout container = row();
        TextView titleTv = text(title, 18f, INK, true);
        if (Build.VERSION.SDK_INT >= 28) {
            titleTv.setAccessibilityHeading(true);
        }
        container.addView(titleTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        container.addView(text(subtitle, 11f, MUTED, false));
        return container;
    }

    private View iconButton(String icon, String desc, Runnable action) {
        IconView iv = new IconView(this, icon, INK);
        iv.setPadding(dp(13f), dp(13f), dp(13f), dp(13f));
        iv.setBackground(ripple(shape(0, 16, 0)));
        iv.setContentDescription(desc);
        iv.setOnClickListener(v -> action.run());
        iv.setLayoutParams(sized(48, 48));
        return iv;
    }

    private TextView button(String label, boolean primary) {
        TextView tv = text(label, 15f, primary ? Color.WHITE : MUTED, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12f), dp(3f), dp(12f), dp(3f));
        tv.setBackground(ripple(shape(primary ? ACCENT : 0xFFF0EDE7, 17, 0)));
        tv.setFocusable(true);
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return tv;
    }

    private TextView text(String content, float sizeSp, int color, boolean medium) {
        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        tv.setFontFeatureSettings("tnum");
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(dp(3f), 1f);
        if (medium) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return tv;
    }

    private GradientDrawable shape(int color, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            d.setStroke(dp(1f), strokeColor);
        }
        return d;
    }

    private RippleDrawable ripple(GradientDrawable content) {
        return new RippleDrawable(
                ColorStateList.valueOf(0x18000000),
                content,
                shape(Color.WHITE, 16, 0));
    }

    private LinearLayout row() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        return ll;
    }

    private LinearLayout column() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        return ll;
    }

    private void space(LinearLayout parent, int heightDp) {
        parent.addView(new View(this), sized(1, heightDp));
    }

    private LinearLayout.LayoutParams sized(int wDp, int hDp) {
        int w = wDp < 0 ? wDp : dp(wDp);
        int h = hDp < 0 ? hDp : dp(hDp);
        return new LinearLayout.LayoutParams(w, h);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    /**
     * 自绘矢量图标视图（按 24x24 坐标系缩放绘制）。
     */
    private static final class IconView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String icon;

        IconView(Context context, String icon, int color) {
            super(context);
            this.icon = icon;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        public void setOnClickListener(OnClickListener l) {
            super.setOnClickListener(l);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
        }

        private void line(Canvas c, float x1, float y1, float x2, float y2) {
            c.drawLine(x1, y1, x2, y2, paint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate(getPaddingLeft(), getPaddingTop());
            float sx = (getWidth() - getPaddingLeft() - getPaddingRight()) / 24f;
            float sy = (getHeight() - getPaddingTop() - getPaddingBottom()) / 24f;
            canvas.scale(sx, sy);

            switch (icon) {
                case "wallet":
                    canvas.drawRoundRect(3f, 5f, 21f, 20f, 3f, 3f, paint);
                    line(canvas, 3f, 9f, 21f, 9f);
                    canvas.drawRoundRect(14f, 12f, 22f, 17f, 1.5f, 1.5f, paint);
                    canvas.drawCircle(17f, 14.5f, 0.6f, paint);
                    break;
                case "food":
                    canvas.drawArc(new RectF(3f, 7f, 21f, 22f), 0f, 180f, false, paint);
                    line(canvas, 3f, 14.5f, 21f, 14.5f);
                    line(canvas, 8f, 22f, 16f, 22f);
                    line(canvas, 7f, 3f, 7f, 8f);
                    line(canvas, 12f, 2f, 12f, 7f);
                    line(canvas, 17f, 3f, 17f, 8f);
                    break;
                case "film":
                    canvas.drawRoundRect(3f, 3f, 21f, 21f, 2f, 2f, paint);
                    line(canvas, 7f, 3f, 7f, 21f);
                    line(canvas, 17f, 3f, 17f, 21f);
                    for (int y = 7; y < 21; y += 5) {
                        line(canvas, 3f, y, 7f, y);
                        line(canvas, 17f, y, 21f, y);
                    }
                    Path play = new Path();
                    play.moveTo(10f, 9f);
                    play.lineTo(14f, 12f);
                    play.lineTo(10f, 15f);
                    play.close();
                    canvas.drawPath(play, paint);
                    break;
                case "game":
                    Path pad = new Path();
                    pad.moveTo(7f, 6f);
                    pad.cubicTo(3f, 6f, 2f, 11f, 2f, 17f);
                    pad.cubicTo(2f, 22f, 7f, 19f, 9f, 16f);
                    pad.lineTo(15f, 16f);
                    pad.cubicTo(17f, 19f, 22f, 22f, 22f, 17f);
                    pad.cubicTo(22f, 11f, 21f, 6f, 17f, 6f);
                    pad.close();
                    canvas.drawPath(pad, paint);
                    line(canvas, 7f, 10f, 7f, 14f);
                    line(canvas, 5f, 12f, 9f, 12f);
                    canvas.drawCircle(16f, 10.5f, 0.8f, paint);
                    canvas.drawCircle(19f, 13f, 0.8f, paint);
                    break;
                case "receipt":
                    Path receipt = new Path();
                    receipt.moveTo(5f, 3f);
                    receipt.lineTo(19f, 3f);
                    receipt.lineTo(19f, 22f);
                    receipt.lineTo(15.5f, 20f);
                    receipt.lineTo(12f, 22f);
                    receipt.lineTo(8.5f, 20f);
                    receipt.lineTo(5f, 22f);
                    receipt.close();
                    canvas.drawPath(receipt, paint);
                    line(canvas, 8f, 8f, 16f, 8f);
                    line(canvas, 8f, 12f, 16f, 12f);
                    line(canvas, 8f, 16f, 12f, 16f);
                    break;
                case "calendar":
                    canvas.drawRoundRect(3f, 5f, 21f, 21f, 2f, 2f, paint);
                    line(canvas, 3f, 10f, 21f, 10f);
                    line(canvas, 8f, 3f, 8f, 7f);
                    line(canvas, 16f, 3f, 16f, 7f);
                    line(canvas, 8f, 14f, 10f, 14f);
                    line(canvas, 14f, 14f, 16f, 14f);
                    break;
                case "left":
                    line(canvas, 15f, 6f, 9f, 12f);
                    line(canvas, 9f, 12f, 15f, 18f);
                    break;
                case "right":
                    line(canvas, 9f, 6f, 15f, 12f);
                    line(canvas, 15f, 12f, 9f, 18f);
                    break;
                case "close":
                    line(canvas, 7f, 7f, 17f, 17f);
                    line(canvas, 17f, 7f, 7f, 17f);
                    break;
                case "chart":
                    line(canvas, 4f, 20f, 20f, 20f);
                    canvas.drawRoundRect(5f, 12f, 8.5f, 18f, 1f, 1f, paint);
                    canvas.drawRoundRect(10.25f, 6f, 13.75f, 18f, 1f, 1f, paint);
                    canvas.drawRoundRect(15.5f, 9f, 19f, 18f, 1f, 1f, paint);
                    break;
                case "settings":
                    canvas.drawCircle(12f, 12f, 3.2f, paint);
                    canvas.drawCircle(12f, 12f, 6.8f, paint);
                    for (int a = 0; a < 360; a += 45) {
                        double rad = Math.toRadians(a);
                        float x1 = 12f + (float) (6.8 * Math.cos(rad));
                        float y1 = 12f + (float) (6.8 * Math.sin(rad));
                        float x2 = 12f + (float) (9.5 * Math.cos(rad));
                        float y2 = 12f + (float) (9.5 * Math.sin(rad));
                        line(canvas, x1, y1, x2, y2);
                    }
                    break;
                default:
                    break;
            }
            canvas.restore();
        }
    }
}
