package com.edris.yearbook2027;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

public class SelfieReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            SelfieReminderScheduler.scheduleAll(context);
            return;
        }
        if (SelfieReminderScheduler.ACTION_REMINDER.equals(action)) {
            int slot = intent.getIntExtra(SelfieReminderScheduler.EXTRA_SLOT, 0);
            int hour = intent.getIntExtra(SelfieReminderScheduler.EXTRA_HOUR, 9);
            int minute = intent.getIntExtra(SelfieReminderScheduler.EXTRA_MINUTE, 0);

            if (SelfieReminderScheduler.isEnabled(context)) {
                int year = Calendar.getInstance().get(Calendar.YEAR);
                if (year == 2027 && !SelfieReminderScheduler.hasTodaySelfie(context)) {
                    SelfieReminderScheduler.showReminderNotification(context, hour);
                }
                SelfieReminderScheduler.scheduleSlot(context, slot, hour, minute, true);
            }
        }
    }
}
