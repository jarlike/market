# 日志服务 - group-buy-log

> 应用名 `group-buy-log` | 端口 `8106` | 消息中间件 `Kafka` | 阶段：网关可观测性基础能力 | 状态：已落地基础版

## 1. 建设目标

建设独立日志服务，承接网关访问日志事件。网关负责采集入口访问行为并发送 Kafka，日志服务负责消费、持久化、查询，不让日志写入影响业务请求。

核心目标：

- 记录谁访问了系统。
- 记录访问了哪个接口。
- 记录有没有携带 token。
- 记录 token 鉴权状态。
- 记录路由到了哪个服务。
- 记录请求耗时。
- 记录最终返回状态。
- 支持按 traceId、userId、path、routeId、状态码、时间范围查询。

## 2. 技术选型

推荐使用 Kafka，不使用 RocketMQ 承载网关访问日志。

原因：

- Kafka 更适合高吞吐、追加写、可回放的日志/行为事件流。
- RocketMQ 更适合业务消息、事务消息、延迟消息、最终一致性链路。
- 网关访问日志不要求事务语义，但要求吞吐、削峰、异步解耦和后续流式分析能力。

中间件分工：

| 中间件 | 使用场景 |
|---|---|
| Kafka | 网关访问日志、用户行为流、风控行为流、CDC 数据流 |
| RocketMQ | 订单、支付、积分、通知等业务最终一致消息 |

## 3. 模块职责

### 3.1 网关服务 group-buy-gateway

网关负责生产访问日志事件：

- 生成或透传 `X-Trace-Id`。
- 解析 `X-User-Id`、`X-User-Name`。
- 判断请求是否携带 token。
- 标记鉴权状态。
- 记录命中的 routeId 和目标服务。
- 统计请求耗时。
- 记录响应状态码。
- 异步发送 Kafka。

网关不负责：

- 不直接写日志数据库。
- 不同步 HTTP 调用日志服务。
- Kafka 发送失败不阻塞业务请求。

### 3.2 日志服务 group-buy-log

日志服务负责消费、存储、查询：

- 消费 Kafka topic `group-buy-gateway-access-log`。
- 将访问日志写入 MySQL。
- 提供查询接口。
- 对消费失败的消息进行重试或转入死信 topic。

### 3.3 Kafka

Kafka 负责异步解耦：

- 承接网关访问日志事件。
- 削峰填谷。
- 支持日志服务故障后的消息积压与恢复消费。
- 支持后续风控、统计、实时看板复用同一行为流。

## 4. 访问日志字段

网关需要采集以下字段：

| 字段 | 说明 |
|---|---|
| logId | 日志唯一 ID |
| traceId | 链路 ID |
| requestTime | 请求进入网关时间，毫秒时间戳 |
| userId | 用户 ID，未登录为空 |
| userName | 用户名，未登录为空 |
| clientIp | 客户端 IP |
| method | HTTP 方法 |
| path | 请求路径 |
| queryString | 查询参数 |
| routeId | Gateway route id |
| targetUri | 下游目标 URI |
| tokenPresent | 是否携带 token |
| authStatus | 鉴权状态 |
| statusCode | 响应状态码 |
| costMs | 网关总耗时 |
| userAgent | User-Agent |
| requestBodyDigest | 请求体摘要，可选，默认不采集原文 |

`authStatus` 枚举：

| 值 | 说明 |
|---|---|
| NONE | 未携带 token |
| BYPASS | 白名单放行 |
| VALID | token 有效 |
| INVALID | token 无效 |
| DISABLED | 网关鉴权关闭 |

## 5. Kafka Topic 规划

| Topic | 用途 |
|---|---|
| group-buy-gateway-access-log | 网关访问日志主 topic |
| group-buy-gateway-access-log-dlq | 死信 topic |

生产者 key：

```text
traceId
```

消息体示例：

```json
{
  "logId": "0c7e672605534fb69a7e660a34f91831",
  "traceId": "9dc97c61b4f64a25850fb7a154045b87",
  "requestTime": 1717300000000,
  "userId": "10001",
  "userName": "admin",
  "clientIp": "127.0.0.1",
  "method": "POST",
  "path": "/api/v1/user/info",
  "queryString": "",
  "routeId": "user-service",
  "targetUri": "http://localhost:8093",
  "tokenPresent": true,
  "authStatus": "VALID",
  "statusCode": 200,
  "costMs": 36,
  "userAgent": "Mozilla/5.0"
}
```

## 6. 数据库设计

日志服务使用独立表：

```text
gateway_access_log
```

建表由日志服务 Flyway 执行。

字段规划：

```sql
CREATE TABLE `gateway_access_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `log_id` VARCHAR(64) NOT NULL,
  `trace_id` VARCHAR(64) NOT NULL,
  `request_time` BIGINT NOT NULL,
  `user_id` VARCHAR(64) DEFAULT NULL,
  `user_name` VARCHAR(128) DEFAULT NULL,
  `client_ip` VARCHAR(64) DEFAULT NULL,
  `method` VARCHAR(16) NOT NULL,
  `path` VARCHAR(512) NOT NULL,
  `query_string` VARCHAR(1024) DEFAULT NULL,
  `route_id` VARCHAR(128) DEFAULT NULL,
  `target_uri` VARCHAR(512) DEFAULT NULL,
  `token_present` TINYINT NOT NULL DEFAULT 0,
  `auth_status` VARCHAR(32) NOT NULL,
  `status_code` INT DEFAULT NULL,
  `cost_ms` BIGINT NOT NULL,
  `user_agent` VARCHAR(512) DEFAULT NULL,
  `request_body_digest` VARCHAR(128) DEFAULT NULL,
  `create_time` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_log_id` (`log_id`),
  KEY `idx_trace_id` (`trace_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_path` (`path`),
  KEY `idx_route_id` (`route_id`),
  KEY `idx_status_code` (`status_code`),
  KEY `idx_request_time` (`request_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Gateway access log';
```

## 7. 网关改造方案

新增能力：

```text
TraceIdGlobalFilter
AccessLogGlobalFilter
KafkaAccessLogPublisher
AccessLogEvent
```

过滤器顺序：

```text
TraceIdGlobalFilter
JwtAuthGlobalFilter
AccessLogGlobalFilter
```

处理流程：

```text
请求进入网关
-> TraceIdGlobalFilter 生成/透传 X-Trace-Id
-> JwtAuthGlobalFilter 校验 token 并写入用户身份
-> Gateway 路由转发
-> AccessLogGlobalFilter 汇总响应状态和耗时
-> KafkaAccessLogPublisher 异步发送日志事件
```

失败策略：

- Kafka 发送失败只打印本地 warn。
- 不影响业务响应。
- 后续可增加本地队列或补偿文件，但第一版不做。

## 8. 日志服务接口规划

```text
GET /api/v1/log/access/query_by_trace_id?traceId=xxx
GET /api/v1/log/access/latest
GET /api/v1/log/access/page?pageNo=1&pageSize=20
GET /api/v1/log/access/page?userId=10001
GET /api/v1/log/access/page?routeId=user-service
GET /api/v1/log/access/page?statusCode=401
```

返回结构沿用统一格式：

```json
{
  "code": "0000",
  "info": "成功",
  "data": {}
}
```

## 9. 配置规划

网关配置：

```yaml
gateway:
  access-log:
    enabled: true
    topic: group-buy-gateway-access-log

spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:127.0.0.1:9094}
```

日志服务配置：

```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:127.0.0.1:9094}
    consumer:
      group-id: group-buy-log
```

## 10. 验收标准

- 启动 Kafka 后可以创建 topic `group-buy-gateway-access-log`。
- 请求经过网关后，响应头包含 `X-Trace-Id`。
- 登录、注册接口日志落库，`authStatus=BYPASS` 或 `NONE`。
- 携带有效 token 的请求日志中有 `userId`。
- 无 token 访问受保护接口，日志中 `statusCode=401`。
- 日志服务数据库可按 traceId 查询到访问日志。
- Kafka 停止时，网关业务请求不被阻塞。

## 11. 实施顺序

1. 部署 Kafka。
2. 新建 `group-buy-log` 日志服务。（已完成）
3. 日志服务接入 MySQL、Flyway、Kafka consumer。（已完成）
4. 网关接入 Kafka producer。（已完成）
5. 网关增加 traceId 和 access log filter。（已完成）
6. 联调注册、登录、查用户、无 token 访问。
7. 查询日志服务落库数据。

## 12. 部署说明

Kafka compose 文件：

```text
docs/dev-ops/kafka/docker-compose-kafka.yml
```

启动命令：

```bash
cd docs/dev-ops/kafka
docker compose -f docker-compose-kafka.yml up -d
```

检查命令：

```bash
docker exec -it kafka kafka-topics.sh --bootstrap-server localhost:9092 --list
docker exec -it kafka kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic group-buy-gateway-access-log
```

## 13. 服务启动顺序

```text
MySQL
Kafka
group-buy-log
group-buy-user
group-buy-gateway
```

如果 Java 服务运行在 Docker 外，Kafka 地址使用虚拟机暴露端口：

```text
KAFKA_BOOTSTRAP_SERVERS=虚拟机IP:9094
```

本机开发默认值：

```text
KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9094
```

日志查询：

```text
http://localhost:8106/api/v1/log/access/latest
http://localhost:9000/api/v1/log/access/latest
```
