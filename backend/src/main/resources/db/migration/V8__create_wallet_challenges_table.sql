-- ==============================================================================
-- Flyway Migration V8: Create wallet_challenges table
-- ==============================================================================

CREATE TABLE wallet_challenges (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    wallet_address VARCHAR(42) NOT NULL,
    nonce VARCHAR(64) NOT NULL UNIQUE,
    message TEXT NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    consumed_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- Fast lookup indexes
CREATE INDEX idx_wallet_challenges_user ON wallet_challenges(user_id);
CREATE INDEX idx_wallet_challenges_nonce ON wallet_challenges(nonce);
CREATE INDEX idx_wallet_challenges_wallet ON wallet_challenges(wallet_address);
CREATE INDEX idx_wallet_challenges_active ON wallet_challenges(id, consumed, expires_at);

