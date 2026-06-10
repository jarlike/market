package cn.bugstack.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 拼团营销试算请求对象。
 * <p>
 * 交易服务 group-buy-order 锁单前，通过 Feign({@code IActivityMarketService}) 远程调用
 * 活动服务 group-buy-activity 的试算端点 {@code /api/v1/gbm/index/index_market_trial}。
 * 对应活动领域入参 MarketProductEntity 的可序列化子集。
 *
 * @author bugstack 微服务化
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TrialBalanceRequestDTO implements Serializable {

    /** 用户ID */
    private String userId;
    /** 渠道 */
    private String source;
    /** 来源 */
    private String channel;
    /** 商品ID */
    private String goodsId;
    /** 活动ID（锁单试算必填，区别于商详展示试算） */
    private Long activityId;

}
