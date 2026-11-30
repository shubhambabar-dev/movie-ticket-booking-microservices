package com.movieticket.catalog.controller;

import com.movieticket.catalog.dto.CatalogDtos.*;
import com.movieticket.catalog.service.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Catalog", description = "Browse movies, shows, and show details including seat layouts and pricing")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @Operation(summary = "List all movies",
               description = "Returns all movies in the catalog. Results are Redis-cached for 5 minutes.")
    @ApiResponse(responseCode = "200", description = "Movie list returned",
                 content = @Content(mediaType = "application/json",
                                    array = @ArraySchema(schema = @Schema(implementation = MovieDto.class))))
    @GetMapping("/movies")
    public List<MovieDto> getMovies() {
        return catalogService.getAllMovies();
    }

    @Operation(summary = "List shows",
               description = "Returns shows optionally filtered by movieId, ordered by start time. Redis-cached.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Show list returned",
                     content = @Content(mediaType = "application/json",
                                        array = @ArraySchema(schema = @Schema(implementation = ShowSummaryDto.class))))
    })
    @GetMapping("/shows")
    public List<ShowSummaryDto> getShows(
            @Parameter(description = "Filter shows by movie UUID (optional)")
            @RequestParam(required = false) UUID movieId) {
        return catalogService.getShows(movieId);
    }

    @Operation(summary = "Get show details",
               description = "Returns full show details: movie, screen, start/end times, seat layout, " +
                              "and ticket prices by seat type. Redis-cached.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Show detail returned",
                     content = @Content(mediaType = "application/json",
                                        schema = @Schema(implementation = ShowDetailDto.class))),
        @ApiResponse(responseCode = "404", description = "Show not found", content = @Content)
    })
    @GetMapping("/shows/{id}")
    public ShowDetailDto getShow(
            @Parameter(description = "Show UUID", required = true) @PathVariable UUID id) {
        return catalogService.getShowDetail(id);
    }
}
