package cn.bugstack.account.controller;

import cn.bugstack.account.api.IAccountService;
import cn.bugstack.account.api.dto.AccountAdjustQuotaRequestDTO;
import cn.bugstack.account.service.IAccountAdjustService;
import cn.bugstack.api.response.Response;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

/**
 * 账户服务对外接口（提供方）。实现共享契约 {@link IAccountService}。
 *
 * @author bugstack 改造：微服务化
 */
@Slf4j
@RestController
public class AccountController implements IAccountService {

    @Resource
    private IAccountAdjustService accountAdjustService;

    @Override
    @PostMapping("/api/v1/account/adjust_quota")
    public Response<Boolean> adjustAccountQuota(@RequestBody AccountAdjustQuotaRequestDTO requestDTO) {
        try {
            log.info("账户额度调整 userId:{} outBizNo:{} type:{} amount:{}",
                    requestDTO.getUserId(), requestDTO.getOutBizNo(), requestDTO.getTradeType(), requestDTO.getAmount());
            boolean success = accountAdjustService.adjustAccountQuota(requestDTO);
            return Response.<Boolean>builder().code("0000").info("调用成功").data(success).build();
        } catch (Exception e) {
            // 注意：P2-Seata 阶段需让异常向上抛出（或消费方校验返回码后抛出），全局事务才能感知并回滚
            log.error("账户额度调整失败 userId:{} outBizNo:{}", requestDTO.getUserId(), requestDTO.getOutBizNo(), e);
            return Response.<Boolean>builder().code("0001").info("调用失败").data(false).build();
        }
    }

}
