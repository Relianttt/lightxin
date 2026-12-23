# 实习签到接口协议

本文记录智慧实习客户端中与实习签到相关的请求结构，供 LightXin 适配时参考。
内容基于客户端行为整理，不是学校或服务方公开的正式接口文档；服务端行为可能随版本变化，接入前应以实际环境验证为准。

> 安全约定：本文只保留接口路径、字段名和流程，不包含任何服务地址、端口、账号、密码、Token、密钥、学号、姓名、设备信息或部署配置。实际服务地址应由本地配置注入，不应提交到仓库。

定位选择、坐标吸附与提交参数的独立参考实现见 [internship-checkin-flow.md](./internship-checkin-flow.md) 和 [internship_checkin_reference.py](./internship_checkin_reference.py)。

## 1. 术语与约定

| 占位符 | 含义 |
| --- | --- |
| `${AUTH_BASE}` | 统一身份认证服务根地址，由本地环境配置提供 |
| `${IMS_BASE}` | 实习管理服务根地址，由本地环境配置提供 |
| `access_token` | 统一身份认证服务签发的访问令牌 |
| `ims_token` | 实习管理服务登录后返回的令牌 |

除特别说明外：

- 请求方法均为 `POST`
- 请求体编码为 `application/x-www-form-urlencoded`，字符集为 UTF-8
- 响应为 JSON
- `flag` 是业务成功标记，不应只根据 HTTP 状态码判断结果
- 字段名区分大小写，需保持与客户端一致

## 2. 推荐调用顺序

1. 调用统一身份认证登录，获取 `access_token` 和用户身份信息
2. 调用实习管理服务登录，获取 `ims_token`
3. 调用签到地址查询，获取签到点、有效范围与签到统计
4. 调用签到报告查询，确认当天是否已有记录及审核状态
5. 需要签到时调用签到提交接口
6. 提交后重新查询报告，以服务端返回状态为准

统一身份认证登录和实习管理登录是两个独立入口。客户端在部分网络环境下可能拿不到 `ims_token`，应允许页面降级展示，不要因单个登录入口失败而阻断整个应用。

## 3. 统一身份认证登录

### 请求

`POST ${AUTH_BASE}/zhxy-information/mobile/getToken.do`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `userCode` | string | 是 | 学号或平台账号 |
| `password` | string | 是 | 客户端加密后的密码密文 |

密码加密算法与密钥属于客户端实现细节，应从当前客户端版本获取或由平台配置注入，不可硬编码在文档、源码或版本库中。

### 响应

典型结构如下，部分版本会同时提供驼峰与下划线字段：

```json
{
  "flag": true,
  "msg": "",
  "data": {
    "token": {
      "access_token": "<token>",
      "refresh_token": "<token>",
      "userCode": "<user-code>",
      "userName": "<user-name>",
      "userType": "<user-type>"
    }
  }
}
```

适配时需要兼容以下别名：

- `access_token` / `accessToken`
- `refresh_token` / `refreshToken`
- `userCode` / `user_code`
- `userName` / `user_name`
- `userType` / `user_type`

若 `flag` 为 `false`，优先读取 `msg` 或 `message` 作为错误提示。

## 4. 实习管理登录

### 请求

`POST ${IMS_BASE}/tokensMobile/login.do`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `userCode` | string | 是 | 学号或平台账号 |
| `password` | string | 是 | 客户端加密后的密码密文 |

该入口的密码密文格式与统一身份认证入口可能不同，不能直接复用。

### 响应

典型字段：

- `flag`：登录是否成功
- `message`：失败原因
- `model.token` 或 `data.token`：`ims_token`
- `model.userCode` 或 `data.userCode`：用户标识
- `model.userType` 或 `data.userType`：用户类型
- `appId`：客户端标识，由运行环境提供，不在文档中记录

## 5. 实习 H5 接口通用鉴权字段

实习签到相关接口通常需要同时携带以下身份字段：

| 字段 | 说明 |
| --- | --- |
| `userCode` | 用户标识 |
| `_userCode` | 用户标识副本 |
| `access_token` | 统一身份认证令牌；部分入口也可使用 `ims_token` |
| `_userType` | 用户类型 |
| `userId` | 用户标识 |
| `_userName` | 用户姓名 |

缺少身份字段或字段不一致时，服务端可能返回业务失败，即使 HTTP 状态码为 200。

## 6. 查询签到地址与统计

### 请求

`POST ${IMS_BASE}/signMobile/querySignAdress.do`

在通用鉴权字段基础上增加：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `userId` | string | 是 | 用户标识 |
| `_userName` | string | 是 | 用户姓名 |

### 响应

典型结构：

```json
{
  "flag": true,
  "data": {
    "address": ["<latitude>,<longitude>"],
    "range": "<radius>",
    "signNum": "<signed-count>",
    "shouldNum": "<required-count>",
    "avgNum": "<average-count>",
    "currentTime": "<server-time>"
  }
}
```

字段说明：

- `data.address`：签到点坐标数组，每个元素为 `latitude,longitude` 字符串
- `data.range`：签到点有效范围，单位由服务端约定
- `data.signNum`：累计签到次数
- `data.shouldNum`：应签到次数
- `data.avgNum`：平均签到次数或统计值
- `data.currentTime`：服务端当前时间

客户端应容忍 `address` 为空、数组元素格式异常或字段缺失，不要把坐标解析失败当成登录失败。

## 7. 查询签到报告

### 请求

`POST ${IMS_BASE}/signMobile/getSignStuReport.do`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| 通用鉴权字段 | - | 是 | 见第 5 节 |
| `userId` | string | 是 | 用户标识 |
| `_userName` | string | 是 | 用户姓名 |
| `studentCode` | string | 是 | 学号 |
| `studentName` | string | 是 | 姓名 |
| `currentPageNo` | string | 否 | 页码，默认 `1` |
| `pageSize` | string | 否 | 每页数量 |

### 响应

典型结构：

```json
{
  "flag": true,
  "rows": [
    {
      "id": "<attendance-id>",
      "attendanceDate": "<yyyy-MM-dd>",
      "firstAttendanceStatus": "<status>",
      "signTime": "<time>",
      "firstAttendanceTime": "<time>",
      "auditResult": "<audit-result>"
    }
  ]
}
```

`firstAttendanceStatus` 的常见取值：

| 值 | 含义 |
| --- | --- |
| `1` | 未签到 |
| `2` | 已登记 |
| `3` ~ `7` | 已签到类状态 |
| `20` | 审核中 |
| `21` | 审核驳回 |

不同服务端版本可能增加新状态，未知值应原样保留并显示为服务端状态，不要自行猜测为成功。

## 8. 提交实习签到

### 请求

`POST ${IMS_BASE}/signMobile/saveSign.do`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| 通用鉴权字段 | - | 是 | 见第 5 节 |
| `userId` | string | 是 | 用户标识 |
| `_userName` | string | 是 | 用户姓名 |
| `signAddress` | string | 是 | 经纬度，格式为 `latitude,longitude` |
| `signAddressName` | string | 否 | 地址名称 |
| `signStatus` | string | 否 | 签到状态，空字符串或服务端约定值 |
| `explain` | string | 否 | 说明 |
| `password` | string | 否 | 签到密码；无密码场景传空字符串 |
| `signDate` | string | 否 | 指定日期，格式由服务端约定 |
| `doc` | string | 否 | 附件或证明字段，可为空 |

坐标应使用十进制经纬度字符串，避免科学计数法、额外空格或非数字字符。签到前建议先用签到报告确认当天状态，避免重复提交。

### 响应

典型字段：

- `flag`：提交是否成功
- `msg` 或 `message`：失败原因或提示
- 部分版本会返回额外业务字段，应以服务端实际响应为准

提交成功后再次调用签到报告查询，确认记录状态和审核结果，不要仅凭本次响应提示用户“签到成功”。

## 9. 客户端适配建议

1. **配置分离**：把服务根地址和客户端标识放入本地配置或构建变体，源码只保留占位符与读取逻辑。
2. **令牌生命周期**：`access_token` 过期时重新登录，不要在日志、崩溃上报或界面中输出明文 Token。
3. **失败降级**：统一身份认证、实习管理登录、签到点查询各自失败时，分别展示可恢复状态。
4. **幂等保护**：提交按钮在请求期间禁用，提交后以报告查询结果为准。
5. **字段兼容**：解析响应时同时兼容驼峰、下划线和空字符串，未知字段不要导致反序列化失败。
6. **隐私最小化**：不要在仓库、Issue、截图或测试夹具中放入真实学号、姓名、Token、密码、设备信息或私有服务地址。

## 10. 提交前安全检查清单

- [ ] 文档与测试数据中没有私有 IP、域名、端口或内网路径
- [ ] 没有账号、密码、Token、Cookie、密钥、证书或客户端标识
- [ ] 没有真实学号、姓名、手机号、地址、签到坐标或设备信息
- [ ] 没有日志、抓包原文件、签名文件或部署脚本
- [ ] 示例值均使用 `<placeholder>` 或合成数据
- [ ] 新增实现通过 `lint`、`test` 与构建检查
