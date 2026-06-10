CREATE TABLE IF NOT EXISTS `user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
  `user_id` VARCHAR(32) NOT NULL COMMENT 'Business user id',
  `username` VARCHAR(64) NOT NULL COMMENT 'Login username',
  `password` VARCHAR(128) NOT NULL COMMENT 'BCrypt password hash',
  `nickname` VARCHAR(64) NOT NULL COMMENT 'Display name',
  `create_time` BIGINT NOT NULL COMMENT 'Create time in milliseconds',
  `update_time` BIGINT NOT NULL COMMENT 'Update time in milliseconds',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='User account';

INSERT INTO `user` (`user_id`, `username`, `password`, `nickname`, `create_time`, `update_time`)
SELECT '10001',
       'admin',
       '$2a$10$7wUjS87z91BO3T9hVtdsquNBdNB/9sgcwMRxbJiPZwVwMYPBK4xwe',
       'admin',
       UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000,
       UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000
WHERE NOT EXISTS (
  SELECT 1 FROM `user` WHERE `username` = 'admin'
);
