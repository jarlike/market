package cn.bugstack.user.dao;

import cn.bugstack.user.model.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface UserDao {

    User queryByUsername(@Param("username") String username);

    User queryByUserId(@Param("userId") String userId);

    void insert(User user);

    List<User> list();

    int count();

}
