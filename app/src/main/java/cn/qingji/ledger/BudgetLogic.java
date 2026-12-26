package cn.qingji.ledger;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

/**
 * 反记账（月度限额花销自动扣减）纯计算逻辑层。
 */
public final class BudgetLogic {

    public static final String DEFAULT_KEY = "DEFAULT";

    /**
     * 月度拆分限额：支持必要额度与非必要额度独立配置，并向后兼容旧版单总额。
     */
    public static final class SplitLimit {
        public final long totalCents;
        public final long necCents;
        public final long unnecCents;

        public SplitLimit(long totalCents, long necCents, long unnecCents) {
            this.totalCents = Math.max(0L, totalCents);
            this.necCents = Math.max(0L, necCents);
            this.unnecCents = Math.max(0L, unnecCents);
        }

        public static SplitLimit ofLegacyTotal(long totalCents) {
            return new SplitLimit(Math.max(0L, totalCents), 0L, 0L);
        }

        public static SplitLimit ofSplit(long necCents, long unnecCents) {
            long n = Math.max(0L, necCents);
            long u = Math.max(0L, unnecCents);
            return new SplitLimit(n + u, n, u);
        }

        public boolean hasSplit() {
            return necCents > 0L || unnecCents > 0L;
        }

        public long effectiveTotal() {
            return hasSplit() ? (necCents + unnecCents) : totalCents;
        }

        public boolean isEnabled() {
            return effectiveTotal() > 0L;
        }
    }

    /**
     * 解析某个月份的“当月有效拆分限额”（本月专属优先，包括显式 0 清除，否则回退 DEFAULT 全局默认）。
     */
    public static SplitLimit resolveSplitLimit(Map<String, SplitLimit> budgets, YearMonth month) {
        if (budgets == null || budgets.isEmpty()) {
            return SplitLimit.ofLegacyTotal(0L);
        }
        if (month != null) {
            SplitLimit specific = budgets.get(month.toString());
            if (specific != null) {
                return specific;
            }
        }
        SplitLimit fallback = budgets.get(DEFAULT_KEY);
        return fallback != null ? fallback : SplitLimit.ofLegacyTotal(0L);
    }

    /**
     * 按当月天数换算每日预算限额（分）。月限额 > 0 时保底 1 分，避免小数向下舍为 0。
     */
    public static long dailyLimitCents(long monthlyCents, YearMonth month) {
        if (monthlyCents <= 0L || month == null) {
            return 0L;
        }
        int days = Math.max(1, month.lengthOfMonth());
        return Math.max(1L, monthlyCents / days);
    }

    public static long dailyNecessaryLimitCents(SplitLimit limit, YearMonth month) {
        if (limit == null || limit.necCents <= 0L) {
            return 0L;
        }
        return dailyLimitCents(limit.necCents, month);
    }

    public static long dailyUnnecessaryLimitCents(SplitLimit limit, YearMonth month) {
        if (limit == null || limit.unnecCents <= 0L) {
            return 0L;
        }
        return dailyLimitCents(limit.unnecCents, month);
    }

    /**
     * 拆分限额综合评估结果：同时包含总预算、必要预算、非必要预算与对应每日额度。
     */
    public static final class SplitBudgetStatus {
        public final SplitLimit limit;
        public final BudgetStatus totalStatus;
        public final BudgetStatus necStatus;
        public final BudgetStatus unnecStatus;
        public final long dailyNecLimitCents;
        public final long dailyUnnecLimitCents;

        public SplitBudgetStatus(
                SplitLimit limit,
                BudgetStatus totalStatus,
                BudgetStatus necStatus,
                BudgetStatus unnecStatus,
                long dailyNecLimitCents,
                long dailyUnnecLimitCents) {
            this.limit = limit;
            this.totalStatus = totalStatus;
            this.necStatus = necStatus;
            this.unnecStatus = unnecStatus;
            this.dailyNecLimitCents = dailyNecLimitCents;
            this.dailyUnnecLimitCents = dailyUnnecLimitCents;
        }
    }

    /**
     * 综合评估指定月份的总预算、必要支出预算与非必要支出预算。
     */
    public static SplitBudgetStatus evaluateSplit(
            SplitLimit limit,
            long totalSpentCents,
            long necSpentCents,
            long unnecSpentCents,
            YearMonth month,
            LocalDate today) {
        SplitLimit safe = limit != null ? limit : SplitLimit.ofLegacyTotal(0L);
        BudgetStatus totalStatus = evaluate(safe.effectiveTotal(), totalSpentCents, month, today);
        BudgetStatus necStatus = evaluate(safe.necCents, necSpentCents, month, today);
        BudgetStatus unnecStatus = evaluate(safe.unnecCents, unnecSpentCents, month, today);
        long dailyNec = dailyNecessaryLimitCents(safe, month);
        long dailyUnnec = dailyUnnecessaryLimitCents(safe, month);
        return new SplitBudgetStatus(safe, totalStatus, necStatus, unnecStatus, dailyNec, dailyUnnec);
    }

    private BudgetLogic() {
    }

    /**
     * 单月限额与剩余可用额度评估结果。
     */
    public static final class BudgetStatus {
        public final long limitCents;
        public final long spentCents;
        public final long remainingCents;
        public final boolean enabled;
        public final boolean overspent;
        public final int usedPercent;
        public final float progressRatio;
        public final long dailyAllowanceCents;

        public BudgetStatus(
                long limitCents,
                long spentCents,
                long remainingCents,
                boolean enabled,
                boolean overspent,
                int usedPercent,
                float progressRatio,
                long dailyAllowanceCents) {
            this.limitCents = limitCents;
            this.spentCents = spentCents;
            this.remainingCents = remainingCents;
            this.enabled = enabled;
            this.overspent = overspent;
            this.usedPercent = usedPercent;
            this.progressRatio = progressRatio;
            this.dailyAllowanceCents = dailyAllowanceCents;
        }
    }

    /**
     * 解析指定月份实际生效的限额（优先月份独立设置，其次回退 DEFAULT；显式 0 表示该月已取消限额）。
     */
    public static long resolveEffectiveLimit(Map<String, Long> budgets, YearMonth month) {
        if (budgets == null || month == null) {
            return 0L;
        }
        Long monthly = budgets.get(month.toString());
        if (monthly != null) {
            return Math.max(0L, monthly);
        }
        Long fallback = budgets.get(DEFAULT_KEY);
        return fallback != null ? Math.max(0L, fallback) : 0L;
    }

    /**
     * 评估指定月份的限额使用与剩余情况。
     */
    public static BudgetStatus evaluate(
            long limitCents, long spentCents, YearMonth month, LocalDate today) {
        if (limitCents <= 0L) {
            return new BudgetStatus(0L, spentCents, 0L, false, false, 0, 0f, 0L);
        }
        long remaining = limitCents - spentCents;
        boolean overspent = remaining < 0L;
        int usedPercent = (int) Math.round(spentCents * 100.0 / limitCents);
        float progressRatio = (float) Math.max(0.0, Math.min(1.0, (double) spentCents / limitCents));

        long dailyAllowance = 0L;
        if (remaining > 0L && month != null) {
            if (today == null || YearMonth.from(today).equals(month)) {
                int dayOfMonth = (today != null) ? today.getDayOfMonth() : 1;
                int remainingDays = month.lengthOfMonth() - dayOfMonth + 1;
                if (remainingDays > 0) {
                    dailyAllowance = remaining / remainingDays;
                }
            } else if (month.isAfter(YearMonth.from(today))) {
                dailyAllowance = remaining / month.lengthOfMonth();
            }
        }
        return new BudgetStatus(
                limitCents,
                spentCents,
                remaining,
                true,
                overspent,
                usedPercent,
                progressRatio,
                dailyAllowance);
    }

    /**
     * 预览新增或修改一笔账单后目标月份的预计剩余额度（负数代表将超支）。
     */
    public static long previewAfterEdit(
            long limitCents,
            long targetMonthSpentCents,
            long oldEntryCentsInTargetMonth,
            long newEntryCents) {
        long projectedSpent = targetMonthSpentCents - oldEntryCentsInTargetMonth + newEntryCents;
        return limitCents - projectedSpent;
    }
}
