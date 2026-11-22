package com.jpkm.gaslockin

import com.jpkm.gaslockin.data.MILLIS_PER_DAY
import com.jpkm.gaslockin.data.daysUntilExam
import com.jpkm.gaslockin.data.formatExamDate
import com.jpkm.gaslockin.data.formatFileSize
import com.jpkm.gaslockin.data.todayUtcMidnightMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class CourseDateUtilsTest {

    @Test
    fun daysUntilExam_countsFutureTodayAndPastCorrectly() {
        val utc = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 22, 14, 30, 0)
        }
        val todayMidnight = todayUtcMidnightMillis(
            nowMillis = cal.timeInMillis,
            localTimeZone = utc
        )

        assertEquals(0, daysUntilExam(todayMidnight, todayMidnight))
        assertEquals(7, daysUntilExam(todayMidnight + 7 * MILLIS_PER_DAY, todayMidnight))
        assertEquals(-2, daysUntilExam(todayMidnight - 2 * MILLIS_PER_DAY, todayMidnight))
    }

    @Test
    fun formatExamDate_formatsUtcDateCleanly() {
        val utc = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 5, 0, 0, 0)
        }
        val formatted = formatExamDate(cal.timeInMillis, Locale.US)
        assertTrue(formatted.contains("Dec"))
        assertTrue(formatted.contains("2026"))
        assertTrue(formatted.contains("5"))
    }

    @Test
    fun formatFileSize_formatsBytesKbAndMb() {
        assertEquals("512 B", formatFileSize(512))
        assertEquals("2.0 KB", formatFileSize(2048))
        assertEquals("1.5 MB", formatFileSize(1_572_864))
    }
}
