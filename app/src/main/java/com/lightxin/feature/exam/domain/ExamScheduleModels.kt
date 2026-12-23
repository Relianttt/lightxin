package com.lightxin.feature.exam.domain

import androidx.annotation.Keep
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@Keep
data class ExamScheduleItem(
    val courseName: String = "",
    val examName: String = "",
    val timeRaw: String = "",
    val campus: String = "",
    val room: String = "",
    val seatNumber: String = "",
    val classes: String = "",
)

@Keep
data class ExamScheduleSnapshot(
    val schoolYear: String = "",
    val semester: String = "",
    val items: List<ExamScheduleItem> = emptyList(),
)

@Keep
data class PortalSessionSnapshot(
    val jsessionId: String = "",
)

data class ParsedExamItem(
    val raw: ExamScheduleItem,
    val startTime: LocalDateTime?,
    val endTime: LocalDateTime?,
    val dateMd: String,
    val weekday: String,
    val timeRange: String,
    val daysLeft: Long?,
    val isPast: Boolean,
) {
    val isUrgent: Boolean get() = !isPast && daysLeft != null && daysLeft <= 1L

    fun countdownLabel(): String {
        val days = daysLeft ?: return ""
        return when {
            days <= 0L -> "今天"
            days == 1L -> "明天"
            else -> "${days} 天后"
        }
    }
}

data class ExamSchedulePartition(
    val termDisplay: String,
    val upcoming: List<ParsedExamItem>,
    val past: List<ParsedExamItem>,
) {
    val nextExam: ParsedExamItem? get() = upcoming.firstOrNull()
}

private val EXAM_TIME_REGEX =
    Regex("""(\d{4})-(\d{1,2})-(\d{1,2})\s+(\d{1,2}):(\d{2})\s*[-~–]\s*(\d{1,2}):(\d{2})""")

fun parseExamItem(item: ExamScheduleItem, now: LocalDateTime = LocalDateTime.now()): ParsedExamItem {
    val match = EXAM_TIME_REGEX.find(item.timeRaw.trim())
    if (match == null) {
        return ParsedExamItem(
            raw = item,
            startTime = null,
            endTime = null,
            dateMd = "--/--",
            weekday = "",
            timeRange = item.timeRaw.trim(),
            daysLeft = null,
            isPast = false,
        )
    }
    val year = match.groupValues[1].toInt()
    val month = match.groupValues[2].toInt()
    val day = match.groupValues[3].toInt()
    val startH = match.groupValues[4].toInt()
    val startM = match.groupValues[5].toInt()
    val endH = match.groupValues[6].toInt()
    val endM = match.groupValues[7].toInt()

    val date = runCatching { LocalDate.of(year, month, day) }.getOrNull()
    val start = date?.let { runCatching { LocalDateTime.of(it, LocalTime.of(startH, startM)) }.getOrNull() }
    val end = date?.let { runCatching { LocalDateTime.of(it, LocalTime.of(endH, endM)) }.getOrNull() }

    val dateMd = "%02d/%02d".format(month, day)
    val weekday = date?.dayOfWeek?.toChineseWeekday().orEmpty()
    val timeRange = "%02d:%02d–%02d:%02d".format(startH, startM, endH, endM)
    val daysLeft = date?.let { ChronoUnit.DAYS.between(now.toLocalDate(), it) }
    val isPast = end != null && end.isBefore(now)

    return ParsedExamItem(
        raw = item,
        startTime = start,
        endTime = end,
        dateMd = dateMd,
        weekday = weekday,
        timeRange = timeRange,
        daysLeft = daysLeft,
        isPast = isPast,
    )
}

fun partitionExamSchedule(
    snapshot: ExamScheduleSnapshot,
    now: LocalDateTime = LocalDateTime.now(),
): ExamSchedulePartition {
    val parsed = snapshot.items.map { parseExamItem(it, now) }
    val upcoming = parsed.filter { !it.isPast }
        .sortedWith(compareBy<ParsedExamItem> { it.startTime ?: LocalDateTime.MAX })
    val past = parsed.filter { it.isPast }
        .sortedWith(compareByDescending<ParsedExamItem> { it.startTime ?: LocalDateTime.MIN })

    val semesterLabel = when (snapshot.semester.trim()) {
        "1" -> "第一学期"
        "2" -> "第二学期"
        else -> snapshot.semester.trim()
    }
    val termDisplay = listOf(snapshot.schoolYear.trim(), semesterLabel)
        .filter { it.isNotBlank() }
        .joinToString(" ")

    return ExamSchedulePartition(
        termDisplay = termDisplay,
        upcoming = upcoming,
        past = past,
    )
}

private fun DayOfWeek.toChineseWeekday(): String = when (this) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}
