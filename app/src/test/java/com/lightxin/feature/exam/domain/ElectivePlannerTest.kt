package com.lightxin.feature.exam.domain

import com.lightxin.feature.exam.data.fetchFirstValidCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ElectivePlannerTest {

    private val sampleCatalog = ElectiveCatalog(
        termLabel = "2025-2026 春季学期",
        ruleNote = "校教字〔2020〕9号",
        totalRequired = 8.0,
        artRequired = 2.0,
        courses = listOf(
            ElectiveCatalogCourse(
                code = "AES014X",
                name = "美术鉴赏",
                credit = 1.5,
                category = "美育类",
                mode = "campus",
                platform = "校内",
                school = "本校开设",
            ),
            ElectiveCatalogCourse(
                code = "REG061X",
                name = "Office应用基础",
                credit = 1.5,
                category = "自然科学类",
                mode = "campus",
                platform = "校内",
                school = "本校开设",
            ),
            ElectiveCatalogCourse(
                code = "",
                name = "走进故宫",
                credit = 1.0,
                category = "综合类",
                mode = "online",
                platform = "智慧树",
                school = "故宫研究院",
            ),
            ElectiveCatalogCourse(
                code = "",
                name = "中国古典诗词中的品格与修养",
                credit = 1.0,
                category = "美育类",
                mode = "online",
                platform = "智慧树",
                school = "南开大学",
            ),
        ),
    )

    @Test
    fun `matches campus codes, normalized online names, skips failed and deduplicates retakes`() {
        val raw = listOf(
            TakenElectiveRaw(
                courseCode = "AES014X",
                courseName = "美术鉴赏",
                credit = "1.5",
                score = "90",
                gpa = "4.0",
                category = "公共选修课",
                termLabel = "2025-2026 ①",
                termSortKey = 20251,
            ),
            // 同课重修旧记录应被去重
            TakenElectiveRaw(
                courseCode = "AES014X",
                courseName = "美术鉴赏",
                credit = "1.5",
                score = "70",
                gpa = "2.0",
                category = "公共选修课",
                termLabel = "2024-2025 ①",
                termSortKey = 20241,
            ),
            // 带书名号与空格的网课名称应命中目录
            TakenElectiveRaw(
                courseCode = "GX1001",
                courseName = " 《走进故宫》 ",
                credit = "1.0",
                score = "优秀",
                gpa = "4.5",
                category = "公共选修课",
                termLabel = "2024-2025 ②",
                termSortKey = 20242,
            ),
            // 不及格不应计入
            TakenElectiveRaw(
                courseCode = "REG061X",
                courseName = "Office应用基础",
                credit = "1.5",
                score = "52",
                gpa = "0",
                category = "公共选修课",
                termLabel = "2024-2025 ②",
                termSortKey = 20242,
            ),
        )

        val summary = summarizeElectives(raw, sampleCatalog, ElectivePrefs())
        assertEquals(2.5, summary.totalCredits, 1e-6)
        assertEquals(1.5, summary.artCredits, 1e-6)
        assertEquals(1.5, summary.campusCredits, 1e-6)
        assertEquals(1.0, summary.onlineCredits, 1e-6)
        assertEquals(5.5, summary.totalRemaining, 1e-6)
        assertEquals(0.5, summary.artRemaining, 1e-6)
        assertFalse(summary.isCompleted)
        assertTrue(summary.plan.title.contains("美育"))
    }

    @Test
    fun `manual override and art exempt update completion and plan`() {
        val raw = listOf(
            TakenElectiveRaw(
                courseCode = "OLD001",
                courseName = "历史公选课A",
                credit = "7.0",
                score = "85",
                gpa = "3.5",
                category = "公共选修课",
                termLabel = "2024-2025 ①",
                termSortKey = 20241,
            ),
        )

        val uncategorized = summarizeElectives(raw, sampleCatalog, ElectivePrefs())
        assertEquals(ElectiveCategory.UNCLASSIFIED, uncategorized.takenCourses.single().category)
        assertEquals(2.0, uncategorized.artRemaining, 1e-6)

        // 手动归为美育类后，美育已满，仅差 1 分 -> 推荐网络公选课
        val manualPrefs = ElectivePrefs(
            artExempt = false,
            categoryOverrides = mapOf("OLD001" to "美育类"),
        )
        val afterManual = summarizeElectives(raw, sampleCatalog, manualPrefs)
        assertEquals(0.0, afterManual.artRemaining, 1e-6)
        assertEquals(1.0, afterManual.totalRemaining, 1e-6)
        assertTrue(afterManual.plan.title.contains("网络共享课"))

        // 美育豁免同样使美育缺口归零
        val exemptSummary = summarizeElectives(raw, sampleCatalog, ElectivePrefs(artExempt = true))
        assertEquals(0.0, exemptSummary.artRemaining, 1e-6)
        assertTrue(exemptSummary.artExempt)
    }

    @Test
    fun `recommendations put untaken art courses first when art credit is missing`() {
        val raw = listOf(
            TakenElectiveRaw(
                courseCode = "AES014X",
                courseName = "美术鉴赏",
                credit = "1.5",
                score = "90",
                gpa = "4.0",
                category = "公共选修课",
                termLabel = "2025-2026 ①",
                termSortKey = 20251,
            ),
        )
        val summary = summarizeElectives(raw, sampleCatalog, ElectivePrefs())
        val recs = buildCatalogRecommendations(sampleCatalog, summary)

        // 第一条应是未修的美育课（中国古典诗词中的品格与修养），最后一条应是已修的美术鉴赏
        assertEquals("中国古典诗词中的品格与修养", recs.first().course.name)
        assertFalse(recs.first().isTaken)
        assertEquals("美术鉴赏", recs.last().course.name)
        assertTrue(recs.last().isTaken)
    }

    @Test
    fun `fetchFirstValidCatalog returns fastest valid mirror without waiting for failed or slow source`() = runBlocking {
        val result = fetchFirstValidCatalog(listOf("https://official", "https://mirror")) { url ->
            if (url == "https://official") {
                delay(5_000)
                null
            } else {
                sampleCatalog.copy(termLabel = "remote-mirror")
            }
        }
        assertEquals("remote-mirror", result?.termLabel)
    }

    @Test
    fun `isArtExemptByProfile matches art majors and zhuanshengben only`() {
        assertTrue(isArtExemptByProfile("动画2401班", "艺术设计学院"))
        assertTrue(isArtExemptByProfile("视觉传达2402班", "艺术设计学院"))
        assertTrue(isArtExemptByProfile("环境设计2301班", "艺术设计学院"))
        assertTrue(isArtExemptByProfile("产品2401班", "艺术设计学院"))
        assertTrue(isArtExemptByProfile("计科2501(专升本)", "计算机与软件工程学院"))
        assertFalse(isArtExemptByProfile("机电2402班", "机械工程学院"))
        assertFalse(isArtExemptByProfile("电信2302班", "电气与电子工程学院"))
    }
}
