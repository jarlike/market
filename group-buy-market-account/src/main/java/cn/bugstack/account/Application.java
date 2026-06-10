package cn.bugstack.account;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 积分/账户微服务启动类。
 * 注册到 Nacos，服务名 group-buy-market-account（与契约 @FeignClient name 一致）。
 *
 * @author bugstack 改造：微服务化
 */
@SpringBootApplication
@EnableDiscoveryClient
@MapperScan("cn.bugstack.account.dao")
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

}
