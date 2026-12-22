---
doc_type: decision
category: convention
status: active
date: 2026-12-11
tags: [designsystem, ui, unification, cards, errors, performance, aiclass, home, startup, running, club, qrcode]
supersedes:
  - 2026-10-18-decision-claude-ui-language.md (无卡片列表与并行隔离条款)
  - 2026-10-25-decision-global-ui-unification.md (局部组件收口补充)
---

# 轻小信设计语言 v2、启动提速与锻炼考勤修复方案

## 背景

项目先后经历了两套视觉语言，且冷启动、AI 课堂预热与大一大二锻炼考勤存在若干体验与稳定性隐患：
1. **UI 割裂**：旧层（居中衬线顶栏 `LxTopBar`、16dp 白卡、圆形 FAB、红图标 `LxError`）与新层（左对齐大标题 `LxNavBar + LxPageHeader`、去卡片列表、矩形 FAB、灰字 `LxErrorState`）并存；错误提示分裂为 7 种形态。
2. **冷启动运动卡片拉伸**：Splash 只等本地课表缓存即放行，而 `RunningCard` 数据在进首页后才拉取且被 `loadExtras()` 串行木桶等待拖慢，空态（~20dp）切数据态（54dp）导致卡片拉伸跳动。
3. **AI 课堂频繁转圈**：预热链路串行且纯内存，页面把全屏转圈绑死在 `courses == null`，且 `fetchCourses()` 内部串行等待 `getTermList` → `getCourses` → `loadTimetableSupplementCourses`（最长 5s）。
4. **大一大二俱乐部锻炼考勤隐患**：签到/签退共用 `checkType="1"` 但 UI 文案写死「开始锻炼」缺少签退状态提示；二维码在主线程逐像素生成；轮询网络异常被静默吞掉；缺亮度提升、60s 倒计时与打卡后自动回刷。

本方案在不推倒重写旧页面的前提下，统一 UI 设计语言、优化首页与 AI 课堂的数据拉取速度，并补齐锻炼考勤的稳定性与体验修复。

---

## 一、UI 设计语言 v2：统一骨架 + 同类归卡 + 克制反馈

### 1. 页面分层：一级重氛围，二级统骨架
- **一级根页面**（首页、课表、登录、欢迎页）：保留品牌叙事质感，允许使用衬线标题点缀（Newsreader + Noto Serif SC Regular）与独立展示卡片。
- **所有二级功能页**：统一使用 **`LxNavBar`（48dp，滚动后淡入小标题 + 0.5dp 底线）+ `LxPageHeader`（24sp 左对齐 SemiBold 无衬线大标题）**。
- 旧居中 `LxTopBar` 不再用于新页面；存量二级页（更多功能、AI 课堂、路线模拟、查寝详情、关于、跑步与俱乐部子页等）逐步切换为 `LxNavBar + LxPageHeader`。

### 2. 「同类归卡」容器规范
- **同一类或同一时间分组的内容收进同一张白卡**，既避免完全去卡片带来的松散感，也禁止给列表里的每一条单独套卡：
  - **按月/按年分组的流水**（请假、劳动教育、报修）：每个月份/年份组头（`LxMonthHeader` / `LxSectionLabel`）下方放一张 `LxGroupCard`，同组记录放进卡内。
  - **汇总 + 列表页**（考试成绩、素质学分）：顶部一张总览卡（`LxPanel`），下方记录列表整体收进一张 `LxGroupCard`。
  - **入口 / 设置 / 状态页**（更多功能、路线模拟、趣智校园、关于）：按语义分组放进 2–3 张 `LxGroupCard`。
- **卡片外框彻底统一**：`LxCard`、`LxPanel`、`LxGroupCard` 统一为 **16dp 圆角（`LxRadiusLg`）、`LxSurface` 底色、`0.5dp LxHairline` 细边、0dp 阴影**（将原 `LxGroupCard` 的 10dp 圆角统一为 16dp）。
- **卡内分隔线规范**：同卡内多行使用 `LxGroupDivider`（`0.5dp LxHairline`，右侧留 16dp），左侧按内容对齐缩进：纯文字 `16dp`、图标行 `48dp`、日期块行 `68dp`、缩略图行 `72dp`。

### 3. 控件几何与交互收口
- **按钮与输入框圆角折中统一为 `10dp`（`LxRadiusControl = 10.dp`）**，高度统一为 `50dp`；`LxButton` 系列内部直接对齐该圆角与高度，无需逐页改调用点。
- **悬浮主动作统一为 `LxFloatingAction`**：14dp 圆角矩形（陶土底 + 图标 + 短文案），淘汰圆形纯图标 FAB（AI 课堂同步切为「扫码」矩形按钮）。
- **弹层与表单统一**：确认、选项、详情、错误详情统一走 **`LxBottomSheet`（24dp 顶圆角）**；不再新增居中 `LxDialog`；禁止业务页裸用原生 M3 `OutlinedTextField`、`Button`、`RadioButton`、`ModalBottomSheet`、`Switch`（`HolidayRegisterScreen` 为首要清理目标）。
- **全局禁用 M3 默认水波纹**：所有 `.clickable` 统一走 `lxPressable` 或 `indication = null`（修复 `ClaudeComponents.kt` 与 `ClaudeSheets.kt` 遗漏点）。
- **色板唯一与 `LxRose` 退场**：全站仅用 `ClaudeTokens` 语义色；移除业务层对 `LxRose` 和 `MaterialTheme.colorScheme.error` 的直接引用，统一走 `LxDanger` / `LxDangerFill` / `LxDangerSurface`。

### 4. 错误提示与反馈四级体系

| 层级 | 场景 | 唯一标准组件 | 视觉规范 | 替代对象 |
|---|---|---|---|---|
| **L1 轻提示** | 提交结果、复制成功、网络抖动、权限提醒 | `LxSnackbarHost`（新增） | 12dp 圆角、暖深墨底（浅 `#232220` / 深 `#3D3D3A`）+ 暖白字 + 陶土操作文字 | 全站 11 处裸 M3 `SnackbarHost` + `NavGraph` 3 处 `Toast.makeText` |
| **L2 行内/局部错误** | 卡片内同步失败、缓存过期提醒、表单项校验 | `LxInlineErrorCard` / `LxField(error)` | 白卡 + 左侧 2–3dp 陶土细竖线 + `LxTextSecondary` + 右侧「重试」；表单项用 12sp `LxDanger` | 裸写 `Text(color = error)`、`LxErrorHint` |
| **L3 全屏加载失败** | 整页无缓存且加载失败 | `LxErrorState` | 无大红图标，居中 `LxTextMuted` 说明 + `LxGhostButton("重试")`（替换内部误用的 `LxSecondaryButton`） | 8 处旧 `LxError`、手写 `LeaveCreateScreen:200` |
| **L4 服务异常 / 会话失效** | 鉴权过期、第三方映射失败 | `LxSessionBanner` / `ServiceErrorCard` | 白卡 + 简短说明 + 主次操作；「查看错误详情」改走 **`LxBottomSheet`** | `ServiceErrorCard` 内部旧 `LxDialog` |

> **空态与加载态**：全屏空态统一 `LxEmptyState`（淘汰 48dp 大图标 `LxEmpty`）；全站骨架统一 `LxSkeletonBlock` / `LxSkeletonList`（淘汰首页 20dp 扫光 `LxShimmerCard`）。

---

## 二、首页冷启动防拉伸 & 数据拉取提速方案

### 1. 首页运动卡片：消灭拉伸与木桶等待
1. **锁定最小高度 + 等高加载占位**（`HomeDashboard.kt` `RunningCard`）：
   - 将 `RunningCard` 内容区统一固定 `defaultMinSize(minHeight = 54.dp)`；
   - 未加载完成时显示等高 `LxSkeletonBlock` 占位，不再短暂闪出「暂无运动数据」，数据到达后卡片高度零变化。
2. **运动进度 & 劳动工时接入本地快照**（复用 `SnapshotStore`）：
   - 冷启动直接从本地 Room `SnapshotStore` 读取上次缓存的 `RunningDashboard` 与 `HoursSummary`（按 `userCode` 隔离），首帧直接画真实进度条，后台静默刷新替换；**不拉长 Splash 超时时间**，保持秒开体验。
3. **拆开 `loadExtras()` 的木桶等待**（`HomeViewModel.kt:220-245`）：
   - 将 `running` / `labor` / `holiday` 从「三路全部 `await()` 后统一 `update`」改为**三路独立 `launch`，谁先返回谁先更新 `_uiState`**，避免慢接口拖累运动卡片。
4. **首屏网络请求提前到 `HomeBootstrap.load()` 并发抢跑**：
   - 在 `MainActivity.onCreate` 触发 `HomeBootstrap.load()` 时，除课表和查寝外，同步异步发起 `running` / `labor` / `holiday` 刷新（仍只以课表本地缓存就绪作为 Splash 放行条件），利用 Splash + 首帧绘制窗口提前几百毫秒把请求发出去。

### 2. AI 课堂：分层缓存 + 缩短网络串行链路

#### 缓存分层原则
- **课程列表（`courses`）→ 本地持久化快照 + 内存缓存**：一学期几乎不变，复用 `SnapshotStore` 按 `userCode` 落盘，冷启动点进 AI 课堂直接秒出课程列表，后台静默刷新；退出登录或 `resetFifSession()` 时同步清除。
- **实时上课状态（`workingRecord`）→ 严格仅内存缓存**：强实时（20 秒 TTL），绝不落盘；如 `mappingFailure != null`（被官方 App 顶号），优先展示 `FifMappingErrorPage`，不用本地缓存掩盖账号异常。

#### 网络拉取提速（砍掉串行 RTT 与阻塞等待）
1. **去掉全屏转圈阻塞**（`AiClassHomeScreen.kt:116`）：
   - 移除 `uiState.isLoading` 的全屏 `LxProgressIndicator()`，直接渲染 `AiClassContent`；顶部沿用现有轻文案提示「正在更新课堂状态…」，底部课程区仅在「无本地缓存且加载中」时展示 2–3 行 `LxSkeletonBlock`，**确保右下角「扫码」与「数字码签到」随时可用**。
2. **`fetchCourses()` 跳过冗余查学期 + 补充课表异步合并**（`AiClassRepository.kt:90-150`）：
   - 将上次成功的 `(termYear, term)` 一并存入课程快照；刷新时**直接跳过 `getTermList`（省 1 次完整 RTT）**，直接并发请求 `getCourses(termYear, term)` 与 `loadTimetableSupplementCourses(termYear, term)`（仅在主课程返回空或首次无缓存时再调 `getTermList`）。
   - **主课程列表返回后立刻发布到内存与本地快照**，不等最多耗 5 秒的 `loadTimetableSupplementCourses()`；补充课表返回后再异步 merge 写回。
3. **预热提前到 `HomeBootstrap.load()` 抢跑**：
   - 将 `checkAiClassSession()` → `warmUp()` 从 `HomeViewModel.init` 前移至 `HomeBootstrap.load()` 中独立异步协程发起（不阻塞 Splash），冷启动即开始 FIF SSO 与实时上课状态拉取。
4. **优化 `FifSessionManager.runSsoChain()` 并发度**（`FifSessionManager.kt:158-170`）：
   - `performSsoRedirect` 拿到 `fifToken` 后，验证 `fetchUserMapping(fifToken)` 若不依赖 `establishSession` 的 `SESSION` Cookie，则将 Step 2（`establishSession`）与 Step 3（`fetchUserMapping`）改为 `coroutineScope { async }` 并行执行，再省 1 次 RTT。

---

## 三、大一大二俱乐部与锻炼考勤（二维码打卡）修复与体验优化

### 1. 签到 / 签退协议确认与 UI 状态感知
- **协议保持不变**：`ExerciseQrPayload.kt` 的 `checkType = "1"`、`qrCodeType = 1` 是原 App 实机确认常量，固定点位打卡机/服务端按同一任务下的扫码次序自动判定签到（开始）与签退（结束），**不需要新增独立签退接口**。
- **补足签退状态感知与文案**（`ClubDetailScreen.kt`、`ClubDetailMapper.kt`）：
  - 若 `task.checkRecords` 中存在 `endDate.isBlank()`（或服务端标记为进行中）的未结束记录，在任务卡内展示一条轻量提示（如「今日 HH:mm 已签到，离开时请再次出示二维码完成签退」），并将主按钮文案切为**「出示签退二维码」**；
  - 常规状态下按钮文案由「开始锻炼」改为**「出示打卡二维码（签到 / 签退）」**，并在 `ExerciseCheckScreen` 副标题说明「签到与签退共用此码，由打卡机自动识别」。
- **页面骨架统一**：`ClubDetailScreen` 与 `ExerciseCheckScreen` 同步由旧 `LxTopBar` 切换为 `LxNavBar + LxPageHeader`，历史打卡异常点色由 `LxRose` 切为 `LxDanger`。

### 2. 二维码生成、轮询与边界稳定性修复（4 项）
1. **将二维码编码与位图生成移出主线程 + 批量写像素**（`QrBitmap.kt`、`ExerciseCheckScreen.kt:45`）：
   - 将 `QrBitmap.kt:13-17` 的 512×512 共 262,144 次 `bitmap.setPixel()` 改为预分配 `IntArray(size * size)` 填充后调用一次 `bitmap.setPixels(pixels, 0, size, 0, 0, size, size)`；
   - `ExerciseCheckScreen` 不再在 `remember` 中同步执行编码，改用 `produceState<ImageBitmap?>(null, uiState.qrContent) { value = withContext(Dispatchers.Default) { qrImageBitmap(uiState.qrContent) } }`，彻底消除进页与重试时的主线程掉帧。
2. **轮询网络异常不再静默吞掉**（`ExerciseCheckViewModel.kt:69`、`ExerciseCheckScreen.kt`）：
   - 保留单次失败继续轮询的容错策略，但区分 `Result.failure` 与正常 `hasResult=NO`：在 `ExerciseCheckUiState` 新增 `pollWarning: String?`（连续失败 ≥ 2 次时置为「网络波动，正在继续重试…」，恢复后清空），UI 层用 L2 `LxInlineErrorCard` 轻量提示，避免信号差时用户干等 60 秒无任何反馈。
3. **扫码友好体验增强**（`ExerciseCheckScreen.kt`、`ExerciseCheckViewModel.kt`）：
   - **自动拉高屏幕亮度**：通过 `DisposableEffect` 读取当前 `Activity.window.attributes.screenBrightness`，进入 `POLLING` 态临时设为 `0.9f`，退出页面或进入 `SUCCESS`/`TIMEOUT` 时恢复原值；
   - **60 秒过期倒计时**：在 `ExerciseCheckUiState` 暴露 `remainingSeconds`（每秒递减）并在二维码下方展示脉冲点 + 剩余秒数，让用户明确码何时失效；
   - **深色模式白卡安全白边**：将二维码 `Image` 包进 `16dp` 圆角纯白 `Surface(color = Color.White)` 容器（内边距 `16.dp`），确保深色模式下打卡机也能稳定识别。
4. **空值保护与打卡后自动回刷**（`ExerciseCheckViewModel.kt`、`ClubDetailScreen.kt`、`NavGraph.kt`）：
   - `startSession()` 在生成二维码前校验 `autoId`、`memberId`、`studentCode` 均非空；任一为空直接切到错误态提示「登录信息或任务参数缺失，请返回重试」，不生成无效二维码并空跑 60 秒轮询；
   - 打卡成功（`CheckPhase.SUCCESS`）时，向 `navController.previousBackStackEntry?.savedStateHandle` 写入 `club_need_refresh = true`（并在成功页提供「返回俱乐部详情」按钮），`ClubDetailScreen` 监听该标记触发 `ClubDetailViewModel.load()` 自动刷新，返回即可看到刚产生的签到/签退记录。

---

## 四、分阶段落地清单

1. **阶段 1 — 设计系统底座收口（改 `core/designsystem/`，零业务改动生效 70%）**
   - `ClaudeComponents.kt`：`LxGroupCard` 圆角改 `16.dp`；`LxErrorState` 按钮改 `LxGhostButton`；新增 `LxSnackbarHost` 与 `LxSwitch`；补齐遗漏 `.clickable` 的 `indication = null` / `lxPressable`。
   - `LxLoadingState.kt`：`LxError` 内部委托给 `LxErrorState`。
   - `ServiceErrorCard.kt`：错误详情由 `LxDialog` 改为 `LxBottomSheet`。
   - `LxButton.kt` & `LxDialog.kt`：按钮圆角统一 `10.dp` / `50.dp` 高；`LxDialog` Destructive 色由 `LxRose` 改 `LxDanger`。
2. **阶段 2 — 冷启动与 AI 课堂提速**
   - `HomeDashboard.kt` / `HomeViewModel.kt` / `HomeBootstrap.kt`：运动卡片锁定 `54.dp` 最小高度 + 接入 `SnapshotStore` + 拆开 `loadExtras()` 三路独立更新 + 提前并发抢跑。
   - `AiClassRepository.kt` / `AiClassViewModel.kt` / `AiClassHomeScreen.kt` / `FifSessionManager.kt`：课程列表接入 `SnapshotStore`（含 `termYear/term`）、跳过冗余 `getTermList`、主课程先上屏/补充课表异步合并、移除全屏转圈、SSO 预热前移与 Step 2/3 并行核验。
3. **阶段 3 — 页面外壳统一与「同类归卡」**
   - `MoreFeaturesScreen`、`AiClassHomeScreen`、`RouteSimulationSettingsScreen` 切 `LxNavBar + LxPageHeader`（AI 课堂换矩形 `扫码` FAB）；清理 `HolidayRegisterScreen` 原生 M3 控件；全站替换 `LxSnackbarHost`。
   - `LeaveListScreen`、`RepairListScreen`、`ExamScreen`、`CreditScreen`、`LaborSummaryScreen` 按月/按类包入 `LxGroupCard` + `LxGroupDivider`。
4. **阶段 4 — 俱乐部与锻炼考勤修复**
   - `QrBitmap.kt` & `ExerciseCheckScreen.kt`：`setPixels` 批量写入 + `Dispatchers.Default` 异步生成、纯白圆角容器、临时亮度提升、60s 倒计时、`LxNavBar + LxPageHeader`。
   - `ExerciseCheckViewModel.kt`：参数非空保护、轮询连续失败暴露 `pollWarning`（L2 轻提示）、保留 `checkType="1"`。
   - `ClubDetailScreen.kt` & `NavGraph.kt`：签到/签退状态感知文案与提示、打卡成功后通过 `savedStateHandle` 触发 `ClubDetailViewModel.load()` 自动回刷。
