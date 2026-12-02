package com.example.demo.messaging;

import com.example.demo.exception.ShipmentNotFoundException;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.ProducerFactory;
import java.util.LinkedHashMap;
import java.util.Map;

//what happens when a consumer fails to process a message:
//retry temporary failures, send permanent failures to the dead-letter topic - DLT

@Configuration
public class KafkaErrorHandlingConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandlingConfig.class);

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate,
                                                 ProducerFactory<Object, Object> producerFactory){
        // Raw bytes (messages that couldn't be read) are copied to the DLT unchanged
        KafkaTemplate<String, byte[]> rawTemplate = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                producerFactory.getConfigurationProperties(), new StringSerializer(), new ByteArraySerializer()));

        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, rawTemplate);   // broken messages
        templates.put(Object.class, kafkaTemplate); // normal events, as JSON

        DeadLetterPublishingRecoverer sendToDLT = new DeadLetterPublishingRecoverer(templates,
                (record, exception) -> new TopicPartition(KafkaTopicConfig.LOCATION_UPDATES_DLT, record.partition()));

        DefaultErrorHandler handler = new DefaultErrorHandler(sendToDLT, new FixedBackOff(1000L, 2));

        handler.addNotRetryableExceptions(ShipmentNotFoundException.class, IllegalArgumentException.class);
        handler.setRetryListeners((record, exception, attempt) ->
                log.warn("Processing failed (attempt {}) for key {}: {}",
                        attempt, record.key(), exception.getMessage()));
        return handler;
    }
}
