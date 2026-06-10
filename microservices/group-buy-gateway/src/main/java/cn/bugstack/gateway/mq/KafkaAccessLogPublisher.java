package cn.bugstack.gateway.mq;

import com.alibaba.fastjson.JSON;
import cn.bugstack.gateway.config.GatewayAccessLogProperties;
import cn.bugstack.gateway.model.AccessLogEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Slf4j
@Component
public class KafkaAccessLogPublisher {

    @Resource
    private GatewayAccessLogProperties accessLogProperties;

    @Resource
    private KafkaTemplate<String, String> kafkaTemplate;

    public void publish(AccessLogEvent event) {
        if (!accessLogProperties.isEnabled()) {
            return;
        }

        try {
            kafkaTemplate.send(accessLogProperties.getTopic(), event.getTraceId(), JSON.toJSONString(event))
                    .addCallback(
                            result -> {
                            },
                            ex -> log.warn("Send gateway access log failed, traceId={}", event.getTraceId(), ex)
                    );
        } catch (Exception e) {
            log.warn("Publish gateway access log failed, traceId={}", event.getTraceId(), e);
        }
    }

}
