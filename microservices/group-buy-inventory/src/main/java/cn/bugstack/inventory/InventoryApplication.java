package cn.bugstack.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 库存服务（骨架）。
 *
 * 当前仅提供健康检查端点 GET /api/v1/inventory/health，用于验证：
 *   1) 服务能独立启动；2) 注册到 Nacos 后网关能正确路由。
 * 真实业务逻辑后续从单体 group-buy-market 对应领域逐步迁入。
 *
 * @author bugstack 微服务拆分
 */
@SpringBootApplication
@EnableDiscoveryClient
@RestController
public class InventoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryApplication.class, args);
    }

    @GetMapping("/api/v1/inventory/health")
    public Map<String, Object> health() {
        Map<String, Object> map = new HashMap<>();
        map.put("service", "group-buy-inventory");
        map.put("status", "UP");
        map.put("desc", "库存服务");
        return map;
    }

}
