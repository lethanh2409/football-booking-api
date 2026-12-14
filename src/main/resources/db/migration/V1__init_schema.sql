-- btree_gist lets a GiST index mix "=" on bigint with "&&" (overlap) on ranges.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    phone         VARCHAR(20),
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE fields (
    id             BIGSERIAL PRIMARY KEY,
    owner_id       BIGINT        NOT NULL REFERENCES users (id),
    name           VARCHAR(150)  NOT NULL,
    address        VARCHAR(255)  NOT NULL,
    district       VARCHAR(100)  NOT NULL,
    field_type     VARCHAR(20)   NOT NULL,
    price_per_hour NUMERIC(12, 0) NOT NULL CHECK (price_per_hour > 0),
    open_hour      SMALLINT      NOT NULL CHECK (open_hour BETWEEN 0 AND 23),
    close_hour     SMALLINT      NOT NULL CHECK (close_hour BETWEEN 1 AND 24),
    description    TEXT,
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP     NOT NULL DEFAULT now(),
    CHECK (close_hour > open_hour)
);
CREATE INDEX idx_fields_district ON fields (district);

CREATE TABLE bookings (
    id          BIGSERIAL PRIMARY KEY,
    field_id    BIGINT         NOT NULL REFERENCES fields (id),
    user_id     BIGINT         NOT NULL REFERENCES users (id),
    start_time  TIMESTAMP      NOT NULL,
    end_time    TIMESTAMP      NOT NULL,
    total_price NUMERIC(12, 0) NOT NULL,
    status      VARCHAR(20)    NOT NULL,
    note        VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL DEFAULT now(),
    CHECK (end_time > start_time),
    -- The real guard against double booking: two active bookings of the same
    -- field can never overlap in time, even if two requests arrive at once.
    CONSTRAINT no_overlapping_bookings EXCLUDE USING gist (
        field_id WITH =,
        tsrange(start_time, end_time) WITH &&
    ) WHERE (status <> 'CANCELLED')
);
CREATE INDEX idx_bookings_user ON bookings (user_id);

CREATE TABLE reviews (
    id         BIGSERIAL PRIMARY KEY,
    field_id   BIGINT    NOT NULL REFERENCES fields (id),
    user_id    BIGINT    NOT NULL REFERENCES users (id),
    rating     SMALLINT  NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (field_id, user_id)
);
