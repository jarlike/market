# 用户服务 · group-buy-user

> 应用名 `group-buy-user` ｜ 端口 `8093` ｜ 阶段一 ｜ 全新

## 1. 职责与边界
- **做**：注册、登录、JWT 签发与刷新、用户资料、收货地址、（可选）第三方授权。
- **不做**：人群标签（归标签服务）；不做业务鉴权决策（仅提供身份）。

## 2. 迁移来源
全新。复用现有依赖 `io.jsonwebtoken:jjwt` / `com.auth0:java-jwt`、`commons-codec`。

## 3. 数据库与表（`gb_user`）
| 表 | 说明 |
|---|---|
| `user` | 用户主表（user_id、手机号、密码哈希、昵称、状态） |
| `user_address` | 收货地址 |
| `user_auth` | 第三方授权绑定（可选） |

## 4. 对外接口
**REST**：
- `POST /api/v1/user/register` 注册
- `POST /api/v1/user/login` 登录 → 返回 JWT
- `GET  /api/v1/user/info` 当前用户资料
- `GET/POST /api/v1/user/address/**` 地址管理

**Feign 契约 `IUserService`（`group-buy-user-api`）**：
- `getUserInfo(userId)`、`batchGetUser(userIds)` —— 供订单/评价展示用户信息。

## 5. 上下游依赖
- 被调：网关（登录/校验）、订单（限购展示）、评价（昵称头像）。
- 调用：无（基础服务）。

## 6. 中间件清单
| 中间件 | 用途 | 关键配置 |
|---|---|---|
| Redis | 登录态、短信验证码、JWT 黑名单（登出失效） | TTL 控制 |
| Nacos | 注册 + 配置 | JWT 密钥配置 |
| Sentinel | 登录/注册接口防刷 | 按 IP/手机号限流 |

## 7. 关键流程
- 登录：校验密码 → 签发 JWT（RS256，私钥在用户服务）→ 网关用公钥校验。
- 登出：把 jti 加入 Redis 黑名单至过期。

## 8. 一致性策略
注册手机号唯一索引；本地事务即可，无分布式事务。

## 9. 容错与降级
- 短信网关故障 → 降级图形验证码。
- Sentinel 防暴力破解。

## 10. 配置项
- JWT 私钥、有效期、刷新策略；短信渠道配置。

## 11. 风险与遗留
- 密码安全：BCrypt 加盐；敏感字段加密。
- 是否独立出 `auth` 服务：初期并入 user，量大再拆。
