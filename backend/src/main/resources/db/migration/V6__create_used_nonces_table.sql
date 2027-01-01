-- ==============================================================================
-- Flyway Migration V6: Create used_nonces table
-- ==============================================================================

CREATE TABLE used_nonces (
    nonce VARCHAR(64) PRIMARY KEY,
    ticket_id BIGINT NOT NULL REFERENCES tickets(id),
    consumed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

