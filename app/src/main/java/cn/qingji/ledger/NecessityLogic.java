package cn.qingji.ledger;

import java.time.LocalDate;
import java.util.List;

/**
 * 消费性质（必要 / 非必要）的联动规则、筛选与总账单汇总纯逻辑层。
 */
public final class NecessityLogic {

    private NecessityLogic() {
    }

    /**
     * 编辑弹窗中分类与消费性质的联动状态。
     */
    public static final class EditorState {
        public int category;
        public int necessity;
        public boolean manual;
        public boolean editingExisting;

        public EditorState(int category, int necessity, boolean manual, boolean editingExisting) {
            this.category = category;
            this.necessity = necessity;
            this.manual = manual;
            this.editingExisting = editingExisting;
        }
    }

    /**
     * 账单汇总统计结果（月度或全部历史）。
     */
    public static final class Summary {
        public final long totalCents;
        public final int totalCount;
        public final long todayCents;
        public final long[] categoryCents;
        public final long necessaryCents;
        public final int necessaryCount;
        public final long unnecessaryCents;
        public final int unnecessaryCount;
        public final int necessaryPercent;
        public final int unnecessaryPercent;

        public Summary(
                long totalCents,
                int totalCount,
                long todayCents,
                long[] categoryCents,
                long necessaryCents,
                int necessaryCount,
                long unnecessaryCents,
                int unnecessaryCount,
                int necessaryPercent,
                int unnecessaryPercent) {
            this.totalCents = totalCents;
            this.totalCount = totalCount;
            this.todayCents = todayCents;
            this.categoryCents = categoryCents;
            this.necessaryCents = necessaryCents;
            this.necessaryCount = necessaryCount;
            this.unnecessaryCents = unnecessaryCents;
            this.unnecessaryCount = unnecessaryCount;
            this.necessaryPercent = necessaryPercent;
            this.unnecessaryPercent = unnecessaryPercent;
        }
    }

    /**
     * 新建账单时初始化分类与消费性质：饮食默认预选“必要”，其他分类默认未选。
     */
    public static EditorState initForNew(int initialCategory) {
        int safeCat = (initialCategory >= 0 && initialCategory < LedgerEntry.CATEGORIES.length)
                ? initialCategory
                : LedgerEntry.CATEGORY_FOOD;
        int initialNecessity = (safeCat == LedgerEntry.CATEGORY_FOOD)
                ? LedgerEntry.NECESSITY_NECESSARY
                : LedgerEntry.NECESSITY_UNSET;
        return new EditorState(safeCat, initialNecessity, false, false);
    }

    /**
     * 编辑已有账单时初始化：回填已保存的分类与消费性质。
     */
    public static EditorState initForEdit(LedgerEntry entry) {
        return new EditorState(entry.category, entry.necessity, true, true);
    }

    /**
     * 切换大分类时的联动规则：
     * 1) 切到“饮食”时自动预选“必要”（仍允许后续手动改为“非必要”）；
     * 2) 切到非饮食分类时，若用户尚未手动选过，则清除默认带入，要求必选；
     * 3) 若用户已手动选过或正在编辑旧账单，在非饮食分类间切换保留当前选择。
     */
    public static void selectCategory(EditorState state, int newCategory) {
        if (newCategory < 0 || newCategory >= LedgerEntry.CATEGORIES.length) {
            return;
        }
        if (newCategory == state.category) {
            return;
        }
        state.category = newCategory;
        if (newCategory == LedgerEntry.CATEGORY_FOOD) {
            state.necessity = LedgerEntry.NECESSITY_NECESSARY;
            state.manual = false;
        } else if (!state.editingExisting && !state.manual) {
            state.necessity = LedgerEntry.NECESSITY_UNSET;
        }
    }

    /**
     * 用户手动点击“必要”或“非必要”。
     */
    public static void selectNecessity(EditorState state, int necessity) {
        if (necessity == LedgerEntry.NECESSITY_NECESSARY
                || necessity == LedgerEntry.NECESSITY_UNNECESSARY) {
            state.necessity = necessity;
            state.manual = true;
        }
    }

    /**
     * 计算指定账单列表的总支出、分类支出及必要/非必要总账单统计。
     */
    public static Summary summarize(List<LedgerEntry> entries, LocalDate today) {
        long totalCents = 0L;
        long todayCents = 0L;
        long[] categoryCents = new long[LedgerEntry.CATEGORIES.length];
        long necessaryCents = 0L;
        int necessaryCount = 0;
        long unnecessaryCents = 0L;
        int unnecessaryCount = 0;

        for (LedgerEntry entry : entries) {
            totalCents += entry.cents;
            categoryCents[entry.category] += entry.cents;
            if (today != null && entry.date.equals(today)) {
                todayCents += entry.cents;
            }
            if (entry.isNecessary()) {
                necessaryCents += entry.cents;
                necessaryCount++;
            } else {
                unnecessaryCents += entry.cents;
                unnecessaryCount++;
            }
        }

        int necessaryPercent = 0;
        int unnecessaryPercent = 0;
        if (totalCents > 0L) {
            necessaryPercent = (int) Math.round(necessaryCents * 100.0 / totalCents);
            unnecessaryPercent = 100 - necessaryPercent;
        }

        return new Summary(
                totalCents,
                entries.size(),
                todayCents,
                categoryCents,
                necessaryCents,
                necessaryCount,
                unnecessaryCents,
                unnecessaryCount,
                necessaryPercent,
                unnecessaryPercent);
    }

    /**
     * 判断账单是否符合分类与消费性质组合筛选条件（-1 表示全部）。
     */
    public static boolean matches(LedgerEntry entry, int categoryFilter, int necessityFilter) {
        boolean categoryOk = categoryFilter == -1 || entry.category == categoryFilter;
        boolean necessityOk = necessityFilter == -1 || entry.necessity == necessityFilter;
        return categoryOk && necessityOk;
    }
}
