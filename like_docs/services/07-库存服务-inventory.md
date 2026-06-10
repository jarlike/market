# 库存服务 · group-buy-inventory

> 应用名 `group-buy-inventory` ｜ 端口 `8105` ｜ 阶段三 ｜ 全新

## 1. 职责与边界 ★（重要：与"拼团名额"区分）
- **做**：**真实商品 SKU 库存**的扣减 / 锁定 / 释放 / 回补，库存预扣（Redis）+ 异步落库 + 对账。
- **不做**：**拼团组队名额**（`group_buy_order.lock_count ≤ target_count`）——那是营销玩法的"名额"，仍留在**订单服务**用 Redis Lua 原子占用，**不在本服务**。

> **为什么这样切**：现有代码中"库存"= 拼团目标量(target)，靠订单服务 Redis Lua 占用，是与 `group_buy_order` 同库的本地原子操作。若把这个名额拆到库存服务，会把一次本地原子更新退化为跨服务分布式事务，反而引入超卖风险与性能瓶颈。因此库存服务**只承载真实商品供给库存**这一全新职责；拼团名额防超卖留在订单服务。

## 2. 迁移来源
全新。可借鉴订单服务 `occupyTeamStock` 的 Lua 原子化思路。

## 3. 数据库与表（`gb_inventory`）
| 表 | 说明 |
|---|---|
| `inventory` | 商品库存（goods_id、total_stock、available_stock、locked_stock、version） |
| `inventory_log` | 库存流水（幂等：biz_no 唯一） |
| `undo_log` | Seata AT 回滚日志 |

## 4. 对外接口
**Feign 契约 `IInventoryService`（`group-buy-inventory-api`）**：
- `boolean deduct(goodsId, count, bizNo)` 扣减（下单/支付）
- `boolean lock(goodsId, count, bizNo)` 预占 / `release(...)` 释放
- `int queryAvailable(goodsId)` 查可用

## 5. 上下游依赖
- 被调：订单服务（下单扣/锁库存）、支付服务（支付成功确认扣减）。
- 调用：无。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | **库存预扣 Lua 原子**（读→扣→不足回退）、热点库存缓存 | 与订单 Lua 同思路 |
| Seata | 强占库存时与订单写库同全局事务（AT） | `undo_log` |
| RocketMQ | 预扣 + 异步落库对账、超时释放（延迟消息） | 最终一致兜底 |
| Sentinel / Nacos | 限流 / 注册配置 | — |

## 7. 关键流程
- **强一致路径**：下单 → 订单服务 `@GlobalTransactional` → 调本服务 `deduct`（Seata 分支，DB 行锁/乐观锁 version）。
- **高并发路径**：Redis Lua 预扣（毫秒级）→ 发 MQ 异步落库 → 对账补偿。两种模式按业务量选用。

## 8. 一致性策略
- 强占：Seata AT；预扣：Redis + MQ 最终一致 + 定时对账。
- 幂等：`inventory_log.biz_no` 唯一索引。

## 9. 容错与降级
- Redis 故障 → 降级直连 DB 乐观锁扣减（限流保护）。
- 超时未支付 → MQ 延迟消息触发库存释放。

## 10. 配置项
- 预扣模式开关、对账周期、库存预警阈值。

## 11. 风险与遗留
- Redis 与 DB 库存对账是关键，需定时核对 + 告警。
- 与订单"拼团名额"职责边界必须在文档/代码注释中反复强调，避免混淆。
