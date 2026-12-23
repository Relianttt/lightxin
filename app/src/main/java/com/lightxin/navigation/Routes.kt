package com.lightxin.navigation

import android.net.Uri
import kotlinx.serialization.Serializable

object Routes {
    const val ONBOARDING = "onboarding"
    const val LOGIN = "login"
    const val HOME = "home"

    // Checkin
    const val CHECKIN_LIST = "checkin/list"
    const val CHECKIN_DETAIL = "checkin/detail/{taskDateId}"
    fun checkinDetail(taskDateId: String) = "checkin/detail/$taskDateId"

    // Holiday
    const val HOLIDAY_REGISTER = "holiday/register/{holidayId}"
    fun holidayRegister(holidayId: String) = "holiday/register/$holidayId"

    // Running
    const val RUNNING_HOME = "running/home"
    const val RUNNING_ACTIVE = "running/active"
    const val RUNNING_SIM = "running/sim"
    const val RUNNING_RESULT = "running/result"
    const val RUNNING_ROUTE_SETTINGS = "running/route/settings"
    const val RUNNING_ROUTE_RECORD = "running/route/record"
    const val RUNNING_ROUTE_LIST = "running/route/list"
    const val RUNNING_ROUTE_IMPORT = "running/route/import"
    const val RUNNING_ROUTE_DETAIL = "running/route/detail/{templateId}"
    fun runningRouteDetail(templateId: String) = "running/route/detail/$templateId"

    // Running - 大二俱乐部 / 锻炼考勤
    const val RUNNING_CLUB_DETAIL = "running/club"
    const val RUNNING_EXERCISE_CHECK = "running/exercise/{autoId}/{memberId}"
    fun runningExerciseCheck(autoId: String, memberId: String) =
        "running/exercise/${Uri.encode(autoId)}/${Uri.encode(memberId)}"

    // Labor
    const val LABOR_SUMMARY = "labor/summary"

    // AI Class
    const val AICLASS_HOME = "aiclass/home"
    const val AICLASS_SCAN = "aiclass/scan"
    const val AICLASS_DETAIL = "aiclass/detail/{classId}"
    fun aiClassDetail(classId: String) = "aiclass/detail/${Uri.encode(classId)}"

    // More Features
    const val MORE_FEATURES = "more"

    // Exam
    const val EXAM_SCORES = "exam/scores"
    const val EXAM_ELECTIVE = "exam/elective"
    const val EXAM_SCHEDULE = "exam/schedule"

    // Credit
    const val CREDIT_OVERVIEW = "credit/overview"

    // AI Homework
    const val AICLASS_HOMEWORK_DETAIL = "aiclass/homework/{cwId}/{teachClassId}"
    fun aiClassHomeworkDetail(cwId: String, teachClassId: String) =
        "aiclass/homework/${Uri.encode(cwId)}/${Uri.encode(teachClassId)}"

    // Leave (请假)
    const val LEAVE_LIST = "leave/list"
    const val LEAVE_CREATE = "leave/create"
    const val LEAVE_DETAIL = "leave/detail/{executionId}"
    fun leaveDetail(executionId: String) = "leave/detail/${Uri.encode(executionId)}"

    // Repair (报修)
    const val REPAIR_LIST = "repair/list"
    const val REPAIR_CREATE = "repair/create"
    const val REPAIR_DETAIL = "repair/detail/{bxdh}"
    fun repairDetail(bxdh: String) = "repair/detail/${Uri.encode(bxdh)}"

    // Water (趣智校园)
    const val WATER_HOME = "water/home"
    const val WATER_LOGIN = "water/login"
    const val WATER_SCAN = "water/scan"
    const val WATER_DEVICE = "water/device/{mac}"
    fun waterDevice(mac: String) = "water/device/${Uri.encode(mac)}"

    // About
    const val ABOUT = "about"
}
