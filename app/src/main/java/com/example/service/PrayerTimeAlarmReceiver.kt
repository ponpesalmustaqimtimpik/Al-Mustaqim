package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PrayerTimeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val prayerName = intent?.getStringExtra(EXTRA_PRAYER_NAME) ?: "Sholat"
        AdzanNotificationService.instance.sendPrayerReminder(context, prayerName)

        // Re-schedule alarms for tomorrow after triggering
        PrayerTimeScheduler.scheduleDailyAlarms(context)
    }
}
