# 商品服务 · group-buy-product

> 应用名 `group-buy-product` ｜ 端口 `8094` ｜ 阶段二 ｜ 迁移现有

## 1. 职责与边界
- **做**：SKU 主数据、商品详情、渠道(source/channel)与商品的关联配置、商品底价。
- **不做**：营销折扣（归优惠）、库存数量（归库存）、活动配置（归活动）。

## 2. 迁移来源
迁移现有 `activity` 域中的商品相关查询：`ActivityRepository#querySkuByGoodsId`、`sc_sku_activity` 查询逻辑（`querySCSkuActivityBySCGoodsId`）。

## 3. 数据库与表（`gb_product`）
| 表 | 说明 |
|---|---|
| `sku` | 商品信息（source、channel、goods_id、goods_name、original_price） |
| `sc_sku_activity` | 渠道-商品-活动关联（source、channel、goods_id → activity_id） |

## 4. 对外接口
**REST**：`GET /api/v1/product/sku/{goodsId}`、`GET /api/v1/product/channel/config`

**Feign 契约 `IProductService`（`group-buy-product-api`）**：
- `SkuVO querySku(goodsId)`
- `SCSkuActivityVO queryScSkuActivity(source, channel, goodsId)` —— 试算时用 goodsId 反查 activityId

## 5. 上下游依赖
- 被调：活动（试算取 SKU/渠道）、订单（校验 SKU）、搜索（建索引数据源）、评价（展示商品）。
- 调用：无。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | 商品详情缓存 + **布隆防穿透**（`getBloomFilter` 接口已有） | 启动预热 goodsId / (source,channel,goodsId) 到布隆 |
| Canal | 商品库 binlog → 同步 ES/缓存 | 订阅 `gb_product`，投递 RocketMQ 供搜索消费 |
| Nacos / Sentinel | 注册配置 / 限流 | — |

## 7. 关键流程
- 查 SKU：Redis 缓存 → 未命中查布隆（不存在直接返回空对象缓存，**防穿透**）→ 回库 → 回填缓存。
- 商品变更 → Canal 捕获 → MQ → 搜索服务更新索引（**单写源，不双写 ES**）。

## 8. 一致性策略
商品为读多写少；缓存与 DB 用"先写库后删缓存 + 延迟双删"；ES 经 Canal 最终一致。

## 9. 容错与降级
- 缓存击穿：热点 SKU Redisson 互斥重建。
- Sentinel：查询接口高 QPS 限流。

## 10. 配置项
- 布隆预热开关与容量；缓存 TTL；Canal instance。

## 11. 风险与遗留
- `sc_sku_activity` 唯一键 (source,channel,goods_id)：一个渠道商品仅映射一个活动，跨活动需扩展。
