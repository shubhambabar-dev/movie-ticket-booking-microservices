package com.movieticket.booking.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.UUID;

@FeignClient(name = "seat-lock-service", url = "${app.clients.seat-lock-url:http://localhost:8083}")
public interface SeatLockClient {

    record ReleaseSeatsRequest(UUID bookingId, List<String> seatIds) {}

    @PostMapping("/shows/{showId}/locks/release")
    long releaseSeats(@PathVariable("showId") UUID showId, @RequestBody ReleaseSeatsRequest request);
}
