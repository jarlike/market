# 网关服务 · group-buy-gateway

> 应用名 `group-buy-gateway` ｜ 端口 `9000` ｜ 阶段一 ｜ 全新

## 1. 职责与边界
- **做**：统一入口、动态路由、跨域(CORS)、全局限流/熔断、JWT 鉴权与身份透传(`X-User-Id`)、灰度路由、统一异常与日志埋点。
- **不做**：任何业务逻辑、不连业务库；不做重鉴权逻辑（仅校验 JWT 签名与有效期，用户中心管签发）。

## 2. 迁移来源
全新。基于 Spring Cloud Gateway（WebFlux/Netty 栈，**不可引入 spring-boot-starter-web**）。

## 3. 数据库与表
无。路由规则、限流规则放 **Nacos 配置中心**动态下发。

## 4. 对外接口
不暴露业务 API。对外是统一前缀转发：
```
/api/v1/user/**      → group-buy-user
/api/v1/product/**   → group-buy-product
/api/v1/market/**    → group-buy-activity   (试算)
/api/v1/trade/**     → group-buy-order      (锁单)
/api/v1/pay/**       → group-buy-pay
/api/v1/search/**    → group-buy-search
/api/v1/comment/**   → group-buy-comment
... (路由表见 Nacos: gateway-routes.yaml)
```

## 5. 上下游依赖
- 被调：前端 / Nginx。
- 调用：通过 Nacos 服务发现转发到所有后端服务。鉴权采用**本地校验 JWT 签名**（不每请求回调用户服务，降低一跳）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Spring Cloud Gateway | 路由/过滤 | `spring.cloud.gateway.discovery.locator` + 显式路由；`GlobalFilter` 鉴权 |
| Nacos | 路由动态化 + 注册发现 | 路由配置 dataId `gateway-routes.yaml`，改配置热更新 |
| Sentinel | 网关流控 | `spring-cloud-alibaba-sentinel-gateway`，按 route/API 维度限流；规则 Nacos 持久化 |
| Redis | 限流计数/黑名单 | 配合 Sentinel 集群限流 or 自定义 IP 黑名单（对接风控服务） |
| SkyWalking | 入口埋点 | 生成 traceId，全链路透传 |

## 7. 关键流程
```
请求 → CORS → 限流(Sentinel) → JWT 校验(GlobalFilter)
     → 解析 userId 写入 header X-User-Id → 路由转发 → 下游
```

## 8. 一致性策略
无状态，不涉及。

## 9. 容错与降级
- Sentinel 网关流控触发 → 返回统一限流响应体（与业务 `Response<T>` 风格一致）。
- 下游不可达 → 网关熔断 + 友好降级提示。

## 10. 配置项（Nacos）
- `gateway-routes.yaml`：路由表。
- `sentinel-gateway-rules`：网关流控规则。
- JWT 公钥/密钥（与用户服务约定，建议非对称 RS256，网关只持公钥）。

## 11. 风险与遗留
- 鉴权 bug 影响全站 → 灰度 + 一键 bypass。
- WebFlux 与部分阻塞型 starter 不兼容，依赖需谨慎。
