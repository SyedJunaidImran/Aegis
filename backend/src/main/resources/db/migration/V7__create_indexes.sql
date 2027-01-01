-- ==============================================================================
-- Flyway Migration V7: Create indexes
-- ==============================================================================

-- Fast event discovery
CREATE INDEX idx_events_status ON events(status);
CREATE INDEX idx_events_date ON events(event_date);
CREATE INDEX idx_events_organizer ON events(organizer_id);

-- Fast ticket ownership queries for My Tickets page
CREATE INDEX idx_tickets_owner ON tickets(owner_id);
CREATE INDEX idx_tickets_event ON tickets(event_id);
CREATE INDEX idx_tickets_token_id ON tickets(token_id);
CREATE INDEX idx_tickets_status_reserved ON tickets(status, reserved_until);

-- Fast resale searches
CREATE INDEX idx_resale_status ON resale_listings(status);
CREATE INDEX idx_resale_ticket ON resale_listings(ticket_id);

-- Fast FIFO waitlist lookups
CREATE INDEX idx_waitlist_fifo ON waitlist_entries(event_id, status, position);
CREATE UNIQUE INDEX idx_waitlist_unique_user ON waitlist_entries(event_id, user_id);

-- Replay protection nonce lookups
CREATE INDEX idx_used_nonces_expires ON used_nonces(expires_at);

