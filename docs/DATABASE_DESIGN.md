# Aegis — Database Design (Supabase PostgreSQL)

> **Document Focus**: Relational schema, JPA entity mapping, and Flyway migration strategy for the Aegis backend.  
> **Database Engine**: PostgreSQL 15+ hosted on **Supabase**.  
> **Target Audience**: 3rd-year CS student — clean, understandable explanations of every table, column, and relationship.

---

## Table of Contents

1. [Architectural Principles: PostgreSQL vs. Blockchain](#1-architectural-principles-postgresql-vs-blockchain)
2. [Supabase Integration Rules](#2-supabase-integration-rules)
3. [Entity-Relationship Diagram](#3-entity-relationship-diagram)
4. [Detailed Table Specifications](#4-detailed-table-specifications)
5. [Transaction Consistency & Timeout Schema Design](#5-transaction-consistency--timeout-schema-design)
6. [Flyway Migration Strategy](#6-flyway-migration-strategy)

---

## 1. Architectural Principles: PostgreSQL vs. Blockchain

One of the most important concepts to understand and defend in a university project review is **data placement**: why is some data stored in PostgreSQL and other data stored on the Ethereum Sepolia blockchain?

| Data Item | Storage Location | Technical & Business Justification |
|---|---|---|
| **User Passwords & Emails** | Supabase PostgreSQL | **Must never be on-chain**. Storing personal data on a public ledger violates privacy and security standards. Passwords are encrypted with BCrypt. |
| **Event Details (Venue, Description)** | Supabase PostgreSQL | High-volume, text-heavy data that requires fast full-text searching, sorting, and filtering in the UI. Storing long strings on-chain costs excessive gas. |
| **Ticket Ownership & Authenticity** | Sepolia Smart Contract | **Trustless requirement**. No party (not even the server admin) can fake ticket ownership or alter the record of who owns which NFT. |
| **Resale Price Ceilings** | Sepolia Smart Contract | **Anti-scalping enforcement**. Hardcoded in the smart contract bytecode so no web2 backend bug or manipulation can bypass the original face-value limit. |
| **Gate Entry Status (`isUsed`)** | Sepolia Smart Contract | **Duplicate-entry prevention**. An immutable one-way boolean flag prevents the same NFT from ever being scanned twice. |
| **FIFO Waitlist Queue** | Supabase PostgreSQL | Queue sorting, real-time priority notifications, and queue expiration timers are traditional relational database operations. |
| **Dynamic QR Validation Secrets** | Spring Boot / PostgreSQL | Cryptographic server secrets used for HMAC validation must remain private off-chain to prevent fraudulent screenshot generation. |

---

## 2. Supabase Integration Rules

Aegis uses **Supabase strictly as a managed PostgreSQL instance**:

```
┌────────────────────────────────┐
│   Spring Boot Application      │
│   (Spring Data JPA + Flyway)   │
└───────────────┬────────────────┘
                │
                │ Standard PostgreSQL JDBC Driver
                │ Port 5432 (SSL enabled)
                ▼
┌────────────────────────────────┐
│      Supabase PostgreSQL       │
│      (Managed Database)        │
└────────────────────────────────┘
```

### Strict Rules to Remember
- **Direct JDBC Connection**: Spring Boot connects to Supabase using standard JDBC:
  ```properties
  spring.datasource.url=jdbc:postgresql://db.<supabase-ref>.supabase.co:5432/postgres?sslmode=require
  spring.datasource.username=postgres
  spring.datasource.password=${DB_PASSWORD}
  spring.datasource.driver-class-name=org.postgresql.Driver
  ```
- **NO Supabase Auth**: All user authentication is handled via Spring Security with JWT. Do NOT use Supabase Auth tables or cookies.
- **NO Supabase Client Libraries**: We do NOT import `@supabase/supabase-js` or Supabase REST APIs. Spring Data JPA handles all persistence.
- **Flyway Versioned Migrations**: Flyway manages all DDL schema changes automatically on startup. We do NOT use the Supabase web dashboard to manually create production tables.

---

## 3. Entity-Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ EVENTS : organizes
    USERS ||--o{ TICKETS : owns
    USERS ||--o{ RESALE_LISTINGS : sells
    USERS ||--o{ WAITLIST_ENTRIES : queues_in
    EVENTS ||--o{ TICKETS : contains
    EVENTS ||--o{ WAITLIST_ENTRIES : has_queue
    TICKETS ||--o| RESALE_LISTINGS : listed_under

    USERS {
        bigserial id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar role
        varchar wallet_address UK
        timestamp wallet_linked_at
        timestamp created_at
        timestamp updated_at
    }

    EVENTS {
        bigserial id PK
        bigint organizer_id FK
        varchar title
        text description
        varchar venue
        timestamp event_date
        numeric ticket_price
        integer max_tickets
        integer tickets_sold
        varchar blockchain_event_id UK
        varchar status
        timestamp created_at
        timestamp updated_at
    }

    TICKETS {
        bigserial id PK
        bigint event_id FK
        bigint owner_id FK
        bigint token_id UK
        varchar transaction_hash
        varchar status
        numeric price_paid
        timestamp reserved_until
        timestamp purchased_at
        timestamp created_at
        timestamp updated_at
    }

    RESALE_LISTINGS {
        bigserial id PK
        bigint ticket_id FK, UK
        bigint seller_id FK
        bigint reserved_buyer_id FK
        numeric resale_price
        varchar status
        timestamp reserved_until
        timestamp listed_at
        timestamp sold_at
        bigint buyer_id FK
    }

    WAITLIST_ENTRIES {
        bigserial id PK
        bigint event_id FK
        bigint user_id FK
        integer position
        varchar status
        timestamp joined_at
        timestamp notified_at
        timestamp expires_at
    }
```

---

## 4. Detailed Table Specifications

### 4.1 `users` Table

Stores credentials, profile information, and verified Ethereum wallet addresses.

| Column | Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique internal user ID |
| `email` | `VARCHAR(255)` | `UNIQUE`, `NOT NULL` | User email for login |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | BCrypt-hashed password (12 rounds) |
| `full_name` | `VARCHAR(255)` | `NOT NULL` | Real name or display name |
| `role` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'ROLE_USER'` | `ROLE_USER`, `ROLE_ORGANIZER`, `ROLE_ADMIN` |
| `wallet_address` | `VARCHAR(42)` | `UNIQUE`, `NULLABLE` | Verified MetaMask wallet address (`0x...`) |
| `wallet_linked_at` | `TIMESTAMP` | `NULLABLE` | Timestamp when signature was verified |
| `created_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Account creation time |
| `updated_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Last profile update |

**Why `wallet_address` is unique and nullable**: Users can create an account and explore events before linking a wallet. However, once linked via cryptographic signature verification, a wallet can belong to only one account.

---

### 4.2 `events` Table

Stores event metadata, schedules, capacity, and original face-value ticket pricing.

| Column | Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique internal event ID |
| `organizer_id` | `BIGINT` | `FK -> users.id`, `NOT NULL` | Creator and manager of the event |
| `title` | `VARCHAR(255)` | `NOT NULL` | Event title |
| `description` | `TEXT` | `NULLABLE` | Rich description and event details |
| `venue` | `VARCHAR(255)` | `NOT NULL` | Physical location or arena name |
| `event_date` | `TIMESTAMP` | `NOT NULL` | Date and time the event starts |
| `ticket_price` | `NUMERIC(18, 6)`| `NOT NULL` | Original face-value price in ETH |
| `max_tickets` | `INTEGER` | `NOT NULL` | Maximum capacity / ticket supply |
| `tickets_sold` | `INTEGER` | `NOT NULL`, `DEFAULT 0` | Current count of confirmed + pending tickets |
| `blockchain_event_id` | `VARCHAR(66)` | `UNIQUE`, `NULLABLE` | Sepolia transaction hash or bytes32 event ID |
| `status` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'DRAFT'` | `DRAFT`, `ACTIVE`, `SOLD_OUT`, `COMPLETED`, `CANCELLED` |
| `created_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Creation timestamp |
| `updated_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Last update timestamp |

**Anti-Scalping Rule**: The `ticket_price` column defines the **absolute maximum price ceiling** for subsequent resales. Tickets can never be resold for more than this original face-value.

---

### 4.3 `tickets` Table

Represents tickets issued by the platform, linked directly to ERC-721 token IDs on Sepolia.

| Column | Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique internal ticket ID |
| `event_id` | `BIGINT` | `FK -> events.id`, `NOT NULL` | Event this ticket grants admission to |
| `owner_id` | `BIGINT` | `FK -> users.id`, `NOT NULL` | Current database-recognized ticket holder |
| `token_id` | `BIGINT` | `UNIQUE`, `NULLABLE` | ERC-721 NFT Token ID on Sepolia |
| `transaction_hash` | `VARCHAR(66)` | `NULLABLE` | Sepolia transaction hash that minted the NFT |
| `status` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'PENDING'` | `PENDING`, `MINTED`, `RESALE`, `USED`, `EXPIRED`, `CANCELLED` |
| `price_paid` | `NUMERIC(18, 6)`| `NOT NULL` | ETH amount paid for primary or resale purchase |
| `reserved_until` | `TIMESTAMP` | `NULLABLE` | Expiration deadline for pending purchases (10 min lock) |
| `purchased_at` | `TIMESTAMP` | `NULLABLE` | Confirmation timestamp |
| `created_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Record creation timestamp |
| `updated_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | Record update timestamp |

**Ticket Lifecycle States**:
```
[User clicks Buy] -> PENDING (10-min reservation lock)
   ├── [MetaMask tx confirmed] -> MINTED (token_id linked)
   │     ├── [Listed for resale] -> RESALE
   │     │     ├── [Resold] -> MINTED (new owner)
   │     │     └── [Cancelled] -> MINTED (original owner)
   │     └── [Scanned at venue] -> USED (final state)
   └── [MetaMask rejected / 10-min timeout] -> EXPIRED (slot returned to event)
```

---

### 4.4 `resale_listings` Table

Tracks active and historical ticket resale listings.

| Column | Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique listing ID |
| `ticket_id` | `BIGINT` | `FK -> tickets.id`, `UNIQUE`, `NOT NULL` | The ticket being offered for resale |
| `seller_id` | `BIGINT` | `FK -> users.id`, `NOT NULL` | The user offering the ticket |
| `reserved_buyer_id` | `BIGINT` | `FK -> users.id`, `NULLABLE` | Waitlist user granted temporary exclusivity |
| `resale_price` | `NUMERIC(18, 6)`| `NOT NULL` | Resale price in ETH (MUST be $\le$ `ticket_price`) |
| `status` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'ACTIVE'` | `ACTIVE`, `RESERVED`, `SOLD`, `CANCELLED` |
| `reserved_until` | `TIMESTAMP` | `NULLABLE` | Expiration of waitlist buyer's priority window |
| `listed_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | When the ticket was listed |
| `sold_at` | `TIMESTAMP` | `NULLABLE` | When the resale was finalized |
| `buyer_id` | `BIGINT` | `FK -> users.id`, `NULLABLE` | New owner after completed resale |

---

### 4.5 `waitlist_entries` Table

Maintains the strict First-In, First-Out (FIFO) queue for sold-out events.

| Column | Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique waitlist record ID |
| `event_id` | `BIGINT` | `FK -> events.id`, `NOT NULL` | Event the user is waiting for |
| `user_id` | `BIGINT` | `FK -> users.id`, `NOT NULL` | User in the queue |
| `position` | `INTEGER` | `NOT NULL` | Queue position (1 = next in line) |
| `status` | `VARCHAR(20)` | `NOT NULL`, `DEFAULT 'WAITING'` | `WAITING`, `OFFERED`, `PURCHASED`, `EXPIRED`, `CANCELLED` |
| `joined_at` | `TIMESTAMP` | `NOT NULL`, `DEFAULT NOW()` | When the user joined the waitlist |
| `notified_at` | `TIMESTAMP` | `NULLABLE` | When ticket was offered |
| `expires_at` | `TIMESTAMP` | `NULLABLE` | Deadline (e.g. 15 minutes) to complete purchase |

**Unique Constraint**: `(event_id, user_id)` prevents a user from occupying multiple slots in the same event waitlist.

---

## 5. Transaction Consistency & Timeout Schema Design

To guarantee that the Supabase PostgreSQL database never gets out of sync with Ethereum Sepolia:
1. **The `reserved_until` Column in `tickets`**: When a buyer initiates a checkout, a ticket row is inserted with `status = 'PENDING'` and `reserved_until = NOW() + INTERVAL '10 minutes'`.
2. **Reconciliation Job**: Spring Boot runs a background cron:
   ```sql
   -- Find all expired pending reservations
   SELECT * FROM tickets 
   WHERE status = 'PENDING' AND reserved_until < NOW();
   ```
   If a matching transaction on Sepolia is NOT found, the ticket row is marked `EXPIRED`, releasing the slot so another fan can purchase.

---

## 6. Flyway Migration Strategy

All database schemas are managed as sequential SQL migration scripts inside `backend/src/main/resources/db/migration/`:

```
backend/src/main/resources/db/migration/
├── V1__create_users_table.sql
├── V2__create_events_table.sql
├── V3__create_tickets_table.sql
├── V4__create_resale_listings_table.sql
├── V5__create_waitlist_entries_table.sql
└── V6__create_indexes_and_constraints.sql
```

### Essential Query Performance Indexes (V6)

```sql
-- V6__create_indexes_and_constraints.sql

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
```
