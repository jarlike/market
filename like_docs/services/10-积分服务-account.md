# 积分/账户服务 · group-buy-account（已有）

> 应用名 `group-buy-market-account` ｜ 端口 `8092` ｜ **已存在** ｜ 阶段三完善

## 1. 职责与边界
- **做**：用户额度账户、积分流水（幂等调额，ADD/SUBTRACT）。
- **不做**：积分规则计算（由调用方决定加多少）；不主动调他人。

## 2. 迁移来源
**已实现**，保持现状。是项目第一个拆出的微服务（参考其 `*-api` 契约范式给其他服务建模）。

## 3. 数据库与表（`gb_account`，现 `group_buy_market` 中的两表）
| 表 | 说明 |
|---|---|
| `user_credit_account` | 用户额度账户（user_id 唯一、total/available、status） |
| `user_credit_order` | 积分流水（**out_biz_no 唯一索引做幂等**） |
| `undo_log` | Seata AT |

## 4. 对外接口（已有）
**Feign 契约 `IAccountService`（`group-buy-market-account-api`）**：
- `Response<Boolean> adjustAccountQuota(AccountAdjustQuotaRequestDTO)` —— `@FeignClient("group-buy-market-account")`

## 5. 上下游依赖
- 被调：当前主服务结算后 Feign 调用（尽力而为）。
- **演进**：改为**消费 RocketMQ `pay_success` 事件**发放积分，与支付解耦。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| RocketMQ | 消费支付成功事件发积分（演进后） | 幂等消费 |
| Seata | 若需与结算强一致则作为分支（备选） | `undo_log` |
| Redis | 账户额度缓存（可选） | — |
| Nacos / Sentinel | 注册配置（已接）/ 限流 fallback | — |

## 7. 关键流程（现状 + 演进）
- **现状**：结算成功 → 主服务 Feign 调 `adjustAccountQuota`（try/catch 尽力而为，失败仅告警）。
- **演进**：支付成功 → RocketMQ → 积分服务消费 → 先写流水（`out_biz_no` 唯一幂等）→ 增减额度。

## 8. 一致性策略
- 幂等核心：`user_credit_order.out_biz_no` 唯一索引（重复消息直接拦截，已实现）。
- 与结算：**优先 MQ 最终一致**（不阻塞支付）；强一致诉求时才用 Seata。

## 9. 容错与降级
- 当前失败仅告警；演进后失败进 MQ 重试 + 死信，恢复后补偿。

## 10. 配置项
- 应用名暂保持 `group-buy-market-account`（避免改 Feign name），全部服务稳定后统一为 `group-buy-account`。

## 11. 风险与遗留
- 命名统一是收尾项（会动 Feign 契约 name，连环改动，放最后）。
- 从"Feign 尽力而为"到"MQ 最终一致"的切换需与支付服务联调。
