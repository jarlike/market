package cn.bugstack.account.service;

import cn.bugstack.account.api.dto.AccountAdjustQuotaRequestDTO;

/**
 * 账户额度调整领域服务。
 *
 * @author bugstack 改造：微服务化
 */
public interface IAccountAdjustService {

    /**
     * 幂等地调整用户账户额度（写流水 + 改余额）。
     *
     * @param requestDTO 调整请求（outBizNo 作为幂等键）
     * @return 是否成功（重复单号视为已成功）
     */
    boolean adjustAccountQuota(AccountAdjustQuotaRequestDTO requestDTO);

}
