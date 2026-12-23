# 实习签到定位与提交流程

本文只描述地址选择、坐标处理和签到提交的核心逻辑，不包含部署脚本、服务地址或任何真实凭据。

可运行参考实现见 [internship_checkin_reference.py](./internship_checkin_reference.py)。该实现使用 Python 存放，是为了尽量贴近整理时的客户端逻辑；其中距离公式、阈值判断和请求字段可直接迁移到 Kotlin。

## 1. 数据流

```text
输入关键词
  ├─ 查询官方签到点
  │    └─ data.address[] + data.range
  └─ 地图候选（可选）
       ├─ Nominatim
       └─ Photon
  ↓
合并、去重、排序
  ↓
用户选择地址候选
  ↓
读取第一个官方签到点
  ↓
计算候选坐标到官方点的球面距离
  ├─ 距离 <= 有效半径 × 容差比例 → 提交官方点坐标
  └─ 距离 >  有效半径 × 容差比例 → 提交候选原坐标
  ↓
构造 saveSign 表单并提交
```

这里的“模拟定位”不是随机偏移，也不会把任意地址强制改成官方坐标。现有逻辑只有在候选坐标进入容差范围时才吸附到官方签到点；范围外仍提交用户选择的原始坐标。

## 2. 候选地址

候选地址统一表示为：

```text
name       展示名称
address    完整地址，提交时优先使用
latitude   纬度
longitude  经度
radius     候选默认半径
source     official 或 map
```

官方签到点响应中的 `data.address` 是 `latitude,longitude` 字符串数组，`data.range` 是有效范围。解析时应逐项容错：忽略空值、缺少逗号或无法转为数字的元素；`range` 缺失或非法时使用 100，不能因单个坏元素丢弃整批结果。

## 3. 合并与排序

给定关键词时：

1. 保留官方签到点候选。
2. 合并地图服务返回的真实地址。
3. 按坐标四舍五入到 4 位小数去重；官方候选先加入，因此重复位置优先保留官方项。
4. 官方候选始终排在前面。
5. 地图候选按关键词匹配质量排序：
   - 名称包含关键词：优先级 0
   - 地址包含关键词：优先级 1
   - 其他：优先级 2
6. 最多返回 8 条。

关键词为空时直接返回最多 8 个官方签到点。

## 4. 坐标吸附

两点距离使用 Haversine 球面距离，地球半径取 `6371000` 米：

```text
dLat   = radians(lat2 - lat1)
dLon   = radians(lon2 - lon1)
a      = sin²(dLat / 2)
       + cos(radians(lat1)) × cos(radians(lat2)) × sin²(dLon / 2)
d      = 6371000 × 2 × asin(min(1, sqrt(a)))
```

吸附判定：

```kotlin
val radius = if (official.radius != 0.0) official.radius else 1000.0
val threshold = radius * maxOf(0.5, toleranceRatio) // toleranceRatio 默认 1.2
val snapped = distanceMeters <= threshold
```

命中时：

```text
submitLatitude  = official.latitude
submitLongitude = official.longitude
snapped         = true
```

未命中时：

```text
submitLatitude  = candidate.latitude
submitLongitude = candidate.longitude
snapped         = false
```

现有实现固定使用响应中的第一个官方签到点。若产品需要支持多个签到点，可以由调用方改为选择最近点，但必须作为明确的适配决策，不能默认修改协议语义。

## 5. 提交参数

提交端点为：

```text
POST ${IMS_BASE}/signMobile/saveSign.do
Content-Type: application/x-www-form-urlencoded
```

身份字段由宿主应用注入，参考实现不保存 Token：

```text
userCode
_userCode
access_token
_userType
userId
_userName
```

签到字段：

```text
signAddress      "latitude,longitude"
signAddressName  候选的完整 address；为空时退回 name
signStatus       默认空字符串
explain          默认空字符串
password         无签到密码时为空字符串
signDate         可选
doc              可选
```

坐标应使用普通十进制字符串，不使用科学计数法。参考实现最多保留 8 位小数并去掉末尾的零。

提交结果以响应中的 `flag` 为准，但还应再次查询签到报告确认最终记录状态。不要把 HTTP 200 等同于业务成功。

## 6. 最小适配步骤

1. 由宿主应用注入 `${IMS_BASE}`；不要把真实服务地址写进公共仓库。
2. 由登录模块提供 `access_token`、`userCode`、`userName` 和 `userType`；参考模块不接收账号密码。
3. 实现两个网络调用：
   - `POST ${IMS_BASE}/signMobile/querySignAdress.do`
   - `POST ${IMS_BASE}/signMobile/saveSign.do`
4. 用 `parse_official_points` 解析官方签到点，用 `merge_candidates` 合并地图候选。
5. 用户选择候选后调用 `plan_checkin`，得到最终坐标和 `snapped` 标记。
6. 调用 `build_save_sign_fields` 或 `submit_candidate` 提交，并记录 `snapped` 与最近官方点距离，便于排查。

## 7. 边界与隐私

- 地图服务不可用不应阻断官方签到点展示。
- 官方签到点查询失败时不要猜测签到点，应让上层决定重试或降级。
- 不要记录 Token、密码、姓名、学号、真实坐标或完整响应体。
- 不要提交与实习签到定位无关的系统代码、日志、抓包原文件、部署脚本或服务器配置。
- 单元测试只使用合成坐标与占位 Token，例如 `30.123456,120.123456` 和 `<token>`。

