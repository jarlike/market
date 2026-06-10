package cn.bugstack.user.controller;

import cn.bugstack.user.config.JwtUtil;
import cn.bugstack.user.model.Response;
import cn.bugstack.user.model.User;
import cn.bugstack.user.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * User service APIs.
 */
@RestController
@RequestMapping("/api/v1/user")
public class UserController {

    @Resource
    private UserService userService;
    @Resource
    private JwtUtil jwtUtil;
    @Resource
    private DataSource dataSource;

    @PostMapping("/register")
    public Response<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String username = trim(body.get("username"));
        String password = trim(body.get("password"));
        String nickname = trim(body.get("nickname"));
        if (username.isEmpty() || password.isEmpty()) {
            return Response.fail("用户名和密码不能为空");
        }

        User user = userService.register(username, password, nickname);
        if (user == null) {
            return Response.fail("用户名已存在");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getUserId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        return Response.ok(data);
    }

    @PostMapping("/login")
    public Response<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = trim(body.get("username"));
        String password = trim(body.get("password"));
        User user = userService.login(username, password);
        if (user == null) {
            return Response.fail("用户名或密码错误");
        }

        String token = jwtUtil.generateToken(user);
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getUserId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        return Response.ok(data);
    }

    @GetMapping("/info")
    public Response<Map<String, Object>> info(@RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
                                              @RequestHeader(value = "X-User-Name", required = false) String gatewayUserName,
                                              @RequestHeader(value = "Authorization", required = false) String authorization) {
        String userId = trim(gatewayUserId);
        String username = trim(gatewayUserName);
        if (userId.isEmpty() && username.isEmpty()) {
            String token = stripBearer(authorization);
            if (token.isEmpty()) {
                return Response.fail("缺少 token，请先登录");
            }
            userId = jwtUtil.parseUserId(token);
            username = jwtUtil.parseUsername(token);
        }

        if ((userId == null || userId.isEmpty()) && (username == null || username.isEmpty())) {
            return Response.fail("token 无效或已过期，请重新登录");
        }

        User user = userId == null || userId.isEmpty()
                ? userService.getByUsername(username)
                : userService.getByUserId(userId);
        if (user == null) {
            return Response.fail("用户不存在");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getUserId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        data.put("createTime", user.getCreateTime());
        return Response.ok(data);
    }

    @GetMapping("/list")
    public Response<List<User>> list() {
        return Response.ok(userService.list());
    }

    @GetMapping("/persistence")
    public Response<Map<String, Object>> persistence() throws Exception {
        Map<String, Object> data = new HashMap<>();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            data.put("database", connection.getCatalog());
            data.put("url", metaData.getURL());
            data.put("userCount", userService.count());
        }
        return Response.ok(data);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String stripBearer(String authorization) {
        if (authorization == null) {
            return "";
        }
        String token = authorization.trim();
        if (token.toLowerCase().startsWith("bearer ")) {
            return token.substring(7).trim();
        }
        return token;
    }

}
