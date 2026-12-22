package com.example.data.model

data class PrayerTime(
    val id: String,
    val prayerName: String, // e.g. "Subuh", "Dzuhur", "Ashar", "Maghrib", "Isya'"
    val time: String, // "03:45", "12:00", "15:45", "17:45", "19:50"
    val isEnabled: Boolean = true
)
