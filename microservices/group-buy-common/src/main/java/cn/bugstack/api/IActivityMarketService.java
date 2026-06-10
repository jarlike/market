package cn.bugstack.api;

import cn.bugstack.api.dto.TrialBalanceRequestDTO;
import cn.bugstack.api.dto.TrialBalanceResponseDTO;
import cn.bugstack.api.response.Response;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 活动营销试算服务契约（跨服务）。
 * <p>
 * 消费方：交易服务 group-buy-order，锁单前通过 @FeignClient 注入此接口远程试算。
 * 提供方：活动服务 group-buy-activity 的 {@code MarketIndexController#indexMarketTrial} 实现该 HTTP 端点。
 * 服务名 group-buy-activity 需与活动服务 spring.application.name 一致并注册在 Nacos。
 * <p>
 * 注意：本接口带 @FeignClient，仅被开启了 @EnableFeignClients 且 basePackages 覆盖 cn.bugstack.api 的
 * 消费方（order）注册为远程客户端；活动服务自身未开启 Feign，不会自调。
 * <p>
 * url 占位：{@code group-buy.activity.service-url} 为空（默认）时走 Nacos 服务发现（lb）；
 * 开发期可在 order 的配置里设为 http://localhost:8096 直连，免 Nacos 即可跑通锁单链路。
 *
 * @author bugstack 微服务化
 */
@FeignClient(name = "group-buy-activity", url = "${group-buy.activity.service-url:}")
public interface IActivityMarketService {

    /**
     * 营销优惠试算（锁单前置）。
     *
     * @param requestDTO 试算请求（含 activityId）
     * @return 试算结果（价格/活动配置/人群可见性）
     */
    @PostMapping("/api/v1/gbm/index/index_market_trial")
    Response<TrialBalanceResponseDTO> indexMarketTrial(@RequestBody TrialBalanceRequestDTO requestDTO);

}
