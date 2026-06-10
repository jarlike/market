# 拼团微服务工程 · 项目书（服务作用速查 + 本地启动指南）

> 本文件是 `microservices/` 工程的总入口。  
> 目标：一眼看懂**每个服务负责什么**，并能在本地把**网关 + 用户服务 + 前端**真正跑起来。  
> 架构选型、分阶段计划、每个服务的详细设计见 `like_docs/` 根目录与 `like_docs/services/`（文末有索引）。

---

## 1. 这是什么

`microservices/` 是把现有单体 `group-buy-market`（DDD 拼团营销系统）按领域**拆分**出来的微服务聚合工程。

- 与原单体**完全隔离**：独立的聚合 `pom.xml`（groupId `cn.bugstack.microservices`），不改动任何 `group-buy-market-*` 模块和根 `pom.xml`。
- 本阶段进度：
  - ✅ **网关 gateway**、**用户服务 user** 已完善为可运行的简单模板（user 自带 HTML/JS 前端）。
  - ✅ **活动 activity / 标签 tag / 订单 order** 三个核心业务服务，已由单体 `group-buy-market` 按领域**真正拆分**为三个独立服务（独立 module/端口/启动类，各含一个领域），抽出共享基础设施库 **group-buy-common**；服务间同步调用走 **OpenFeign**（订单锁单前置试算远程调活动），并**删除全部 DCC 动态配置/限流**代码——详见 [02-代码迁移说明](02-代码迁移说明.md)。
  - 🟡 其余 9 个服务为**骨架**：能独立启动、对外暴露一个 `/health` 端点用于验证路由，业务逻辑后续从单体逐步迁入。
  - ⏭️ **积分服务 account** 已存在于原项目，故此聚合工程不重复创建（路由/规划里仍保留它的位置）。

---

## 2. 服务全景（作用速查）

| # | 服务 | artifactId | 端口 | 路由前缀 | 作用（一句话） | 状态 |
|---|------|-----------|------|---------|--------------|------|
| 0 | 网关 | group-buy-gateway | 9000 | — | 系统统一入口：路由转发、跨域、(后续)JWT 鉴权与 Sentinel 限流 | ✅ 完善 |
| 1 | 用户 | group-buy-user | 8093 | /api/v1/user | 注册、登录(签发 JWT)、查询当前用户、用户列表 | ✅ 完善+前端 |
| 2 | 商品 | group-buy-product | 8094 | /api/v1/product | 商品(SPU/SKU)信息与详情查询 | 🟡 骨架 |
| 3 | 优惠 | group-buy-promotion | 8095 | /api/v1/promotion | 优惠券/折扣/营销规则，拼团**折扣试算** | 🟡 骨架 |
| 4 | 活动 | group-buy-activity | 8096 | /api/v1/gbm/index | ★拼团营销**试算**：责任链(开关→人群→折扣)；对外提供试算接口供订单锁单远程调用 | ✅ 独立 |
| 5 | 标签 | group-buy-tag | 8097 | /api/v1/tag | 人群圈选批次任务，结果写 Redis bitmap 供活动试算判定可见性 | ✅ 独立 |
| 6 | 订单 | group-buy-order | 8098 | /api/v1/gbm/trade | 锁单(Feign 调活动试算)、**拼团名额组队**(Redis Lua 原子)、结算、成团回调通知(MQ+HTTP) | ✅ 独立 |
| 7 | 支付 | group-buy-pay | 8099 | /api/v1/pay | 支付下单、支付回调、退款 | 🟡 骨架 |
| 8 | 评价 | group-buy-comment | 8100 | /api/v1/comment | 订单评价、评分、晒单 | 🟡 骨架 |
| 9 | 搜索 | group-buy-search | 8101 | /api/v1/search | 商品/活动检索(ElasticSearch) | 🟡 骨架 |
| 10 | 库存 | group-buy-inventory | 8105 | /api/v1/inventory | **真实 SKU 库存**扣减(区别于订单的拼团名额) | 🟡 骨架 |
| 11 | 通知 | group-buy-notify | 8102 | /api/v1/notify | 成团回调通知(HTTP/MQ)、消息推送 | 🟡 骨架 |
| 12 | 风控 | group-buy-risk | 8103 | /api/v1/risk | 下单风控、防刷、黑名单 | 🟡 骨架 |
| 13 | 短链 | group-buy-shortlink | 8104 | /api/v1/shortlink | 拼团分享短链的生成与还原 | 🟡 骨架 |
| — | 公共库 | group-buy-common | — | — | 共享基础设施库：types/api/account + 活动试算 Feign 契约 + infrastructure(DAO/PO/Redis/AbstractRepository) + 通用 config + mybatis mapper，被三服务复用 | ✅ 已迁移 |
| — | 积分 | (account，原项目已存在) | — | — | 用户积分账户(已在单体中) | ⏭️ 复用 |

> **边界要点（易踩坑）**：  
> “拼团名额”（`group_buy_order.lock_count`，靠 Redis Lua 原子保证不超卖）属于**订单服务**，**不要**拆给库存服务——否则一次本地原子操作会退化成跨服务分布式事务，带来超卖风险。  
> “库存服务”管理的是**真实商品 SKU 库存**，两者是不同概念。详见 `like_docs/services/07-库存服务-inventory.md` 与 `08-订单服务-order.md`。

---

## 3. 目录结构

```
microservices/
├── pom.xml                      # 聚合父工程（管理第三方库版本 + 注册各 module；公共依赖 nacos-discovery+lombok）
├── group-buy-gateway/           # ✅ 网关：Spring Cloud Gateway（WebFlux，无 spring-web）
│   ├── pom.xml
│   └── src/main/
│       ├── java/cn/bugstack/gateway/GatewayApplication.java
│       └── resources/application.yml      # 9000 端口 + 全 12 服务路由 + CORS
├── group-buy-user/              # ✅ 用户：注册/登录(JWT)/查询 + 前端页面
│   ├── pom.xml
│   └── src/main/
│       ├── java/cn/bugstack/user/
│       │   ├── UserApplication.java
│       │   ├── controller/UserController.java   # /api/v1/user/{register,login,info,list}
│       │   ├── service/UserService.java         # 内存 Map 存储（预置 admin/123456）
│       │   ├── config/JwtUtil.java              # JWT 签发/解析（HS256）
│       │   └── model/{User,Response}.java
│       └── resources/
│           ├── application.yml                  # 8093 端口
│           └── static/                          # 前端（与服务同源）
│               ├── index.html                   # 注册/登录/查询/列表 页面
│               └── app.js                       # 原生 fetch 调接口
└── group-buy-{product,promotion,activity,tag,order,
              pay,comment,search,inventory,notify,
              risk,shortlink}/    # 🟡 12 个骨架，每个结构相同：
    ├── pom.xml
    └── src/main/
        ├── java/cn/bugstack/<svc>/<Svc>Application.java  # 启动类 + /health 端点
        └── resources/application.yml                     # 各自端口
```

每个骨架的 `*Application.java` 同时是 `@RestController`，暴露 `GET <前缀>/health`，返回 `{service,status:UP,desc}`，用于验证“服务能启动 + 网关能路由”。

---

## 4. 环境要求

| 项 | 版本/说明 |
|----|----------|
| JDK | 8（与现有项目一致；聚合 pom `java.version=1.8`） |
| Maven | 3.6+ |
| Spring Boot | 2.7.12 |
| Spring Cloud | 2021.0.5 |
| Spring Cloud Alibaba | 2021.0.5.0 |
| Nacos | **可选**：所有服务默认 `NACOS_ENABLED=false`，不装 Nacos 也能单机启动 |

> ⚠️ **关于编译**：本仓库所在的沙箱环境**无法访问 Maven 中央仓库**，因此 Java 服务**不能在沙箱内编译/运行**。请在**你本地**执行下面的命令。前端是纯静态 HTML/JS，浏览器可直接打开。

---

## 5. 快速开始

### 5.1 构建

```bash
cd microservices
# 首次会从中央仓库拉依赖，需联网
mvn -q clean install -DskipTests
```

### 5.2 启动用户服务并体验前端（最小闭环，无需网关/Nacos）

```bash
cd microservices/group-buy-user
mvn spring-boot:run
# 或： java -jar target/group-buy-user-1.0-SNAPSHOT.jar
```

启动后浏览器打开 **http://localhost:8093/** ，即用户服务自带前端页面：

1. **登录**：默认演示账号 `admin / 123456` → 点“登录获取 Token”，返回里有 `token`，自动存入浏览器。
2. **查询当前用户**：点“查询当前用户 (带 Token)”，前端自动带上 `Authorization: Bearer <token>`。
3. **注册**：填用户名/密码/昵称 → 注册成功后即可用新账号登录。
4. **用户列表**：点“刷新列表”查看内存中所有用户（脱敏，不含密码）。

### 5.3 启动网关并验证路由（可选）

```bash
cd microservices/group-buy-gateway
mvn spring-boot:run    # 端口 9000
```

网关默认把各前缀直连到对应服务端口（单机 demo，无需 Nacos）：

```
http://localhost:9000/api/v1/user/list      → 转发到 user(8093)
http://localhost:9000/api/v1/market/health  → 转发到 activity(8096)
http://localhost:9000/api/v1/trade/health   → 转发到 order(8098)
... 其余服务同理（见第 2 节路由前缀）
```

在前端页面右上角把“请求入口”切到 **网关 http://localhost:9000**，再点按钮即可验证经网关转发的链路（注意：跨端口属跨域，网关已开启全局 CORS）。

### 5.4 启动任一骨架服务验证存活

```bash
cd microservices/group-buy-activity && mvn spring-boot:run   # 8096
curl http://localhost:8096/api/v1/market/health
# {"service":"group-buy-activity","status":"UP","desc":"拼团活动服务"}
```

---

## 6. 用户服务接口清单

| 方法 | 路径 | 入参 | 说明 |
|------|------|------|------|
| POST | /api/v1/user/register | `{username,password,nickname}` | 注册；用户名重复返回 0001 |
| POST | /api/v1/user/login | `{username,password}` | 成功返回 `data.token`（JWT，2h 有效） |
| GET | /api/v1/user/info | Header `Authorization: Bearer <token>` | 解析 token 返回当前用户 |
| GET | /api/v1/user/list | — | demo：列出全部用户（脱敏） |

统一响应体：`{ "code": "0000", "info": "成功", "data": {...} }`（`0000` 成功，`0001` 失败）。

curl 示例：

```bash
# 登录拿 token
curl -s -X POST http://localhost:8093/api/v1/user/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"123456"}'

# 用 token 查当前用户
curl -s http://localhost:8093/api/v1/user/info \
  -H 'Authorization: Bearer <把上一步的 token 贴这里>'
```

---

## 7. 从“骨架”到“完整”的下一步

本工程刻意保持精简（demo 内存存储、不强依赖中间件），便于先跑通骨架。后续按 `like_docs/03-项目书-分阶段实施计划.md` 推进：

1. **接入注册中心**：各服务设 `NACOS_ENABLED=true`，网关 `uri` 由 `http://localhost:xxxx` 改为 `lb://group-buy-xxx`，实现服务发现 + 负载均衡。
2. **服务间调用**：用 OpenFeign + LoadBalancer 替代直连。
3. **网关增强**：JWT 鉴权 `GlobalFilter`（在网关统一校验 user 服务签发的 token）、Sentinel 限流。
4. **数据落地**：user 等服务把内存存储换成 MyBatis + MySQL。
5. **分布式事务**：下单链路按 `like_docs/02-分布式事务与一致性设计.md` 选型（强一致用 Seata，最终一致用 RocketMQ）。
6. **可观测性**：SkyWalking 链路追踪、Prometheus/Grafana 指标、ELK 日志。

> JWT 说明：demo 用对称密钥 HS256（密钥写在 `JwtUtil`）。生产建议改 RS256——用户服务持私钥签发，网关持公钥校验，密钥从 Nacos 配置注入。

---

## 8. 文档索引（like_docs/）

| 文档 | 内容 |
|------|------|
| `README.md` | like_docs 总览 |
| `00-总体架构设计.md` | 整体架构、服务划分原则、调用关系 |
| `01-中间件选型与全景.md` | Nacos/Gateway/Feign/Sentinel/Seata/Redis/MQ/ES… 选型理由 |
| `02-分布式事务与一致性设计.md` | 强一致 vs 最终一致决策矩阵、下单链路一致性方案 |
| `03-项目书-分阶段实施计划.md` | 五阶段实施计划（第一阶段/第二阶段…要做的事） |
| `services/01~14-*.md` | 每个服务的详细设计（11 节模板：职责/接口/数据/中间件/边界…） |

> 📦 **代码迁移**：单体 → 微服务的实际迁移（共享库 common + 活动/标签/订单**三服务拆分** + Feign 解耦 + 删除 DCC，含本地跑通步骤与测试 URL）见 [help/02-代码迁移说明.md](02-代码迁移说明.md)。

本项目书（`help/README.md`）= 工程速查 + 跑起来；要深入某个服务的设计，去读 `services/` 对应文档。
