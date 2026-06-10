package cn.bugstack.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 拼团营销试算应答对象。
 * <p>
 * 活动服务把领域对象 TrialBalanceEntity 转为此 DTO 跨服务返回；
 * 交易服务用它构建锁单入参（价格 + 活动配置 + 人群可见性）。
 * 字段命名与 TrialBalanceEntity / GroupBuyActivityDiscountVO 的 getter 对齐，
 * 使交易服务锁单构建代码无需改动。
 *
 * @author bugstack 微服务化
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TrialBalanceResponseDTO implements Serializable {

    /** 商品ID */
    private String goodsId;
    /** 商品名称 */
    private String goodsName;
    /** 原始价格 */
    private BigDecimal originalPrice;
    /** 折扣金额 */
    private BigDecimal deductionPrice;
    /** 支付金额 */
    private BigDecimal payPrice;
    /** 是否可见拼团（人群标签可见性已在活动域算好） */
    private Boolean isVisible;
    /** 是否可参与进团 */
    private Boolean isEnable;
    /** 活动配置信息（锁单所需子集） */
    private GroupBuyActivityDiscount groupBuyActivityDiscount;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class GroupBuyActivityDiscount implements Serializable {
        /** 活动ID */
        private Long activityId;
        /** 活动名称 */
        private String activityName;
        /** 拼团目标数量 */
        private Integer target;
        /** 拼团时长（分钟） */
        private Integer validTime;
        /** 活动开始时间 */
        private Date startTime;
        /** 活动结束时间 */
        private Date endTime;
    }

}
