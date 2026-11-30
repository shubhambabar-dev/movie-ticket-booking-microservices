package com.movieticket.catalog.service;

import com.movieticket.catalog.dto.CatalogDtos.*;
import com.movieticket.catalog.entity.ShowEntity;
import com.movieticket.catalog.entity.TicketPriceEntity;
import com.movieticket.catalog.repository.MovieRepository;
import com.movieticket.catalog.repository.SeatLayoutRepository;
import com.movieticket.catalog.repository.ShowRepository;
import com.movieticket.catalog.repository.TicketPriceRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CatalogService {

    private final MovieRepository movieRepository;
    private final ShowRepository showRepository;
    private final SeatLayoutRepository seatLayoutRepository;
    private final TicketPriceRepository ticketPriceRepository;

    public CatalogService(
            MovieRepository movieRepository,
            ShowRepository showRepository,
            SeatLayoutRepository seatLayoutRepository,
            TicketPriceRepository ticketPriceRepository
    ) {
        this.movieRepository = movieRepository;
        this.showRepository = showRepository;
        this.seatLayoutRepository = seatLayoutRepository;
        this.ticketPriceRepository = ticketPriceRepository;
    }

    @Cacheable("movies")
    public List<MovieDto> getAllMovies() {
        return movieRepository.findAll().stream()
                .map(m -> new MovieDto(m.getId(), m.getTitle(), m.getGenre(), m.getDurationMinutes(), m.getLanguage(), m.getRating()))
                .toList();
    }

    @Cacheable(value = "showsByMovie", key = "#movieId != null ? #movieId.toString() : 'ALL'")
    public List<ShowSummaryDto> getShows(UUID movieId) {
        List<ShowEntity> shows = movieId == null
                ? showRepository.findAll()
                : showRepository.findByMovieIdOrderByStartTimeAsc(movieId);
        return shows.stream()
                .map(s -> new ShowSummaryDto(s.getId(), s.getMovieId(), s.getScreenId(), s.getStartTime(), s.getEndTime()))
                .toList();
    }

    @Cacheable(value = "showDetail", key = "#showId.toString()")
    public ShowDetailDto getShowDetail(UUID showId) {
        ShowEntity show = showRepository.findById(showId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Show not found"));

        Map<String, BigDecimal> prices = ticketPriceRepository.findByShowId(showId).stream()
                .collect(Collectors.toMap(TicketPriceEntity::getSeatType, TicketPriceEntity::getPrice));

        List<SeatDto> seats = seatLayoutRepository.findByScreenIdOrderByRowLabelAscSeatNumberAsc(show.getScreenId()).stream()
                .map(seat -> new SeatDto(
                        seat.getSeatId(),
                        seat.getRowLabel(),
                        seat.getSeatNumber(),
                        seat.getSeatType(),
                        prices.getOrDefault(seat.getSeatType(), BigDecimal.ZERO)
                ))
                .toList();

        return new ShowDetailDto(
                show.getId(),
                show.getMovieId(),
                show.getScreenId(),
                show.getStartTime(),
                show.getEndTime(),
                prices,
                seats
        );
    }
}
