package com.lightxin.feature.exam.domain

import androidx.annotation.Keep

enum class ElectiveCategory(val label: String, val shortLabel: String) {
    ART("美育类", "美育"),
    HUMANITIES("人文社科类", "人文"),
    SCIENCE("自然科学类", "自然"),
    GENERAL("综合类", "综合"),
    UNCLASSIFIED("未分类", "未分类");

    companion object {
        val assignable: List<ElectiveCategory> = listOf(ART, HUMANITIES, SCIENCE, GENERAL)

        fun fromLabel(raw: String?): ElectiveCategory {
            val text = raw?.trim().orEmpty()
            return when {
                "美育" in text -> ART
                "人文" in text -> HUMANITIES
                "自然" in text -> SCIENCE
                "综合" in text -> GENERAL
                else -> UNCLASSIFIED
            }
        }
    }
}

enum class ElectiveMode(val label: String) {
    CAMPUS("校内"),
    ONLINE("网络");

    companion object {
        fun fromRaw(raw: String?): ElectiveMode =
            if (raw.equals("campus", ignoreCase = true) || raw == "校内") CAMPUS else ONLINE
    }
}

@Keep
data class ElectiveCatalogCourse(
    val code: String = "",
    val name: String = "",
    val credit: Double = 0.0,
    val category: String = "",
    val mode: String = "online",
    val platform: String = "",
    val school: String = "",
    val restricted: String = "",
) {
    val resolvedCategory: ElectiveCategory get() = ElectiveCategory.fromLabel(category)
    val resolvedMode: ElectiveMode get() = ElectiveMode.fromRaw(mode)
}

@Keep
data class ElectiveCatalog(
    val termLabel: String = "",
    val ruleNote: String = "",
    val totalRequired: Double = 8.0,
    val artRequired: Double = 2.0,
    val courses: List<ElectiveCatalogCourse> = emptyList(),
)

@Keep
data class TakenElectiveRaw(
    val courseCode: String = "",
    val courseName: String = "",
    val department: String = "",
    val credit: String = "",
    val score: String = "",
    val gpa: String = "",
    val category: String = "",
    val termLabel: String = "",
    val termSortKey: Int = 0,
)

@Keep
data class TakenElectiveSnapshot(
    val items: List<TakenElectiveRaw> = emptyList(),
)

@Keep
data class ElectivePrefs(
    val artExempt: Boolean = false,
    val categoryOverrides: Map<String, String> = emptyMap(),
)

data class TakenElective(
    val courseKey: String,
    val courseCode: String,
    val courseName: String,
    val credit: Double,
    val score: String,
    val termLabel: String,
    val category: ElectiveCategory,
    val mode: ElectiveMode,
    val platform: String,
    val isManualCategory: Boolean,
)

data class ElectivePlanTag(
    val text: String,
    val highlighted: Boolean = false,
    val positive: Boolean = false,
)

data class ElectivePlan(
    val title: String,
    val detail: String,
    val tags: List<ElectivePlanTag>,
)

data class ElectiveSummary(
    val totalCredits: Double,
    val totalRequired: Double,
    val artCredits: Double,
    val artRequired: Double,
    val artExempt: Boolean,
    val campusCredits: Double,
    val onlineCredits: Double,
    val creditsByCategory: Map<ElectiveCategory, Double>,
    val totalRemaining: Double,
    val artRemaining: Double,
    val isCompleted: Boolean,
    val takenCourses: List<TakenElective>,
    val plan: ElectivePlan,
)

data class CatalogRecommendationItem(
    val course: ElectiveCatalogCourse,
    val isTaken: Boolean,
)
