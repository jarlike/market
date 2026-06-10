# 中间件 / 微服务化改造路线图

> 目标：在现有 xfg 拼团营销系统（Spring Boot 2.7.12 / Java 8 / DDD 单体）基础上，
> 以「**生产可用**」标准引入微服务全家桶与高并发中间件。
> 架构策略：**保留拼团单体为核心，拆出 1~2 个示范服务**，真实跑通 Nacos + OpenFeign + Sentinel + Seata，
> 其余能力（限流、超卖、布隆、MQ、风控、短链）作为模块/服务增量落地。

## 1. 背景与动机（Why）

当前系统是单进程、单库（`group_buy_market`）、单端口（8091）的单体，已集成 Redisson、RabbitMQ、MyBatis。
要满足高并发拼团秒杀场景与可演进的微服务架构，需要补齐：注册/配置中心、跨服务 RPC 与容错、分布式事务，
并强化下单链路的并发安全（超卖、限流、缓存穿透）与异步化（支付后置、风控）。

部分需求**已存在基础**，避免重复造轮子：
- 超卖：`TeamStockOccupyRuleFilter` → `TradeRepository.occupyTeamStock` 已用 Redis 占库存（**P1 已改为 Lua 原子化**）。
- 异步通知：已有 RabbitMQ `TeamSuccessTopicListener` + `GroupBuyNotifyJob`（P3 RocketMQ 可借鉴/迁移此模式）。
- 布隆过滤器：`IRedisService.getBloomFilter` 接口已具备，仅需预热与接入。

## 2. 现状快照

- 模块依赖：`types ← domain ← infrastructure ← app`；`{types,api,domain} ← trigger ← app`。
  仅 `group-buy-market-app` 是可执行 jar（`spring-boot-maven-plugin`，mainClass `cn.bugstack.Application`）。
- 领域：`activity`（试算/折扣）、`tag`（人群标签）、`trade`（锁单 lock / 结算 settlement）。
- 下单链路：`MarketTradeController#lockMarketPayOrder` → `TradeLockOrderService` → 规则链
  `ActivityUsabilityRuleFilter → UserTakeLimitRuleFilter → TeamStockOccupyRuleFilter` → `TradeRepository`。
- 无任何 spring-cloud / nacos / feign / sentinel / seata / rocketmq / kafka 依赖；无 Web 拦截器/Filter/AOP。
- 关键表：`sku`、`group_buy_activity`、`group_buy_discount`、`sc_sku_activity`、
  `group_buy_order`(team_id, target_count, complete_count, lock_count, status)、`group_buy_order_list`、`notify_task`。
  SQL：`docs/dev-ops/mysql/sql/2-19-group_buy_market.sql`。**无独立库存表**，库存=拼团组队目标量(target)，靠 Redis 占用。

## 3. 分阶段方案

### Phase 1 — 高并发交易核心（仅依赖已有 Redis，无需新外部服务）

| 项 | 改动点 | 状态 |
|---|---|---|
| **1a 超卖 Lua 原子化** | `IRedisService#executeLuaScript` + `RedissonService` 实现；`TradeRepository#occupyTeamStock` 用 Lua 把「读恢复量+incr+超量回退」收敛为原子操作，保留 `setNx` 兜底锁 | ✅ 已完成 |
| **1b 滑动窗口限流** | 新增 `@RateLimit` 注解（types）+ AOP 切面（trigger），Redis ZSET 滑动窗口按 userId 限流 `lock_market_pay_order`；引入 `spring-boot-starter-aop` | ⏳ |
| **1c 布隆过滤器防穿透** | 启动预热 `sku.goods_id` / `(source,channel,goods_id)` / `activity_id` 到 `RBloomFilter`；在 `ActivityRepository#querySkuByGoodsId` 等 3 处前置布隆判断 + 空对象缓存；补 DAO「查全部 ID」查询 | ⏳ |

> 1a 修复的并发隐患：原实现 `getAtomicLong → incr → 比较 → setAtomicLong` 为多次独立往返，
> 在「incr 与阈值比较之间」存在并发窗口，仅靠后置 `setNx(lockKey)` 兜底；Lua 化后由 Redis 单线程原子执行。

### Phase 2 — 微服务基础设施（需要外部 Nacos / Seata Server）

> 拆分对象已定为 **积分/账户服务**（订单库 vs 账户库 = 干净的 Seata 事务边界，且落地「支付加积分」）。

| 项 | 改动点 | 状态 |
|---|---|---|
| **2a Nacos** | 根 pom 加 `spring-cloud 2021.0.5` + `spring-cloud-alibaba 2021.0.5.0` BOM；app 加 nacos-discovery/-config；`spring.application.name=group-buy-market`；`spring.config.import=optional:nacos:...`（boot-safe）；`docs/dev-ops/nacos/docker-compose-nacos.yml` | ✅ 已完成 |
| **2b 拆积分/账户服务 + Feign** | 新增 `group-buy-market-account-api`(契约) + `group-buy-market-account`(独立服务, 端口 8092, `user_credit_account`/`user_credit_order` 表)；主服务 `@EnableFeignClients` + `TradeRepository` 结算成功后 Feign 调 `IAccountService` 发积分（当前尽力而为，待 Seata 纳入全局事务） | ✅ 已完成 |
| **2c Sentinel** | 对 `IAccountService` Feign 调用配置熔断 + fallback 降级；资源与规则可用 Nacos 持久化 | ⏳ |
| **2d Seata** | 主服务结算写库与账户服务写库用 `@GlobalTransactional`（AT 模式）；两库各建 `undo_log` 表（见 `account-service-schema.sql`）；配置 Seata TC | ⏳ |

> ⚠️ 本沙箱无法联网拉 Maven 依赖（中央仓库被屏蔽），P1/P2 所有改动均需在**本地 `mvn clean compile` / 启动**验证。

> 版本基线建议（与 Spring Boot 2.7.x 对齐）：Spring Cloud `2021.0.x` + Spring Cloud Alibaba `2021.0.5.0`（Nacos2/Sentinel/Seata1.5.x）。

### Phase 3 — 异步与消息 / 风控 / 短链（后续）

| 项 | 改动点 |
|---|---|
| **3a RocketMQ 异步支付** | 支付成功后异步处理订单状态/积分/通知；生产者+消费者+幂等；可替换或并存现有 RabbitMQ team_success |
| **3b Kafka 风控** | Web Filter 异步采集请求 IP 行为 → Kafka；消费者聚合到 Redis 频率统计识别爬虫 IP；拦截器按黑名单拦截 |
| **3c 短链接服务** | Base62 编解码、统一跳转入口、访问统计、动态改跳转地址、隐藏原始参数；可作为独立示范微服务 |

## 4. 外部基础设施前置条件（Phase 2/3 阻塞项）

需提供可连通的：**Nacos Server**（2a）、**Seata TC Server**（2d）、**RocketMQ NameServer+Broker**（3a）、**Kafka**（3b）。
请在进入 Phase 2 前确认这些服务的地址，否则引入 `nacos-discovery`（默认 fail-fast）会导致应用启动失败。

## 5. 验证

- **编译**：`mvn -DskipTests clean compile`（注意环境若为 JDK21、项目目标 Java8，Lombok 需 ≥1.18.30）。
- **1a 超卖**：`ITradeLockOrderServiceTest` 基础上加并发用例——`target=N`，并发 `M(>N)` 个 join 同一 teamId，
  断言成功占用数 == 可用余量、`group_buy_order.lock_count` 不超过 `target_count`，无超卖。
- **1b 限流**：单用户高频打 `lock_market_pay_order`，断言超阈值返回限流码。
- **1c 布隆**：查询不存在的 goodsId/activityId，断言不落库（DAO 不被调用）。
- **端到端**：`MarketTradeControllerTest` 锁单 → 结算流程回归。
