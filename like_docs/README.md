# 拼团营销系统 · 微服务化架构规划（like_docs）

> 本目录是把现有 **DDD 单体拼团系统**（`group-buy-market`，Spring Boot 2.7.12 / Spring Cloud 2021.0.5 / Spring Cloud Alibaba 2021.0.5.0）重构为**完整微服务体系**的架构规划文档集。
> 当前阶段：**只做规划，不写业务代码、不改动现有项目**。文档可作为后续分阶段落地的蓝本。

## 一句话目标

把单体按业务能力拆为 **14 个微服务 + 1 个已有积分服务**，用满微服务全套中间件（Nacos、Gateway、OpenFeign、Sentinel、Seata、Redis、RocketMQ、Kafka、ElasticSearch、Canal、XXL-Job、SkyWalking、Prometheus、ELK），并以**五个阶段**渐进式、可回滚地落地。

## 文档索引

| 文档 | 内容 |
|---|---|
| [00-总体架构设计.md](00-总体架构设计.md) | 背景、架构原则、服务全景表、端口/应用名/分库总表、服务依赖图、技术栈基线 |
| [01-中间件选型与全景.md](01-中间件选型与全景.md) | 每个中间件用在哪、解决什么、选型理由（Feign vs Dubbo、RocketMQ vs Kafka）、部署 |
| [02-分布式事务与一致性设计.md](02-分布式事务与一致性设计.md) | Seata 强一致边界、MQ 最终一致场景、防超卖/防穿透/限流/幂等落地 |
| [03-项目书-分阶段实施计划.md](03-项目书-分阶段实施计划.md) | **项目书**：第一~五阶段的目标、范围、交付物、里程碑、风险与回滚 |
| [services/](services/) | **每个服务一篇**规划（一个"项"），统一模板 |

## 服务清单（每个服务一篇，见 services/）

| # | 服务 | 文档 | 阶段 |
|---|---|---|---|
| 1 | 网关服务 | [services/01-网关服务-gateway.md](services/01-网关服务-gateway.md) | 一 |
| 2 | 用户服务 | [services/02-用户服务-user.md](services/02-用户服务-user.md) | 一 |
| 3 | 商品服务 | [services/03-商品服务-product.md](services/03-商品服务-product.md) | 二 |
| 4 | 优惠服务 | [services/04-优惠服务-promotion.md](services/04-优惠服务-promotion.md) | 二 |
| 5 | 活动服务 | [services/05-活动服务-activity.md](services/05-活动服务-activity.md) | 二 |
| 6 | 标签/人群服务 | [services/06-标签人群服务-tag.md](services/06-标签人群服务-tag.md) | 二 |
| 7 | 库存服务 | [services/07-库存服务-inventory.md](services/07-库存服务-inventory.md) | 三 |
| 8 | 订单服务 | [services/08-订单服务-order.md](services/08-订单服务-order.md) | 三 |
| 9 | 支付服务 | [services/09-支付服务-pay.md](services/09-支付服务-pay.md) | 三 |
| 10 | 积分服务 | [services/10-积分服务-account.md](services/10-积分服务-account.md) | 已有/三 |
| 11 | 评价服务 | [services/11-评价服务-comment.md](services/11-评价服务-comment.md) | 四 |
| 12 | 搜索服务 | [services/12-搜索服务-search.md](services/12-搜索服务-search.md) | 四 |
| 13 | 通知服务 | [services/13-通知服务-notify.md](services/13-通知服务-notify.md) | 四 |
| 14 | 风控 & 短链服务 | [services/14-风控与短链服务-risk-shortlink.md](services/14-风控与短链服务-risk-shortlink.md) | 五 |

## 关键设计决策（速览）

1. **库存服务**承载"真实商品 SKU 库存"；拼团**组队名额防超卖**仍留在**订单服务**（Redis + Lua 原子），不拆，以免本地原子操作退化为分布式事务。
2. **试算引擎**（责任链编排）归**活动服务**；**优惠服务**只做无状态折扣计算，避免循环依赖。
3. **标签/人群**独立成服务（离线批处理 + bitmap），不并入用户服务。
4. RPC 统一 **OpenFeign**；**RocketMQ** 管业务最终一致 + 事务/延迟消息，**Kafka** 管行为日志/CDC 数据流。
5. **Seata** 只用于"必须同步、写多库"的强一致点；支付后的扇出（发积分/通知）走 **MQ 最终一致**，不阻塞主链路。

> 注：现有 `middleware-upgrade-roadmap.md`（仓库 docs/ 下）是上一版"单体增量改造"路线；本目录是"完整微服务化"的更大蓝图，与其对齐并扩展。
