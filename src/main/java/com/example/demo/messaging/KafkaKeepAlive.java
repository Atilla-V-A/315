package com.example.demo.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * Keeps the free Aiven Kafka service active (it powers off when idle) by sending a small
 * message to its own topic at a regular interval. Nothing consumes that topic, so no
 * shipment is created or moved and the database is never touched.
 * Only runs when tracking.simulator.enabled=true (property name kept from the earlier
 * demo route simulator so existing deployments need no new settings).
 */
@Component
@ConditionalOnProperty(name = "tracking.simulator.enabled", havingValue = "true")
public class KafkaKeepAlive {

    private static final Logger log = LoggerFactory.getLogger(KafkaKeepAlive.class);
    static final String KEY = "keep-alive";

    private final KafkaTemplate<Object, Object> kafkaTemplate;

    public KafkaKeepAlive(KafkaTemplate<Object, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    // Runs repeatedly: first after 15 s, then every interval (default 60 s)
    @Scheduled(initialDelayString = "${tracking.simulator.initial-delay-ms:15000}",
            fixedDelayString = "${tracking.simulator.interval-ms:60000}")
    public void ping() {
        kafkaTemplate.send(KafkaTopicConfig.KEEP_ALIVE, KEY, Map.of("sentAt", Instant.now().toString()))
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.warn("Keep-alive message to Kafka failed: {}", error.getMessage());
                    } else {
                        log.debug("Keep-alive message sent to Kafka");
                    }
                });
    }
}
