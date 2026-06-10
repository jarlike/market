-- =====================================================================================
-- 拼团营销(group-buy-market 8091) + 积分账户(group-buy-market-account 8092) 一键测试库
-- 库名：group_buy_market（两个服务当前同库，account 表仅多出 user_credit_* / undo_log）
-- 执行：mysql -u root -p group_buy_market < docs/dev-ops/mysql/sql/2-20-test-all-in-one.sql
--      或在客户端里直接整段运行。可重复执行（DROP + CREATE），会清空下列表的数据。
--
-- 相对官方 2-19 脚本的改动（都是为了“能跑通全链路”）：
--   1) group_buy_activity.status = 1（生效）。原种子是 3=废弃 → 试算直接报 E0002。
--   2) group_buy_activity.tag_id = NULL。TagNode 见空标签直接放行，绕开人群可见性(E0007)。
--   3) take_limit_count = 10。参与次数校验 count(*) 不区分状态，放大后同一用户可反复测试，不撞 E0103。
--   4) group_buy_order_list.out_trade_no：varchar(12) -> varchar(32)。
--      ★这是你之前锁单返回 0001 的高度疑似根因：外部单号超过 12 字符时
--        insert 触发 “Data too long for column 'out_trade_no'” → SQLException → UN_ERROR(0001)。
--   5) 预置两个活动：100123(target=1 单人即成团，最快验证) / 100124(target=2 双人拼团，演示参团)。
--   6) 预置“进行中的团”，供 参团锁单 与 营销配置查询 直接看到数据。
-- =====================================================================================

CREATE DATABASE IF NOT EXISTS `group_buy_market` DEFAULT CHARACTER SET utf8mb4;
USE `group_buy_market`;

SET NAMES utf8mb4;

-- =====================================================================================
-- 一、人群标签（活动已不绑定标签，这几张表仅用于演示人群圈选，不影响主链路）
-- =====================================================================================
DROP TABLE IF EXISTS `crowd_tags`;
CREATE TABLE `crowd_tags` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `tag_id` varchar(32) NOT NULL COMMENT '人群ID',
  `tag_name` varchar(64) NOT NULL COMMENT '人群名称',
  `tag_desc` varchar(256) NOT NULL COMMENT '人群描述',
  `statistics` int(8) NOT NULL DEFAULT '0' COMMENT '人群标签统计量',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_tag_id` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人群标签';
INSERT INTO `crowd_tags` (`tag_id`, `tag_name`, `tag_desc`, `statistics`) VALUES
  ('RQ_KJHKL98UU78H66554GFDV', '潜在消费用户', '潜在消费用户', 10);

DROP TABLE IF EXISTS `crowd_tags_detail`;
CREATE TABLE `crowd_tags_detail` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `tag_id` varchar(32) NOT NULL COMMENT '人群ID',
  `user_id` varchar(16) NOT NULL COMMENT '用户ID',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_tag_user` (`tag_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人群标签明细';
INSERT INTO `crowd_tags_detail` (`tag_id`, `user_id`) VALUES
  ('RQ_KJHKL98UU78H66554GFDV', 'xfg01'),
  ('RQ_KJHKL98UU78H66554GFDV', 'xfg02'),
  ('RQ_KJHKL98UU78H66554GFDV', 'xfg03');

DROP TABLE IF EXISTS `crowd_tags_job`;
CREATE TABLE `crowd_tags_job` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `tag_id` varchar(32) NOT NULL COMMENT '标签ID',
  `batch_id` varchar(8) NOT NULL COMMENT '批次ID',
  `tag_type` tinyint(1) NOT NULL DEFAULT '1' COMMENT '标签类型（参与量、消费金额）',
  `tag_rule` varchar(8) NOT NULL COMMENT '标签规则（限定类型 N次）',
  `stat_start_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '统计开始时间',
  `stat_end_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '统计结束时间',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '状态；0初始、1计划、2重置、3完成',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_batch_id` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人群标签任务';
INSERT INTO `crowd_tags_job` (`tag_id`, `batch_id`, `tag_type`, `tag_rule`, `status`) VALUES
  ('RQ_KJHKL98UU78H66554GFDV', '10001', 0, '100', 0);

-- =====================================================================================
-- 二、活动 / 折扣 / 商品 / 渠道商品关联（试算链路的配置数据）
-- =====================================================================================
DROP TABLE IF EXISTS `group_buy_activity`;
CREATE TABLE `group_buy_activity` (
  `id` bigint(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增',
  `activity_id` bigint(8) NOT NULL COMMENT '活动ID',
  `activity_name` varchar(128) NOT NULL COMMENT '活动名称',
  `discount_id` varchar(8) NOT NULL COMMENT '折扣ID',
  `group_type` tinyint(1) NOT NULL DEFAULT '0' COMMENT '拼团方式（0自动成团、1达成目标拼团）',
  `take_limit_count` int(4) NOT NULL DEFAULT '1' COMMENT '拼团次数限制',
  `target` int(5) NOT NULL DEFAULT '1' COMMENT '拼团目标',
  `valid_time` int(4) NOT NULL DEFAULT '15' COMMENT '拼团时长（分钟）',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '活动状态（0创建、1生效、2过期、3废弃）',
  `start_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '活动开始时间',
  `end_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '活动结束时间',
  `tag_id` varchar(8) DEFAULT NULL COMMENT '人群标签规则标识',
  `tag_scope` varchar(4) DEFAULT NULL COMMENT '人群标签规则范围（1可见限制、2参与限制）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_activity_id` (`activity_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拼团活动';
-- status=1 生效；tag_id=NULL 放行所有人；take_limit_count=10 可反复测；时间 2024~2029 一直有效
INSERT INTO `group_buy_activity`
  (`activity_id`, `activity_name`, `discount_id`, `group_type`, `take_limit_count`, `target`, `valid_time`, `status`, `start_time`, `end_time`, `tag_id`, `tag_scope`) VALUES
  (100123, '测试活动-单人即成团', '25120207', 0, 10, 1, 60, 1, '2024-01-01 00:00:00', '2029-12-31 23:59:59', NULL, NULL),
  (100124, '测试活动-双人拼团',   '25120207', 0, 10, 2, 60, 1, '2024-01-01 00:00:00', '2029-12-31 23:59:59', NULL, NULL);

DROP TABLE IF EXISTS `group_buy_discount`;
CREATE TABLE `group_buy_discount` (
  `id` bigint(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `discount_id` varchar(8) NOT NULL COMMENT '折扣ID',
  `discount_name` varchar(64) NOT NULL COMMENT '折扣标题',
  `discount_desc` varchar(256) NOT NULL COMMENT '折扣描述',
  `discount_type` tinyint(1) NOT NULL DEFAULT '0' COMMENT '折扣类型（0:base、1:tag）',
  `market_plan` varchar(4) NOT NULL DEFAULT 'ZJ' COMMENT '营销优惠计划（ZJ:直减、MJ:满减、N:N元购、ZK:折扣）',
  `market_expr` varchar(32) NOT NULL COMMENT '营销优惠表达式',
  `tag_id` varchar(8) DEFAULT NULL COMMENT '人群标签，特定优惠限定',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_discount_id` (`discount_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='折扣配置';
-- ZJ 直减 20 元：原价 - 20 = 支付价
INSERT INTO `group_buy_discount`
  (`discount_id`, `discount_name`, `discount_desc`, `discount_type`, `market_plan`, `market_expr`, `tag_id`) VALUES
  ('25120207', '直减20元', '下单立减20元', 0, 'ZJ', '20', NULL);

DROP TABLE IF EXISTS `sku`;
CREATE TABLE `sku` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `source` varchar(8) NOT NULL COMMENT '渠道',
  `channel` varchar(8) NOT NULL COMMENT '来源',
  `goods_id` varchar(16) NOT NULL COMMENT '商品ID',
  `goods_name` varchar(128) NOT NULL COMMENT '商品名称',
  `original_price` decimal(10,2) NOT NULL COMMENT '商品价格',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_goods_id` (`goods_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品信息';
INSERT INTO `sku` (`source`, `channel`, `goods_id`, `goods_name`, `original_price`) VALUES
  ('s01', 'c01', '9890001', '《手写MyBatis：渐进式源码实践》', 100.00),
  ('s01', 'c01', '9890002', '《手写Spring：渐进式源码实践》',  200.00);

DROP TABLE IF EXISTS `sc_sku_activity`;
CREATE TABLE `sc_sku_activity` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `source` varchar(8) NOT NULL COMMENT '渠道',
  `channel` varchar(8) NOT NULL COMMENT '来源',
  `activity_id` bigint(8) NOT NULL COMMENT '活动ID',
  `goods_id` varchar(16) NOT NULL COMMENT '商品ID',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sc_goodsid` (`source`,`channel`,`goods_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='渠道商品活动配置关联表';
-- 试算用 goodsId 反查 activityId：9890001->100123, 9890002->100124
INSERT INTO `sc_sku_activity` (`source`, `channel`, `activity_id`, `goods_id`) VALUES
  ('s01', 'c01', 100123, '9890001'),
  ('s01', 'c01', 100124, '9890002');

-- =====================================================================================
-- 三、拼团订单（运行时写入；预置“进行中的团”供 参团 / 查询 直接演示）
-- =====================================================================================
DROP TABLE IF EXISTS `group_buy_order`;
CREATE TABLE `group_buy_order` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `team_id` varchar(8) NOT NULL COMMENT '拼单组队ID',
  `activity_id` bigint(8) NOT NULL COMMENT '活动ID',
  `source` varchar(8) NOT NULL COMMENT '渠道',
  `channel` varchar(8) NOT NULL COMMENT '来源',
  `original_price` decimal(8,2) NOT NULL COMMENT '原始价格',
  `deduction_price` decimal(8,2) NOT NULL COMMENT '折扣金额',
  `pay_price` decimal(8,2) NOT NULL COMMENT '支付价格',
  `target_count` int(5) NOT NULL COMMENT '目标数量',
  `complete_count` int(5) NOT NULL COMMENT '完成数量',
  `lock_count` int(5) NOT NULL COMMENT '锁单数量',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '状态（0-拼单中、1-完成、2-失败）',
  `valid_start_time` datetime NOT NULL COMMENT '拼团开始时间',
  `valid_end_time` datetime NOT NULL COMMENT '拼团结束时间',
  `notify_type` varchar(8) NOT NULL DEFAULT 'HTTP' COMMENT '回调类型（HTTP、MQ）',
  `notify_url` varchar(512) DEFAULT NULL COMMENT '回调地址（HTTP 回调不可为空）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_team_id` (`team_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户拼单';
-- 两个进行中的团（活动 100124，target=2，已 1 人、还差 1 人），有效期到 2029：
--   77777777 留给你用来测【参团锁单】（让 xfg06 参团）
--   66666666 用于【营销配置查询】能看到“进行中的拼团队伍”
INSERT INTO `group_buy_order`
  (`team_id`, `activity_id`, `source`, `channel`, `original_price`, `deduction_price`, `pay_price`, `target_count`, `complete_count`, `lock_count`, `status`, `valid_start_time`, `valid_end_time`, `notify_type`, `notify_url`) VALUES
  ('77777777', 100124, 's01', 'c01', 200.00, 20.00, 180.00, 2, 0, 1, 0, '2024-01-01 00:00:00', '2029-12-31 23:59:59', 'MQ', NULL),
  ('66666666', 100124, 's01', 'c01', 200.00, 20.00, 180.00, 2, 0, 1, 0, '2024-01-01 00:00:00', '2029-12-31 23:59:59', 'MQ', NULL);

DROP TABLE IF EXISTS `group_buy_order_list`;
CREATE TABLE `group_buy_order_list` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `user_id` varchar(64) NOT NULL COMMENT '用户ID',
  `team_id` varchar(8) NOT NULL COMMENT '拼单组队ID',
  `order_id` varchar(12) NOT NULL COMMENT '订单ID',
  `activity_id` bigint(8) NOT NULL COMMENT '活动ID',
  `start_time` datetime NOT NULL COMMENT '活动开始时间',
  `end_time` datetime NOT NULL COMMENT '活动结束时间',
  `goods_id` varchar(16) NOT NULL COMMENT '商品ID',
  `source` varchar(8) NOT NULL COMMENT '渠道',
  `channel` varchar(8) NOT NULL COMMENT '来源',
  `original_price` decimal(8,2) NOT NULL COMMENT '原始价格',
  `deduction_price` decimal(8,2) NOT NULL COMMENT '折扣金额',
  `pay_price` decimal(8,2) NOT NULL COMMENT '支付金额',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '状态；0初始锁定、1消费完成、2用户退单',
  `out_trade_no` varchar(32) NOT NULL COMMENT '外部交易单号-幂等（已由12放宽到32，避免长单号 Data too long）',
  `out_trade_time` datetime DEFAULT NULL COMMENT '外部交易时间',
  `biz_id` varchar(64) NOT NULL COMMENT '业务唯一ID（activityId_userId_第几次）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_order_id` (`order_id`),
  KEY `idx_user_id_activity_id` (`user_id`,`activity_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户拼单明细';
-- 两个团各自的“开团者”订单（status=0 锁定中、有效期到 2029）。
-- 注意：故意不给主测试用户 xfg01 预置任何订单，以免参与次数被计入。
INSERT INTO `group_buy_order_list`
  (`user_id`, `team_id`, `order_id`, `activity_id`, `start_time`, `end_time`, `goods_id`, `source`, `channel`, `original_price`, `deduction_price`, `pay_price`, `status`, `out_trade_no`, `out_trade_time`, `biz_id`) VALUES
  ('xfg05', '77777777', '850001000001', 100124, '2024-01-01 00:00:00', '2029-12-31 23:59:59', '9890002', 's01', 'c01', 200.00, 20.00, 180.00, 0, 'PRE77777777', NULL, '100124_xfg05_1'),
  ('xfg07', '66666666', '850002000002', 100124, '2024-01-01 00:00:00', '2029-12-31 23:59:59', '9890002', 's01', 'c01', 200.00, 20.00, 180.00, 0, 'PRE66666666', NULL, '100124_xfg07_1');

DROP TABLE IF EXISTS `notify_task`;
CREATE TABLE `notify_task` (
  `id` int(11) unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID',
  `activity_id` bigint(8) NOT NULL COMMENT '活动ID',
  `team_id` varchar(8) NOT NULL COMMENT '拼单组队ID',
  `notify_type` varchar(8) NOT NULL DEFAULT 'HTTP' COMMENT '回调类型（HTTP、MQ）',
  `notify_mq` varchar(32) DEFAULT NULL COMMENT '回调消息',
  `notify_url` varchar(128) DEFAULT NULL COMMENT '回调接口',
  `notify_count` int(8) NOT NULL DEFAULT '0' COMMENT '回调次数',
  `notify_status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '回调状态【0初始、1完成、2重试、3失败】',
  `parameter_json` varchar(256) NOT NULL COMMENT '参数对象',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_team_id` (`team_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通知回调任务';
-- 成团后由结算流程自动写入，初始留空。

-- =====================================================================================
-- 四、积分账户服务（group-buy-market-account）：user_credit_account / user_credit_order / undo_log
-- =====================================================================================
DROP TABLE IF EXISTS `user_credit_account`;
CREATE TABLE `user_credit_account` (
  `id`               bigint unsigned AUTO_INCREMENT COMMENT '自增ID' PRIMARY KEY,
  `user_id`          varchar(64)    NOT NULL COMMENT '用户ID',
  `total_amount`     decimal(10,2)  NOT NULL DEFAULT 0.00 COMMENT '累计总额度',
  `available_amount` decimal(10,2)  NOT NULL DEFAULT 0.00 COMMENT '可用额度',
  `account_status`   varchar(8)     NOT NULL DEFAULT 'open' COMMENT '账户状态：open/close',
  `create_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY `uq_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户额度账户';
-- 预置一条演示账户；xfg01 故意不预置，方便验证“远程调用首次会自动建账户”
INSERT INTO `user_credit_account` (`user_id`, `total_amount`, `available_amount`, `account_status`) VALUES
  ('user_demo', 50.00, 50.00, 'open');

DROP TABLE IF EXISTS `user_credit_order`;
CREATE TABLE `user_credit_order` (
  `id`          bigint unsigned AUTO_INCREMENT COMMENT '自增ID' PRIMARY KEY,
  `user_id`     varchar(64)    NOT NULL COMMENT '用户ID',
  `order_id`    varchar(32)    NOT NULL COMMENT '流水单号',
  `trade_name`  varchar(64)    NULL COMMENT '业务名称',
  `trade_type`  varchar(16)    NOT NULL COMMENT '交易类型：ADD/SUBTRACT',
  `amount`      decimal(10,2)  NOT NULL COMMENT '变动额度',
  `out_biz_no`  varchar(64)    NOT NULL COMMENT '业务幂等单号',
  `create_time` datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY `uq_out_biz_no` (`out_biz_no`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户额度流水';
INSERT INTO `user_credit_order` (`user_id`, `order_id`, `trade_name`, `trade_type`, `amount`, `out_biz_no`) VALUES
  ('user_demo', '900000000001', '账户初始化', 'ADD', 50.00, 'INIT_user_demo');

-- Seata AT 模式回滚日志表（P2-Seata 阶段使用；当前同库一张即可）
DROP TABLE IF EXISTS `undo_log`;
CREATE TABLE `undo_log` (
  `branch_id`     bigint       NOT NULL COMMENT 'branch transaction id',
  `xid`           varchar(128) NOT NULL COMMENT 'global transaction id',
  `context`       varchar(128) NOT NULL COMMENT 'undo_log context',
  `rollback_info` longblob     NOT NULL COMMENT 'rollback info',
  `log_status`    int          NOT NULL COMMENT '0:normal 1:defense',
  `log_created`   datetime(6)  NOT NULL COMMENT 'create datetime',
  `log_modified`  datetime(6)  NOT NULL COMMENT 'modify datetime',
  UNIQUE KEY `ux_undo_log` (`xid`,`branch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AT transaction mode undo table';

-- =====================================================================================
-- 完成。验证数据：
--   SELECT activity_id, status, target, take_limit_count, tag_id FROM group_buy_activity;
--   SELECT team_id, activity_id, target_count, lock_count, status FROM group_buy_order;
-- =====================================================================================
