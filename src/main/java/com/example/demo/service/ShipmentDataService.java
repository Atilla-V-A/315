package com.example.demo.service;

import com.example.demo.dto.CreateShipmentRequest;
import com.example.demo.entity.Shipment;
import com.example.demo.entity.TrackingEvent;
import com.example.demo.exception.ShipmentNotFoundException;
import com.example.demo.messaging.event.LocationUpdateEvent;
import com.example.demo.repository.ShipmentRepository;
import com.example.demo.repository.TrackingEventRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
@Profile("data")
@RequiredArgsConstructor
public class ShipmentDataService {

    private final ShipmentRepository shipmentRepository;
    private final TrackingEventRepository trackingEventRepository;

    @Transactional
    public Map<String, Object> createShipment(
            CreateShipmentRequest request) {

        String trackingNumber;

        do {
            trackingNumber = "TRK-" + UUID.randomUUID()
                    .toString().substring(0, 6).toUpperCase();
        } while (shipmentRepository
                .existsByTrackingNumber(trackingNumber));

        Shipment shipment = new Shipment();

        shipment.setTrackingNumber(trackingNumber);
        shipment.setSenderName(request.getSenderName());
        shipment.setReceiverName(request.getReceiverName());
        shipment.setDestinationAddress(
                request.getDestinationAddress());
        shipment.setStatus("CREATED");
        shipment.setCurrentLocation("Merkez Depo");

        shipmentRepository.save(shipment);

        TrackingEvent initialEvent = new TrackingEvent();

        initialEvent.setEventId(UUID.randomUUID().toString());
        initialEvent.setShipment(shipment);
        initialEvent.setLocation("Merkez Depo");
        initialEvent.setStatus("CREATED");
        initialEvent.setOccurredAt(Instant.now());

        trackingEventRepository.save(initialEvent);

        return toResponse(shipment);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllShipments() {

        return shipmentRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getShipmentByTrackingNumber(
            String trackingNumber) {

        return toResponse(findShipment(trackingNumber));
    }

    @Transactional

    public void applyLocationUpdate(LocationUpdateEvent event) {

        Shipment shipment = shipmentRepository
                .findByTrackingNumberForUpdate(event.trackingNumber())
                .orElseThrow(() -> new ShipmentNotFoundException(
                        "Kargo bulunamadı: " + event.trackingNumber()));

        if (trackingEventRepository
                .existsByEventId(event.eventId())) {
            return;
        }

        Optional<TrackingEvent> latestEvent = trackingEventRepository
                .findFirstByShipment_IdOrderByOccurredAtDescIdDesc(
                        shipment.getId());

        if (latestEvent.isEmpty()
                || !event.occuredAt().isBefore(
                        latestEvent.get().getOccurredAt())) {

            shipment.setCurrentLocation(event.location());
            shipment.setStatus(event.status());

            shipmentRepository.save(shipment);
        }

        TrackingEvent trackingEvent = new TrackingEvent();

        trackingEvent.setEventId(event.eventId());
        trackingEvent.setShipment(shipment);
        trackingEvent.setLocation(event.location());
        trackingEvent.setStatus(event.status());
        trackingEvent.setOccurredAt(event.occuredAt());

        trackingEventRepository.save(trackingEvent);
    }

    private Shipment findShipment(String trackingNumber) {

        return shipmentRepository
                .findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new ShipmentNotFoundException(
                        "Kargo bulunamadı: " + trackingNumber));
    }

    private Map<String, Object> toResponse(Shipment shipment) {

        Map<String, Object> response = new HashMap<>();

        response.put("trackingNumber",
                shipment.getTrackingNumber());
        response.put("senderName", shipment.getSenderName());
        response.put("receiverName", shipment.getReceiverName());
        response.put("destinationAddress",
                shipment.getDestinationAddress());
        response.put("status", shipment.getStatus());
        response.put("currentLocation",
                shipment.getCurrentLocation());

        List<Map<String, Object>> history = new ArrayList<>();

        List<TrackingEvent> events = trackingEventRepository
                .findByShipment_IdOrderByOccurredAtAsc(
                        shipment.getId());

        for (TrackingEvent event : events) {

            history.add(Map.of(
                    "location", event.getLocation(),
                    "status", event.getStatus(),
                    "time", LocalDateTime.ofInstant(
                            event.getOccurredAt(),
                            ZoneId.systemDefault()).toString()));
        }

        response.put("history", history);

        return response;
    }
}