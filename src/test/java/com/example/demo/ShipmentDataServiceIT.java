package com.example.demo;

import com.example.demo.dto.CreateShipmentRequest;
import com.example.demo.exception.ShipmentNotFoundException;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.repository.ShipmentRepository;
import com.example.demo.repository.TrackingEventRepository;
import com.example.demo.service.ShipmentDataService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("data")
@Transactional
class ShipmentDataServiceIT {

        @Autowired
        private ShipmentDataService shipmentDataService;

        @Autowired
        private ShipmentRepository shipmentRepository;

        @Autowired
        private TrackingEventRepository trackingEventRepository;

        private Map<String, Object> createTestShipment() {

                CreateShipmentRequest request = new CreateShipmentRequest();

                request.setSenderName("Test Sender");
                request.setReceiverName("Test Receiver");
                request.setDestinationAddress("Ankara");

                return shipmentDataService.createShipment(request);
        }

        @Test
        void createShipmentSavesInitialEvent() {

                Map<String, Object> shipment = createTestShipment();

                String trackingNumber = (String) shipment.get("trackingNumber");

                assertNotNull(trackingNumber);
                assertEquals("CREATED", shipment.get("status"));
                assertEquals("Merkez Depo",
                                shipment.get("currentLocation"));

                assertTrue(shipmentRepository
                                .existsByTrackingNumber(trackingNumber));

                List<?> history = (List<?>) shipment.get("history");

                assertEquals(1, history.size());
        }

        @Test
        void retrieveShipmentByTrackingNumber() {

                Map<String, Object> created = createTestShipment();

                String trackingNumber = (String) created.get("trackingNumber");

                Map<String, Object> retrieved = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                assertEquals(trackingNumber,
                                retrieved.get("trackingNumber"));

                assertEquals("Test Sender",
                                retrieved.get("senderName"));

                assertEquals("Test Receiver",
                                retrieved.get("receiverName"));
        }

        @Test
        void retrieveAllShipments() {

                Map<String, Object> created = createTestShipment();

                List<Map<String, Object>> shipments = shipmentDataService.getAllShipments();

                assertTrue(shipments.stream().anyMatch(shipment -> shipment.get("trackingNumber")
                                .equals(created.get("trackingNumber"))));
        }

        @Test
        void locationUpdateChangesShipmentAndHistory() {

                Map<String, Object> created = createTestShipment();

                String trackingNumber = (String) created.get("trackingNumber");

                LocationUpdateEvent event = LocationUpdateEvent.of(
                                trackingNumber,
                                "Istanbul",
                                "IN_TRANSIT");

                shipmentDataService.applyLocationUpdate(event);

                Map<String, Object> updated = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                assertEquals("Istanbul",
                                updated.get("currentLocation"));

                assertEquals("IN_TRANSIT",
                                updated.get("status"));

                assertEquals(2,
                                ((List<?>) updated.get("history")).size());

                assertTrue(trackingEventRepository
                                .existsByEventId(event.eventId()));
        }

        @Test
        void duplicateEventIsNotSavedTwice() {

                Map<String, Object> created = createTestShipment();

                String trackingNumber = (String) created.get("trackingNumber");

                LocationUpdateEvent event = LocationUpdateEvent.of(
                                trackingNumber,
                                "Istanbul",
                                "IN_TRANSIT");

                shipmentDataService.applyLocationUpdate(event);

                shipmentDataService.applyLocationUpdate(event);

                Map<String, Object> updated = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                assertEquals(2,
                                ((List<?>) updated.get("history")).size());
        }

        @Test
        void unknownShipmentThrowsException() {

                assertThrows(
                                ShipmentNotFoundException.class,
                                () -> shipmentDataService
                                                .getShipmentByTrackingNumber("UNKNOWN"));
        }

        @Test
        void trackingHistoryIsChronological() {

                Map<String, Object> created = createTestShipment();

                String trackingNumber = (String) created.get("trackingNumber");

                Instant now = Instant.now();

                LocationUpdateEvent first = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Istanbul",
                                "IN_TRANSIT",
                                now.plusSeconds(1));

                LocationUpdateEvent second = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Ankara",
                                "DELIVERED",
                                now.plusSeconds(2));

                shipmentDataService.applyLocationUpdate(first);
                shipmentDataService.applyLocationUpdate(second);

                Map<String, Object> updated = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                List<?> history = (List<?>) updated.get("history");

                assertEquals(3, history.size());

                assertEquals("Merkez Depo",
                                ((Map<?, ?>) history.get(0)).get("location"));

                assertEquals("Istanbul",
                                ((Map<?, ?>) history.get(1)).get("location"));

                assertEquals("Ankara",
                                ((Map<?, ?>) history.get(2)).get("location"));
        }

        @Test
        void olderEventDoesNotOverwriteCurrentState() {

                Map<String, Object> created = createTestShipment();
                String trackingNumber = (String) created.get("trackingNumber");

                Instant now = Instant.now();

                LocationUpdateEvent newerEvent = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Ankara",
                                "DELIVERED",
                                now.plusSeconds(20));

                LocationUpdateEvent olderEvent = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Istanbul",
                                "IN_TRANSIT",
                                now.plusSeconds(10));

                shipmentDataService.applyLocationUpdate(newerEvent);
                shipmentDataService.applyLocationUpdate(olderEvent);

                Map<String, Object> updated = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                assertEquals("Ankara", updated.get("currentLocation"));
                assertEquals("DELIVERED", updated.get("status"));

                List<?> history = (List<?>) updated.get("history");

                assertEquals(3, history.size());

                assertEquals("Merkez Depo",
                                ((Map<?, ?>) history.get(0)).get("location"));

                assertEquals("Istanbul",
                                ((Map<?, ?>) history.get(1)).get("location"));

                assertEquals("Ankara",
                                ((Map<?, ?>) history.get(2)).get("location"));

                assertTrue(trackingEventRepository
                                .existsByEventId(olderEvent.eventId()));
        }

        @Test
        void replayedEventDoesNotOverwriteLatestState() {

                Map<String, Object> created = createTestShipment();
                String trackingNumber = (String) created.get("trackingNumber");

                Instant now = Instant.now();

                LocationUpdateEvent firstEvent = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Istanbul",
                                "IN_TRANSIT",
                                now.plusSeconds(10));

                LocationUpdateEvent secondEvent = new LocationUpdateEvent(
                                UUID.randomUUID().toString(),
                                trackingNumber,
                                "Ankara",
                                "DELIVERED",
                                now.plusSeconds(20));

                shipmentDataService.applyLocationUpdate(firstEvent);
                shipmentDataService.applyLocationUpdate(secondEvent);

                // Simulate Kafka redelivering the first event
                shipmentDataService.applyLocationUpdate(firstEvent);

                Map<String, Object> updated = shipmentDataService
                                .getShipmentByTrackingNumber(trackingNumber);

                assertEquals("Ankara", updated.get("currentLocation"));
                assertEquals("DELIVERED", updated.get("status"));
                assertEquals(3, ((List<?>) updated.get("history")).size());
        }

        @Test
        void locationUpdateForUnknownShipmentThrowsException() {

                LocationUpdateEvent event = LocationUpdateEvent.of(
                                "UNKNOWN",
                                "Istanbul",
                                "IN_TRANSIT");

                assertThrows(
                                ShipmentNotFoundException.class,
                                () -> shipmentDataService.applyLocationUpdate(event));

                assertFalse(trackingEventRepository
                                .existsByEventId(event.eventId()));
        }

}