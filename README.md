# like_market

`like_market` 是一个基于 Java 8、Spring Boot 2.7.12、Spring Cloud 2021.0.5、Spring Cloud Alibaba 2021.0.5.0 的拼团营销系统。工程当前同时保留了两条演进线：

- 根目录 `group-buy-market-*`：DDD 分层的拼团营销主工程，包含营销试算、拼团锁单、拼团结算、动态配置、通知任务、积分账户远程调用等能力。
- `microservices/`：微服务化拆分工程，包含网关、用户、日志、商品、优惠、活动、标签、库存、订单、支付、评价、搜索、通知、风控、短链等服务骨架和部分可运行实现。

## 技术栈

| 类别 | 技术 |
|---|---|
| 语言与构建 | Java 8、Maven |
| 应用框架 | Spring Boot 2.7.12 |
| 微服务 | Spring Cloud 2021.0.5、Spring Cloud Alibaba 2021.0.5.0、Nacos、OpenFeign、Spring Cloud Gateway |
| 数据访问 | MyBatis、MySQL 8、HikariCP |
| 缓存与并发 | Redis、Redisson、Lua 原子库存占用 |
| 消息 | RabbitMQ，微服务网关日志侧预留 Kafka |
| 工具库 | Lombok、Fastjson、Guava、OkHttp、JWT |

## 工程结构

```text
.
├── group-buy-market-api              # 主工程对外 API 契约与 DTO
├── group-buy-market-app              # 主应用启动模块，默认端口 8091
├── group-buy-market-domain           # 领域层：活动试算、锁单、结算、规则链/策略树
├── group-buy-market-trigger          # 触发器层：HTTP 接口、MQ 监听、定时任务
├── group-buy-market-infrastructure   # 基础设施层：DAO、Redis、仓储、网关适配、事件发布
├── group-buy-market-types            # 通用类型、枚举、异常、设计框架
├── group-buy-market-account-api      # 积分账户服务契约
├── group-buy-market-account          # 积分账户服务，默认端口 8092
├── microservices                     # 微服务拆分聚合工程
├── docs                              # 运维、SQL、前端静态页、标签版本文档
└── like_docs                         # 微服务化架构规划文档
```

### 根工程模块说明

| 模块 | 说明 |
|---|---|
| `group-buy-market-app` | 主服务启动入口 `cn.bugstack.Application`，聚合 trigger、domain、infrastructure |
| `group-buy-market-trigger` | 提供营销首页、交易锁单、交易结算、DCC 动态配置接口 |
| `group-buy-market-domain` | 负责拼团业务核心规则，如优惠试算、参与次数、活动可用性、组队库存、结算过滤 |
| `group-buy-market-infrastructure` | 负责 MySQL、Redis、RabbitMQ、远程通知、账户服务调用等外部资源适配 |
| `group-buy-market-account` | 积分账户服务，提供积分增加/扣减接口，可被主服务通过 Feign 调用 |

## 环境准备

本地开发建议准备：

- JDK 8
- Maven 3.6+
- Docker / Docker Compose
- MySQL 8、Redis 6、RabbitMQ 3.12、Nacos 2.2.3

项目已提供本地中间件编排文件：

```bash
# MySQL(13306)、Redis(16379)、RabbitMQ(5672/15672)、phpMyAdmin(8899)、Redis Admin(8081)
cd docs/dev-ops
docker compose -f docker-compose-environment.yml up -d

# Nacos，控制台 http://localhost:8848/nacos，默认账号密码 nacos/nacos
docker compose -f nacos/docker-compose-nacos.yml up -d
```

默认连接信息：

| 组件 | 地址 | 账号 |
|---|---|---|
| MySQL | `127.0.0.1:13306` | `root / 123456` |
| Redis | `127.0.0.1:16379` | 无 |
| RabbitMQ | `127.0.0.1:5672`，控制台 `127.0.0.1:15672` | `admin / admin` |
| Nacos | `127.0.0.1:8848` | `nacos / nacos` |

## 数据初始化

测试全链路推荐导入：

```bash
mysql -h 127.0.0.1 -P 13306 -u root -p group_buy_market < docs/dev-ops/mysql/sql/2-20-test-all-in-one.sql
```

常用 SQL 文件：

- `docs/dev-ops/mysql/sql/2-20-test-all-in-one.sql`：拼团营销 + 积分账户全链路测试数据。
- `docs/dev-ops/mysql/sql/2-19-group_buy_market.sql`：拼团营销基础表结构与数据。
- `docs/dev-ops/mysql/sql/account-service-schema.sql`：积分账户服务表结构。

## 构建与启动

在项目根目录执行：

```bash
# 编译打包
mvn clean package -DskipTests

# 运行主拼团营销服务，默认端口 8091
mvn -pl group-buy-market-app -am spring-boot:run

# 运行积分账户服务，默认端口 8092
mvn -pl group-buy-market-account -am spring-boot:run
```

如果 Nacos 不在本机，可通过环境变量覆盖：

```bash
NACOS_ADDR=192.168.1.10:8848 mvn -pl group-buy-market-app -am spring-boot:run
```

Windows PowerShell 示例：

```powershell
$env:NACOS_ADDR="127.0.0.1:8848"
mvn -pl group-buy-market-app -am spring-boot:run
```

## 接口示例

### 查询拼团营销配置

```bash
curl -X POST http://localhost:8091/api/v1/gbm/index/query_group_buy_market_config \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","source":"s01","channel":"c01","goodsId":"9890001"}'
```

### 拼团锁单

```bash
curl -X POST http://localhost:8091/api/v1/gbm/trade/lock_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","activityId":100123,"goodsId":"9890001","source":"s01","channel":"c01","outTradeNo":"T100123A","notifyConfigVO":{"notifyType":"MQ"}}'
```

### 支付后结算

```bash
curl -X POST http://localhost:8091/api/v1/gbm/trade/settlement_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","source":"s01","channel":"c01","outTradeNo":"T100123A","outTradeTime":"2026-06-01 12:00:00"}'
```

### DCC 动态配置

```bash
curl "http://127.0.0.1:8091/api/v1/gbm/dcc/update_config?key=downgradeSwitch&value=1"
curl "http://127.0.0.1:8091/api/v1/gbm/dcc/update_config?key=cutRange&value=0"
```

### 积分账户服务

```bash
curl -X POST http://localhost:8092/api/v1/account/adjust_quota \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","outBizNo":"MANUAL001","tradeName":"手动测试加分","tradeType":"ADD","amount":15}'
```

更多全链路测试步骤见 `docs/dev-ops/TEST-GUIDE.md`。

## 微服务工程

`microservices/` 是独立的微服务聚合工程：

```bash
cd microservices
mvn clean package -DskipTests

# 示例：启动网关、用户服务、日志服务
mvn -pl group-buy-gateway -am spring-boot:run
mvn -pl group-buy-user -am spring-boot:run
mvn -pl group-buy-log -am spring-boot:run
```

常见端口：

| 服务 | 模块 | 默认端口 |
|---|---|---|
| 网关 | `group-buy-gateway` | `9000` |
| 用户 | `group-buy-user` | `8093` |
| 商品 | `group-buy-product` | `8094` |
| 优惠 | `group-buy-promotion` | `8095` |
| 活动 | `group-buy-activity` | `8096` |
| 标签 | `group-buy-tag` | `8097` |
| 订单 | `group-buy-order` | `8098` |
| 支付 | `group-buy-pay` | `8099` |
| 评价 | `group-buy-comment` | `8100` |
| 搜索 | `group-buy-search` | `8101` |
| 通知 | `group-buy-notify` | `8102` |
| 风控 | `group-buy-risk` | `8103` |
| 短链 | `group-buy-shortlink` | `8104` |
| 库存 | `group-buy-inventory` | `8105` |
| 日志 | `group-buy-log` | `8116` |

微服务化设计规划见 `like_docs/README.md` 与 `like_docs/services/`。

## 文档索引

- `docs/dev-ops/TEST-GUIDE.md`：拼团营销 + 积分账户全链路测试指南。
- `docs/dev-ops/docker-compose-environment.yml`：本地基础中间件。
- `docs/dev-ops/nacos/docker-compose-nacos.yml`：Nacos 单机版。
- `docs/dev-ops/mysql/sql/`：数据库脚本。
- `docs/ui/html/`：前端静态页面示例。
- `like_docs/`：完整微服务化架构规划。

## 常见问题

### 1. 主服务启动后无法发积分

主服务结算本身会尽力而为调用积分账户服务。若希望看到积分真正入账，需要同时启动：

- Nacos：`127.0.0.1:8848`
- 积分账户服务：`group-buy-market-account`，端口 `8092`
- 主服务：`group-buy-market-app`，端口 `8091`

### 2. Redis 相关锁单失败

参团锁单会走 Redis Lua 原子占库存，请确认 Redis 运行在 `127.0.0.1:16379`，或修改对应 `application-dev.yml` 配置。

### 3. SQL 导入后仍提示查不到活动

请确认当前连接的是 `group_buy_market` 数据库，并使用测试指南中的 `goodsId` / `activityId`：

- `9890001` / `100123`：单人即成团。
- `9890002` / `100124`：双人拼团，可测试参团与成团。

## License

Apache License 2.0
