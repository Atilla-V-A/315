package com.example.demo.messaging;

import com.example.demo.dto.CreateShipmentRequest;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.service.ShipmentDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Simulates a delivery truck: regularly publishes the next location of a demo shipment.
 * Keeps the free Aiven Kafka service active (it powers off when idle) and makes the live demo move.
 * Only runs when tracking.simulator.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "tracking.simulator.enabled", havingValue = "true")
public class DemoRouteSimulator {

    private static final Logger log = LoggerFactory.getLogger(DemoRouteSimulator.class);
    private static final String DEMO_SENDER = "Demo Simulator";
    private static final List<String> ROUTE = List.of("Istanbul", "Kocaeli", "Sakarya", "Bolu", "Ankara");

    private final ShipmentDataService shipmentDataService;
    private final LocationEventPublisher publisher;

    private String trackingNumber; // the demo shipment we keep moving
    private int step = 0;          // position on the route

    public DemoRouteSimulator(ShipmentDataService shipmentDataService, LocationEventPublisher publisher) {
        this.shipmentDataService = shipmentDataService;
        this.publisher = publisher;
    }

    // Runs repeatedly: first after 15 s, then every interval (default 60 s)
    @Scheduled(initialDelayString = "${tracking.simulator.initial-delay-ms:15000}",
            fixedDelayString = "${tracking.simulator.interval-ms:60000}")
    public void sendNextLocation() {
        if (trackingNumber == null) {
            trackingNumber = findOrCreateDemoShipment();
        }
        int position = step % ROUTE.size();
        String location = ROUTE.get(position);
        String status = (position == ROUTE.size() - 1) ? "OUT_FOR_DELIVERY" : "IN_TRANSIT";

        // Same path as a real update: producer -> Kafka -> consumer -> database
        publisher.publish(LocationUpdateEvent.of(trackingNumber, location, status));
        log.info("Simulator: {} is now in {} ({})", trackingNumber, location, status);
        step++;
    }

    // Reuse the demo shipment if it already exists in the database, otherwise create one
    private String findOrCreateDemoShipment() {
        return shipmentDataService.getAllShipments().stream()
                .filter(shipment -> DEMO_SENDER.equals(shipment.get("senderName")))
                .map(shipment -> (String) shipment.get("trackingNumber"))
                .findFirst()
                .orElseGet(() -> {
                    CreateShipmentRequest request = new CreateShipmentRequest();
                    request.setSenderName(DEMO_SENDER);
                    request.setReceiverName("Demo Receiver");
                    request.setDestinationAddress("Ankara");
                    String created = (String) shipmentDataService.createShipment(request).get("trackingNumber");
                    log.info("Simulator: created demo shipment {}", created);
                    return created;
                });
    }
}
