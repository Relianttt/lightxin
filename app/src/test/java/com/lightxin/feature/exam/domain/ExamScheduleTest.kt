package com.lightxin.feature.exam.domain

import com.lightxin.core.auth.CasDesCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ExamScheduleTest {

    @Test
    fun `CasDesCipher matches uaac-server des js golden vectors`() {
        val vectors = listOf(
            "abc" to "B1F0F96F6236325F",
            "1234" to "91EA70186295EC2D",
            "123456" to "91EA70186295EC2D7544128D365B5FAF",
            "Abc@2026!" to "73205483F6FC6227A78224935549E25DD2CA90472E2191EF",
            "a1b2c3d4e5" to "B3E15B49F586B4C4CDDAB3A529AC7874878575E03FE37A40",
        )
        for ((plain, expectedHex) in vectors) {
            assertEquals("mismatch for $plain", expectedHex, CasDesCipher.encryptPortalPassword(plain))
        }
    }

    @Test
    fun `partitionExamSchedule splits upcoming and past and computes countdown`() {
        val now = LocalDateTime.of(2027, 1, 7, 10, 0)
        val snapshot = ExamScheduleSnapshot(
            schoolYear = "2026-2027",
            semester = "1",
            items = listOf(
                ExamScheduleItem(
                    courseName = "已考课程",
                    examName = "期末考试",
                    timeRaw = "2027-01-06 14:00-16:00",
                    campus = "新芜校区",
                    room = "博行楼 S101",
                    seatNumber = "4",
                ),
                ExamScheduleItem(
                    courseName = "复变函数",
                    examName = "期末考试",
                    timeRaw = "2027-01-08 14:00-16:00",
                    campus = "新芜校区",
                    room = "博行楼 N102",
                    seatNumber = "4",
                ),
                ExamScheduleItem(
                    courseName = "机械工程测试技术",
                    examName = "期末考试",
                    timeRaw = "2027-01-07 14:00-16:00",
                    campus = "新芜校区",
                    room = "博行楼 S101",
                    seatNumber = "4",
                ),
            ),
        )

        val partition = partitionExamSchedule(snapshot, now)
        assertEquals("2026-2027 第一学期", partition.termDisplay)
        assertEquals(2, partition.upcoming.size)
        assertEquals(1, partition.past.size)
        assertEquals("机械工程测试技术", partition.nextExam?.raw?.courseName)
        assertEquals("今天", partition.nextExam?.countdownLabel())
        assertTrue(partition.nextExam?.isUrgent == true)
        assertEquals("01/07", partition.nextExam?.dateMd)
        assertEquals("周四", partition.nextExam?.weekday)
        assertEquals("明天", partition.upcoming[1].countdownLabel())
        assertFalse(partition.past.single().isUrgent)
    }
}
