package cn.qingji.ledger;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 轻记账核心业务逻辑纯 Java 单元测试。
 */
public class LedgerLogicTest {

    private static int passed = 0;

    private static void check(boolean cond, String message) {
        if (!cond) {
            throw new AssertionError("断言失败: " + message);
        }
        passed++;
    }

    private static void expectThrow(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            passed++;
            return;
        }
        throw new AssertionError("预期抛出 IllegalArgumentException 但未抛出: " + message);
    }

    private static void testLedgerEntryValidation() {
        check(LedgerEntry.parseCents("12.34") == 1234L, "parse 12.34");
        check(LedgerEntry.parseCents(" .5 ") == 50L, "parse .5");
        check(LedgerEntry.parseCents("0.01") == 1L, "parse min 0.01");
        check(LedgerEntry.parseCents("99999999.99") == LedgerEntry.MAX_CENTS, "parse max");
        check("12.34".equals(LedgerEntry.amount(1234L)), "format 1234");

        expectThrow(() -> LedgerEntry.parseCents("0"), "zero");
        expectThrow(() -> LedgerEntry.parseCents("0.00"), "zero decimal");
        expectThrow(() -> LedgerEntry.parseCents("-1"), "negative");
        expectThrow(() -> LedgerEntry.parseCents("1.234"), "3 decimals");
        expectThrow(() -> LedgerEntry.parseCents("100000000.00"), "above max");
        expectThrow(() -> LedgerEntry.parseCents("abc"), "non-numeric");

        LocalDate today = LocalDate.of(2026, 12, 6);
        expectThrow(() -> new LedgerEntry(0, 500, 0, LedgerEntry.NECESSITY_UNSET, today, ""),
                "unset necessity rejected");
        expectThrow(() -> new LedgerEntry(0, 500, 1, 2, today, ""),
                "invalid necessity rejected");
        expectThrow(() -> new LedgerEntry(0, 500, LedgerEntry.CATEGORY_OTHER,
                LedgerEntry.NECESSITY_NECESSARY, today, "   "),
                "other category requires non-empty note");
        expectThrow(() -> new LedgerEntry(0, 500, 0, LedgerEntry.NECESSITY_NECESSARY,
                LocalDate.of(1999, 12, 31), ""),
                "year < 2000 rejected");
        expectThrow(() -> new LedgerEntry(0, 500, 0, LedgerEntry.NECESSITY_NECESSARY,
                LocalDate.of(2101, 1, 1), ""),
                "year > 2100 rejected");

        StringBuilder longNote = new StringBuilder();
        for (int i = 0; i < 81; i++) {
            longNote.append('a');
        }
        expectThrow(() -> new LedgerEntry(0, 500, 0, LedgerEntry.NECESSITY_NECESSARY,
                today, longNote.toString()), "note > 80 rejected");

        LedgerEntry snack = new LedgerEntry(
                1L, 1850L, LedgerEntry.CATEGORY_FOOD, LedgerEntry.NECESSITY_UNNECESSARY, today, " 奶茶 ");
        check(!snack.isNecessary(), "food can be unnecessary");
        check("非必要".equals(snack.necessityLabel()), "label 非必要");
        check("奶茶".equals(snack.note), "note trimmed");
    }

    private static void testEditorNecessityStateMachine() {
        // 1. 新建且初始为饮食：自动预选必要，可手动改为非必要
        NecessityLogic.EditorState s1 = NecessityLogic.initForNew(LedgerEntry.CATEGORY_FOOD);
        check(s1.category == LedgerEntry.CATEGORY_FOOD, "init food cat");
        check(s1.necessity == LedgerEntry.NECESSITY_NECESSARY, "food auto necessary");
        check(!s1.manual, "food auto not manual");

        NecessityLogic.selectNecessity(s1, LedgerEntry.NECESSITY_UNNECESSARY);
        check(s1.necessity == LedgerEntry.NECESSITY_UNNECESSARY && s1.manual, "override food to unnecessary");

        // 再次点击当前饮食分类不覆盖用户已做的修改
        NecessityLogic.selectCategory(s1, LedgerEntry.CATEGORY_FOOD);
        check(s1.necessity == LedgerEntry.NECESSITY_UNNECESSARY, "reclick food keeps manual choice");

        // 2. 新建从默认饮食（未手动改过）切换到其他大分类：自动清空为未选择
        NecessityLogic.EditorState s2 = NecessityLogic.initForNew(LedgerEntry.CATEGORY_FOOD);
        NecessityLogic.selectCategory(s2, 1); // 娱乐
        check(s2.category == 1 && s2.necessity == LedgerEntry.NECESSITY_UNSET,
                "switch from default food to entertainment clears necessity");

        // 3. 非饮食分类初始化为未选，手动选择后在非饮食间切换保留，切回饮食再自动必要
        NecessityLogic.EditorState s3 = NecessityLogic.initForNew(2); // 游戏
        check(s3.necessity == LedgerEntry.NECESSITY_UNSET, "init game unset");
        NecessityLogic.selectNecessity(s3, LedgerEntry.NECESSITY_NECESSARY);
        NecessityLogic.selectCategory(s3, LedgerEntry.CATEGORY_OTHER);
        check(s3.necessity == LedgerEntry.NECESSITY_NECESSARY, "manual choice preserved across non-food");
        NecessityLogic.selectCategory(s3, LedgerEntry.CATEGORY_FOOD);
        check(s3.necessity == LedgerEntry.NECESSITY_NECESSARY && !s3.manual, "switch to food resets auto");
        NecessityLogic.selectCategory(s3, 1);
        check(s3.necessity == LedgerEntry.NECESSITY_UNSET, "switch away from auto food clears again");

        // 4. 编辑已有账单保留原值，只有切回饮食才自动预选必要
        LedgerEntry existing = new LedgerEntry(
                10L, 3000L, 1, LedgerEntry.NECESSITY_NECESSARY, LocalDate.of(2026, 12, 5), "电影");
        NecessityLogic.EditorState s4 = NecessityLogic.initForEdit(existing);
        check(s4.necessity == LedgerEntry.NECESSITY_NECESSARY && s4.editingExisting, "edit preserves value");
        NecessityLogic.selectCategory(s4, 2);
        check(s4.necessity == LedgerEntry.NECESSITY_NECESSARY, "edit switch non-food keeps value");
        NecessityLogic.selectNecessity(s4, LedgerEntry.NECESSITY_UNNECESSARY);
        NecessityLogic.selectCategory(s4, LedgerEntry.CATEGORY_FOOD);
        check(s4.necessity == LedgerEntry.NECESSITY_NECESSARY, "edit switch to food sets necessary");
    }

    private static void testSummaryAndFiltering() {
        LocalDate today = LocalDate.of(2026, 12, 6);
        LocalDate yesterday = LocalDate.of(2026, 12, 5);
        LocalDate prevMonth = LocalDate.of(2026, 11, 20);

        NecessityLogic.Summary empty = NecessityLogic.summarize(Collections.emptyList(), today);
        check(empty.totalCents == 0L && empty.totalCount == 0
                && empty.necessaryPercent == 0 && empty.unnecessaryPercent == 0, "empty summary");

        List<LedgerEntry> list = Arrays.asList(
                new LedgerEntry(1, 3000L, 0, LedgerEntry.NECESSITY_NECESSARY, today, "午饭"),
                new LedgerEntry(2, 2000L, 0, LedgerEntry.NECESSITY_UNNECESSARY, today, "奶茶"),
                new LedgerEntry(3, 5000L, 3, LedgerEntry.NECESSITY_NECESSARY, yesterday, "地铁卡"),
                new LedgerEntry(4, 10000L, 2, LedgerEntry.NECESSITY_UNNECESSARY, prevMonth, "游戏充值")
        );
        NecessityLogic.Summary sum = NecessityLogic.summarize(list, today);
        check(sum.totalCents == 20000L, "total cents");
        check(sum.totalCount == 4, "total count");
        check(sum.todayCents == 5000L, "today cents");
        check(sum.categoryCents[0] == 5000L && sum.categoryCents[2] == 10000L && sum.categoryCents[3] == 5000L,
                "category cents");
        check(sum.necessaryCents == 8000L && sum.necessaryCount == 2, "necessary totals");
        check(sum.unnecessaryCents == 12000L && sum.unnecessaryCount == 2, "unnecessary totals");
        check(sum.necessaryPercent == 40 && sum.unnecessaryPercent == 60, "percentages 40/60");

        check(NecessityLogic.matches(list.get(0), -1, -1), "match all");
        check(NecessityLogic.matches(list.get(0), 0, -1), "match food");
        check(!NecessityLogic.matches(list.get(0), 1, -1), "mismatch film");
        check(NecessityLogic.matches(list.get(1), 0, LedgerEntry.NECESSITY_UNNECESSARY),
                "match food + unnecessary");
        check(!NecessityLogic.matches(list.get(0), 0, LedgerEntry.NECESSITY_UNNECESSARY),
                "mismatch food + unnecessary on necessary entry");
    }

    private static void testReminderTime() {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        ZonedDateTime before = ZonedDateTime.of(2026, 12, 6, 23, 22, 59, 0, zone);
        check(ReminderTime.next(before).equals(ZonedDateTime.of(2026, 12, 6, 23, 23, 0, 0, zone)),
                "before 23:23 stays today");

        ZonedDateTime exact = ZonedDateTime.of(2026, 12, 6, 23, 23, 0, 0, zone);
        check(ReminderTime.next(exact).equals(ZonedDateTime.of(2026, 12, 7, 23, 23, 0, 0, zone)),
                "exact 23:23 moves to tomorrow");

        ZonedDateTime after = ZonedDateTime.of(2026, 12, 6, 23, 23, 1, 0, zone);
        check(ReminderTime.next(after).equals(ZonedDateTime.of(2026, 12, 7, 23, 23, 0, 0, zone)),
                "after 23:23 moves to tomorrow");
    }

    private static void testBackupSerializationAndParsing() {
        LocalDate d1 = LocalDate.of(2026, 12, 6);
        LocalDate d2 = LocalDate.of(2026, 11, 20);
        List<LedgerEntry> source = Arrays.asList(
                new LedgerEntry(1L, 1850L, 0, LedgerEntry.NECESSITY_NECESSARY, d1, "牛肉面 \"加蛋\""),
                new LedgerEntry(2L, 3500L, 3, LedgerEntry.NECESSITY_UNNECESSARY, d2, "目录\\周边\n换行")
        );
        String json = LedgerBackup.toJson(source);
        List<LedgerEntry> parsed = LedgerBackup.fromJson(json);
        check(parsed.size() == 2, "backup roundtrip count");
        check(parsed.get(0).cents == 1850L && parsed.get(0).category == 0
                && parsed.get(0).necessity == 1 && "牛肉面 \"加蛋\"".equals(parsed.get(0).note),
                "backup roundtrip entry 0");
        check(parsed.get(1).cents == 3500L && parsed.get(1).category == 3
                && parsed.get(1).necessity == 0 && "目录\\周边\n换行".equals(parsed.get(1).note),
                "backup roundtrip entry 1");
        check(LedgerBackup.dedupKey(source.get(0)).equals(LedgerBackup.dedupKey(parsed.get(0))),
                "dedupKey matches across id differences");

        // 兼容旧版缺少 necessity 字段的 JSON：饮食->必要，其余->非必要
        String legacyJson = "{\"version\":2,\"entries\":["
                + "{\"cents\":1200,\"category\":0,\"date\":\"2026-10-01\",\"note\":\"早饭\"},"
                + "{\"cents\":5000,\"category\":2,\"date\":\"2026-10-02\",\"note\":\"皮肤\"}"
                + "]}";
        List<LedgerEntry> legacyParsed = LedgerBackup.fromJson(legacyJson);
        check(legacyParsed.size() == 2, "legacy json count");
        check(legacyParsed.get(0).necessity == LedgerEntry.NECESSITY_NECESSARY, "legacy food -> necessary");
        check(legacyParsed.get(1).necessity == LedgerEntry.NECESSITY_UNNECESSARY, "legacy game -> unnecessary");

        expectThrow(() -> LedgerBackup.fromJson(""), "empty json rejected");
        expectThrow(() -> LedgerBackup.fromJson("{\"entries\":123}"), "invalid entries type rejected");
        expectThrow(() -> LedgerBackup.fromJson("{\"entries\":[{\"cents\":0,\"category\":0,\"date\":\"2026-10-01\",\"note\":\"\"}]}"),
                "invalid cents inside json rejected");

        byte[] sqliteMagic = "SQLite format 3\0extra".getBytes(StandardCharsets.US_ASCII);
        check(LedgerBackup.isSqliteHeader(sqliteMagic), "sqlite header positive");
        check(!LedgerBackup.isSqliteHeader("{\"version\":3}".getBytes(StandardCharsets.UTF_8)),
                "sqlite header negative");
    }

    private static void testChartLogic() {
        LocalDate d1 = LocalDate.of(2026, 12, 1);
        LocalDate d2 = LocalDate.of(2026, 12, 6);
        LocalDate d3 = LocalDate.of(2026, 11, 20);
        List<LedgerEntry> entries = Arrays.asList(
                new LedgerEntry(1, 3000L, 0, LedgerEntry.NECESSITY_NECESSARY, d1, "午饭"),
                new LedgerEntry(2, 1000L, 0, LedgerEntry.NECESSITY_UNNECESSARY, d2, "奶茶"),
                new LedgerEntry(3, 4000L, 2, LedgerEntry.NECESSITY_UNNECESSARY, d2, "皮肤"),
                new LedgerEntry(4, 2000L, 3, LedgerEntry.NECESSITY_NECESSARY, d3, "公交")
        );

        // 必要 vs 非必要扇区（总 10000：必要 5000=50%，非必要 5000=50%）
        List<ChartLogic.DonutSlice> necSlices = ChartLogic.buildNecessitySlices(entries);
        check(necSlices.size() == 2, "2 necessity slices");
        check(necSlices.get(0).percent + necSlices.get(1).percent == 100, "necessity percents sum to 100");
        check(necSlices.get(0).cents == 5000L && necSlices.get(0).count == 2, "necessary slice totals");

        // 全必要时仅 1 个扇区且 100%
        List<ChartLogic.DonutSlice> allNec = ChartLogic.buildNecessitySlices(
                Collections.singletonList(entries.get(0)));
        check(allNec.size() == 1 && allNec.get(0).percent == 100, "single slice 100%");
        check(ChartLogic.buildNecessitySlices(Collections.emptyList()).isEmpty(), "empty slices");

        // 分类扇区（按金额降序：饮食4000, 游戏4000, 其他2000，过滤掉0元的娱乐）
        List<ChartLogic.DonutSlice> catSlices = ChartLogic.buildCategorySlices(entries);
        check(catSlices.size() == 3, "zero-amount category filtered out");
        check(catSlices.get(0).key == 0 && catSlices.get(0).percent == 40, "food first 40%");
        check(catSlices.get(1).key == 2 && catSlices.get(1).percent == 40, "game second 40%");
        check(catSlices.get(2).key == 3 && catSlices.get(2).percent == 20, "other third 20%");

        // 按日趋势（2026年12月应有31天，只统计12月，忽略11月）
        ChartLogic.TrendStats decDaily = ChartLogic.buildDailyTrend(YearMonth.of(2026, 12), entries);
        check(decDaily.buckets.size() == 31, "december 31 buckets");
        check(decDaily.buckets.get(0).necessaryCents == 3000L && decDaily.buckets.get(0).count == 1, "dec 1");
        check(decDaily.buckets.get(5).necessaryCents == 0L
                && decDaily.buckets.get(5).unnecessaryCents == 5000L
                && decDaily.buckets.get(5).count == 2, "dec 6 stacked");
        check(decDaily.activePeriods == 2 && decDaily.maxTotalCents == 5000L
                && decDaily.averageActiveCents == 4000L, "daily trend stats");

        // 2月28天
        check(ChartLogic.buildDailyTrend(YearMonth.of(2026, 2), Collections.emptyList()).buckets.size() == 28,
                "february 28 days");

        // 按月趋势（同一年用 M月，跨年用 yy/M，连续补月）
        ChartLogic.TrendStats monthlySameYear = ChartLogic.buildMonthlyTrend(entries);
        check(monthlySameYear.buckets.size() == 2, "nov and dec 2026");
        check("11月".equals(monthlySameYear.buckets.get(0).shortLabel), "same year label 11月");
        check("12月".equals(monthlySameYear.buckets.get(1).shortLabel), "same year label 12月");

        List<LedgerEntry> crossYear = Arrays.asList(
                new LedgerEntry(1, 100L, 0, 1, LocalDate.of(2025, 11, 1), ""),
                new LedgerEntry(2, 200L, 0, 1, LocalDate.of(2026, 1, 1), "")
        );
        ChartLogic.TrendStats crossStats = ChartLogic.buildMonthlyTrend(crossYear);
        check(crossStats.buckets.size() == 3, "continuous fill across Dec 2025");
        check("25/11".equals(crossStats.buckets.get(0).shortLabel), "cross year label 25/11");
        check(crossStats.buckets.get(1).count == 0 && crossStats.buckets.get(1).totalCents == 0L,
                "filled empty month Dec 2025");

        // 超长跨度（>18个月）仅返回活跃月
        List<LedgerEntry> longSpan = Arrays.asList(
                new LedgerEntry(1, 100L, 0, 1, LocalDate.of(2024, 1, 1), ""),
                new LedgerEntry(2, 200L, 0, 1, LocalDate.of(2026, 12, 1), "")
        );
        check(ChartLogic.buildMonthlyTrend(longSpan).buckets.size() == 2,
                "long span (>18 months) returns active months only");
    }

    private static void testBudgetLogicAndBackup() {
        YearMonth dec = YearMonth.of(2026, 12);
        YearMonth jan = YearMonth.of(2027, 1);
        YearMonth nov = YearMonth.of(2026, 11);

        Map<String, Long> budgets = new LinkedHashMap<>();
        budgets.put(BudgetLogic.DEFAULT_KEY, 300000L); // 默认 ¥3000.00
        budgets.put("2026-12", 200000L);               // 12月单独 ¥2000.00
        budgets.put("2026-11", 0L);                    // 11月显式取消

        check(BudgetLogic.resolveEffectiveLimit(budgets, dec) == 200000L, "explicit monthly limit");
        check(BudgetLogic.resolveEffectiveLimit(budgets, jan) == 300000L, "fallback to DEFAULT");
        check(BudgetLogic.resolveEffectiveLimit(budgets, nov) == 0L, "explicit 0 cancels month without losing default");
        check(BudgetLogic.resolveEffectiveLimit(Collections.emptyMap(), dec) == 0L, "empty budgets returns 0");

        // 正常剩余（12月6日，剩余26天：200000 - 44000 = 156000，156000 / 26 = 6000）
        BudgetLogic.BudgetStatus ok = BudgetLogic.evaluate(
                200000L, 44000L, dec, LocalDate.of(2026, 12, 6));
        check(ok.enabled && !ok.overspent, "budget enabled and not overspent");
        check(ok.remainingCents == 156000L, "remaining 1560.00");
        check(ok.usedPercent == 22, "used 22%");
        check(ok.dailyAllowanceCents == 6000L, "daily allowance 60.00");

        // 刚好用完（100%）
        BudgetLogic.BudgetStatus exact = BudgetLogic.evaluate(
                200000L, 200000L, dec, LocalDate.of(2026, 12, 6));
        check(!exact.overspent && exact.remainingCents == 0L && exact.usedPercent == 100
                && exact.dailyAllowanceCents == 0L, "exact limit 100%");

        // 超支（负数剩余）
        BudgetLogic.BudgetStatus over = BudgetLogic.evaluate(
                200000L, 250000L, dec, LocalDate.of(2026, 12, 6));
        check(over.overspent && over.remainingCents == -50000L
                && over.usedPercent == 125 && over.dailyAllowanceCents == 0L, "overspent -500.00");

        // 过去月份日均为0，未来月份按整月天数均摊
        BudgetLogic.BudgetStatus past = BudgetLogic.evaluate(
                310000L, 10000L, nov, LocalDate.of(2026, 12, 6));
        check(past.dailyAllowanceCents == 0L, "past month daily allowance 0");
        BudgetLogic.BudgetStatus future = BudgetLogic.evaluate(
                310000L, 0L, jan, LocalDate.of(2026, 12, 6));
        check(future.dailyAllowanceCents == 10000L, "future month daily allowance");

        // 预览扣减：新增、同月修改差额、跨月移动
        check(BudgetLogic.previewAfterEdit(200000L, 50000L, 0L, 2500L) == 147500L,
                "preview new expense");
        check(BudgetLogic.previewAfterEdit(200000L, 50000L, 10000L, 2500L) == 157500L,
                "preview edit reduced expense in same month");
        check(BudgetLogic.previewAfterEdit(200000L, 50000L, 0L, 180000L) == -30000L,
                "preview overspend");

        // 备份含 budgets 往返与向后兼容
        List<LedgerEntry> entries = Collections.singletonList(
                new LedgerEntry(1L, 1200L, 0, LedgerEntry.NECESSITY_NECESSARY,
                        LocalDate.of(2026, 12, 8), "早餐"));
        String json = LedgerBackup.toJson(entries, budgets);
        LedgerBackup.BackupData restored = LedgerBackup.fromJsonFull(json);
        check(restored.entries.size() == 1 && restored.budgets.size() == 3, "backup with budgets size");
        check(restored.budgets.get(BudgetLogic.DEFAULT_KEY) == 300000L
                && restored.budgets.get("2026-12") == 200000L
                && restored.budgets.get("2026-11") == 0L, "backup budgets values preserved");

        LedgerBackup.BackupData noBudgets = LedgerBackup.fromJsonFull(
                "{\"version\":3,\"entries\":[{\"cents\":500,\"category\":0,\"necessity\":1,\"date\":\"2026-12-01\",\"note\":\"\"}]}");
        check(noBudgets.entries.size() == 1 && noBudgets.budgets.isEmpty(),
                "legacy v3 json without budgets loads cleanly");
        expectThrow(() -> LedgerBackup.fromJsonFull(
                "{\"version\":4,\"entries\":[],\"budgets\":{\"bad-key\":1000}}"),
                "invalid budget key rejected");

        // 必要与非必要拆分额度 + 日额度换算 + budgetSplits JSON 往返
        BudgetLogic.SplitLimit decSplit = BudgetLogic.SplitLimit.ofSplit(155000L, 62000L);
        check(decSplit.effectiveTotal() == 217000L && decSplit.hasSplit(), "split effective total");
        check(BudgetLogic.dailyNecessaryLimitCents(decSplit, dec) == 5000L, "dec daily necessary limit 50.00");
        check(BudgetLogic.dailyUnnecessaryLimitCents(decSplit, dec) == 2000L, "dec daily unnecessary limit 20.00");
        check(BudgetLogic.dailyLimitCents(10L, dec) == 1L, "positive small limit floors daily at 1 cent");

        Map<String, BudgetLogic.SplitLimit> splitMap = new LinkedHashMap<>();
        splitMap.put(BudgetLogic.DEFAULT_KEY, BudgetLogic.SplitLimit.ofSplit(120000L, 30000L));
        splitMap.put("2026-12", decSplit);
        splitMap.put("2026-11", BudgetLogic.SplitLimit.ofLegacyTotal(0L));
        check(BudgetLogic.resolveSplitLimit(splitMap, dec).necCents == 155000L, "split explicit month");
        check(BudgetLogic.resolveSplitLimit(splitMap, jan).necCents == 120000L, "split fallback default");
        check(!BudgetLogic.resolveSplitLimit(splitMap, nov).isEnabled(), "split explicit 0 override");

        BudgetLogic.SplitBudgetStatus splitEval = BudgetLogic.evaluateSplit(
                decSplit, 80000L, 60000L, 20000L, dec, LocalDate.of(2026, 12, 6));
        check(splitEval.necStatus.remainingCents == 95000L
                && splitEval.unnecStatus.remainingCents == 42000L
                && splitEval.dailyNecLimitCents == 5000L, "evaluateSplit calculates both buckets");

        String splitJson = LedgerBackup.toJson(entries, budgets, splitMap, null);
        LedgerBackup.BackupData restoredSplit = LedgerBackup.fromJsonFull(splitJson);
        check(restoredSplit.budgetSplits.size() == 3
                && restoredSplit.budgetSplits.get("2026-12").necCents == 155000L
                && restoredSplit.budgetSplits.get("2026-12").unnecCents == 62000L,
                "budgetSplits json roundtrip");
    }

    private static void testPetLogicAndBackup() {
        // 10 阶成长边界（0, 20, 60, 100, 160, 220, 300, 380, 460, 540）
        check(PetLogic.stageForExp(0) == PetLogic.Stage.KITTEN, "exp 0 -> Lv.1");
        check(PetLogic.stageForExp(19) == PetLogic.Stage.KITTEN, "exp 19 -> Lv.1");
        check(PetLogic.stageForExp(20) == PetLogic.Stage.BELL, "exp 20 -> Lv.2");
        check(PetLogic.stageForExp(59) == PetLogic.Stage.BELL, "exp 59 -> Lv.2");
        check(PetLogic.stageForExp(60) == PetLogic.Stage.SCARF, "exp 60 -> Lv.3");
        check(PetLogic.stageForExp(100) == PetLogic.Stage.BERET, "exp 100 -> Lv.4");
        check(PetLogic.stageForExp(160) == PetLogic.Stage.SCHOLAR, "exp 160 -> Lv.5");
        check(PetLogic.stageForExp(220) == PetLogic.Stage.STEWARD, "exp 220 -> Lv.6");
        check(PetLogic.stageForExp(300) == PetLogic.Stage.RANGER, "exp 300 -> Lv.7");
        check(PetLogic.stageForExp(380) == PetLogic.Stage.GENTLEMAN, "exp 380 -> Lv.8");
        check(PetLogic.stageForExp(460) == PetLogic.Stage.KING, "exp 460 -> Lv.9");
        check(PetLogic.stageForExp(540) == PetLogic.Stage.CELESTIAL
                && PetLogic.isMaxStage(PetLogic.Stage.CELESTIAL), "exp 540 -> Lv.10 max");
        check(PetLogic.nextStageMinExp(160) == 220 && PetLogic.nextStageMinExp(540) == 540,
                "nextStageMinExp across 10 levels");

        // 新用户提高难度，初始 0 鱼干 0 经验
        LocalDate d1 = LocalDate.of(2026, 12, 1);
        LocalDate d2 = LocalDate.of(2026, 12, 2);
        YearMonth dec = YearMonth.of(2026, 12);
        PetLogic.PetState seeded = PetLogic.seedInitialState(Arrays.asList(
                new LedgerEntry(1, 1000L, 0, 1, d1, "a"),
                new LedgerEntry(2, 3000L, 1, 0, d2, "c")
        ), dec);
        check(seeded.fish == 0 && seeded.exp == 0 && "2026-12".equals(seeded.activeMonth)
                && PetLogic.DEFAULT_NAME.equals(seeded.name),
                "harder initial start: 0 fish 0 exp");

        // 每日必要额度奖励机制：每日至多 +1，严格小于日额度且有记账，超时自动收回
        LocalDate today = LocalDate.of(2026, 12, 8);
        long dailyNecLimit = 5000L; // 每日必要额度 50 元
        PetLogic.RewardResult noLimit = PetLogic.reconcileDailyNecessaryReward(
                seeded, 0L, 1000L, 1, today);
        check(noLimit.fishEarned == 0 && noLimit.updatedState.fish == 0,
                "no necessary budget -> 0 fish");

        PetLogic.RewardResult noEntries = PetLogic.reconcileDailyNecessaryReward(
                seeded, dailyNecLimit, 0L, 0, today);
        check(noEntries.fishEarned == 0, "0 entries today -> 0 fish");

        PetLogic.RewardResult equalLimit = PetLogic.reconcileDailyNecessaryReward(
                seeded, dailyNecLimit, 5000L, 1, today);
        check(equalLimit.fishEarned == 0, "equal to daily necessary limit -> 0 fish (strict <)");

        PetLogic.RewardResult earned = PetLogic.reconcileDailyNecessaryReward(
                seeded, dailyNecLimit, 3500L, 1, today);
        check(earned.fishEarned == 1 && earned.updatedState.fish == 1
                && earned.updatedState.totalFish == 1
                && today.toString().equals(earned.updatedState.dailyEntriesDate),
                "below daily necessary limit with entry -> +1 fish");

        PetLogic.RewardResult repeatSameDay = PetLogic.reconcileDailyNecessaryReward(
                earned.updatedState, dailyNecLimit, 4000L, 2, today);
        check(repeatSameDay.fishEarned == 0 && repeatSameDay.updatedState.fish == 1,
                "second entry below limit still capped at +1/day");

        // 后续记账超出每日必要额度 -> 收回今日已发放鱼干
        PetLogic.RewardResult revokedUnfed = PetLogic.reconcileDailyNecessaryReward(
                repeatSameDay.updatedState, dailyNecLimit, 6000L, 3, today);
        check(revokedUnfed.fishEarned == -1 && revokedUnfed.updatedState.fish == 0
                && revokedUnfed.updatedState.totalFish == 0
                && revokedUnfed.updatedState.dailyEntriesDate.isEmpty(),
                "exceeding daily limit later revokes provisional +1 fish");

        // 若已经提前喂掉今日鱼干后再记超标账，同样扣除对应经验防止刷分
        PetLogic.RewardResult fedToday = PetLogic.feed(earned.updatedState);
        check(fedToday.leveledUp && fedToday.newStage == PetLogic.Stage.BELL
                && fedToday.updatedState.exp == 20 && fedToday.updatedState.fish == 0,
                "feed 1 fish promotes Lv.1 -> Lv.2");
        PetLogic.RewardResult revokedFed = PetLogic.reconcileDailyNecessaryReward(
                fedToday.updatedState, dailyNecLimit, 5500L, 2, today);
        check(revokedFed.fishEarned == -1 && revokedFed.expEarned == -20
                && revokedFed.updatedState.exp == 0 && revokedFed.updatedState.fedCount == 0
                && revokedFed.newStage == PetLogic.Stage.KITTEN,
                "revoking already-fed today fish reverts +20 EXP exploit");

        // 月初等级重置机制：同月保留，跨月重置 exp=0, fish=0 (Lv.1)，保留昵称与历史总鱼干/次数
        PetLogic.PetState midDec = new PetLogic.PetState(
                "团子", 2, 15, 310, 15, 9, "2026-12-20", "2026-12-20", 1, "2026-12");
        PetLogic.ResetResult sameMonth = PetLogic.resetIfNewMonth(midDec, dec);
        check(!sameMonth.didReset && sameMonth.state.exp == 310 && sameMonth.state.fish == 2,
                "same month preserves exp and fish");

        YearMonth jan = YearMonth.of(2027, 1);
        PetLogic.ResetResult newMonth = PetLogic.resetIfNewMonth(midDec, jan);
        check(newMonth.didReset && newMonth.previousLevel == 7
                && newMonth.state.exp == 0 && newMonth.state.fish == 0
                && PetLogic.stageForExp(newMonth.state.exp) == PetLogic.Stage.KITTEN
                && "团子".equals(newMonth.state.name)
                && newMonth.state.totalFish == 15
                && newMonth.state.fedCount == 15
                && "2027-01".equals(newMonth.state.activeMonth),
                "month rollover resets cat level to Lv.1 while preserving lifetime stats");

        // 旧版未带 activeMonth 的状态跨月同样触发月初重置
        PetLogic.PetState legacyState = new PetLogic.PetState(
                "团子", 3, 12, 180, 9, 4, "2026-12-30", "2026-12-30", 1, "");
        PetLogic.ResetResult legacyRollover = PetLogic.resetIfNewMonth(legacyState, jan);
        check(legacyRollover.didReset && legacyRollover.state.exp == 0
                && "2027-01".equals(legacyRollover.state.activeMonth),
                "legacy state without activeMonth resets on new month");

        // 喂食 0 鱼干拦截与情绪状态覆盖
        PetLogic.PetState zeroFish = new PetLogic.PetState("团子", 0, 10, 85, 2, 2, "", "", 0, "2026-12");
        expectThrow(() -> PetLogic.feed(zeroFish), "zero fish rejected");

        BudgetLogic.BudgetStatus okBudget = BudgetLogic.evaluate(200000L, 50000L, dec, today);
        BudgetLogic.BudgetStatus overBudget = BudgetLogic.evaluate(200000L, 220000L, dec, today);
        check(PetLogic.evaluateMood(okBudget, 1, false) == PetLogic.Mood.ECSTATIC, "<=60% budget + checkin -> ECSTATIC");
        BudgetLogic.BudgetStatus midBudget = BudgetLogic.evaluate(200000L, 140000L, dec, today);
        check(PetLogic.evaluateMood(midBudget, 1, false) == PetLogic.Mood.HAPPY, "70% budget + checkin -> HAPPY");
        check(PetLogic.evaluateMood(midBudget, 0, false) == PetLogic.Mood.SLEEPY, "0 entries today -> SLEEPY");
        BudgetLogic.BudgetStatus tightBudget = BudgetLogic.evaluate(200000L, 180000L, dec, today);
        check(PetLogic.evaluateMood(tightBudget, 1, false) == PetLogic.Mood.NERVOUS, ">=85% budget -> NERVOUS");
        check(PetLogic.evaluateMood(overBudget, 1, false) == PetLogic.Mood.DIZZY, "overspent -> DIZZY");
        check(PetLogic.evaluateMood(overBudget, 1, true) == PetLogic.Mood.ECSTATIC, "recent interact -> ECSTATIC");

        // 含 pet (activeMonth, costumeOverride) 与 budgetSplits 的备份 JSON 往返
        LedgerEntry necFood = new LedgerEntry(1, 1500L, 0, LedgerEntry.NECESSITY_NECESSARY, today, "午饭");
        PetLogic.PetState samplePet = new PetLogic.PetState(
                "团子", 2, 12, 160, 8, 5, today.toString(), today.toString(), 1, "2026-12", "DONGZHI");
        String jsonWithPet = LedgerBackup.toJson(
                Collections.singletonList(necFood),
                Collections.singletonMap(BudgetLogic.DEFAULT_KEY, 217000L),
                Collections.singletonMap(BudgetLogic.DEFAULT_KEY, BudgetLogic.SplitLimit.ofSplit(155000L, 62000L)),
                samplePet);
        LedgerBackup.BackupData full = LedgerBackup.fromJsonFull(jsonWithPet);
        check(full.pet != null && "团子".equals(full.pet.name)
                && full.pet.exp == 160 && full.pet.fish == 2 && full.pet.fedCount == 8
                && "2026-12".equals(full.pet.activeMonth)
                && "DONGZHI".equals(full.pet.costumeOverride)
                && full.budgetSplits.get(BudgetLogic.DEFAULT_KEY).necCents == 155000L,
                "backup roundtrip preserves pet activeMonth, costumeOverride and split budgets");
        LedgerBackup.BackupData noPet = LedgerBackup.fromJsonFull(
                "{\"version\":4,\"entries\":[],\"budgets\":{}}");
        check(noPet.pet == null && noPet.budgetSplits.isEmpty(),
                "legacy v4 json without pet or splits parses cleanly");
    }

    private static void testFestivalLogicAndCostumes() {
        // 完整 49 套装扮目录校验（24 节气 + 25 节日）
        FestivalLogic.Costume[] all = FestivalLogic.Costume.values();
        check(all.length == 49, "total 49 festival & solar-term costumes");
        check(FestivalLogic.costumesByCategory(FestivalLogic.Category.SOLAR_TERM).size() == 24,
                "24 solar terms");
        check(FestivalLogic.costumesByCategory(FestivalLogic.Category.FESTIVAL).size() == 25,
                "25 festivals");
        for (FestivalLogic.Costume c : all) {
            check(FestivalLogic.byId(c.id) == c, "byId resolves " + c.id);
        }

        // 2026 年节气精确校验
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 2, 4)) == FestivalLogic.Costume.LICHUN,
                "2026 Lichun");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 4, 5)) == FestivalLogic.Costume.QINGMING,
                "2026 Qingming");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 6, 21)) == FestivalLogic.Costume.XIAZHI,
                "2026 Xiazhi");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 9, 23)) == FestivalLogic.Costume.QIUFEN,
                "2026 Qiufen");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 12, 7)) == FestivalLogic.Costume.DAXUE,
                "2026 Daxue");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 12, 22)) == FestivalLogic.Costume.DONGZHI,
                "2026 Dongzhi");
        check(FestivalLogic.solarTermForDate(LocalDate.of(2026, 12, 9)) == null,
                "non solar-term day returns null");

        // 2025-2027 农历节日及 2025 闰六月验证
        FestivalLogic.LunarDate leap2025 = FestivalLogic.toLunar(LocalDate.of(2025, 7, 25));
        check(leap2025 != null && leap2025.year == 2025 && leap2025.month == 6
                && leap2025.day == 1 && leap2025.isLeap, "2025-07-25 is leap 6/1");
        check(FestivalLogic.festivalForDate(LocalDate.of(2025, 5, 31)) == FestivalLogic.Costume.DRAGON_BOAT,
                "2025 Dragon Boat");
        check(FestivalLogic.festivalForDate(LocalDate.of(2025, 10, 6)) == FestivalLogic.Costume.MID_AUTUMN,
                "2025 Mid Autumn");

        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 2, 16)) == FestivalLogic.Costume.CHUXI,
                "2026 Chuxi");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 2, 17)) == FestivalLogic.Costume.SPRING_FESTIVAL,
                "2026 Spring Festival day 1");
        check(FestivalLogic.resolveForDate(LocalDate.of(2026, 2, 18)) == FestivalLogic.Costume.SPRING_FESTIVAL
                && FestivalLogic.resolveAllForDate(LocalDate.of(2026, 2, 18)).size() == 2,
                "Spring Festival day 2 prioritizes festival over Yushui");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 3, 3)) == FestivalLogic.Costume.LANTERN_FESTIVAL,
                "2026 Lantern Festival");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 6, 19)) == FestivalLogic.Costume.DRAGON_BOAT,
                "2026 Dragon Boat");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 8, 19)) == FestivalLogic.Costume.QIXI,
                "2026 Qixi");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 9, 25)) == FestivalLogic.Costume.MID_AUTUMN,
                "2026 Mid Autumn");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 10, 18)) == FestivalLogic.Costume.DOUBLE_NINTH,
                "2026 Double Ninth");
        check(FestivalLogic.festivalForDate(LocalDate.of(2027, 1, 15)) == FestivalLogic.Costume.LABA,
                "2027 Laba");
        check(FestivalLogic.festivalForDate(LocalDate.of(2027, 1, 30)) == FestivalLogic.Costume.XIAONIAN,
                "2027 Xiaonian");
        check(FestivalLogic.festivalForDate(LocalDate.of(2027, 2, 5)) == FestivalLogic.Costume.CHUXI,
                "2027 Chuxi (29-day 12th lunar month)");
        check(FestivalLogic.festivalForDate(LocalDate.of(2027, 2, 6)) == FestivalLogic.Costume.SPRING_FESTIVAL,
                "2027 Spring Festival");

        // 公历与浮动节日
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 1, 1)) == FestivalLogic.Costume.NEW_YEAR,
                "2026 New Year");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 2, 14)) == FestivalLogic.Costume.VALENTINE,
                "2026 Valentine");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 5, 10)) == FestivalLogic.Costume.MOTHERS_DAY,
                "2026 Mothers Day (2nd Sun of May)");
        check(FestivalLogic.resolveAllForDate(LocalDate.of(2026, 6, 21))
                .containsAll(Arrays.asList(FestivalLogic.Costume.FATHERS_DAY, FestivalLogic.Costume.XIAZHI)),
                "2026-06-21 includes both Fathers Day and Xiazhi");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 10, 31)) == FestivalLogic.Costume.HALLOWEEN,
                "2026 Halloween");
        check(FestivalLogic.festivalForDate(LocalDate.of(2026, 12, 25)) == FestivalLogic.Costume.CHRISTMAS,
                "2026 Christmas");

        // 自动跟随、试穿覆盖、下次节日倒计时及跨月重置保留偏好
        LocalDate regularDay = LocalDate.of(2026, 12, 9);
        FestivalLogic.ActiveCostume autoNone = FestivalLogic.resolveActiveCostume("", regularDay);
        check(autoNone.costume == null && !autoNone.isOverride, "regular day auto has no costume");
        FestivalLogic.ActiveCostume autoTerm = FestivalLogic.resolveActiveCostume("", LocalDate.of(2026, 12, 22));
        check(autoTerm.costume == FestivalLogic.Costume.DONGZHI && !autoTerm.isOverride,
                "Dongzhi day auto equips DONGZHI");
        FestivalLogic.ActiveCostume manualTry = FestivalLogic.resolveActiveCostume("MID_AUTUMN", regularDay);
        check(manualTry.costume == FestivalLogic.Costume.MID_AUTUMN && manualTry.isOverride,
                "manual override wears MID_AUTUMN");

        FestivalLogic.NextOccasion nextOcc = FestivalLogic.findNextOccasion(regularDay);
        check(nextOcc != null && nextOcc.costume == FestivalLogic.Costume.DONGZHI && nextOcc.daysUntil == 13,
                "2026-12-09 next occasion is DONGZHI in 13 days");

        PetLogic.PetState dressed = PetLogic.withCostumeOverride(
                new PetLogic.PetState("团子", 2, 10, 120, 6, 3, "2026-12-09", "2026-12-09", 1, "2026-12", ""),
                "SPRING_FESTIVAL");
        check("SPRING_FESTIVAL".equals(dressed.costumeOverride), "withCostumeOverride sets valid ID");
        check(PetLogic.withCostumeOverride(dressed, "UNKNOWN_ID").costumeOverride.isEmpty(),
                "invalid override resets to empty");
        PetLogic.ResetResult janReset = PetLogic.resetIfNewMonth(dressed, YearMonth.of(2027, 1));
        check(janReset.didReset && janReset.state.exp == 0
                && "SPRING_FESTIVAL".equals(janReset.state.costumeOverride),
                "month rollover resets level but preserves costumeOverride");
    }

    private static void testMultiSpeciesSettingsAndCsv() {
        // 5 种电子宠物枚举及称号映射
        PetLogic.Species[] allSpecies = PetLogic.Species.values();
        check(allSpecies.length == 5, "5 pet species available");
        check(PetLogic.Species.fromId("SHIBA") == PetLogic.Species.SHIBA, "fromId SHIBA");
        check(PetLogic.Species.fromId("UNKNOWN") == PetLogic.Species.CAT, "invalid species falls back to CAT");
        check("奶团小奶猫".equals(PetLogic.Stage.KITTEN.titleFor(PetLogic.Species.CAT)), "CAT Lv.1 title");
        check("奶团小柴犬".equals(PetLogic.Stage.KITTEN.titleFor(PetLogic.Species.SHIBA)), "SHIBA Lv.1 title");
        check("星辰招财兔神".equals(PetLogic.Stage.CELESTIAL.titleFor(PetLogic.Species.RABBIT)), "RABBIT Lv.10 title");

        PetLogic.PetState catDefault = new PetLogic.PetState(
                "小橘", 2, 10, 120, 6, 3, "2026-12-09", "2026-12-09", 1, "2026-12", "DONGZHI", "CAT", true);
        PetLogic.PetState toShiba = PetLogic.withSpecies(catDefault, PetLogic.Species.SHIBA);
        check("SHIBA".equals(toShiba.species) && "柴柴".equals(toShiba.name),
                "switching species updates unmodified default name");

        PetLogic.PetState customNamed = new PetLogic.PetState(
                "大福", 2, 10, 120, 6, 3, "2026-12-09", "2026-12-09", 1, "2026-12", "", "CAT", true);
        PetLogic.PetState toPanda = PetLogic.withSpecies(customNamed, PetLogic.Species.RED_PANDA);
        check("RED_PANDA".equals(toPanda.species) && "大福".equals(toPanda.name),
                "switching species preserves custom name");

        PetLogic.PetState hiddenPanda = PetLogic.withEnabled(toPanda, false);
        check(!hiddenPanda.enabled, "withEnabled disables home pet display");
        PetLogic.ResetResult rollHidden = PetLogic.resetIfNewMonth(hiddenPanda, YearMonth.of(2027, 1));
        check(rollHidden.didReset && !rollHidden.state.enabled
                && "RED_PANDA".equals(rollHidden.state.species),
                "month rollover preserves species and enabled flag");

        // v8 JSON 往返保存 species 与 enabled
        LedgerEntry sampleEntry = new LedgerEntry(
                1L, 2550L, LedgerEntry.CATEGORY_FOOD, LedgerEntry.NECESSITY_NECESSARY,
                LocalDate.of(2026, 12, 9), "午餐,含\"双引号\"");
        String v8Json = LedgerBackup.toJson(
                Collections.singletonList(sampleEntry),
                Collections.singletonMap(BudgetLogic.DEFAULT_KEY, 200000L),
                Collections.emptyMap(),
                hiddenPanda);
        LedgerBackup.BackupData restoredV8 = LedgerBackup.fromJsonFull(v8Json);
        check(restoredV8.pet != null
                && "RED_PANDA".equals(restoredV8.pet.species)
                && !restoredV8.pet.enabled,
                "v8 backup roundtrip preserves pet species and enabled flag");

        // 旧版 v4/v5 无 species/enabled 的 pet JSON 向后兼容
        LedgerBackup.BackupData legacyPet = LedgerBackup.fromJsonFull(
                "{\"version\":5,\"entries\":[],\"pet\":{\"name\":\"团子\",\"fish\":1,\"totalFish\":1,\"exp\":20,\"fedCount\":1,\"petCount\":0}}");
        check(legacyPet.pet != null
                && "CAT".equals(legacyPet.pet.species)
                && legacyPet.pet.enabled,
                "legacy pet json defaults to CAT and enabled=true");

        // CSV 导出校验：UTF-8 BOM、表头、RFC4180 转义及防公式注入
        LedgerEntry formulaEntry = new LedgerEntry(
                2L, 990L, LedgerEntry.CATEGORY_OTHER, LedgerEntry.NECESSITY_UNNECESSARY,
                LocalDate.of(2026, 12, 8), "=SUM(A1)");
        String csv = LedgerBackup.toCsv(Arrays.asList(sampleEntry, formulaEntry));
        check(csv.startsWith("\uFEFF日期,分类,消费性质,金额(元),备注\r\n"), "CSV starts with BOM and header");
        check(csv.contains("2026-12-09,饮食,必要,25.50,\"午餐,含\"\"双引号\"\"\"\r\n"),
                "CSV escapes comma and quotes");
        check(csv.contains("2026-12-08,其他,非必要,9.90,'=SUM(A1)\r\n"),
                "CSV neutralizes formula prefix");
    }

    public static void main(String[] args) {
        testLedgerEntryValidation();
        testEditorNecessityStateMachine();
        testSummaryAndFiltering();
        testReminderTime();
        testBackupSerializationAndParsing();
        testChartLogic();
        testBudgetLogicAndBackup();
        testPetLogicAndBackup();
        testFestivalLogicAndCostumes();
        testMultiSpeciesSettingsAndCsv();
        System.out.println("ALL TESTS PASSED (" + passed + " assertions)");
    }
}
