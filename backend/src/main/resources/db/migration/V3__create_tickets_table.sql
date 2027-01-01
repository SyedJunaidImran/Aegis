-- ==============================================================================
-- Flyway Migration V3: Create tickets table
-- ==============================================================================

CREATE TABLE tickets (
    id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id),
    owner_id BIGINT NOT NULL REFERENCES users(id),
    token_id BIGINT UNIQUE,
    transaction_hash VARCHAR(66),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    price_paid NUMERIC(78, 0) NOT NULL,
    reserved_until TIMESTAMP WITH TIME ZONE,
    purchased_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

