package cn.qingji.ledger;

import java.time.ZonedDateTime;

/**
 * 每日记账提醒时间计算工具。
 */
public final class ReminderTime {

    private ReminderTime() {
    }

    /**
     * 计算下一次本地 23:23:00 的提醒时间。
     */
    public static ZonedDateTime next(ZonedDateTime now) {
        ZonedDateTime target = now.toLocalDate().atTime(23, 23).atZone(now.getZone());
        return target.isAfter(now) ? target : target.plusDays(1);
    }
}
