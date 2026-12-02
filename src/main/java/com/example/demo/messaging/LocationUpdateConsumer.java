package com.example.demo.messaging;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.service.ShipmentDataService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class LocationUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(LocationUpdateConsumer.class);
    private final ShipmentDataService shipmentDataService;

    public LocationUpdateConsumer(ShipmentDataService shipmentDataService){
        this.shipmentDataService = shipmentDataService;
    }

    @KafkaListener(topics = KafkaTopicConfig.LOCATION_UPDATES, groupId = "tracking-persistence")
    public void onLocationUpdate(ConsumerRecord<String, LocationUpdateEvent> record){
        LocationUpdateEvent event = record.value();
        log.info("Received location update for {} <- partition {}, offset {}",
                record.key(), record.partition(), record.offset());

        //rejected messages with missing data - goes straight to the DLT, no retries
        if (event.trackingNumber() == null || event.trackingNumber().isBlank() || event.location()==null || event.location().isBlank()){
            throw new IllegalArgumentException("Invalid location update, missing tracking number or location");
        }

        //if this throws the errorhandler takes over -retry/DLT
            shipmentDataService.applyLocationUpdate(event);
            log.info("Saved location update {} for {} to the database", event.eventId(), event.trackingNumber());

    }
}
