package cn.bugstack.user.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户实体（demo 内存存储；生产对应 gb_user.user 表）。
 *
 * @author bugstack 微服务拆分
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class User {

    /** 用户ID */
    private String userId;
    /** 登录名 */
    private String username;
    /** 密码（demo 明文；生产须 BCrypt 加盐存储） */
    private String password;
    /** 昵称 */
    private String nickname;
    /** 注册时间(毫秒) */
    private Long createTime;

}
