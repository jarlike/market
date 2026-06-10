# 通知服务 · group-buy-notify

> 应用名 `group-buy-notify` ｜ 端口 `8102` ｜ 阶段四 ｜ 迁移现有

## 1. 职责与边界
- **做**：拼团成团/支付结果回调通知（HTTP/MQ）、`notify_task` 任务管理、失败重试。
- **不做**：业务结算逻辑（归支付/订单）。

## 2. 迁移来源
迁移现有：`notify_task` 表 + `GroupBuyNotifyService`（OkHttp 回调）+ `GroupBuyNotifyJob`（定时重试）+ RabbitMQ `TeamSuccessTopicListener`。

## 3. 数据库与表（`gb_notify`）
| 表 | 说明 |
|---|---|
| `notify_task` | 回调任务（activity_id、team_id、notify_type HTTP/MQ、notify_url、notify_count、notify_status、parameter_json） |

## 4. 对外接口
**REST**：`POST /api/v1/notify/retry`（手动重试，运维用）

主要由 **MQ 消费** 与 **XXL-Job** 驱动，非主动 REST 暴露。

## 5. 上下游依赖
- 消费 MQ：支付成功/成团事件 → 生成并执行回调。
- 调用：商户回调地址（OkHttp HTTP 回调）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| RocketMQ | 消费成团/支付事件触发回调（替代现有 RabbitMQ team_success） | 幂等 |
| XXL-Job | `notify_task` 失败重试调度（替代现有单机 @Scheduled+Redis 锁） | 分片 |
| Redis | 分布式锁（兜底，避免重复回调） | — |
| OkHttp | HTTP 回调客户端 | 现有 GroupBuyNotifyService |
| Nacos / Sentinel | 注册配置 / 限流 | — |

## 7. 关键流程
```
成团/支付成功事件(MQ) → 写 notify_task(status=0)
 → 立即尝试回调(HTTP/MQ) → 成功 status=1 / 失败 status=2
 → XXL-Job 周期扫描 status∈(0,2) 重试 → 超次数 status=3 告警
```

## 8. 一致性策略
回调最终一致 + 幂等（商户侧需支持重复回调去重）。

## 9. 容错与降级
- 回调失败重试（指数退避）→ 死信/人工。

## 10. 配置项
- 重试次数/间隔、回调超时、notify topic。

## 11. 风险与遗留
- 现有 `GroupBuyNotifyJob` 是单机 @Scheduled + Redisson 锁，迁 XXL-Job 后更适合分布式。
- RabbitMQ → RocketMQ 迁移期可并存过渡。
