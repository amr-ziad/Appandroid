package com.example.webrtccall.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Unified, realistic Arabic time & last-seen formatter for Wasl.
 * Defaults to 12-hour format (ص / م) and respects the user's 12h / 24h setting everywhere.
 */
object TimeFormatHelper {

    @Volatile
    var use24Hour: Boolean = false

    private val ARABIC_DAYS = arrayOf(
        "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )

    /**
     * Formats clock time in realistic 12-hour Arabic ("01:25 م" / "09:05 ص") or 24-hour ("13:25").
     */
    fun formatClockTime(timestampMillis: Long, is24Hour: Boolean = use24Hour): String {
        if (timestampMillis <= 0L) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val min = cal.get(Calendar.MINUTE)
        return if (is24Hour) {
            val h24 = cal.get(Calendar.HOUR_OF_DAY)
            String.format(Locale.US, "%02d:%02d", h24, min)
        } else {
            val h24 = cal.get(Calendar.HOUR_OF_DAY)
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            val period = if (h24 < 12) "ص" else "م"
            String.format(Locale.US, "%d:%02d %s", h12, min, period)
        }
    }

    /**
     * Formats chat list / thread timestamp realistically:
     * Today -> "1:25 م", Yesterday -> "أمس", Within 6 days -> "الثلاثاء", Older -> "15/12".
     */
    fun formatThreadTime(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        is24Hour: Boolean = use24Hour
    ): String {
        if (timestampMillis <= 0L) return ""
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val msgCal = Calendar.getInstance().apply { timeInMillis = timestampMillis }

        val sameDay = nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return formatClockTime(timestampMillis, is24Hour)

        val yestCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yestCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            yestCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "أمس"

        val diffDays = ((nowMillis - timestampMillis) / 86_400_000L).coerceAtLeast(0L)
        if (diffDays in 2L..6L) {
            val dayIdx = (msgCal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
            return ARABIC_DAYS[dayIdx]
        }
        return SimpleDateFormat("dd/MM", Locale.US).format(Date(timestampMillis))
    }

    /**
     * Formats call history / backup date + time ("اليوم 1:25 م", "أمس 11:40 م", "15/12 9:10 ص").
     */
    fun formatDateTime(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        is24Hour: Boolean = use24Hour
    ): String {
        if (timestampMillis <= 0L) return ""
        val clock = formatClockTime(timestampMillis, is24Hour)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val msgCal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val sameDay = nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return "اليوم • $clock"

        val yestCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yestCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
            yestCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "أمس • $clock"

        val datePart = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(timestampMillis))
        return "$datePart • $clock"
    }

    /**
     * Realistic Telegram/WhatsApp-grade Arabic Last Seen formatter with 12h/24h support:
     * - Reciprocal privacy (-1L) -> "آخر ظهور قريبًا"
     * - < 45 sec -> "آخر ظهور منذ لحظات"
     * - 1..59 min -> "آخر ظهور منذ دقيقة / دقيقتين / X دقائق / X دقيقة"
     * - Same day -> "آخر ظهور اليوم الساعة 1:15 م"
     * - Yesterday -> "آخر ظهور أمس الساعة 11:40 م"
     * - Within 6 days -> "آخر ظهور الثلاثاء الساعة 4:30 م"
     * - Older -> "آخر ظهور 15/12/2026"
     */
    fun formatSmartLastSeen(
        lastSeenMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        is24Hour: Boolean = use24Hour
    ): String {
        if (lastSeenMillis == -1L) return "آخر ظهور قريبًا"
        if (lastSeenMillis <= 0L) return "غير متصل"

        val diffSec = ((nowMillis - lastSeenMillis) / 1000L).coerceAtLeast(0L)
        val diffMin = diffSec / 60L

        if (diffSec < 45L) return "آخر ظهور منذ لحظات"
        if (diffMin == 1L) return "آخر ظهور منذ دقيقة"
        if (diffMin == 2L) return "آخر ظهور منذ دقيقتين"
        if (diffMin in 3L..10L) return "آخر ظهور منذ $diffMin دقائق"
        if (diffMin < 60L) return "آخر ظهور منذ $diffMin دقيقة"

        val clock = formatClockTime(lastSeenMillis, is24Hour)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val seenCal = Calendar.getInstance().apply { timeInMillis = lastSeenMillis }

        val sameDay = nowCal.get(Calendar.YEAR) == seenCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == seenCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return "آخر ظهور اليوم الساعة $clock"

        val yestCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yestCal.get(Calendar.YEAR) == seenCal.get(Calendar.YEAR) &&
            yestCal.get(Calendar.DAY_OF_YEAR) == seenCal.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "آخر ظهور أمس الساعة $clock"

        val diffDays = ((nowMillis - lastSeenMillis) / 86_400_000L).coerceAtLeast(0L)
        if (diffDays in 2L..6L) {
            val dayIdx = (seenCal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
            return "آخر ظهور ${ARABIC_DAYS[dayIdx]} الساعة $clock"
        }

        val date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(lastSeenMillis))
        return "آخر ظهور $date"
    }
}
