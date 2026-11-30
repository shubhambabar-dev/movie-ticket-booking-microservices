package com.movieticket.catalog.repository;

import com.movieticket.catalog.entity.MovieEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface MovieRepository extends JpaRepository<MovieEntity, UUID> {
}
