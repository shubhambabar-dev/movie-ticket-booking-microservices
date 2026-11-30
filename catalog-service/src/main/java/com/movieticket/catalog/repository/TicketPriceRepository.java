package com.movieticket.catalog.repository;

import com.movieticket.catalog.entity.TicketPriceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TicketPriceRepository extends JpaRepository<TicketPriceEntity, UUID> {
    List<TicketPriceEntity> findByShowId(UUID showId);
}
