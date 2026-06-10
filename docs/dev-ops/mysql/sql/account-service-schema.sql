-- 积分/账户微服务（group-buy-market-account）建表脚本
-- 库：与主服务同实例，库名 group_buy_market（如需更纯粹的微服务隔离可建独立库）
-- 执行：mysql -u root -p group_buy_market < docs/dev-ops/mysql/sql/account-service-schema.sql

use group_buy_market;

-- 用户额度账户
create table if not exists user_credit_account
(
    id               bigint unsigned auto_increment comment '自增ID' primary key,
    user_id          varchar(64)    not null comment '用户ID',
    total_amount     decimal(10, 2) not null default 0.00 comment '累计总额度',
    available_amount decimal(10, 2) not null default 0.00 comment '可用额度',
    account_status   varchar(8)     not null default 'open' comment '账户状态：open/close',
    create_time      datetime       not null default current_timestamp comment '创建时间',
    update_time      datetime       not null default current_timestamp on update current_timestamp comment '更新时间',
    unique key uq_user_id (user_id)
) comment '用户额度账户';

-- 用户额度流水（out_biz_no 唯一索引做幂等）
create table if not exists user_credit_order
(
    id          bigint unsigned auto_increment comment '自增ID' primary key,
    user_id     varchar(64)    not null comment '用户ID',
    order_id    varchar(32)    not null comment '流水单号',
    trade_name  varchar(64)    null comment '业务名称',
    trade_type  varchar(16)    not null comment '交易类型：ADD/SUBTRACT',
    amount      decimal(10, 2) not null comment '变动额度',
    out_biz_no  varchar(64)    not null comment '业务幂等单号',
    create_time datetime       not null default current_timestamp comment '创建时间',
    update_time datetime       not null default current_timestamp on update current_timestamp comment '更新时间',
    unique key uq_out_biz_no (out_biz_no),
    key idx_user_id (user_id)
) comment '用户额度流水';

-- Seata AT 模式回滚日志表（P2-Seata 阶段使用；主服务库与本服务库都需各自建一张）
create table if not exists undo_log
(
    branch_id     bigint       not null comment 'branch transaction id',
    xid           varchar(128) not null comment 'global transaction id',
    context       varchar(128) not null comment 'undo_log context,such as serialization',
    rollback_info longblob     not null comment 'rollback info',
    log_status    int          not null comment '0:normal status,1:defense status',
    log_created   datetime(6)  not null comment 'create datetime',
    log_modified  datetime(6)  not null comment 'modify datetime',
    unique key ux_undo_log (xid, branch_id)
) comment 'AT transaction mode undo table';
