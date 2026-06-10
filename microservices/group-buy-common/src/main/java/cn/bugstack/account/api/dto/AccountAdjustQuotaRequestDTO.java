package cn.bugstack.account.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 账户额度调整请求（拼团支付成功后发放/扣减积分额度）
 *
 * @description outBizNo 为业务幂等键（用支付外部单号 outTradeNo），保证同一笔支付不会重复记账。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountAdjustQuotaRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户ID */
    private String userId;
    /** 业务幂等单号（建议用支付外部单号 outTradeNo） */
    private String outBizNo;
    /** 业务名称，如：拼团支付成功积分 */
    private String tradeName;
    /** 交易类型：ADD 增加 / SUBTRACT 扣减 */
    private String tradeType;
    /** 变动额度 */
    private BigDecimal amount;

}
