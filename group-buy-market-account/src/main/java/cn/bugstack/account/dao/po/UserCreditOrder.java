package cn.bugstack.account.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 用户额度流水
 *
 * @author bugstack 改造：微服务化
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserCreditOrder {

    /** 自增ID */
    private Long id;
    /** 用户ID */
    private String userId;
    /** 流水单号 */
    private String orderId;
    /** 业务名称 */
    private String tradeName;
    /** 交易类型：ADD/SUBTRACT */
    private String tradeType;
    /** 变动额度 */
    private BigDecimal amount;
    /** 业务幂等单号（唯一索引） */
    private String outBizNo;
    /** 创建时间 */
    private Date createTime;
    /** 更新时间 */
    private Date updateTime;

}
