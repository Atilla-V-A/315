package com.example.demo.messaging;
import com.example.demo.exception.ShipmentNotFoundException;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.service.ShipmentService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class LocationUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(LocationUpdateConsumer.class);
    private final ShipmentService shipmentService;

    public LocationUpdateConsumer(ShipmentService shipmentService){
        this.shipmentService = shipmentService;
    }

    @KafkaListener(topics = KafkaTopicConfig.LOCATION_UPDATES, groupId = "tracking-persistence")
    public void onLocationUpdate(ConsumerRecord<String, LocationUpdateEvent> record){
        LocationUpdateEvent event = record.value();
        log.info("Recieved location update for {} <- partition {}, offset {}",
                record.key(), record.partition(), record.offset());

        try {
            shipmentService.applyLocationUpdate(event);
        }catch(ShipmentNotFoundException e){
            log.warn("Skipping update for unknown shipment {}", event.trackingNumber());
        }
    }
}
