# 优惠服务 · group-buy-promotion

> 应用名 `group-buy-promotion` ｜ 端口 `8095` ｜ 阶段二 ｜ 迁移现有

## 1. 职责与边界
- **做**：折扣配置管理 + **4 种折扣策略的无状态计算**（ZJ 直减 / MJ 满减 / N 元购 / ZK 折扣）。
- **不做**：试算编排（归活动服务）、活动配置（归活动）。**纯计算、无副作用、不反向依赖他人**（避免循环依赖）。

## 2. 迁移来源
迁移现有 `activity` 域的 `group_buy_discount` + `IDiscountCalculateService` 的 4 个实现（`ZJCalculateService`/`MJCalculateService`/`NCalculateService`/`ZKCalculateService`）。

## 3. 数据库与表（`gb_promotion`）
| 表 | 说明 |
|---|---|
| `group_buy_discount` | 折扣配置（discount_id、market_plan、market_expr、discount_type、tag_id） |

## 4. 对外接口
**Feign 契约 `IPromotionService`（`group-buy-promotion-api`）**：
- `DiscountResultDTO calculate(discountId, originalPrice, userId)` → 返回成交价/优惠额
- `GroupBuyDiscountVO queryDiscount(discountId)`

**REST**：折扣配置后台管理接口（增删改查）。

## 5. 上下游依赖
- 被调：活动服务（试算时计算折扣价）。
- 调用：无（纯函数式计算）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | 折扣配置缓存 | 配置变更失效 |
| Nacos / Sentinel | 注册配置 / 限流 | — |

## 7. 关键流程
`calculate(discountId, originalPrice)` → 查折扣配置（缓存）→ 按 `market_plan` 选策略 → 套 `market_expr` 算成交价。

## 8. 一致性策略
无状态，无事务。配置变更经缓存失效即可。

## 9. 容错与降级
- 折扣计算异常 → 降级返回原价（不优惠），由活动服务决定是否继续。
- `discountCalculateServiceMap` 中无对应 `market_plan` → 明确报错（对应现有 E0001），不静默。

## 10. 配置项
- 各策略开关；缓存 TTL。

## 11. 风险与遗留
- 折扣表达式 `market_expr` 解析需健壮（脏配置防御）。
- 新增折扣类型时只需加策略实现 + 配置，符合开闭原则。
