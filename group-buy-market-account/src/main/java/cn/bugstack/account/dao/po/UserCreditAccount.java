package cn.bugstack.account.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 用户额度账户
 *
 * @author bugstack 改造：微服务化
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserCreditAccount {

    /** 自增ID */
    private Long id;
    /** 用户ID */
    private String userId;
    /** 累计总额度 */
    private BigDecimal totalAmount;
    /** 可用额度 */
    private BigDecimal availableAmount;
    /** 账户状态：open 可用 / close 冻结 */
    private String accountStatus;
    /** 创建时间 */
    private Date createTime;
    /** 更新时间 */
    private Date updateTime;

}
