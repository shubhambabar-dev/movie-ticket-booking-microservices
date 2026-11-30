CREATE TABLE bookings (
    id BINARY(16) PRIMARY KEY,
    booking_ref VARCHAR(20) NOT NULL UNIQUE,
    user_id BINARY(16) NOT NULL,
    show_id BINARY(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_amount DECIMAL(10, 2) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    lock_expires_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uq_user_idempotency (user_id, idempotency_key)
);

CREATE TABLE booking_seats (
    id BINARY(16) PRIMARY KEY,
    booking_id BINARY(16) NOT NULL,
    show_id BINARY(16) NOT NULL,
    seat_id VARCHAR(16) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    confirmed_seat_guard VARCHAR(64) GENERATED ALWAYS AS (
        IF(status = 'CONFIRMED', CONCAT(BIN_TO_UUID(show_id), ':', seat_id), NULL)
    ) STORED,
    UNIQUE KEY uq_confirmed_show_seat (confirmed_seat_guard),
    CONSTRAINT fk_booking_seats_booking FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE
);

CREATE TABLE outbox_events (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    topic VARCHAR(128) NOT NULL,
    partition_key VARCHAR(128) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    payload LONGTEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at TIMESTAMP(6) NULL
);

CREATE TABLE processed_events (
    event_id BINARY(16) PRIMARY KEY,
    consumer VARCHAR(128) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE INDEX idx_bookings_user_id ON bookings(user_id);
CREATE INDEX idx_bookings_status_expires ON bookings(status, lock_expires_at);
CREATE INDEX idx_outbox_unpublished ON outbox_events(published_at, created_at);
