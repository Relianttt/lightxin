package com.lightxin.feature.exam.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

class ElectiveCatalogIndex(val catalog: ElectiveCatalog) {
    private val byCode: Map<String, ElectiveCatalogCourse> = catalog.courses
        .filter { it.code.isNotBlank() }
        .associateBy { it.code.trim().uppercase() }

    private val byNormalizedName: Map<String, ElectiveCatalogCourse> = catalog.courses
        .filter { it.name.isNotBlank() }
        .associateBy { normalizeCourseName(it.name) }

    fun match(courseCode: String, courseName: String): ElectiveCatalogCourse? {
        val codeKey = courseCode.trim().uppercase()
        if (codeKey.isNotEmpty()) {
            byCode[codeKey]?.let { return it }
        }
        val nameKey = normalizeCourseName(courseName)
        if (nameKey.isNotEmpty()) {
            byNormalizedName[nameKey]?.let { return it }
        }
        return null
    }
}

private val CAMPUS_ELECTIVE_CODE = Regex("^(AES|REG)\\d+X$", RegexOption.IGNORE_CASE)
private val CAMPUS_ART_CODE = Regex("^AES\\d+X$", RegexOption.IGNORE_CASE)
private val NON_CONTENT_CHARS = Regex("[\\s《》“”\"'（）()【】\\[\\]—\\-:：·,，.。]")

fun normalizeCourseName(raw: String): String =
    raw.trim()
        .replace('Ⅰ', '1')
        .replace('Ⅱ', '2')
        .replace('Ⅲ', '3')
        .replace(NON_CONTENT_CHARS, "")
        .lowercase()

fun electiveCourseKey(courseCode: String, courseName: String): String {
    val code = courseCode.trim().uppercase()
    return code.ifEmpty { normalizeCourseName(courseName) }
}

fun isPassedScore(score: String, gpa: String): Boolean {
    val s = score.trim()
    if (s.isEmpty()) return false
    if ("不及格" in s || "不合格" in s || "缺考" in s || "作弊" in s || "取消" in s || "缓考" in s) {
        return false
    }
    s.toDoubleOrNull()?.let { return it >= 60.0 }
    if (s in setOf("优秀", "良好", "中等", "及格", "合格", "通过", "免修")) {
        return true
    }
    return gpa.trim().toDoubleOrNull()?.let { it > 0.0 } ?: false
}

fun isArtExemptByProfile(className: String, collegeName: String): Boolean {
    val combined = "$className $collegeName"
    if (combined.isBlank()) return false
    if ("专升本" in combined || "升本" in combined) return true
    val artMajors = listOf("动画", "产品设计", "环境设计", "视觉传达", "视传", "环艺")
    if (artMajors.any { it in combined }) return true
    if ("艺术" in collegeName && ("产品" in className || "环境" in className || "视觉" in className)) return true
    return false
}

fun isElectiveCourse(score: ExamScore, index: ElectiveCatalogIndex): Boolean {
    val cat = score.category.trim()
    if ("公选" in cat || "公共选修" in cat || "通识选修" in cat || "任选" in cat) {
        return true
    }
    if (CAMPUS_ELECTIVE_CODE.matches(score.courseCode.trim())) {
        return true
    }
    return index.match(score.courseCode, score.courseName) != null
}

fun summarizeElectives(
    rawItems: List<TakenElectiveRaw>,
    catalog: ElectiveCatalog,
    prefs: ElectivePrefs,
): ElectiveSummary {
    val index = ElectiveCatalogIndex(catalog)

    // 按 courseKey 去重（重修时保留最新学期记录），仅统计已及格且学分 > 0 的课程
    val deduped = LinkedHashMap<String, TakenElectiveRaw>()
    for (item in rawItems.sortedByDescending { it.termSortKey }) {
        if (!isPassedScore(item.score, item.gpa)) continue
        val credit = item.credit.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: continue
        if (credit <= 0.0) continue
        val key = electiveCourseKey(item.courseCode, item.courseName)
        if (key.isEmpty()) continue
        deduped.putIfAbsent(key, item)
    }

    val takenCourses = deduped.map { (key, item) ->
        val matched = index.match(item.courseCode, item.courseName)
        val manualLabel = prefs.categoryOverrides[key]
        val isCampusCode = CAMPUS_ELECTIVE_CODE.matches(item.courseCode.trim())
        val isArtCode = CAMPUS_ART_CODE.matches(item.courseCode.trim())

        val category = when {
            !manualLabel.isNullOrBlank() -> ElectiveCategory.fromLabel(manualLabel)
            isArtCode -> ElectiveCategory.ART
            matched != null -> matched.resolvedCategory
            else -> ElectiveCategory.fromLabel(item.category)
        }
        val mode = when {
            matched != null -> matched.resolvedMode
            isCampusCode -> ElectiveMode.CAMPUS
            else -> ElectiveMode.ONLINE
        }
        val platform = when {
            matched != null && matched.platform.isNotBlank() -> matched.platform
            mode == ElectiveMode.CAMPUS -> "校内"
            else -> "网络公选"
        }

        TakenElective(
            courseKey = key,
            courseCode = item.courseCode.trim(),
            courseName = item.courseName.trim(),
            credit = item.credit.toDoubleOrNull() ?: 0.0,
            score = item.score.trim(),
            termLabel = item.termLabel,
            category = category,
            mode = mode,
            platform = platform,
            isManualCategory = !manualLabel.isNullOrBlank(),
        )
    }

    val totalCredits = roundCredit(takenCourses.sumOf { it.credit })
    val byCategory = ElectiveCategory.assignable.associateWith { cat ->
        roundCredit(takenCourses.filter { it.category == cat }.sumOf { it.credit })
    }
    val artCredits = byCategory[ElectiveCategory.ART] ?: 0.0
    val campusCredits = roundCredit(takenCourses.filter { it.mode == ElectiveMode.CAMPUS }.sumOf { it.credit })
    val onlineCredits = roundCredit(takenCourses.filter { it.mode == ElectiveMode.ONLINE }.sumOf { it.credit })

    val totalRequired = catalog.totalRequired.takeIf { it > 0 } ?: 8.0
    val artRequired = catalog.artRequired.takeIf { it > 0 } ?: 2.0
    val totalRemaining = roundCredit(max(0.0, totalRequired - totalCredits))
    val artRemaining = if (prefs.artExempt) 0.0 else roundCredit(max(0.0, artRequired - artCredits))
    val isCompleted = totalRemaining <= 0.0 && artRemaining <= 0.0

    val plan = buildPlan(
        totalRequired = totalRequired,
        artRequired = artRequired,
        totalRemaining = totalRemaining,
        artRemaining = artRemaining,
        artExempt = prefs.artExempt,
    )

    return ElectiveSummary(
        totalCredits = totalCredits,
        totalRequired = totalRequired,
        artCredits = artCredits,
        artRequired = artRequired,
        artExempt = prefs.artExempt,
        campusCredits = campusCredits,
        onlineCredits = onlineCredits,
        creditsByCategory = byCategory,
        totalRemaining = totalRemaining,
        artRemaining = artRemaining,
        isCompleted = isCompleted,
        takenCourses = takenCourses,
        plan = plan,
    )
}

fun buildCatalogRecommendations(
    catalog: ElectiveCatalog,
    summary: ElectiveSummary,
): List<CatalogRecommendationItem> {
    val takenCodes = summary.takenCourses.mapNotNull { it.courseCode.uppercase().ifBlank { null } }.toSet()
    val takenNames = summary.takenCourses.map { normalizeCourseName(it.courseName) }.toSet()

    return catalog.courses.map { course ->
        val isTaken = (course.code.isNotBlank() && course.code.uppercase() in takenCodes) ||
            normalizeCourseName(course.name) in takenNames
        CatalogRecommendationItem(course = course, isTaken = isTaken)
    }.sortedWith(
        compareBy<CatalogRecommendationItem>(
            { if (it.isTaken) 1 else 0 },
            { if (summary.artRemaining > 0 && it.course.resolvedCategory != ElectiveCategory.ART) 1 else 0 },
            { if (summary.totalRemaining in 0.01..1.0 && it.course.resolvedMode != ElectiveMode.ONLINE) 1 else 0 },
        ),
    )
}

fun formatCredit(value: Double): String {
    val rounded = roundCredit(value)
    return if (abs(rounded - rounded.toInt()) < 1e-6) {
        rounded.toInt().toString()
    } else {
        "%.1f".format(rounded)
    }
}

private fun roundCredit(value: Double): Double = round(value * 10.0) / 10.0

private fun buildPlan(
    totalRequired: Double,
    artRequired: Double,
    totalRemaining: Double,
    artRemaining: Double,
    artExempt: Boolean,
): ElectivePlan {
    if (totalRemaining <= 0.0 && artRemaining <= 0.0) {
        return ElectivePlan(
            title = "已修满毕业学分，无需再选",
        )
    }

    if (artRemaining > 0.0) {
        val restAfterOneArt = roundCredit(max(0.0, totalRemaining - max(artRemaining, 1.0)))
        return when {
            totalRemaining <= 0.0 -> ElectivePlan(
                title = "再选 1 门美育公选课",
                detail = "美育类差 ${formatCredit(artRemaining)} 分，总分已满",
            )
            artRemaining > 1.0 && restAfterOneArt <= 0.0 -> ElectivePlan(
                title = "选 2 门美育网课，或 1 门校内美育 + 1 门网课",
                detail = "美育类需满 ${formatCredit(artRequired)} 分",
            )
            restAfterOneArt > 0.0 -> ElectivePlan(
                title = "先选 1 门美育网课，再补 ${formatCredit(restAfterOneArt)} 分任意公选",
                detail = "每学期限 1 校内 + 2 网课",
            )
            else -> ElectivePlan(
                title = "选 1 门美育公选课即可达标",
            )
        }
    }

    if (totalRemaining <= 1.0) {
        return ElectivePlan(
            title = "选 1 门网络共享课即可达标",
            detail = if (artExempt) "美育已豁免" else "美育已满，无需抢线下课",
        )
    }

    return ElectivePlan(
        title = "任选公选课补足 ${formatCredit(totalRemaining)} 分",
        detail = "每学期限 1 校内 + 2 网课",
    )
}
