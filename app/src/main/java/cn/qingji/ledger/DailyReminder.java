package cn.qingji.ledger;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.time.LocalDate;
import java.time.ZonedDateTime;

/**
 * 每日 23:23 记账提醒广播接收器与闹钟调度器。
 */
public class DailyReminder extends BroadcastReceiver {

    static final String ACTION = "cn.qingji.ledger.DAILY_REMINDER";
    static final String CHANNEL = "daily_ledger";
    static final int ID = 2323;
    static final String MESSAGE = "今天花得还顺利吗？花 10 秒记下今日账单，早点休息吧~";

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("daily_reminder", Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context context) {
        return preferences(context).getBoolean("enabled", true);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean("enabled", enabled).apply();
        schedule(context);
        if (!enabled) {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.cancel(ID);
            }
        }
    }

    static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) {
            return false;
        }
        NotificationChannel channel = nm.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = context.getSystemService(AlarmManager.class);
            return am != null && am.canScheduleExactAlarms();
        }
        return true;
    }

    static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, "每日记账提醒", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("每天 23:23 提醒记录今天的账单");
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(channel);
        }
    }

    private static PendingIntent alarmIntent(Context context) {
        Intent intent = new Intent(context, DailyReminder.class);
        intent.setAction(ACTION);
        return PendingIntent.getBroadcast(
                context, ID, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context context) {
        createChannel(context);
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) {
            return;
        }
        PendingIntent pi = alarmIntent(context);
        if (!isEnabled(context) || !canNotify(context)) {
            am.cancel(pi);
            return;
        }
        long triggerAtMillis = ReminderTime.next(ZonedDateTime.now()).toInstant().toEpochMilli();
        if (canScheduleExact(context)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
                return;
            } catch (SecurityException ignored) {
                // 无精确闹钟权限时降级为普通唤醒闹钟
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && ACTION.equals(intent.getAction())) {
            createChannel(context);
            String today = LocalDate.now().toString();
            if (isEnabled(context) && canNotify(context)) {
                String lastDay = preferences(context).getString("last_day", "");
                if (!today.equals(lastDay)) {
                    try {
                        Intent activityIntent = new Intent(context, MainActivity.class);
                        activityIntent.addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        activityIntent.putExtra("open_editor", true);
                        PendingIntent contentIntent = PendingIntent.getActivity(
                                context,
                                ID,
                                activityIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                        Notification notification = new Notification.Builder(context, CHANNEL)
                                .setSmallIcon(R.drawable.ic_notification)
                                .setContentTitle("轻记账 · 记账提醒")
                                .setContentText(MESSAGE)
                                .setStyle(new Notification.BigTextStyle().bigText(MESSAGE))
                                .setContentIntent(contentIntent)
                                .setAutoCancel(true)
                                .setCategory(Notification.CATEGORY_REMINDER)
                                .build();
                        NotificationManager nm = context.getSystemService(NotificationManager.class);
                        if (nm != null) {
                            nm.notify(ID, notification);
                            preferences(context).edit().putString("last_day", today).apply();
                        }
                    } catch (Throwable ignored) {
                        // 忽略通知发送异常，确保仍继续调度下次提醒
                    }
                }
            }
        }
        schedule(context);
    }
}
