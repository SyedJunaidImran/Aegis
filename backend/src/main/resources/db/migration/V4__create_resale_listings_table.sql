-- ==============================================================================
-- Flyway Migration V4: Create resale_listings table
-- ==============================================================================

CREATE TABLE resale_listings (
    id BIGSERIAL PRIMARY KEY,
    ticket_id BIGINT NOT NULL UNIQUE REFERENCES tickets(id),
    seller_id BIGINT NOT NULL REFERENCES users(id),
    reserved_buyer_id BIGINT REFERENCES users(id),
    resale_price NUMERIC(78, 0) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    reserved_until TIMESTAMP WITH TIME ZONE,
    listed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    sold_at TIMESTAMP WITH TIME ZONE,
    buyer_id BIGINT REFERENCES users(id)
);

