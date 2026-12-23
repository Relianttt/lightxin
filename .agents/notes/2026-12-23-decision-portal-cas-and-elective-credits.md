---
doc_type: decision
category: architecture
status: active
date: 2026-12-23
tags: [exam, portal, cas, des, elective, snapshot, remote-catalog]
---

# 门户 CAS 换票（考试安排）与公选课学分架构决策

## 1. 门户 `zhxy-portal` 考试安排与 CAS 换票

### 事实与约束
- `GET https://in.aiit.edu.cn/zhxy-portal/portal/selectExamInformation.do` 仅认门户 `JSESSIONID`（不认移动端 `access_token`），无有效会话时返回 HTTP 500 HTML 页。
- `https://in.aiit.edu.cn/uaac-server/login` 为标准 CAS 表单（`lt` + `execution` + `_eventId=submit` + `loginType=LOGINNAME`），正常登录无验证码（连续错 > 5 次才触发），且 **2026-12-23 双端实测不会踢掉 Web 端会话**。
- **加密陷阱**：`uaac-server/js/zhxy/des.js` 为 Guapo 2006 DESCore，其 `generateKeys` 使用非标准 PC-1 密钥置换（按 `i=0..6, k=7..0` 取 `8*k+i`），直接调用标准 `DES/ECB` 会算错密文。`core/auth/CasDesCipher.kt` 通过 PC-1 位重排复用 JVM `DES/ECB/NoPadding`，并以 5 组 `des.js` 黄金向量固化在 `ExamScheduleTest.kt`。

### 会话与展示策略
- **异步预热**：主登录 `getToken.do` 成功后，`LoginViewModel` 异步调用 `ExamScheduleRepository.warmUpAfterLoginAsync()`，不阻塞主登录。
- **不碰 `RememberedLoginStore`**：不复用“记住密码”做暗箱免密；`JSESSIONID` 落盘 `SnapshotKeys.PortalSession`，排考结果落盘 `SnapshotKeys.ExamSchedule`。
- **会话过期降级**：首页保持沉默（仅读缓存，有待考场次才在运动卡片上方浮现）；二级页 `ExamScheduleScreen` 直接复用 `LxSessionBanner`，点击「重新同步」弹出 `LxBottomSheet` 输入一次密码换票。
- **跨页实时同步**：`ExamScheduleRepository` 暴露 `scheduleFlow`，`HomeViewModel` 订阅并在下拉刷新时静默刷新。

## 2. 公选课学分进度与选课规划

### 规则依据
- 依据《校教字〔2020〕9号》及 2025-2026 春季学期两份官方通知：公选课总计修满 **8 学分**，其中**美育类 ≥ 2 学分**（动画、产品设计、环境设计、视觉传达设计及专升本各专业豁免）；每学期限 1 门校内公选 + 智慧树/讯飞智慧课程各 1 门网课。

### 目录单一事实来源与远程热更新
- `app/src/main/assets/elective_catalog.json` 同时作为 APK 内置离线兜底与远程拉取的唯一源文件，不在仓库维护第二份。
- `ElectiveRepository` 使用独立裸 `OkHttpClient`（5s 超时，不挂学校 `AuthInterceptor`）并行竞速拉取 GitHub Raw 与 jsDelivr 镜像，先返回合法目录（`courses` 非空且 `totalRequired > 0`）者胜出并立即取消另一路，写入 `SnapshotKeys.ElectiveCatalog`（24h TTL，二级页下拉刷新强制重拉，失败静默保留旧缓存/内置兜底）。

### 识别与自动美育豁免
- 公选课识别走三层匹配：课程类别含公选/任选、`AES*X`/`REG*X` 代码前缀、或归一化课名命中 153 门官方目录；同课重修按 `courseKey` 去重且仅计及格学分；未命中历史旧课支持用户点击手动归类并持久化到 `SnapshotKeys.ElectivePrefs`。
- 美育豁免不留手动开关：`ElectiveRepository` 复用 `LeaveRepository.getDefaults()` 获取 `bjmc`/`yxmc`，经 `isArtExemptByProfile()` 自动识别艺术 4 专业与专升本并缓存（仅首次查询一次）。

## 关键文件
- [CasDesCipher.kt](../../app/src/main/java/com/lightxin/core/auth/CasDesCipher.kt)
- [ExamScheduleRepository.kt](../../app/src/main/java/com/lightxin/feature/exam/data/ExamScheduleRepository.kt)
- [ElectiveRepository.kt](../../app/src/main/java/com/lightxin/feature/exam/data/ElectiveRepository.kt)
- [ElectivePlanner.kt](../../app/src/main/java/com/lightxin/feature/exam/domain/ElectivePlanner.kt)
- [ExamScheduleTest.kt](../../app/src/test/java/com/lightxin/feature/exam/domain/ExamScheduleTest.kt)
- [ElectivePlannerTest.kt](../../app/src/test/java/com/lightxin/feature/exam/domain/ElectivePlannerTest.kt)
