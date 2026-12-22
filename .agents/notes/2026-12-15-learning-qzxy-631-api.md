---
doc_type: learning
track: knowledge
status: active
date: 2026-12-15
tags: [qzxy, water, protocol, signature]
---

## 现象

LightXin 点「开始洗澡」时 `rateOrder` 返回 `success=false, errorCode=-1, errorMessage=系统版本错误,请更新到最新版本`；抓包显示 `0x23` 状态正常（`state=0, protocolType=10, randomNumber=00000000, macType=0039`），设备开阀前的蓝牙查询没问题。

## 根因

官方 Android 6.5.31 把蓝牙热水表订单接口整体换代，旧接口被服务端拒绝：

| 版本 | 开阀 | 结算 | 失败上报 |
|---|---|---|---|
| 6.5.28 / 旧 | `POST /order/downRate/bluetooth/rateOrder` | `POST /order/upload/bluetooth/data` | `POST /order/upload/bluetooth/fail` |
| 6.5.31 / 新 | `POST /order/bluetooth/app/downRate/rateOrder` | `POST /order/bluetooth/app/upload/data` | **尚未确认** |

- 只把 `version` 从 6.5.28 改到 6.5.30/6.5.31 不能修复；旧路径仍回「系统版本错误」。
- 新签名仍是双层 MD5，但外层密钥从 `sign-kailu-855c…` 换成 `sign-quzhi-d773120e929945b0d1c111e2d6bcf4c3`（官方 `libklcxkjencry.so` 的 `signParams1`）。参与签名的字段白名单不变。另一把 `sign-quzhi-6c28…` 对应 `signParams2`，这两个新订单接口没有用到。
- 新 `rateOrder` 的 `downData` 是**整帧 ASCII 文本的 hex**（含 `#`、CRC、末尾 `0a`），不再是 48 字节裸载荷 hex；`QzxyFrame.ratePayload` 统一转回裸载荷给蓝牙层。
- 新 `upload/data` 的 `xfData` 是 **0x85 应答的整帧 ASCII 文本**（大写 hex、以 `#` 开头、不含换行），不再是 42 字节裸载荷 hex；签名要按这个实际发送的文本计算。
- `User-Agent` 也随 6.5.31 抓包改为 `okhttp/4.10.0`。

## 解法 / 当前状态

- `QzxyApi` 的两条路径、`QzxyCrypto` 密钥、`QzxyFrame` 的整帧转换已改；`QzxyRepository` 在数据层完成裸载荷 ↔ 整帧文本转换，`WaterOrderRunner` 与设备帧协议不用改。
- 本地 `HAR/趣智校园热水-20261215.har` 回放会校验新签名、字段集合、48 字节费率载荷和 0x85 整帧。
- **未决**：旧 `upload/fail` 已失效，新失败上报接口没找到（`/order/bluetooth/app/upload/fail` 等候选均 404）。`0x21` 写费率失败时的撤销预扣路径暂时仍会失败，保留 `ActiveOrder`。下次有官方抓包或真机时优先补这个接口。

## 预防

- 以后服务端再次报「系统版本错误」时，先查官方最新版的抓包路径和 `libklcxkjencry.so` 的 `signParams1/2`，不要只改 `version` 参数。
- 不要把旧接口的裸载荷约定套到新整帧接口上；把转换收敛在 `QzxyRepository` + `QzxyFrame`，避免蓝牙层和单测跟着换口径。
