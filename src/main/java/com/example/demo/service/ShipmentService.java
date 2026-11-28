package com.example.demo.service;

import com.example.demo.dto.CreateShipmentRequest;
import com.example.demo.dto.LocationUpdateRequest;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

import com.example.demo.messaging.LocationEventPublisher;
import com.example.demo.messaging.event.LocationUpdateEvent;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class ShipmentService {

    private final ShipmentDataService shipmentDataService;


    private final LocationEventPublisher locationEventPublisher;

    public Map<String, Object> createShipment(CreateShipmentRequest request) {
        return shipmentDataService.createShipment(request);
    }

    public List<Map<String, Object>> getAllShipments() {
        return shipmentDataService.getAllShipments();
    }

    public Map<String, Object> getShipmentByTrackingNumber(String trackingNumber) {
        return shipmentDataService.getShipmentByTrackingNumber(trackingNumber);
    }

   public void publishLocationUpdate(String trackingNumber, LocationUpdateRequest request){
        getShipmentByTrackingNumber(trackingNumber);
        locationEventPublisher.publish(
                LocationUpdateEvent.of(trackingNumber, request.getCurrentLocation(), request.getStatus()));
   }

}