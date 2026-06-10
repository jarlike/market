# 拼团营销 + 积分账户 全链路测试指南

> 配套 SQL：`docs/dev-ops/mysql/sql/2-20-test-all-in-one.sql`
> 覆盖方法：营销试算/查询、开团锁单、参团锁单（Lua 占库存）、结算成团、跨服务发积分（Feign）、账户额度直连调用。

---

## 0. 启动前置 & 依赖矩阵

```bash
# 1) 导入测试库（会 DROP 重建这些表，清空旧数据）
mysql -u root -p group_buy_market < docs/dev-ops/mysql/sql/2-20-test-all-in-one.sql

# 2) 起依赖：MySQL(13306) + Redis(16379) 必须；Nacos(8848) + account(8092) 仅“看积分”时需要
# 3) 起主服务（8091）；要测远程发积分再起 account 服务（8092）
```

| 测试场景 | MySQL | Redis | 主服务8091 | Nacos | account8092 |
|---|:---:|:---:|:---:|:---:|:---:|
| ① 营销试算/查询 | ✅ | ✅ | ✅ | — | — |
| ② 开团锁单（100123）| ✅ | ✅ | ✅ | — | — |
| ③ 结算成团 | ✅ | ✅ | ✅ | ▲ | ▲ |
| ④ 参团锁单（100124）| ✅ | ✅ | ✅ | — | — |
| ⑤ 直连账户服务 | ✅ | — | — | — | ✅ |
| ⑥ 完整：结算→Feign发积分 | ✅ | ✅ | ✅ | ✅ | ✅ |

> ▲：结算本身不依赖 Nacos/account（发积分是 try/catch 尽力而为，失败只告警、不阻断结算）；
> 但要**看到积分真的入账**，必须 Nacos + account 都在线。

### 测试数据速查
| 商品 goodsId | 活动 activityId | target | 说明 |
|---|---|---|---|
| 9890001 | 100123 | 1 | 单人即成团，最快验证「锁单→结算→发积分」|
| 9890002 | 100124 | 2 | 双人拼团，演示「参团锁单 + 成团」|

| 预置进行中的团 teamId | 活动 | 状态 | 用途 |
|---|---|---|---|
| 77777777 | 100124 | 差 1 人 | 给你测**参团锁单**（让 xfg06 参团）|
| 66666666 | 100124 | 差 1 人 | 营销查询接口能看到「进行中队伍」|

- 主测试用户 **xfg01**（活动未绑定人群标签，任何 userId 都可参与；`take_limit_count=10` 可反复测）。
- ⚠️ **`outTradeNo` 自己每次换一个新值**（外部单号要唯一），长度 ≤ 32 字符。

---

## ① 营销试算 / 拼团配置查询（最直观，先验证数据通不通）

```bash
curl -s -X POST http://localhost:8091/api/v1/gbm/index/query_group_buy_market_config \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","source":"s01","channel":"c01","goodsId":"9890001"}'
```
**预期**：`code=0000`，`data.goods` 为 `originalPrice=100, deductionPrice=20, payPrice=80`，`activityId=100123`。
换 `"goodsId":"9890002"` → 看到活动 100124，并在 `teamList` 里看到 77777777/66666666 两个进行中的团。

---

## ② 开团锁单（活动 100123，不传 teamId）

```bash
curl -s -X POST http://localhost:8091/api/v1/gbm/trade/lock_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","activityId":100123,"goodsId":"9890001","source":"s01","channel":"c01","outTradeNo":"T100123A","notifyConfigVO":{"notifyType":"MQ"}}'
```
**预期**：`code=0000`，返回 `orderId`、`payPrice=80`、`tradeOrderStatus=0`。
**验证**：`SELECT team_id,target_count,lock_count,status FROM group_buy_order ORDER BY id DESC LIMIT 1;`（新团 target=1,lock=1,status=0）

---

## ③ 结算成团 + 发积分（紧接 ②，用同一 outTradeNo）

```bash
curl -s -X POST http://localhost:8091/api/v1/gbm/trade/settlement_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","source":"s01","channel":"c01","outTradeNo":"T100123A","outTradeTime":"2026-06-01 12:00:00"}'
```
**预期**：`code=0000`。target=1 的团首次结算即成团：`group_buy_order_list.status→1`、`group_buy_order.complete_count→1,status→1`，并写入 `notify_task`。
**验证发积分**（需 Nacos+account 在线）：
```sql
SELECT * FROM user_credit_account WHERE user_id='xfg01';   -- 自动建账户，total=10/available=10
SELECT * FROM user_credit_order   WHERE out_biz_no='T100123A'; -- 一条 ADD 10 流水
```
> `outTradeTime` 用“当前时间附近”，必须早于拼团结束时间（新开的团默认 60 分钟内有效）。

---

## ④ 参团锁单（活动 100124，带 teamId，走 Redis Lua 占库存）

直接用预置的「差 1 人」团 `77777777`，换个用户参团：
```bash
curl -s -X POST http://localhost:8091/api/v1/gbm/trade/lock_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg06","teamId":"77777777","activityId":100124,"goodsId":"9890002","source":"s01","channel":"c01","outTradeNo":"T100124B","notifyConfigVO":{"notifyType":"MQ"}}'
```
**预期**：`code=0000`；`group_buy_order(77777777).lock_count` 1→2。这条路径会触发 `TeamStockOccupyRuleFilter` 的 **Lua 原子占库存**（所以 Redis 必须在线）。
**再结算两人即成团**（顺序无所谓，第 2 个触发成团，两人各发 10 积分）：
```bash
# 开团者 xfg05（预置单号）
curl -s -X POST http://localhost:8091/api/v1/gbm/trade/settlement_market_pay_order -H "Content-Type: application/json" \
  -d '{"userId":"xfg05","source":"s01","channel":"c01","outTradeNo":"PRE77777777","outTradeTime":"2026-06-01 12:00:00"}'
# 参团者 xfg06
curl -s -X POST http://localhost:8091/api/v1/gbm/trade/settlement_market_pay_order -H "Content-Type: application/json" \
  -d '{"userId":"xfg06","source":"s01","channel":"c01","outTradeNo":"T100124B","outTradeTime":"2026-06-01 12:00:00"}'
```

---

## ⑤ 直连积分账户服务（远程调用最简验证，不需要 Nacos/主服务）

这是 `IAccountService` 提供方的真身，主服务正是经 Feign 调它：
```bash
# 加额度
curl -s -X POST http://localhost:8092/api/v1/account/adjust_quota \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","outBizNo":"MANUAL001","tradeName":"手动测试加分","tradeType":"ADD","amount":15}'

# 幂等校验：同 outBizNo 再调一次，仍返回成功但不会重复加分
curl -s -X POST http://localhost:8092/api/v1/account/adjust_quota \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","outBizNo":"MANUAL001","tradeName":"重复请求","tradeType":"ADD","amount":15}'

# 扣减额度
curl -s -X POST http://localhost:8092/api/v1/account/adjust_quota \
  -H "Content-Type: application/json" \
  -d '{"userId":"xfg01","outBizNo":"MANUAL002","tradeName":"手动测试扣分","tradeType":"SUBTRACT","amount":5}'
```
**预期**：均 `{"code":"0000","data":true}`；`user_credit_order` 只新增 2 条（MANUAL001、MANUAL002），第二次重复请求被幂等拦截。

---

## ⑥ 完整远程链路（结算 → Feign → 积分入账）

确保 Nacos + account(8092) + 主服务(8091) 全在线，重复「② 开团 → ③ 结算」用一个新单号即可。
**判断 Feign 真的调通**：
- ✅ account 服务控制台出现 `账户额度调整 userId:xfg01 outBizNo:... type:ADD amount:10`；
- ✅ `user_credit_order` 出现对应 `out_biz_no` 流水。
- ❌ 若主服务日志出现 `拼团结算-发放积分失败(尽力而为...)` → Nacos/account 未起或表未建。

---

## 附：常见返回码对照（排错用）

| code | 含义 | 触发点 |
|---|---|---|
| 0000 | 成功 | — |
| 0001 | 系统未知异常 | 非业务异常（如写库报错、空指针）。**本次重构已修复 out_trade_no 过短导致的 0001** |
| E0002 | 无拼团营销配置 | 试算查不到生效活动（status≠1 / 渠道商品未配） |
| E0004 | 重复参与（唯一索引）| 同一 bizId 再次锁单 |
| E0006 | 拼单目标已达成 | 团已满还来参团 |
| E0007 | 人群不可见 | 命中人群可见限制（本测试活动 tag_id=NULL 已绕开）|
| E0103 | 参与次数达上限 | 该用户在该活动订单数 ≥ take_limit_count（已放大到 10）|
| E0104 | 无可结算订单 | 结算时找不到 status=0 的锁定单（没先锁单 / 单号写错 / 已结算）|
| E0105 | 渠道黑名单 | source+channel 命中 s02c02 |
| E0106 | 不在拼团有效期 | outTradeTime ≥ 团的 valid_end_time |
