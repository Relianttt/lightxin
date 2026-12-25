---
doc_type: decision
category: architecture
status: active
date: 2026-12-25
tags: [tablet, adaptive, layout, motion, compose, designsystem]
---

# 平板与宽屏响应式 UI、双栏工作台及动效架构决策

## 背景

LightXin 原为纯手机单栏布局，在平板横竖屏下存在卡片过度拉伸、单屏信息密度失衡、多级跳转路径长等问题。在 `feat/tablet-ui` 完成全模块平板适配并在 `TB138FC` 真机横竖屏多轮验收后，形成本套响应式断点、双栏容器、右栏弹层与宽屏动效规范，作为后续新增页面与重构的统一约定。

## 决定

### 1. 三档窗口宽度断点与布局分工
- 统一由 `NavGraph.kt` 根部 `BoxWithConstraints` 实时计算 `LxWindowWidthClass` 并通过 `LocalLxWindowWidthClass` 下发：
  - **Compact (`< 600dp`)**：手机单栏，保留底部 `NavigationBar` 与全屏覆盖式转场，零回归。
  - **Medium (`600dp–839dp`，平板竖屏/分屏)**：启用左侧常驻可折叠侧栏 `LxSidebar`（默认收起 `72dp`）；正文维持单栏，经 `LxContentContainer(maxWidth = 640.dp)` 限宽居中；**首页 `HomeDashboard` 保持单列卡片堆叠**（`useTwoColumns = widthClass.supportsTwoPane`），避免 2–4 张卡片在竖屏硬挤两列造成下方大面积留白。
  - **Expanded (`>= 840dp`，平板横屏)**：首页为限宽 `960dp` 的双列 Bento，课表为左侧大字号格网 + 右侧详情卡；一级根页侧栏默认展开 `200dp`，进入二级页自动收窄 `72dp`；全屏沉浸与登录/扫码/录制页通过 `HideSidebarRoutes` 隐藏侧栏，登录/欢迎/跑步沉浸页走居中限宽兜底。

### 2. 双栏工作台与右栏嵌入契约
- 统一使用 `LxTwoPaneScaffold`：左栏固定 `340dp`，右栏为沉一档异色大圆角卡片容器（`LxPaneContainer`、`LxRadiusPane = 20.dp`），通过 `LocalInDetailPane` 通知子页处于嵌入态：
  - 嵌入态页面必须使用 `lxScreenContainerColor()`（透出容器底色）与 `lxScreenWindowInsets()`（清零重复系统栏安全区）；顶栏 `LxNavBar` 自动隐藏返回箭头（需要右栏内三级下钻时显式传 `showBackInDetailPane = true` 与 `backLabel`）。
  - 单页型或轻下钻模块（`劳动教育`、`考试成绩` + 右栏内下钻 `公选课学分`、`考试安排`、`素质学分`、`关于轻小信`）直接挂载到上级页右栏展开，**不再单独建半边留白的二级双栏页**。
  - 双 Tab 列表页（`学工在线`、`请假`、`报修`）在宽屏双栏下**继续使用 `LxTabPager`**，左栏保留左右手势滑动切换，同时按频道独立记忆右栏选中态，过滤视图切回「进行中」时自动校验回落空态。

### 3. 右栏专属弹层与弹窗限宽
- `LxTwoPaneScaffold` 在右栏大圆角容器内挂载 `LocalPaneSheetHost` 与 `LxPaneSheetLayer`：
  - `LxBottomSheet`（及基于它的 `LxOptionSheet`、`LxConfirmSheet`、`LxDateTimeSheet`、`LxDateRangeSheet`）在右栏嵌入态自动锚定到**右侧信息面板底部中央**（限宽 `520dp`，最高 `94%` 面板高度），仅遮罩右栏卡片内部（左侧导航与菜单清晰可交互），保留下拉关闭、点遮罩关闭、系统返回键与 `LxSheetScope.hide(then)`。
  - **新页面不得裸写 `ModalBottomSheet`**（`HolidayDatePicker` 与 `AiHomeworkDetailScreen` 已收口到 `LxBottomSheet`），否则在双栏右栏内会回退为全屏中央弹出、跨裂左右栏。
  - `LxDialog` 统一限宽 `widthIn(max = 420.dp)`，防止宽屏下对话框横向拉满。

### 4. 宽屏动效节奏、指示器滑移与防溢画约束
- 遵循「动画节奏统一（~340ms）、行为按场景区分」原则，所有参数收口至 `LxMotion.kt`：
  - **右栏内容切换（`LxTwoPaneScaffold`）**：退场 `fadeOut(PaneExitMs = 110)`，进场 `delay ContentDelayMs = 60` + `fadeIn(PaneEnterMs = 280)` + `slideInVertically(PaneShiftDp = 14dp)`，避免 `160ms` 瞬切与文字叠印。
  - **宽屏独立页 Push / Pop（`NavGraph.kt`）**：退场 `fadeOut(110ms) + ±2.5% 水平微移`，进场 `delay 60ms + fadeIn(280ms) + ±5% 方向性滑入`；侧栏一级 Tab（`HomeScreen.kt`）同步走 `110ms` 退场 + `60ms` 错峰 `280ms` 淡入与 `10dp` 上浮。
  - **防溢画铁律**：`NavHost` 外层内容容器（`LxSidebar` 右侧 `Box`）必须加 `.clipToBounds()`；否则竖屏 `Medium` 覆盖式转场中下层页的 `-25%` 视差位移会直接溢出画在左侧常驻导航栏之上形成动画残留。
  - **选中态指示器**：
    - `LxSidebar` 与 `LxSelectableGroupCard`（如「更多功能」服务卡）将**选中底色阴影 + 左侧橙色竖条作为一个整体**，以 `MoveStiffness` 临界阻尼弹簧平滑纵向滑移。
    - 左侧选中竖条统一内缩 `4dp`、固定最大高度 `20dp` 垂直居中（`3dp` 宽胶囊），避开 `LxGroupCard` 的 `16dp` 圆角裁切（贴边 `x = 0` 会导致首尾行被圆角斜切）。
    - `LxFilterTabs` 选中块采用外层 `drawBehind` 实体白色滑块，随 `LxTabPager` 手势 1:1 平移，点选走 `pagerSnap()` 临界阻尼弹簧。

## 考虑过的替代方案

- **宽屏独立页与右栏沿用 `160ms` 纯淡切**：真机录屏验证叠加首帧组合耗时后形同瞬切且有短暂叠印，否决。
- **宽屏双 Tab 用 `AnimatedContent` 替代 `LxTabPager`**：禁用左栏横向滑动且破坏与手机端一致的跟手肌肉记忆，否决。
- **右栏弹层直接用 Material 3 `ModalBottomSheet`**：系统弹窗窗口锚定全屏中央并遮罩整屏，破坏双栏空间归属感，否决。
- **平板竖屏（Medium）沿用首页双列 Bento**：首页常驻仅 2–4 张卡片，竖屏强分两列导致卡片局促且下方留白过多，否决。

## 后果

- 全部平板适配改动已通过 `test`、`lint`、`assembleRelease`，并在 `TB138FC` 真机完成横竖屏与右栏弹层验收，已 Fast-Forward 并入 `main`（`12bbfab`）。
- 后续新增嵌入右栏的页面只需复用 `lxScreenContainerColor()`、`lxScreenWindowInsets()` 与 `LxBottomSheet` 即可自动获得双栏底色、安全区及右栏中央弹层能力；若新增分组式左栏菜单，接入 `LxSelectableGroupCard` 即可复用选中阴影与竖条一体滑移。

## 关键文件

- [LxAdaptive.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/LxAdaptive.kt)
- [LxSidebarShell.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/LxSidebarShell.kt)
- [LxTwoPaneScaffold.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/LxTwoPaneScaffold.kt)
- [ClaudeSheets.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/ClaudeSheets.kt)
- [ClaudeComponents.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/ClaudeComponents.kt)
- [LxDialog.kt](../../app/src/main/java/com/lightxin/core/designsystem/component/LxDialog.kt)
- [LxMotion.kt](../../app/src/main/java/com/lightxin/core/designsystem/theme/LxMotion.kt)
- [NavGraph.kt](../../app/src/main/java/com/lightxin/navigation/NavGraph.kt)
- [HomeDashboard.kt](../../app/src/main/java/com/lightxin/feature/home/ui/HomeDashboard.kt)
- [MoreFeaturesScreen.kt](../../app/src/main/java/com/lightxin/feature/more/ui/MoreFeaturesScreen.kt)
