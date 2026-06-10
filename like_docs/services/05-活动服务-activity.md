# 活动服务 · group-buy-activity

> 应用名 `group-buy-activity` ｜ 端口 `8096` ｜ 阶段二 ｜ 迁移现有（核心编排层）

## 1. 职责与边界
- **做**：① 拼团活动配置（`group_buy_activity`）管理；② **营销试算编排引擎**（`indexMarketTrial` + 责任链 `RootNode→SwitchNode→MarketNode→TagNode→EndNode/ErrorNode`）；③ 人群可见性校验（调标签服务）。
- **不做**：折扣计算（调优惠）、SKU 数据（调商品）、下单组队（归订单）。**定位为"读多写少的营销编排层"**。

## 2. 迁移来源
迁移现有 `activity` 域：活动配置 + 试算责任链（`DefaultActivityStrategyFactory` 及各 Node）。

## 3. 数据库与表（`gb_activity`）
| 表 | 说明 |
|---|---|
| `group_buy_activity` | 活动主表（activity_id、discount_id、target、take_limit_count、status、start/end、tag_id、tag_scope） |

## 4. 对外接口
**REST**：`POST /api/v1/market/index/query_group_buy_market_config`（营销首页试算）

**Feign 契约 `IActivityService`（`group-buy-activity-api`）**：
- `TrialBalanceDTO indexMarketTrial(MarketProductDTO)` —— 供订单锁单前校验/试算
- `GroupBuyActivityDTO queryActivity(activityId)` —— 校验活动有效性(status/时间)

## 5. 上下游依赖
- 调用（Feign）：**商品**（取 SKU/渠道映射）、**优惠**（折扣计算）、**标签**（人群命中判定）。
- 被调：网关（试算页）、订单（锁单前校验）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | 活动配置缓存、试算结果短缓存 | 防击穿（热点活动 Redisson 互斥重建）|
| Sentinel | 试算高 QPS 限流 + 各 Feign 出口 fallback | 降级返回底价 |
| Nacos | 注册 + 配置（开关切量等，迁现有 DCC） | `downgradeSwitch`/`cutRange` |

## 7. 关键流程（试算编排）
```
indexMarketTrial:
 RootNode(参数校验)
 → SwitchNode(降级/切量开关, 现 DCC→Nacos)
 → MarketNode(并行: Feign 商品取SKU + 活动取配置 → Feign 优惠算折扣价)
 → TagNode(Feign 标签判定人群可见 isVisible/isEnable)
 → EndNode(组装试算结果) / ErrorNode(无营销配置 E0002)
```

## 8. 一致性策略
读链路为主，无写事务。活动配置变更经缓存失效。

## 9. 容错与降级
- 任一下游(商品/优惠/标签)超时 → Sentinel fallback：标签降级放行、折扣降级返回原价、整体降级返回"无优惠可购买"。
- 试算结果短缓存削峰。

## 10. 配置项
- 试算结果缓存 TTL、降级开关、切量比例（Nacos）。

## 11. 风险与遗留
- 试算扇出链路长 → 并行调用 + 短缓存 + 降级，控制 P99。
- `status=1` 才生效、人群 `tag_id` 校验（现有坑点，迁移时保留语义）。
