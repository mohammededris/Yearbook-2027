package com.edris.yearbook2027;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.format.DateFormat;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public final class SelfieReminderScheduler {
    public static final String PREFS_NAME = "yearbook2027";
    public static final String KEY_ENABLED = "selfie_notif_enabled";
    public static final String KEY_TIMES = "selfie_notif_times";
    public static final String KEY_PERM_ASKED = "selfie_notif_perm_asked";

    public static final String CHANNEL_ID = "daily_selfie_reminder";
    public static final String ACTION_REMINDER = "com.edris.yearbook2027.ACTION_SELFIE_REMINDER";
    public static final String EXTRA_SLOT = "slot_index";
    public static final String EXTRA_HOUR = "slot_hour";
    public static final String EXTRA_MINUTE = "slot_minute";
    public static final String EXTRA_OPEN_SELFIE = "open_selfie";

    public static final int MAX_SLOTS = 5;
    public static final int DEFAULT_COUNT = 3;
    public static final String DEFAULT_TIMES = "09:00,15:00,21:00";

    private static final int[] FALLBACK_TIMES_MIN = new int[] {
        9 * 60,   // 09:00
        15 * 60,  // 15:00
        21 * 60,  // 21:00
        12 * 60,  // 12:00
        18 * 60   // 18:00
    };

    private static final int REQ_BASE = 7100;
    private static final int NOTIF_ID = 7201;

    private SelfieReminderScheduler() {}

    public static boolean isEnabled(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_ENABLED, true);
    }

    public static List<int[]> getTimes(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return parseTimes(sp.getString(KEY_TIMES, DEFAULT_TIMES));
    }

    public static void saveConfig(Context ctx, boolean enabled, List<int[]> times) {
        String encoded = encodeTimes(times);
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_TIMES, encoded)
            .apply();
        scheduleAll(ctx);
    }

    public static int[] fallbackTimeForSlot(int slot) {
        int idx = Math.max(0, Math.min(FALLBACK_TIMES_MIN.length - 1, slot));
        int total = FALLBACK_TIMES_MIN[idx];
        return new int[] { total / 60, total % 60 };
    }

    public static List<int[]> parseTimes(String raw) {
        List<int[]> out = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            String[] parts = raw.split(",");
            for (String p : parts) {
                if (out.size() >= MAX_SLOTS) break;
                String s = p.trim();
                int colon = s.indexOf(':');
                if (colon <= 0 || colon >= s.length() - 1) continue;
                try {
                    int h = Integer.parseInt(s.substring(0, colon).trim());
                    int m = Integer.parseInt(s.substring(colon + 1).trim());
                    if (h >= 0 && h < 24 && m >= 0 && m < 60) {
                        out.add(new int[] { h, m });
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (out.isEmpty()) {
            for (int i = 0; i < DEFAULT_COUNT; i++) {
                out.add(fallbackTimeForSlot(i));
            }
        }
        return out;
    }

    public static String encodeTimes(List<int[]> times) {
        StringBuilder sb = new StringBuilder();
        int count = Math.min(MAX_SLOTS, times == null ? 0 : times.size());
        for (int i = 0; i < count; i++) {
            int[] t = times.get(i);
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.US, "%02d:%02d",
                Math.max(0, Math.min(23, t[0])),
                Math.max(0, Math.min(59, t[1]))));
        }
        return sb.length() == 0 ? DEFAULT_TIMES : sb.toString();
    }

    public static String formatTime(Context ctx, int hour, int minute) {
        if (DateFormat.is24HourFormat(ctx)) {
            return String.format(Locale.getDefault(), "%02d:%02d", hour, minute);
        }
        int h12 = hour % 12;
        if (h12 == 0) h12 = 12;
        String suffix = hour < 12 ? "AM" : "PM";
        return String.format(Locale.getDefault(), "%d:%02d %s", h12, minute, suffix);
    }

    public static String summarize(Context ctx, boolean enabled, List<int[]> times) {
        if (!enabled) return "Off";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < times.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(formatTime(ctx, times.get(i)[0], times.get(i)[1]));
        }
        return times.size() + "x daily (" + sb + ")";
    }

    public static void ensureChannel(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
            CHANNEL_ID,
            "Daily Selfie Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        );
        ch.setDescription("Reminds you to capture your daily selfie for Yearbook 2027");
        nm.createNotificationChannel(ch);
    }

    public static void cancelAll(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < MAX_SLOTS; i++) {
            Intent intent = new Intent(ctx, SelfieReminderReceiver.class);
            intent.setAction(ACTION_REMINDER);
            PendingIntent pi = PendingIntent.getBroadcast(
                ctx,
                REQ_BASE + i,
                intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
            );
            if (pi != null) {
                am.cancel(pi);
                pi.cancel();
            }
        }
    }

    public static void scheduleAll(Context ctx) {
        ensureChannel(ctx);
        cancelAll(ctx);
        if (!isEnabled(ctx)) return;
        List<int[]> times = getTimes(ctx);
        for (int i = 0; i < times.size(); i++) {
            int[] t = times.get(i);
            scheduleSlot(ctx, i, t[0], t[1], false);
        }
    }

    public static void scheduleSlot(Context ctx, int slotIndex, int hour, int minute, boolean forceTomorrow) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        target.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (forceTomorrow || !target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }

        Intent intent = new Intent(ctx, SelfieReminderReceiver.class);
        intent.setAction(ACTION_REMINDER);
        intent.putExtra(EXTRA_SLOT, slotIndex);
        intent.putExtra(EXTRA_HOUR, hour);
        intent.putExtra(EXTRA_MINUTE, minute);

        PendingIntent pi = PendingIntent.getBroadcast(
            ctx,
            REQ_BASE + slotIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.getTimeInMillis(), pi);
        } catch (Throwable ignored) {
        }
    }

    public static boolean hasTodaySelfie(Context ctx) {
        Calendar cal = Calendar.getInstance();
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        String name = String.format(Locale.US, "2027-%02d-%02d.jpg", month, day);
        File full = new File(new File(ctx.getFilesDir(), "selfies/full"), name);
        if (full.exists() && full.length() > 0) return true;
        File legacy = new File(new File(ctx.getFilesDir(), "photos"), name);
        return legacy.exists() && legacy.length() > 0;
    }

    public static void showReminderNotification(Context ctx, int hour) {
        ensureChannel(ctx);
        if (Build.VERSION.SDK_INT >= 33) {
            if (ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra(EXTRA_OPEN_SELFIE, true);
        PendingIntent contentIntent = PendingIntent.getActivity(
            ctx,
            NOTIF_ID,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String body;
        if (hour < 12) {
            body = "Good morning! Capture today's selfie for your 2027 recap.";
        } else if (hour < 18) {
            body = "Quick check-in: snap today's selfie while there's still good light.";
        } else {
            body = "Don't break your streak! Take today's selfie before the day ends.";
        }

        Notification notification = new Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Daily Selfie Reminder")
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build();

        nm.notify(NOTIF_ID, notification);
    }
}
