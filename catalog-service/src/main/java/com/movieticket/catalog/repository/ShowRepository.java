package com.movieticket.catalog.repository;

import com.movieticket.catalog.entity.ShowEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ShowRepository extends JpaRepository<ShowEntity, UUID> {
    List<ShowEntity> findByMovieIdOrderByStartTimeAsc(UUID movieId);
}
