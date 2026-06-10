package cn.bugstack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 交易订单服务启动类：锁单/结算/成团通知（domain/trade）。
 * 接口前缀 /api/v1/gbm/trade，端口 8098。
 * 开启定时任务（成团通知 Job）与 Feign（调积分服务 group-buy-market-account）。
 *
 * @author bugstack 微服务化
 */
@SpringBootApplication
@EnableScheduling
@EnableDiscoveryClient
@EnableFeignClients(basePackages = {"cn.bugstack.account.api", "cn.bugstack.api"})
public class OrderApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderApplication.class, args);
    }

}
