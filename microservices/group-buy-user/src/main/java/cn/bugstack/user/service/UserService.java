package cn.bugstack.user.service;

import cn.bugstack.user.dao.UserDao;
import cn.bugstack.user.model.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class UserService {

    @Resource
    private UserDao userDao;

    @Resource
    private BCryptPasswordEncoder passwordEncoder;

    public User register(String username, String password, String nickname) {
        User exist = userDao.queryByUsername(username);
        if (exist != null) {
            return null;
        }

        long now = System.currentTimeMillis();
        User user = User.builder()
                .userId(generateUserId())
                .username(username)
                .password(passwordEncoder.encode(password))
                .nickname(StringUtils.hasText(nickname) ? nickname : username)
                .createTime(now)
                .build();
        try {
            userDao.insert(user);
            log.info("User registered in MySQL, userId={}, username={}", user.getUserId(), user.getUsername());
            return desensitize(user);
        } catch (DuplicateKeyException e) {
            return null;
        }
    }

    public User login(String username, String password) {
        User user = userDao.queryByUsername(username);
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            return null;
        }
        return desensitize(user);
    }

    public User getByUsername(String username) {
        User user = userDao.queryByUsername(username);
        return desensitize(user);
    }

    public User getByUserId(String userId) {
        User user = userDao.queryByUserId(userId);
        return desensitize(user);
    }

    public List<User> list() {
        List<User> users = userDao.list();
        List<User> result = new ArrayList<>();
        for (User user : users) {
            result.add(desensitize(user));
        }
        return result;
    }

    public int count() {
        return userDao.count();
    }

    private User desensitize(User user) {
        if (user == null) {
            return null;
        }
        return User.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .createTime(user.getCreateTime())
                .build();
    }

    private String generateUserId() {
        return String.valueOf(1000000000000000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 9000000000000000L));
    }

}
