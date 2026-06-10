# 支付服务 · group-buy-pay

> 应用名 `group-buy-pay` ｜ 端口 `8099` ｜ 阶段三 ｜ 全新 + 迁移结算

## 1. 职责与边界
- **做**：支付单创建、对接第三方支付、支付回调处理、**支付成功触发结算**（迁移现有 `settlement` 规则链）、发起支付后扇出事件。
- **不做**：订单组队/锁单（归订单）、积分发放具体逻辑（异步交积分服务消费）。

## 2. 迁移来源
全新支付能力 + 迁移现有 `trade` 域 settlement 规则链（`SCRuleFilter → OutTradeNoRuleFilter → SettableRuleFilter → EndRuleFilter`）。

## 3. 数据库与表（`gb_pay`）
| 表 | 说明 |
|---|---|
| `pay_order` | 支付单（out_trade_no、user_id、金额、状态、第三方流水号） |
| `pay_callback_log` | 回调日志（幂等：第三方流水号唯一） |
| `undo_log` | Seata AT |

## 4. 对外接口
**REST**：
- `POST /api/v1/pay/create` 创建支付单
- `POST /api/v1/pay/callback/{channel}` 第三方支付回调

**Feign 契约 `IPayService`**：`queryPayOrder(outTradeNo)` 等。

## 5. 上下游依赖
- 调用（Feign）：订单（查订单、结算改状态）。
- 发 MQ：支付成功 → RocketMQ 事务消息 `pay_success`。
- 被调：网关、订单。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| RocketMQ | **支付成功事务消息**（扇出积分/通知/订单） + 超时关单延迟消息 | 事务消息 + 延迟 |
| Seata | 结算：改 `pay_order` + 调订单改状态，强一致那部分 | `@GlobalTransactional` 发起方 |
| Redis | 回调幂等去重 | 第三方流水号 SETNX |
| Sentinel / Nacos | 限流熔断 / 注册配置 | — |

## 7. 关键流程（支付回调 → 结算 → 扇出）
```
回调:
 验签 + 幂等(pay_callback_log 唯一) 
 → 结算规则链(SC黑名单/单号校验/可结算/有效期)
 → @GlobalTransactional{ 更新 pay_order=已支付; Feign 订单.updateSettleStatus }   ← Seata 强一致
 → 发 RocketMQ 事务消息 pay_success
        ├─► 积分服务 消费: adjustAccountQuota(幂等 out_biz_no)   ← 最终一致
        ├─► 通知服务 消费: 成团回调 notify_task
        └─► 订单服务 消费: 成团统计/complete_count
```

## 8. 一致性策略
- 结算改单：**Seata 强一致**（用户在线等待结果）。
- 支付后扇出（积分/通知）：**MQ 最终一致**，不阻塞支付主链路。
- 现有"Feign 尽力而为发积分" → 演进为"MQ 事务消息 + 积分消费"。

## 9. 容错与降级
- 回调重复 → 幂等拦截。
- 下游消费失败 → MQ 重试 + 死信 + 告警，支付主流程不受影响。

## 10. 配置项
- 第三方支付渠道密钥、回调地址、超时关单时长、黑名单（现 `scBlacklist`，迁 Nacos）。

## 11. 风险与遗留
- 结算的 `outTradeTime < valid_end_time` 等校验（现有 E0106 语义）迁移时保留。
- Seata 全局事务范围要小（只含必须同步的写），扇出全部走 MQ。
