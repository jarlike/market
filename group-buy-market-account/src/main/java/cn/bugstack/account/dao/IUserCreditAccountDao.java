package cn.bugstack.account.dao;

import cn.bugstack.account.dao.po.UserCreditAccount;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户额度账户 DAO
 *
 * @author bugstack 改造：微服务化
 */
@Mapper
public interface IUserCreditAccountDao {

    UserCreditAccount queryByUserId(String userId);

    void insert(UserCreditAccount userCreditAccount);

    /**
     * 在现有账户上增加（或减少，delta 为负）额度。
     *
     * @return 受影响行数
     */
    int updateAddAmount(UserCreditAccount userCreditAccount);

}
