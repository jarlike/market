package cn.bugstack.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 网关服务启动类。
 * 默认 NACOS_ENABLED=false，可脱离 Nacos 独立启动（路由直连各服务端口）。
 * 开启 Nacos 后可改用 lb://service-name 按服务名负载均衡路由。
 *
 * @author bugstack 微服务拆分
 */
@SpringBootApplication
@EnableDiscoveryClient
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }

}
