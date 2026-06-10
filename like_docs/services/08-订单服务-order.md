# 订单服务 · group-buy-order

> 应用名 `group-buy-order` ｜ 端口 `8098` ｜ 阶段三 ｜ 迁移现有（交易主链路）

## 1. 职责与边界
- **做**：拼团**组队** + **锁单** + **名额占用（防超卖）** + 拼团进度查询 + 订单状态。
- **不做**：折扣/试算（调活动）、支付/结算触发（归支付）、真实商品库存（调库存服务）。

## 2. 迁移来源
迁移现有 `trade` 域 lock 部分：
- 锁单规则链 `ActivityUsabilityRuleFilter → UserTakeLimitRuleFilter → TeamStockOccupyRuleFilter`
- 名额占用 `TradeRepository#occupyTeamStock`（**已有 Lua 原子防超卖**，核心资产，原样保留）

## 3. 数据库与表（`gb_order`）
| 表 | 说明 |
|---|---|
| `group_buy_order` | 拼团组队主表（team_id、target_count、complete_count、lock_count、status、有效期、回调配置） |
| `group_buy_order_list` | 用户订单明细（user_id、team_id、order_id、out_trade_no、status、biz_id） |
| `undo_log` | Seata（被支付结算事务作为分支时用） |

## 4. 对外接口
**REST**：
- `POST /api/v1/trade/lock_market_pay_order` 锁单
- `POST /api/v1/trade/query_group_buy_progress` 进度

**Feign 契约 `IOrderService`（`group-buy-order-api`）**：
- `lockMarketPayOrder(...)`、`queryGroupBuyProgress(teamId)`、`updateSettleStatus(...)`（供支付结算回调）

## 5. 上下游依赖
- 调用（Feign）：**活动**（试算/校验活动有效性）、**用户**（限购次数）、**商品/库存**（校验/扣减，按业务）。
- 被调：网关（锁单）、支付（结算改单状态）。
- 消费 MQ：支付成功事件 → 更新结算/成团统计。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis + Lua | **名额防超卖**（occupyTeamStock）+ setNx 兜底锁 | 核心资产，保留 |
| Redis ZSET | **滑动窗口限流**按 userId 限锁单（roadmap 1b） | 防刷单 |
| Redis 布隆 | 活动/商品存在性前置判断 | 防穿透 |
| Seata | 作为支付结算全局事务的分支（改订单状态） | `undo_log` |
| RocketMQ | 消费支付成功事件；发延迟消息做超时关单/解散 | 延迟消息 |
| Sentinel / Nacos | 限流熔断 / 注册配置 | — |

## 7. 关键流程（锁单）
```
lockMarketPayOrder:
 查幂等(out_trade_no 是否已锁)
 → Feign 活动试算+校验(status=1/时间/人群可见)
 → 规则链: 活动可用 → 用户限购(take_limit_count) → 名额占用(Redis Lua 防超卖)
 → 本地事务: 写 group_buy_order(开团) / updateAddLockCount(参团) + 写 group_buy_order_list
 → 失败回补名额(recoveryTeamStock)
```

## 8. 一致性策略
- 锁单写两表：**同库本地事务**（不需 Seata）。
- 名额占用：**Redis Lua 原子**（绝不进 Seata，避免热点行全局锁）。
- 被支付结算纳入 Seata 时，仅"改订单状态"这一分支参与。

## 9. 容错与降级
- 试算 Feign 失败 → Sentinel fallback（按策略拒单或降级）。
- 名额占用失败 → 返回 E0008（拼团已满）。

## 10. 配置项
- 限流阈值（ZSET 窗口）、超时关单时长、布隆预热。

## 11. 风险与遗留
- 现有坑：`out_trade_no` 列宽（已在测试库放宽到 32）、活动 status/人群校验语义，迁移时保留。
- 高并发热点 teamId：依赖 Redis Lua，不可退化为 DB 行锁或 Seata。
