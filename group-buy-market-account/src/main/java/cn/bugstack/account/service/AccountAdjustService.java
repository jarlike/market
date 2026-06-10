package cn.bugstack.account.service;

import cn.bugstack.account.api.dto.AccountAdjustQuotaRequestDTO;
import cn.bugstack.account.dao.IUserCreditAccountDao;
import cn.bugstack.account.dao.IUserCreditOrderDao;
import cn.bugstack.account.dao.po.UserCreditAccount;
import cn.bugstack.account.dao.po.UserCreditOrder;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;

/**
 * 账户额度调整实现：先写流水（out_biz_no 唯一索引做幂等），再增/减账户余额，置于本地事务内。
 * <p>
 * 该方法是 Seata 全局事务的一个分支（branch）；接入 Seata 后由数据源代理自动登记 undo_log 实现回滚。
 *
 * @author bugstack 改造：微服务化
 */
@Slf4j
@Service
public class AccountAdjustService implements IAccountAdjustService {

    @Resource
    private IUserCreditAccountDao userCreditAccountDao;
    @Resource
    private IUserCreditOrderDao userCreditOrderDao;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean adjustAccountQuota(AccountAdjustQuotaRequestDTO requestDTO) {
        // 1. 幂等：先写流水，out_biz_no 唯一索引；命中重复说明已记账
        UserCreditOrder creditOrder = UserCreditOrder.builder()
                .userId(requestDTO.getUserId())
                .orderId(RandomStringUtils.randomNumeric(12))
                .tradeName(requestDTO.getTradeName())
                .tradeType(requestDTO.getTradeType())
                .amount(requestDTO.getAmount())
                .outBizNo(requestDTO.getOutBizNo())
                .build();
        try {
            userCreditOrderDao.insert(creditOrder);
        } catch (DuplicateKeyException e) {
            log.info("账户额度调整-幂等拦截，重复业务单号 outBizNo:{}", requestDTO.getOutBizNo());
            return true;
        }

        // 2. 账户余额变更：SUBTRACT 取负；账户不存在则初始化
        BigDecimal delta = "SUBTRACT".equalsIgnoreCase(requestDTO.getTradeType())
                ? requestDTO.getAmount().negate() : requestDTO.getAmount();

        UserCreditAccount account = userCreditAccountDao.queryByUserId(requestDTO.getUserId());
        if (null == account) {
            userCreditAccountDao.insert(UserCreditAccount.builder()
                    .userId(requestDTO.getUserId())
                    .totalAmount(delta)
                    .availableAmount(delta)
                    .accountStatus("open")
                    .build());
        } else {
            int count = userCreditAccountDao.updateAddAmount(UserCreditAccount.builder()
                    .userId(requestDTO.getUserId())
                    .totalAmount(delta)
                    .availableAmount(delta)
                    .build());
            if (1 != count) {
                throw new RuntimeException("账户额度更新失败 userId:" + requestDTO.getUserId());
            }
        }

        return true;
    }

}
