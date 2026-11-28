package com.example.demo.repository;

import com.example.demo.entity.TrackingEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TrackingEventRepository
        extends JpaRepository<TrackingEvent, Long> {

    List<TrackingEvent> findByShipment_IdOrderByOccurredAtAsc(Long shipmentId);

    boolean existsByEventId(String eventId);

    Optional<TrackingEvent> findFirstByShipment_IdOrderByOccurredAtDescIdDesc(
            Long shipmentId);
}