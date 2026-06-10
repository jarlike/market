package cn.bugstack.account.api;

import cn.bugstack.account.api.dto.AccountAdjustQuotaRequestDTO;
import cn.bugstack.api.response.Response;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 积分/账户服务契约。
 * <p>
 * 消费方（主服务）通过 @FeignClient 注入此接口发起远程调用；
 * 提供方（group-buy-market-account 服务）用 @RestController 实现此接口对外提供 HTTP 服务。
 * 服务名 group-buy-market-account 需与提供方 spring.application.name 一致，并注册在 Nacos。
 *
 * @author bugstack 改造：微服务化
 */
@FeignClient(name = "group-buy-market-account")
public interface IAccountService {

    /**
     * 调整账户额度（幂等）。
     *
     * @param requestDTO 额度调整请求
     * @return 是否成功
     */
    @PostMapping("/api/v1/account/adjust_quota")
    Response<Boolean> adjustAccountQuota(@RequestBody AccountAdjustQuotaRequestDTO requestDTO);

}
