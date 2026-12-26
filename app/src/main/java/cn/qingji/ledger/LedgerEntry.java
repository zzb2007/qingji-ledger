package cn.qingji.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * 单笔账单数据模型及字段校验。
 */
public class LedgerEntry {

    public static final String[] CATEGORIES = {"饮食", "娱乐", "游戏", "其他"};
    public static final int CATEGORY_FOOD = 0;
    public static final int CATEGORY_OTHER = 3;

    public static final int NECESSITY_UNSET = -1;
    public static final int NECESSITY_UNNECESSARY = 0;
    public static final int NECESSITY_NECESSARY = 1;
    public static final String[] NECESSITY_LABELS = {"非必要", "必要"};

    public static final long MAX_CENTS = 9_999_999_999L;

    public final long id;
    public final long cents;
    public final int category;
    public final int necessity;
    public final LocalDate date;
    public final String note;

    public LedgerEntry(long id, long cents, int category, int necessity, LocalDate date, String note) {
        if (cents < 1L || cents > MAX_CENTS) {
            throw new IllegalArgumentException("金额须在 0.01～99,999,999.99 元之间");
        }
        if (category < 0 || category >= CATEGORIES.length) {
            throw new IllegalArgumentException("请选择支出分类");
        }
        if (necessity != NECESSITY_UNNECESSARY && necessity != NECESSITY_NECESSARY) {
            throw new IllegalArgumentException("请选择“必要”或“非必要”");
        }
        if (date == null || date.getYear() < 2000 || date.getYear() > 2100) {
            throw new IllegalArgumentException("日期须在 2000～2100 年之间");
        }
        if (note == null || note.trim().length() > 80) {
            throw new IllegalArgumentException("备注最多 80 个字");
        }
        String trimmedNote = note.trim();
        if (category == CATEGORY_OTHER && trimmedNote.isEmpty()) {
            throw new IllegalArgumentException("请填写这笔钱的去向");
        }
        this.id = id;
        this.cents = cents;
        this.category = category;
        this.necessity = necessity;
        this.date = date;
        this.note = trimmedNote;
    }

    public boolean isNecessary() {
        return necessity == NECESSITY_NECESSARY;
    }

    public String necessityLabel() {
        return NECESSITY_LABELS[necessity];
    }

    /**
     * 将以分为单位的整数金额格式化为纯小数文本（不带千分位）。
     */
    public static String amount(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    /**
     * 解析用户输入的元金额字符串并转为“分”。
     */
    public static long parseCents(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("请输入有效金额，最多保留两位小数");
        }
        String trimmed = raw.trim();
        if (!trimmed.matches("(?:[0-9]+(?:\\.[0-9]{1,2})?|\\.[0-9]{1,2})")) {
            throw new IllegalArgumentException("请输入有效金额，最多保留两位小数");
        }
        try {
            long cents = new BigDecimal(trimmed)
                    .setScale(2, RoundingMode.UNNECESSARY)
                    .movePointRight(2)
                    .longValueExact();
            if (cents < 1L || cents > MAX_CENTS) {
                throw new IllegalArgumentException("金额须在 0.01～99,999,999.99 元之间");
            }
            return cents;
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("金额过大或小数位数不正确");
        }
    }
}
