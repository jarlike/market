package cn.bugstack.account.dao;

import cn.bugstack.account.dao.po.UserCreditOrder;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户额度流水 DAO
 *
 * @author bugstack 改造：微服务化
 */
@Mapper
public interface IUserCreditOrderDao {

    void insert(UserCreditOrder userCreditOrder);

}
