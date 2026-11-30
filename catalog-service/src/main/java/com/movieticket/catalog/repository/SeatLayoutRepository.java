package com.movieticket.catalog.repository;

import com.movieticket.catalog.entity.SeatLayoutEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface SeatLayoutRepository extends JpaRepository<SeatLayoutEntity, UUID> {
    List<SeatLayoutEntity> findByScreenIdOrderByRowLabelAscSeatNumberAsc(UUID screenId);
}
