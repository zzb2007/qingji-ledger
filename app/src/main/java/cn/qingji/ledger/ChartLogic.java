package cn.qingji.ledger;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 图表统计数据聚合纯逻辑层（支持环形占比图与按日/按月堆叠柱状趋势图）。
 */
public final class ChartLogic {

    public static final int NECESSARY_COLOR = 0xFF42735C;
    public static final int NECESSARY_SOFT = 0xFFE5EFEA;
    public static final int UNNECESSARY_COLOR = 0xFFB5492B;
    public static final int UNNECESSARY_SOFT = 0xFFFFEADD;

    private static final int[] CATEGORY_TINT = {0xFFB9502A, 0xFF71608E, 0xFF42735C, 0xFF4F698D};
    private static final int[] CATEGORY_SOFT = {0xFFFFEADD, 0xFFEDEAF8, 0xFFE5EFEA, 0xFFE7EDF7};

    private ChartLogic() {
    }

    /**
     * 环形图单个扇区数据。
     */
    public static final class DonutSlice {
        public final int key;
        public final String label;
        public final long cents;
        public final int count;
        public final int percent;
        public final int color;
        public final int softColor;

        public DonutSlice(
                int key,
                String label,
                long cents,
                int count,
                int percent,
                int color,
                int softColor) {
            this.key = key;
            this.label = label;
            this.cents = cents;
            this.count = count;
            this.percent = percent;
            this.color = color;
            this.softColor = softColor;
        }
    }

    /**
     * 趋势柱状图单个时间桶（单日或单月）。
     */
    public static final class TrendBucket {
        public final String shortLabel;
        public final String fullLabel;
        public final LocalDate day;
        public final YearMonth yearMonth;
        public final long necessaryCents;
        public final long unnecessaryCents;
        public final long totalCents;
        public final int count;

        public TrendBucket(
                String shortLabel,
                String fullLabel,
                LocalDate day,
                YearMonth yearMonth,
                long necessaryCents,
                long unnecessaryCents,
                int count) {
            this.shortLabel = shortLabel;
            this.fullLabel = fullLabel;
            this.day = day;
            this.yearMonth = yearMonth;
            this.necessaryCents = necessaryCents;
            this.unnecessaryCents = unnecessaryCents;
            this.totalCents = necessaryCents + unnecessaryCents;
            this.count = count;
        }
    }

    /**
     * 趋势柱状图整体摘要。
     */
    public static final class TrendStats {
        public final List<TrendBucket> buckets;
        public final long maxTotalCents;
        public final int activePeriods;
        public final long averageActiveCents;
        public final TrendBucket peakBucket;

        public TrendStats(
                List<TrendBucket> buckets,
                long maxTotalCents,
                int activePeriods,
                long averageActiveCents,
                TrendBucket peakBucket) {
            this.buckets = buckets;
            this.maxTotalCents = maxTotalCents;
            this.activePeriods = activePeriods;
            this.averageActiveCents = averageActiveCents;
            this.peakBucket = peakBucket;
        }
    }

    /**
     * 构建「必要 / 非必要」环形图扇区（过滤 0 元项，百分比之和为 100）。
     */
    public static List<DonutSlice> buildNecessitySlices(List<LedgerEntry> entries) {
        long necCents = 0L;
        int necCount = 0;
        long unnecCents = 0L;
        int unnecCount = 0;
        for (LedgerEntry entry : entries) {
            if (entry.isNecessary()) {
                necCents += entry.cents;
                necCount++;
            } else {
                unnecCents += entry.cents;
                unnecCount++;
            }
        }
        List<RawSlice> raw = new ArrayList<>();
        if (necCents > 0L) {
            raw.add(new RawSlice(
                    LedgerEntry.NECESSITY_NECESSARY,
                    "必要支出",
                    necCents,
                    necCount,
                    NECESSARY_COLOR,
                    NECESSARY_SOFT));
        }
        if (unnecCents > 0L) {
            raw.add(new RawSlice(
                    LedgerEntry.NECESSITY_UNNECESSARY,
                    "非必要支出",
                    unnecCents,
                    unnecCount,
                    UNNECESSARY_COLOR,
                    UNNECESSARY_SOFT));
        }
        return toSlicesWithExactPercentages(raw);
    }

    /**
     * 构建「4 大支出分类」环形图扇区（过滤 0 元项，按金额降序，百分比之和为 100）。
     */
    public static List<DonutSlice> buildCategorySlices(List<LedgerEntry> entries) {
        long[] cents = new long[LedgerEntry.CATEGORIES.length];
        int[] counts = new int[LedgerEntry.CATEGORIES.length];
        for (LedgerEntry entry : entries) {
            cents[entry.category] += entry.cents;
            counts[entry.category]++;
        }
        List<RawSlice> raw = new ArrayList<>();
        for (int i = 0; i < LedgerEntry.CATEGORIES.length; i++) {
            if (cents[i] > 0L) {
                raw.add(new RawSlice(
                        i,
                        LedgerEntry.CATEGORIES[i],
                        cents[i],
                        counts[i],
                        CATEGORY_TINT[i],
                        CATEGORY_SOFT[i]));
            }
        }
        raw.sort((a, b) -> {
            int cmp = Long.compare(b.cents, a.cents);
            return cmp != 0 ? cmp : Integer.compare(a.key, b.key);
        });
        return toSlicesWithExactPercentages(raw);
    }

    private static List<DonutSlice> toSlicesWithExactPercentages(List<RawSlice> raw) {
        if (raw.isEmpty()) {
            return Collections.emptyList();
        }
        long total = 0L;
        for (RawSlice r : raw) {
            total += r.cents;
        }
        int n = raw.size();
        int[] percents = new int[n];
        double[] remainders = new double[n];
        int assigned = 0;
        for (int i = 0; i < n; i++) {
            double exact = (raw.get(i).cents * 100.0) / total;
            int floorVal = (int) Math.floor(exact);
            percents[i] = floorVal;
            remainders[i] = exact - floorVal;
            assigned += floorVal;
        }
        int left = 100 - assigned;
        while (left > 0) {
            int bestIdx = 0;
            for (int i = 1; i < n; i++) {
                if (remainders[i] > remainders[bestIdx]) {
                    bestIdx = i;
                }
            }
            percents[bestIdx]++;
            remainders[bestIdx] = -1.0;
            left--;
        }

        List<DonutSlice> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            RawSlice r = raw.get(i);
            out.add(new DonutSlice(
                    r.key, r.label, r.cents, r.count, percents[i], r.color, r.softColor));
        }
        return out;
    }

    /**
     * 按日构建指定月份的堆叠趋势桶（1 日～月末）。
     */
    public static TrendStats buildDailyTrend(YearMonth month, List<LedgerEntry> entries) {
        int days = month.lengthOfMonth();
        long[] nec = new long[days + 1];
        long[] unnec = new long[days + 1];
        int[] cnt = new int[days + 1];

        for (LedgerEntry entry : entries) {
            if (!YearMonth.from(entry.date).equals(month)) {
                continue;
            }
            int d = entry.date.getDayOfMonth();
            if (entry.isNecessary()) {
                nec[d] += entry.cents;
            } else {
                unnec[d] += entry.cents;
            }
            cnt[d]++;
        }

        List<TrendBucket> buckets = new ArrayList<>(days);
        for (int d = 1; d <= days; d++) {
            LocalDate date = month.atDay(d);
            buckets.add(new TrendBucket(
                    Integer.toString(d),
                    month.getMonthValue() + " 月 " + d + " 日",
                    date,
                    null,
                    nec[d],
                    unnec[d],
                    cnt[d]));
        }
        return summarizeBuckets(buckets);
    }

    /**
     * 按月构建全历史堆叠趋势桶（跨度 <= 18 个月补齐中间月份，> 18 个月仅展示活跃月份）。
     */
    public static TrendStats buildMonthlyTrend(List<LedgerEntry> entries) {
        if (entries.isEmpty()) {
            return new TrendStats(Collections.emptyList(), 0L, 0, 0L, null);
        }
        TreeMap<YearMonth, long[]> agg = new TreeMap<>();
        for (LedgerEntry entry : entries) {
            YearMonth ym = YearMonth.from(entry.date);
            long[] vals = agg.get(ym);
            if (vals == null) {
                vals = new long[3]; // [0]=nec, [1]=unnec, [2]=count
                agg.put(ym, vals);
            }
            if (entry.isNecessary()) {
                vals[0] += entry.cents;
            } else {
                vals[1] += entry.cents;
            }
            vals[2]++;
        }

        YearMonth first = agg.firstKey();
        YearMonth last = agg.lastKey();
        long spanMonths = ChronoUnit.MONTHS.between(first, last) + 1;
        boolean sameYear = (first.getYear() == last.getYear());

        List<TrendBucket> buckets = new ArrayList<>();
        if (spanMonths <= 18L) {
            YearMonth cur = first;
            while (!cur.isAfter(last)) {
                long[] vals = agg.get(cur);
                long nec = vals != null ? vals[0] : 0L;
                long unnec = vals != null ? vals[1] : 0L;
                int count = vals != null ? (int) vals[2] : 0;
                buckets.add(makeMonthBucket(cur, sameYear, nec, unnec, count));
                cur = cur.plusMonths(1);
            }
        } else {
            for (Map.Entry<YearMonth, long[]> e : agg.entrySet()) {
                long[] vals = e.getValue();
                buckets.add(makeMonthBucket(
                        e.getKey(), sameYear, vals[0], vals[1], (int) vals[2]));
            }
        }
        return summarizeBuckets(buckets);
    }

    private static TrendBucket makeMonthBucket(
            YearMonth ym, boolean sameYear, long nec, long unnec, int count) {
        String shortLabel = sameYear
                ? ym.getMonthValue() + "月"
                : String.format("%02d/%d", ym.getYear() % 100, ym.getMonthValue());
        String fullLabel = ym.getYear() + " 年 " + ym.getMonthValue() + " 月";
        return new TrendBucket(shortLabel, fullLabel, null, ym, nec, unnec, count);
    }

    private static TrendStats summarizeBuckets(List<TrendBucket> buckets) {
        long maxTotal = 0L;
        int active = 0;
        long sumActive = 0L;
        TrendBucket peak = null;
        for (TrendBucket b : buckets) {
            if (b.count > 0) {
                active++;
                sumActive += b.totalCents;
            }
            if (b.totalCents > maxTotal) {
                maxTotal = b.totalCents;
                peak = b;
            }
        }
        long avg = active > 0 ? Math.round((double) sumActive / active) : 0L;
        return new TrendStats(buckets, maxTotal, active, avg, peak);
    }

    private static final class RawSlice {
        final int key;
        final String label;
        final long cents;
        final int count;
        final int color;
        final int softColor;

        RawSlice(int key, String label, long cents, int count, int color, int softColor) {
            this.key = key;
            this.label = label;
            this.cents = cents;
            this.count = count;
            this.color = color;
            this.softColor = softColor;
        }
    }
}
