package com.jpkm.gaslockin.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val MILLIS_PER_DAY = 86_400_000L

/**
 * Returns today's calendar date expressed as UTC midnight milliseconds,
 * matching Material 3 DatePicker selectedDateMillis semantics.
 */
fun todayUtcMidnightMillis(
    nowMillis: Long = System.currentTimeMillis(),
    localTimeZone: TimeZone = TimeZone.getDefault()
): Long {
    val localCal = Calendar.getInstance(localTimeZone).apply {
        timeInMillis = nowMillis
    }
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }
    return utcCal.timeInMillis
}

/**
 * Returns whole days remaining when counting backward from [examDateUtcMillis].
 */
fun daysUntilExam(
    examDateUtcMillis: Long,
    todayUtcMidnight: Long = todayUtcMidnightMillis()
): Int {
    return ((examDateUtcMillis - todayUtcMidnight) / MILLIS_PER_DAY).toInt()
}

fun formatExamDate(
    examDateUtcMillis: Long,
    locale: Locale = Locale.getDefault()
): String {
    val formatter = SimpleDateFormat("EEE, d MMM yyyy", locale).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return formatter.format(Date(examDateUtcMillis))
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
