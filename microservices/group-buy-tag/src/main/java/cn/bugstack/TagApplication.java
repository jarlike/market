package cn.bugstack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 标签服务启动类：人群圈选（domain/tag）。
 * 接口前缀 /api/v1/tag，端口 8097。
 * 圈选结果写入 Redis bitmap，供活动服务试算时判定人群可见性。
 *
 * @author bugstack 微服务化
 */
@SpringBootApplication
@EnableDiscoveryClient
public class TagApplication {

    public static void main(String[] args) {
        SpringApplication.run(TagApplication.class, args);
    }

}
