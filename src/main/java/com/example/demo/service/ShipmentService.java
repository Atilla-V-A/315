package com.example.demo.service;

import com.example.demo.dto.CreateShipmentRequest;
import com.example.demo.dto.LocationUpdateRequest;
import com.example.demo.exception.ShipmentNotFoundException;
import org.springframework.stereotype.Service;
import java.time.ZoneId;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import com.example.demo.messaging.LocationEventPublisher;
import com.example.demo.messaging.event.LocationUpdateEvent;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class ShipmentService {

    // Veritabani baglanana kadar gecici hafiza (In-Memory)
    private final Map<String, Map<String, Object>> shipmentStore = new ConcurrentHashMap<>();


    private final LocationEventPublisher locationEventPublisher;

    public Map<String, Object> createShipment(CreateShipmentRequest request) {
        String trackingNumber = "TRK-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Map<String, Object> shipment = new HashMap<>();
        shipment.put("trackingNumber", trackingNumber);
        shipment.put("senderName", request.getSenderName());
        shipment.put("receiverName", request.getReceiverName());
        shipment.put("destinationAddress", request.getDestinationAddress());
        shipment.put("status", "CREATED");
        shipment.put("currentLocation", "Merkez Depo");
        shipment.put("history", new ArrayList<>(List.of(
                Map.of("location", "Merkez Depo", "status", "CREATED", "time", LocalDateTime.now().toString()))));

        shipmentStore.put(trackingNumber, shipment);
        return shipment;
    }

    public List<Map<String, Object>> getAllShipments() {
        return new ArrayList<>(shipmentStore.values());
    }

    public Map<String, Object> getShipmentByTrackingNumber(String trackingNumber) {
        Map<String, Object> shipment = shipmentStore.get(trackingNumber);
        if (shipment == null) {
            throw new ShipmentNotFoundException("Shipment not found: " + trackingNumber);
        }
        return shipment;
    }

   public void publishLocationUpdate(String trackingNumber, LocationUpdateRequest request){
        getShipmentByTrackingNumber(trackingNumber);
        locationEventPublisher.publish(
                LocationUpdateEvent.of(trackingNumber, request.getCurrentLocation(), request.getStatus()));
   }

   @SuppressWarnings("unchecked")
    public void applyLocationUpdate(LocationUpdateEvent event){
        Map<String, Object> shipment = getShipmentByTrackingNumber(event.trackingNumber());
        shipment.put("currentLocation", event.location());
        shipment.put("status", event.status());

        List<Map<String, Object>> history = (List<Map<String, Object>>) shipment.get("history");
        history.add(Map.of(
                "location", event.location(),
                "status", event.status(),
                "time", LocalDateTime.ofInstant(event.occuredAt(), ZoneId.systemDefault()). toString()
        ));
   }
}