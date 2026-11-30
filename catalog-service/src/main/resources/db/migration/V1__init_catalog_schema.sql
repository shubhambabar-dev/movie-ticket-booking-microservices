CREATE TABLE movies (
    id BINARY(16) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    genre VARCHAR(100) NOT NULL,
    duration_minutes INT NOT NULL,
    language VARCHAR(64) NOT NULL,
    rating VARCHAR(16) NOT NULL
);

CREATE TABLE theaters (
    id BINARY(16) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    city VARCHAR(100) NOT NULL
);

CREATE TABLE screens (
    id BINARY(16) PRIMARY KEY,
    theater_id BINARY(16) NOT NULL,
    name VARCHAR(100) NOT NULL,
    CONSTRAINT fk_screens_theater FOREIGN KEY (theater_id) REFERENCES theaters(id) ON DELETE CASCADE
);

CREATE TABLE seat_layouts (
    id BINARY(16) PRIMARY KEY,
    screen_id BINARY(16) NOT NULL,
    seat_id VARCHAR(16) NOT NULL,
    row_label VARCHAR(8) NOT NULL,
    seat_number INT NOT NULL,
    seat_type VARCHAR(32) NOT NULL,
    UNIQUE KEY uq_screen_seat (screen_id, seat_id),
    CONSTRAINT fk_seat_layouts_screen FOREIGN KEY (screen_id) REFERENCES screens(id) ON DELETE CASCADE
);

CREATE TABLE shows (
    id BINARY(16) PRIMARY KEY,
    movie_id BINARY(16) NOT NULL,
    screen_id BINARY(16) NOT NULL,
    start_time TIMESTAMP(6) NOT NULL,
    end_time TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_shows_movie FOREIGN KEY (movie_id) REFERENCES movies(id) ON DELETE CASCADE,
    CONSTRAINT fk_shows_screen FOREIGN KEY (screen_id) REFERENCES screens(id) ON DELETE CASCADE
);

CREATE TABLE ticket_prices (
    id BINARY(16) PRIMARY KEY,
    show_id BINARY(16) NOT NULL,
    seat_type VARCHAR(32) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    UNIQUE KEY uq_show_seat_type (show_id, seat_type),
    CONSTRAINT fk_ticket_prices_show FOREIGN KEY (show_id) REFERENCES shows(id) ON DELETE CASCADE
);

CREATE INDEX idx_shows_movie_id ON shows(movie_id);
CREATE INDEX idx_seat_layouts_screen_id ON seat_layouts(screen_id);
