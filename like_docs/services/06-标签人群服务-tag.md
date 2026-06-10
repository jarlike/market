# 标签/人群服务 · group-buy-tag

> 应用名 `group-buy-tag` ｜ 端口 `8097` ｜ 阶段二 ｜ 迁移现有

## 1. 职责与边界
- **做**：人群标签定义、离线批处理打标、人群命中判定（Redis bitmap）。
- **不做**：用户身份/登录（归用户服务）。**独立成服务**——它是离线批处理 + bitmap 域，与登录态无关，不应并入用户。

## 2. 迁移来源
迁移现有 `tag` 域：`ITagService#execTagBatchJob`、`ITagRepository`（`crowd_tags` 批处理 + Redis bitmap 写入）。

## 3. 数据库与表（`gb_tag`）
| 表 | 说明 |
|---|---|
| `crowd_tags` | 人群标签定义（tag_id、名称、统计量） |
| `crowd_tags_detail` | 标签-用户明细（打标结果落库源） |
| `crowd_tags_job` | 批处理任务（批次、规则、状态） |

## 4. 对外接口
**Feign 契约 `ITagService`（`group-buy-tag-api`）**：
- `boolean isUserInCrowd(tagId, userId)` —— **基于 Redis bitmap 判定**，bitmap 不存在则放行（与现有语义一致）。

批处理任务由 **XXL-Job** 触发（替代现有手动/单机调度）。

## 5. 上下游依赖
- 被调：活动服务（TagNode 人群校验）。
- 调用：读用户/外部行为数据做打标。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | **bitmap 存人群**（key=tagId，bit=userId 映射），命中 O(1) | `getBitSet` 接口已有 |
| XXL-Job | `crowd_tags_job` 批处理调度 | 执行器注册，分片广播 |
| Kafka(可选) | 实时行为流打标 | 行为事件 → 增量打标 |
| Nacos / Sentinel | 注册配置 / 限流 | — |

## 7. 关键流程
- **离线打标**：XXL-Job 触发 → 按 `crowd_tags_job` 规则统计用户 → 写 `crowd_tags_detail` + **写 Redis bitmap** → 更新 `crowd_tags.statistics`。
- **命中判定**：`isUserInCrowd(tagId,userId)` → 取 bitmap key=tagId 的 userId 位。

## 8. 一致性策略
打标为离线最终一致；bitmap 与明细表以批处理为准，可重建。

## 9. 容错与降级
- bitmap 不存在 → 判定放行（不拦截），避免人群数据缺失误伤。
- 批处理失败 → XXL-Job 重试 + 告警。

## 10. 配置项
- bitmap key 规范、userId→bit 的映射函数、批处理分片参数。

## 11. 风险与遗留
- 现有坑：活动 `tag_id` 与人群表 tagId 必须一致，否则人群限制永不命中（迁移时校对）。
- userId 到 bit 偏移的映射需稳定（建议用数值化用户序号）。
