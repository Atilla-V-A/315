package com.example.demo.messaging;

import com.example.demo.exception.ShipmentNotFoundException;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.service.ShipmentDataService;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;


 //Tests for the Kafka messaging layer, using an embedded Kafka broker.
 // The data layer is replaced by a mock, so only the messaging layer is tested.
@SpringBootTest
@EmbeddedKafka(partitions = 2,
        topics = {KafkaTopicConfig.LOCATION_UPDATES, KafkaTopicConfig.LOCATION_UPDATES_DLT},
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class KafkaMessagingLayerTest {

    @MockitoBean
    ShipmentDataService shipmentDataService;   // fake data layer: records calls, saves nothing

    @Autowired
    LocationEventPublisher publisher;

    @Autowired
    KafkaTemplate<String, LocationUpdateEvent> kafkaTemplate;

    @Autowired
    EmbeddedKafkaBroker broker;

    @Test
    void validUpdateIsPassedToDataLayer() {
        LocationUpdateEvent event = LocationUpdateEvent.of("TRK-TEST01", "Bolu", "IN_TRANSIT");

        publisher.publish(event);

        // Within 10 seconds, the consumer must hand this exact event to the data layer
        verify(shipmentDataService, timeout(10_000))
                .applyLocationUpdate(argThat(e -> e.eventId().equals(event.eventId())));
    }

    @Test
    void unknownShipmentGoesToDeadLetterTopic() {
        doThrow(new ShipmentNotFoundException("Kargo bulunamadı: TRK-NOPE00"))
                .when(shipmentDataService)
                .applyLocationUpdate(argThat(e -> "TRK-NOPE00".equals(e.trackingNumber())));

        publisher.publish(LocationUpdateEvent.of("TRK-NOPE00", "Mars", "IN_TRANSIT"));

        ConsumerRecord<String, String> deadLetter = waitForDeadLetter("TRK-NOPE00");
        assertTrue(headerText(deadLetter, KafkaHeaders.DLT_EXCEPTION_MESSAGE).contains("Kargo bulunamadı"));

        // Tried exactly once: "not found" is not retried
        verify(shipmentDataService, times(1))
                .applyLocationUpdate(argThat(e -> "TRK-NOPE00".equals(e.trackingNumber())));
    }

    @Test
    void brokenMessageGoesToDeadLetterTopic() throws Exception {
        // Send plain text instead of JSON, using a producer that bypasses our JSON serializer
        Map<String, Object> props = Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString());
        try (Producer<String, String> raw = new DefaultKafkaProducerFactory<>(
                props, new StringSerializer(), new StringSerializer()).createProducer()) {
            raw.send(new ProducerRecord<>(KafkaTopicConfig.LOCATION_UPDATES, "TRK-BROKEN", "this is not json")).get();
        }

        waitForDeadLetter("TRK-BROKEN");

        // It could not be read, so it must never reach the data layer
        verify(shipmentDataService, never())
                .applyLocationUpdate(argThat(e -> "TRK-BROKEN".equals(e.trackingNumber())));
    }

    @Test
    void sameKeyAlwaysGoesToSamePartition() throws Exception {
        int first = kafkaTemplate.send(KafkaTopicConfig.LOCATION_UPDATES, "TRK-SAME01",
                LocationUpdateEvent.of("TRK-SAME01", "Bolu", "IN_TRANSIT")).get().getRecordMetadata().partition();
        int second = kafkaTemplate.send(KafkaTopicConfig.LOCATION_UPDATES, "TRK-SAME01",
                LocationUpdateEvent.of("TRK-SAME01", "Ankara", "OUT_FOR_DELIVERY")).get().getRecordMetadata().partition();

        assertEquals(first, second, "Updates for one shipment must stay in one partition (keeps them in order)");
    }

    // ---------- helpers ----------

    /** Reads the DLT until a message with this key shows up (max 15 seconds). */
    private ConsumerRecord<String, String> waitForDeadLetter(String key) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(KafkaTopicConfig.LOCATION_UPDATES_DLT));
            long deadline = System.currentTimeMillis() + 15_000;
            while (System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
            }
        }
        return fail("No dead letter with key " + key + " arrived within 15 seconds");
    }

    private String headerText(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? "" : new String(header.value(), StandardCharsets.UTF_8);
    }
}
