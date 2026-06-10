package cn.bugstack.log.listener;

import com.alibaba.fastjson.JSON;
import cn.bugstack.log.model.GatewayAccessLog;
import cn.bugstack.log.service.GatewayAccessLogService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Slf4j
@Component
public class GatewayAccessLogListener {

    @Resource
    private GatewayAccessLogService gatewayAccessLogService;

    @KafkaListener(topics = "${log-service.topic.access-log}", groupId = "${spring.kafka.consumer.group-id}")
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        try {
            GatewayAccessLog accessLog = JSON.parseObject(record.value(), GatewayAccessLog.class);
            gatewayAccessLogService.save(accessLog);
            acknowledgment.acknowledge();
        } catch (Exception e) {
            log.error("Consume gateway access log failed, topic={}, partition={}, offset={}, value={}",
                    record.topic(), record.partition(), record.offset(), record.value(), e);
            throw e;
        }
    }

}
