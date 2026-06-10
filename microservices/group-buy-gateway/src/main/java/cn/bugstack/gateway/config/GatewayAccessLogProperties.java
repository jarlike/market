package cn.bugstack.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "gateway.access-log")
public class GatewayAccessLogProperties {

    private boolean enabled = true;
    private String topic = "group-buy-gateway-access-log";

}
