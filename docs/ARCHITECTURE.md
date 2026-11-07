# Aegis — System Architecture

> **Project Title**: Aegis: A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform  
> **Author**: Solo-developed university portfolio project (3rd Year Computer Science & Engineering)  
> **Focus**: Production-ready, beginner-friendly architecture combining Spring Boot, Supabase PostgreSQL, and Ethereum Sepolia smart contracts.

---

## Table of Contents

1. [Architecture Overview & Deployment Topology](#1-architecture-overview--deployment-topology)
2. [Technology Stack & Strict Architectural Rules](#2-technology-stack--strict-architectural-rules)
3. [The 10 Mandatory Blockchain Features](#3-the-10-mandatory-blockchain-features)
4. [Backend Modular Monolith Design](#4-backend-modular-monolith-design)
5. [Frontend Page & Component Architecture](#5-frontend-page--component-architecture)
6. [Blockchain Interaction Workflows](#6-blockchain-interaction-workflows)
7. [Blockchain & Database Consistency & Failure Handling](#7-blockchain--database-consistency--failure-handling)
8. [QR-Based Verification & Off-Chain Secret Security](#8-qr-based-verification--off-chain-secret-security)
9. [REST API Endpoint Plan](#9-rest-api-endpoint-plan)
10. [Security & Authentication Model](#10-security--authentication-model)
11. [Environment & Deployment Configuration](#11-environment--deployment-configuration)

---

## 1. Architecture Overview & Deployment Topology

Aegis follows a modular **three-tier architecture** with distinct cloud hosting environments:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            FRONTEND (Vercel)                                │
│                   React 18 + JavaScript + Vite + Tailwind CSS               │
│                                                                             │
│  • Single Page Application (SPA) hosted globally on Vercel Edge Network     │
│  • Connects to MetaMask browser extension via ethers.js v6                  │
│  • Communicates with Spring Boot Backend using JSON REST APIs + JWT         │
│  • Directly sends user-signed transactions to Ethereum Sepolia via RPC      │
└──────────────────────┬───────────────────────────────┬──────────────────────┘
                       │                               │
         REST API (HTTP / JSON + Bearer JWT)           │ Web3 JSON-RPC
                       │                               │ (MetaMask transactions)
┌──────────────────────▼───────────────────────┐       │
│                     BACKEND (Render)         │       │
│          Java 21 + Spring Boot 3.x Monolith  │       │
│                                              │       │
│  • Deployed as a Dockerized service on Render│       │
│  • Manages users, events, waitlists, metadata│       │
│  • Signs dynamic HMAC payloads for QR tickets│       │
│  • Verifies Sepolia on-chain receipts/events │       │
└──────────────────────┬───────────────────────┘       │
                       │ Standard PostgreSQL JDBC      │
                       │ (SSL connection, port 5432)   │
┌──────────────────────▼───────────────────────┐       │
│                DATABASE (Supabase)           │       │
│                 PostgreSQL 15+               │       │
│                                              │       │
│  • Hosted managed PostgreSQL instance        │       │
│  • Database tables managed via Flyway        │       │
│  • ZERO Supabase Auth / JS SDK used          │       │
└──────────────────────────────────────────────┘       │
                                                       │
                               ┌───────────────────────▼──────────────────────┐
                               │             BLOCKCHAIN (Sepolia)             │
                               │           AegisTicket.sol (ERC-721)          │
                               │                                              │
                               │  • Deployed on Ethereum Sepolia Testnet      │
                               │  • Enforces original face-value resale caps  │
                               │  • Controls transfers & prevents scalping    │
                               │  • Immutable entry verification (isUsed)     │
                               └──────────────────────────────────────────────┘
```

### Why This Design?

- **Clean Division of Responsibility**:
  - The **blockchain** is the trustless authority for ticket uniqueness, ownership, transfer legitimacy, resale price limits, and entry status.
  - The **database (Supabase PostgreSQL)** stores high-volume, query-heavy relational application data (user accounts, bcrypt password hashes, event descriptions, venues, waitlist order).
  - The **backend (Spring Boot)** coordinates business rules, protects secrets, and bridges web2 users to web3 actions.
  - The **frontend (React)** provides a fluid interface while keeping private keys inside MetaMask where they belong.
- **Manageable for a Solo Student**: All backend functionality is unified in one clean Spring Boot application (modular monolith), avoiding the devops nightmare of microservices while remaining easy to explain in a technical defense.

---

## 2. Technology Stack & Strict Architectural Rules

### Approved Stack

| Tier | Technology | Hosting | Purpose |
|---|---|---|---|
| **Client** | React 18, JavaScript (ES6+), Vite, Tailwind CSS | **Vercel** | Fast, responsive UI with zero compile lag |
| **Server** | Java 21, Spring Boot 3.x, Spring Security, JPA, Flyway | **Render** | Enterprise-grade, type-safe backend logic |
| **Database** | PostgreSQL 15+ | **Supabase** | Managed cloud relational database |
| **Smart Contract**| Solidity ^0.8.20, Hardhat, OpenZeppelin | **Sepolia** | Immutable anti-scalping token standard |
| **Web3 Client**| ethers.js v6, MetaMask Extension | Browser | Secure user wallet interaction |

### Strict Boundaries & Constraints

1. **Pure JavaScript on Frontend**: Do NOT use TypeScript. Keep component code straightforward, clean, and easily understandable.
2. **Spring Boot is the ONLY Application Backend**: Do NOT use Node.js, Express, or Next.js API routes. Node.js on the developer machine is used strictly for build tooling (Vite and Hardhat).
3. **Supabase is ONLY a PostgreSQL Database**:
   - We connect Spring Boot to Supabase via standard JDBC: `spring.datasource.url=jdbc:postgresql://db.<project-ref>.supabase.co:5432/postgres`.
   - **Do NOT** use Supabase Auth, Supabase Edge Functions, or the `@supabase/supabase-js` SDK.
   - Authentication is handled exclusively by **Spring Security with JWT**.
4. **No Unnecessary Technologies**:
   - No DAO governance tokens.
   - No staking pools or DeFi yield mechanics.
   - No AI/LLM integrations.
   - No multi-chain or cross-chain bridges.
   - No distributed microservices.

---

## 3. The 10 Mandatory Blockchain Features

Aegis is architected around 10 primary blockchain capabilities:

```mermaid
flowchart LR
    A[1. ERC-721 NFT Issuance] --> B[2. On-Chain Event Registration]
    B --> C[3. Organizer Wallet Authorization]
    C --> D[4. Smart-Contract-Controlled Transfers]
    D --> E[5. Face-Value Resale Cap]
    E --> F[6. Official Resale Mechanism]
    F --> G[7. FIFO Waitlist Allocation]
    G --> H[8. On-Chain Lifecycle History]
    H --> I[9. Authenticity Verification]
    I --> J[10. Entry & Duplicate Prevention]
```

1. **ERC-721 NFT-Based Ticket Issuance**: Each ticket is a unique, indivisible on-chain token with an immutable token ID linked to an event ID.
2. **On-Chain Event Registration**: Organizers register events with fixed ticket quotas and immutable original face-value ticket prices directly in contract state.
3. **Organizer Wallet Authorization**: Contract owner uses access control (`onlyOwner`) to whitelist organizer addresses, ensuring only vetted entities can register events or mark tickets as used.
4. **Smart-Contract-Controlled Ticket Transfers**: Standard OpenZeppelin `transferFrom` and `safeTransferFrom` are intercepted and blocked unless routed through approved internal resale mechanisms. Unrestricted transfers that allow off-platform scalping are prohibited.
5. **Smart-Contract-Enforced Original Face-Value Resale Price Limit**:
   $$\text{resalePrice} \le \text{originalTicketPrice}$$
   The contract strictly checks that no ticket can ever be listed or purchased for a price higher than its original face value. Profit-driven scalping is mathematically impossible.
6. **Official Ticket Resale Mechanism**: Sellers list tickets back into the platform's smart contract. Buyer payment is transferred directly to the seller via atomic escrow, and NFT ownership updates in the same transaction.
7. **FIFO Waitlist Allocation**: When tickets sell out, buyers queue in a First-In, First-Out waitlist. When a resale occurs, waitlist members receive primary allocation and an exclusive purchase window.
8. **On-Chain Ticket Lifecycle History**: Full immutable audit trail on the EVM: `Minted` $\to$ `ListedForResale` $\to$ `Resold` $\to$ `Used`.
9. **Blockchain-Based Ticket Authenticity Verification**: Anyone can verify ticket validity, event connection, and genuine ownership by querying `verifyTicket(tokenId)` on Sepolia with zero gas cost.
10. **On-Chain Ticket Entry Status & Duplicate-Entry Prevention**: Organizer scans ticket at venue entry; contract executes `markAsUsed(tokenId)`. The `isUsed` state flag becomes `true` permanently, preventing screenshots or copies from being used twice.

---

## 4. Backend Modular Monolith Design

The Spring Boot application (`backend/src/main/java/com/aegis/`) is divided into cohesive, decoupled packages:

```
com.aegis
├── auth/                      # Authentication & Security
│   ├── controller/AuthController.java
│   ├── service/AuthService.java, JwtService.java, WalletAuthService.java
│   ├── dto/AuthResponse.java, LoginRequest.java, RegisterRequest.java, WalletVerifyRequest.java
│   └── security/JwtFilter.java, SecurityConfig.java, UserDetailsServiceImpl.java
│
├── user/                      # User Profile & Wallet Linking
│   ├── controller/UserController.java
│   ├── service/UserService.java
│   ├── dto/UserDTO.java, UpdateProfileRequest.java
│   ├── entity/User.java
│   └── repository/UserRepository.java
│
├── event/                     # Event Management
│   ├── controller/EventController.java
│   ├── service/EventService.java
│   ├── dto/EventDTO.java, CreateEventRequest.java, EventSearchCriteria.java
│   ├── entity/Event.java
│   └── repository/EventRepository.java
│
├── ticket/                    # Ticket Purchase & Ownership
│   ├── controller/TicketController.java
│   ├── service/TicketService.java, TicketReconciliationService.java
│   ├── dto/TicketDTO.java, PurchaseInitiateRequest.java, PurchaseConfirmRequest.java
│   ├── entity/Ticket.java
│   └── repository/TicketRepository.java
│
├── resale/                    # Resale Marketplace & FIFO Waitlist
│   ├── controller/ResaleController.java, WaitlistController.java
│   ├── service/ResaleService.java, WaitlistService.java
│   ├── dto/ResaleListingDTO.java, WaitlistEntryDTO.java, ResaleCreateRequest.java
│   ├── entity/ResaleListing.java, WaitlistEntry.java
│   └── repository/ResaleListingRepository.java, WaitlistEntryRepository.java
│
├── verification/              # Dynamic QR Codes & Entry Gate
│   ├── controller/VerificationController.java
│   ├── service/VerificationService.java, QrCryptoService.java
│   ├── dto/QrValidationRequest.java, QrValidationResponse.java, DynamicQrPayload.java
│   └── util/ZxingQrGenerator.java
│
├── blockchain/                # Sepolia Web3 Integration
│   ├── config/Web3jConfig.java
│   ├── service/ContractService.java, EventListenerService.java
│   └── dto/TxReceiptDTO.java, OnChainTicketStatus.java
│
└── common/                    # Shared Infrastructure
    ├── exception/GlobalExceptionHandler.java, ResourceNotFoundException.java, BusinessException.java
    ├── config/WebMvcConfig.java (CORS), OpenApiConfig.java
    └── util/Constants.java, DateTimeUtils.java
```

### Architectural Principles of the Backend

1. **Controller $\to$ Service $\to$ Repository**: Controllers only handle HTTP parsing and response formatting. All business logic lives strictly in Services.
2. **Module Independence**: Modules communicate across Service boundaries rather than exposing raw Repositories.
3. **Database Transactions (`@Transactional`)**: All local database mutations use declarative Spring transactions with rollback on failure.

---

## 5. Frontend Page & Component Architecture

The frontend is a single-page application built with React and Vite. It contains 11 dedicated pages matching all user journeys:

```
frontend/src/
├── pages/
│   ├── HomePage.jsx             # Hero section, upcoming events, how it works
│   ├── LoginPage.jsx            # Email/password authentication
│   ├── RegisterPage.jsx         # User registration with role selection
│   ├── EventsPage.jsx           # Browse, filter, and search events
│   ├── EventDetailPage.jsx      # Event specifics, venue, pricing, primary ticket checkout
│   ├── MyTicketsPage.jsx        # User wallet: tickets owned, view dynamic QR, resale button
│   ├── ResaleMarketPage.jsx     # Anti-scalping resale market (prices <= face value)
│   ├── WaitlistPage.jsx         # Track position in FIFO waitlist for sold-out events
│   ├── OrganizerDashboard.jsx   # Create events, register on-chain, sales analytics
│   ├── ScannerPage.jsx          # Mobile-friendly camera scanner for door staff
│   └── ProfilePage.jsx          # Profile details, link/verify MetaMask wallet
│
├── components/
│   ├── layout/                  # Navbar, Footer, AppLayout, Sidebar
│   ├── events/                  # EventCard, EventGrid, EventFilter, CreateEventModal
│   ├── tickets/                 # TicketCard, DynamicQrModal, TicketHistoryTimeline
│   ├── resale/                  # ResaleCard, ListResaleModal, WaitlistQueueBanner
│   ├── wallet/                  # ConnectWalletButton, NetworkBadge (Sepolia), AddressDisplay
│   └── common/                  # Button, Input, Modal, Loader, Badge, Toast
│
├── services/
│   ├── api.js                   # Central Axios client with JWT interceptor
│   ├── authService.js           # Login, register, token refresh
│   ├── eventService.js          # Fetch and create events
│   ├── ticketService.js         # Purchase lifecycle and ticket queries
│   ├── resaleService.js         # Resale and waitlist endpoints
│   ├── contractService.js       # ethers.js wrappers for AegisTicket.sol
│   └── walletService.js         # MetaMask connection & signature helpers
│
├── context/
│   ├── AuthContext.jsx          # User identity, JWT storage, role state
│   └── WalletContext.jsx        # Connected address, Sepolia network validation, signer
│
└── hooks/
    ├── useAuth.js               # Quick hook for auth state
    └── useWallet.js             # Quick hook for wallet connection & network check
```

---

## 6. Blockchain Interaction Workflows

### 6.1 Event Registration by Organizer

```mermaid
sequenceDiagram
    autonumber
    actor Organizer
    participant Frontend as React Frontend
    participant Backend as Spring Boot
    participant Sepolia as AegisTicket.sol (Sepolia)
    participant DB as Supabase PostgreSQL

    Organizer->>Frontend: Fill Event Form (Title, Price, Capacity)
    Frontend->>Backend: POST /api/events (JWT)
    Backend->>DB: INSERT into events (status: DRAFT)
    Backend-->>Frontend: Return event ID
    Frontend->>Sepolia: registerEvent(eventId, maxTickets, ticketPrice) via MetaMask
    Sepolia-->>Frontend: Transaction Receipt (EventRegistered Event)
    Frontend->>Backend: PUT /api/events/{id}/activate (txHash)
    Backend->>Sepolia: Verify tx receipt & parameters
    Backend->>DB: UPDATE events SET status = 'ACTIVE', blockchain_event_id = txHash
    Backend-->>Frontend: Event live on marketplace!
```

### 6.2 Primary Ticket Purchase Flow

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant Frontend as React Frontend
    participant Backend as Spring Boot
    participant Sepolia as AegisTicket.sol (Sepolia)
    participant DB as Supabase PostgreSQL

    Buyer->>Frontend: Click "Buy Ticket"
    Frontend->>Backend: POST /api/tickets/purchase-intent (eventId)
    Backend->>DB: Check quota; INSERT ticket (status: PENDING, lockExpires: +10min)
    Backend-->>Frontend: Return reservation approval
    Frontend->>Sepolia: mintTicket(eventId) {value: ticketPrice} via MetaMask
    Sepolia-->>Frontend: Transaction mined! (Emits TicketMinted(tokenId, buyer))
    Frontend->>Backend: POST /api/tickets/confirm (txHash, ticketId)
    Backend->>Sepolia: Verify txHash, confirm eventId & buyer wallet match
    Backend->>DB: UPDATE tickets SET status = 'MINTED', token_id = tokenId, tx_hash = txHash
    Backend-->>Frontend: Ticket confirmed & visible in My Tickets!
```

---

## 7. Blockchain & Database Consistency & Failure Handling

Because blockchain operations are distributed, asynchronous, and subject to user cancellation, network delays, or transaction reverts, maintaining consistency with Supabase PostgreSQL is critical.

### The Challenge
1. **User Drops Out**: User clicks "Buy", backend reserves a ticket, but the user closes MetaMask or rejects the prompt.
2. **Transaction Reverts**: The Sepolia transaction fails due to gas starvation or network congestion.
3. **Network Latency / Desync**: The blockchain mined the token, but the user's browser disconnected before notifying the backend.

### Dual-State Reconciliation Architecture

```
   [User Initiates Purchase]
              │
              ▼
    ┌───────────────────┐
    │  State: PENDING   │ ──(Locks ticket slot for 10 minutes)
    └─────────┬─────────┘
              │
      ┌───────┴───────────────────────┐
      │ MetaMask Transaction Submitted │
      ▼                               ▼
[Transaction Confirms]       [User Rejects / Gas Reverts]
      │                               │
      ▼                               ▼
┌───────────────────┐        ┌───────────────────┐
│   State: MINTED   │        │   State: FAILED   │
│ (token_id linked) │        │ (Slot unlocked)   │
└───────────────────┘        └───────────────────┘
```

### Mitigation Strategies Implemented

1. **Reservation Timeout Pattern**:
   - When a purchase starts, the ticket row in PostgreSQL is created with `status = 'PENDING'` and `reserved_until = NOW() + INTERVAL '10 minutes'`.
   - The event's `tickets_sold` counter reflects reserved seats to prevent overselling.
2. **Automated Scheduled Reconciliation**:
   - A Spring Boot `@Scheduled(fixedRate = 60000)` cron job (`TicketReconciliationService`) queries tickets stuck in `PENDING` past their `reserved_until` timestamp.
   - For each expired ticket:
     - If a transaction hash was recorded, Web3j checks its Sepolia receipt status.
     - If the transaction succeeded on-chain, the record is auto-updated to `MINTED`.
     - If the transaction failed, reverted, or was never submitted, the ticket is marked `EXPIRED` and the reserved quota is released back to the event.
3. **Idempotent Confirmation Endpoints**:
   - `/api/tickets/confirm` can be called safely multiple times without creating duplicate records.
   - Token ID uniqueness is enforced by both PostgreSQL (`UNIQUE(token_id)`) and the ERC-721 contract.

---

## 8. QR-Based Verification & Off-Chain Secret Security

### The Scalping / Fraud Threat
If ticket QR codes merely contain static strings (such as `tokenId: 42`), bad actors can take screenshots, text them to friends, or resell duplicates outside the venue.

### Aegis Dynamic HMAC-SHA256 Architecture

To eliminate this vulnerability, ticket verification secrets are kept **strictly off-chain in the Spring Boot backend**:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        TICKET OWNER'S DEVICE                           │
│                                                                        │
│   Frontend calls: GET /api/tickets/{id}/dynamic-qr                     │
│   Receives dynamic token refreshed every 30 seconds:                   │
│   { tokenId: 42, timestamp: 1731000000, nonce: "a8f1", signature: "..."}│
│   Renders dynamic QR code in MyTickets view                            │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
                       Scanned by Camera at Door
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                       ORGANIZER SCANNER APP                            │
│                                                                        │
│   Organizer device scans QR code and sends payload to:                 │
│   POST /api/verify/scan                                                │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                     SPRING BOOT BACKEND (Render)                       │
│                                                                        │
│   1. Recomputes HMAC-SHA256 signature using internal server secret.    │
│   2. Validates timestamp freshness (rejects if older than 90s).        │
│   3. Checks single-use nonce in database / Redis cache.                │
│   4. Queries Sepolia contract: verifyTicket(42)                        │
│      - Confirms ticket belongs to this event                           │
│      - Confirms ticket is NOT already used (isUsed == false)           │
│   5. Calls smart contract: markAsUsed(42) using organizer key         │
│   6. Updates Supabase PostgreSQL status: tickets.status = 'USED'       │
└────────────────────────────────────────────────────────────────────────┘
```

### Key Security Guarantees
- **No Secrets on Blockchain**: The cryptographic signing key never touches Sepolia.
- **Screenshot Protection**: Because the dynamic QR code expires after a rolling time window (60–90 seconds), forwarded screenshots cannot be used by unauthorized holders.
- **On-Chain Immutability**: The smart contract's `isUsed` mapping guarantees that even if a network outage occurs, a ticket cannot physically pass gate entry twice.

---

## 9. REST API Endpoint Plan

All endpoints prefixed with `/api/v1` and return standardized responses:
```json
{
  "success": true,
  "message": "Operation completed",
  "data": { ... }
}
```

### 9.1 Authentication (`/api/v1/auth`)
- `POST /register`: Create new user account (email, hashed password, full name, role).
- `POST /login`: Authenticate and receive signed Bearer JWT token.
- `POST /wallet/nonce`: Retrieve random challenge string for EIP-191 signature.
- `POST /wallet/verify`: Submit wallet address + signature; links wallet to user account.

### 9.2 Events (`/api/v1/events`)
- `GET /`: Search and filter events (pagination, category, date).
- `GET /{id}`: Retrieve detailed event information.
- `POST /`: Organizer creates new event draft.
- `PUT /{id}/activate`: Record on-chain registration transaction hash and activate event.
- `GET /organizer`: List all events managed by the authenticated organizer.

### 9.3 Tickets (`/api/v1/tickets`)
- `POST /purchase-intent`: Reserve ticket slot for 10 minutes before MetaMask transaction.
- `POST /confirm`: Submit transaction hash to finalize minting in database.
- `GET /my-tickets`: Retrieve all tickets owned by the authenticated user.
- `GET /{id}/dynamic-qr`: Generate a cryptographically signed, rolling dynamic QR payload.

### 9.4 Resale & Waitlist (`/api/v1/resale`, `/api/v1/waitlist`)
- `POST /resale/list`: List an owned ticket for resale (backend verifies price $\le$ original price).
- `GET /resale/listings`: Browse active resale listings for an event.
- `POST /resale/confirm`: Submit transaction hash for completed resale purchase.
- `POST /waitlist/join`: Join the FIFO waitlist for a sold-out event.
- `GET /waitlist/my-status`: View user's current queue position and notification status.

### 9.5 Verification (`/api/v1/verify`)
- `POST /scan`: Organizer scans attendee's dynamic QR code; verifies HMAC and entry status.
- `POST /mark-used`: Execute on-chain entry confirmation on Sepolia and mark ticket `USED`.

---

## 10. Security & Authentication Model

1. **Password Storage**: All passwords hashed using `BCryptPasswordEncoder` with strength factor 12.
2. **Stateless JWT**: Standard Bearer token with 24-hour expiration containing user ID, email, and role.
3. **Wallet Verification (EIP-191)**:
   - When linking a MetaMask wallet, the backend generates a cryptographically secure random nonce.
   - The user signs `"Sign this message to authenticate with Aegis: <nonce>"` in MetaMask.
   - Backend recovers the public address using Web3j's `Sign.signedPrefixedMessageToKey()` and verifies matching ownership without ever asking for a private key.
4. **Role-Based Access Control (RBAC)**:
   - `ROLE_USER`: Can browse events, purchase tickets, list on resale, view QR codes, join waitlists.
   - `ROLE_ORGANIZER`: All user permissions plus event creation, dashboard analytics, and door scanning.
   - `ROLE_ADMIN`: Platform oversight and emergency contract pause/organizer authorization.
5. **CORS Policy**: Configured in Spring Boot to accept requests exclusively from the approved Vercel production frontend domain and local development origins.

---

## 11. Environment & Deployment Configuration

### 11.1 Backend Configuration (`backend/.env` / Render Environment)

```env
# Server
SERVER_PORT=8080
SPRING_PROFILES_ACTIVE=prod

# Supabase PostgreSQL (Standard JDBC over SSL)
DB_URL=jdbc:postgresql://db.<your-supabase-project-ref>.supabase.co:5432/postgres?sslmode=require
DB_USERNAME=postgres
DB_PASSWORD=<your-supabase-db-password>

# Security
JWT_SECRET=<min-64-character-random-hex-string>
JWT_EXPIRATION_MS=86400000
QR_SECRET_KEY=<min-32-character-random-secret-for-hmac>

# Sepolia Blockchain
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
CONTRACT_ADDRESS=0x<deployed-aegis-ticket-contract-address>
ORGANIZER_GATE_PRIVATE_KEY=<wallet-private-key-for-backend-gas-sponsoring-or-empty>

# CORS
CORS_ALLOWED_ORIGINS=https://aegis-ticketing.vercel.app,http://localhost:5173
```

### 11.2 Frontend Configuration (`frontend/.env` / Vercel Environment)

```env
VITE_API_URL=https://aegis-backend.onrender.com/api/v1
VITE_CONTRACT_ADDRESS=0x<deployed-aegis-ticket-contract-address>
VITE_SEPOLIA_CHAIN_ID=11155111
VITE_SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
```

### 11.3 Blockchain Configuration (`blockchain/.env`)

```env
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
DEPLOYER_PRIVATE_KEY=<your-testnet-wallet-private-key-with-sepolia-eth>
ETHERSCAN_API_KEY=<optional-for-contract-verification>
```
