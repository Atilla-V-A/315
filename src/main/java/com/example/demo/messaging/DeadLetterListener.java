package com.example.demo.messaging;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

//watches the dead letter topic and logs every failed message wit the reason.
//reads values as plain text so even broken /non-JSON messages can be shown.
@Component
public class DeadLetterListener {
    private static final Logger log = LoggerFactory.getLogger(DeadLetterListener.class);

    @KafkaListener(topics = KafkaTopicConfig.LOCATION_UPDATES_DLT, groupId="dlt-monitor", properties = "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer")

    public void onDeadLetter(ConsumerRecord<String, String> record){
        log.error("DEAD LETTER key={} partition={} offset={} reason=\"{}\" value={}",
                record.key(), record.partition(), record.offset(),
                headerText(record, KafkaHeaders.DLT_EXCEPTION_MESSAGE), record.value());
    }
    private String headerText(ConsumerRecord<?, ?> record, String name){
        Header header = record.headers().lastHeader(name);
        return header == null? "unknown": new String(header.value(), StandardCharsets.UTF_8);
        }

}
