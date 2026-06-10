package cn.bugstack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 活动服务启动类：拼团营销试算（domain/activity）。
 * 接口前缀 /api/v1/gbm/index，端口 8096。
 * 共享 group-buy-common 的 DAO/Redis/Config（同包名 cn.bugstack.* 被组件扫描与 MyBatis @Mapper 自动扫描覆盖）。
 *
 * @author bugstack 微服务化
 */
@SpringBootApplication
@EnableDiscoveryClient
public class ActivityApplication {

    public static void main(String[] args) {
        SpringApplication.run(ActivityApplication.class, args);
    }

}
