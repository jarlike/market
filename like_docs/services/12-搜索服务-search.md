# 搜索服务 · group-buy-search

> 应用名 `group-buy-search` ｜ 端口 `8101` ｜ 阶段四 ｜ 全新

## 1. 职责与边界
- **做**：商品全文检索、聚合筛选（价格/渠道/分类）、热词、搜索建议。
- **不做**：商品写入（只读 ES）、不直接写业务库。

## 2. 迁移来源
全新。

## 3. 数据存储
- **ElasticSearch 索引 `product_index`**（无关系库）。
- 数据来源：商品库变更经 **Canal → RocketMQ/Kafka → 本服务消费建索引**（单写源，杜绝双写 ES）。

## 4. 对外接口
**REST**：`GET /api/v1/search/products?keyword=&filters=`、`GET /api/v1/search/suggest?q=`

## 5. 上下游依赖
- 读：ElasticSearch。
- 数据同步：消费商品变更事件（Canal/MQ）。
- 被调：网关。可 Feign 调评价取评分加权排序（可选）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| ElasticSearch | 检索/聚合 | 7.17.x，与 SB2.7 client 兼容 |
| Canal | 商品库 binlog 捕获 | 订阅 `gb_product` |
| RocketMQ/Kafka | 索引变更流 | Canal → MQ → 消费建索引 |
| Redis | 热词/结果缓存 | — |
| Nacos / Sentinel | 注册配置 / 限流 | — |

## 7. 关键流程
- **建索引**：商品变更 → Canal 捕获 binlog → 投递 MQ → 本服务消费 → 写 ES（单写源）。
- **查询**：keyword + filters → ES 检索 → 结果缓存热词。

## 8. 一致性策略
ES 与商品库**最终一致**（Canal 秒级）；出问题用全量重建索引兜底。

## 9. 容错与降级
- ES 不可用 → 降级到商品库简单查询或缓存结果。

## 10. 配置项
- 索引 mapping、分词器、同步 topic、重建任务。

## 11. 风险与遗留
- 索引与库一致性靠单写源 + 全量重建；避免应用层双写 ES 与 DB。
