# Aegis — System Architecture

> **Project Title**: Aegis: A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform  
> **Author**: Solo-developed university portfolio project (3rd Year Computer Science & Engineering)  
> **Core Principle**: Clear separation of responsibilities, robust consistency handling, mathematically enforced anti-scalping, and simple, explainable design.

---

## Table of Contents

1. [Architecture Overview & Deployment Topology](#1-architecture-overview--deployment-topology)
2. [Technology Stack & Division of Responsibilities](#2-technology-stack--division-of-responsibilities)
3. [The 10 Mandatory Blockchain Features](#3-the-10-mandatory-blockchain-features)
4. [Database and Blockchain Consistency Architecture](#4-database-and-blockchain-consistency-architecture)
5. [QR-Based Verification & Threat Model](#5-qr-based-verification--threat-model)
6. [ERC-721 Transfer Controls & Anti-Bypass Architecture](#6-erc-721-transfer-controls--anti-bypass-architecture)
7. [FIFO Waitlist Queue Architecture](#7-fifo-waitlist-queue-architecture)
8. [Backend Modular Monolith Design](#8-backend-modular-monolith-design)
9. [Frontend Page & Component Architecture](#9-frontend-page--component-architecture)
10. [REST API Endpoint Plan](#10-rest-api-endpoint-plan)
11. [Security & Authentication Model](#11-security--authentication-model)
12. [Environment Configuration & Deployment](#12-environment-configuration--deployment)

---

## 1. Architecture Overview & Deployment Topology

Aegis follows a modular **three-tier architecture** with distinct cloud hosting environments:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            FRONTEND (Vercel)                                │
│                   React 18 + JavaScript + Vite + Tailwind CSS               │
│                                                                             │
│  • Single Page Application (SPA) hosted on Vercel                           │
│  • ethers.js v6 handles MetaMask wallet connections & user transactions     │
│  • Communicates with Spring Boot Backend using JSON REST APIs + JWT         │
│  • Submits user-authorized transactions directly to Sepolia via MetaMask    │
└──────────────────────┬───────────────────────────────┬──────────────────────┘
                       │                               │
         REST API (HTTP / JSON + Bearer JWT)           │ Web3 JSON-RPC
                       │                               │ (MetaMask transactions)
┌──────────────────────▼───────────────────────┐       │
│                     BACKEND (Render)         │       │
│          Java 21 + Spring Boot 3.x Monolith  │       │
│                                              │       │
│  • Deployed as a Dockerized web service on Render                            │
│  • Web3j handles blockchain reads, receipt checks & state reconciliation    │
│  • Generates short-lived HMAC-SHA256 QR secrets (kept off-chain)            │
│  • Manages users, event metadata, and relational FIFO waitlist queue        │
└──────────────────────┬───────────────────────┘       │
                       │ Standard PostgreSQL JDBC      │
                       │ (SSL connection, port 5432)   │
┌──────────────────────▼───────────────────────┐       │
│                DATABASE (Supabase)           │       │
│                 PostgreSQL 15+               │       │
│                                              │       │
│  • Managed PostgreSQL instance on Supabase   │       │
│  • ZERO Supabase Auth / JS SDK used          │       │
│  • Flyway manages all migrations             │       │
└──────────────────────────────────────────────┘       │
                                                       │
                               ┌───────────────────────▼──────────────────────┐
                               │             BLOCKCHAIN (Sepolia)             │
                               │           AegisTicket.sol (ERC-721)          │
                               │                                              │
                               │  • Single source of truth for:               │
                               │    - Ticket ownership & authenticity         │
                               │    - Face-value resale price enforcement     │
                               │    - Controlled transfer authorization       │
                               │    - Gate entry status (isUsed)              │
                               └──────────────────────────────────────────────┘
```

---

## 2. Technology Stack & Division of Responsibilities

### 2.1 The Three Core Pillars of Integration

Aegis explicitly defines the technical boundaries between the frontend Web3 client, backend node client, and the on-chain smart contract:

| Component | Technology | Exact Responsibilities | Boundaries |
|---|---|---|---|
| **Frontend Web3 Client** | **ethers.js v6** + MetaMask | • Request wallet connection & track active account.<br>• Prompt user to sign EIP-191 authentication challenge.<br>• Prompt user to sign and broadcast transactions (`mintTicket`, `listForResale`, `buyResaleTicket`). | Does **not** hold backend secrets; never writes directly to PostgreSQL; never manages private keys. |
| **Backend Node Client** | **Web3j** (Java 21) | • Read on-chain state directly from Ethereum Sepolia.<br>• Query transaction receipts by `txHash` to verify execution status (`0x1` vs `0x0`).<br>• Listen for smart contract event logs (`TicketMinted`, `TicketResold`, `TicketUsed`).<br>• Run scheduled reconciliation to synchronize database records. | Does **not** act as a centralized custodian for user funds; does not sign transactions on behalf of buyers. |
| **On-Chain Trust Authority** | **Solidity Smart Contract** (`AegisTicket.sol`) | • The single, unalterable authority for ticket existence, NFT token ID ownership, and transfer permissions.<br>• Enforces that no resale listing can exceed original face value.<br>• Permanently records gate entry status (`isUsed = true`). | Does **not** store personal information (passwords, emails, QR secrets). |

### 2.2 Strict Architectural Boundaries
- **No TypeScript**: Frontend is pure JavaScript (ES6+) for accessibility and rapid university defense preparation.
- **No Node.js Backend**: Node.js/npm is strictly local developer tooling for Vite and Hardhat. Spring Boot is the single backend.
- **Supabase is ONLY a PostgreSQL Database**: Connected via standard JDBC (`org.postgresql.Driver`). No Supabase Auth, no Supabase Edge Functions, no Supabase Client SDK.
- **No Overengineering**: No DAO governance, staking pools, AI, multi-chain bridges, or microservices.

---

## 3. The 10 Mandatory Blockchain Features

1. **ERC-721 NFT-Based Issuance**: Distinct token IDs minted per ticket with verifiable on-chain metadata.
2. **On-Chain Event Registration**: Authorized organizers register events with capacity and immutable original ticket prices.
3. **Organizer Wallet Authorization**: Smart contract access control (`onlyOwner`) whitelists organizer addresses.
4. **Smart-Contract-Controlled Transfers**: Standard unrestricted `transferFrom` is blocked to stop secondary black-market trading.
5. **Smart-Contract-Enforced Original Face-Value Resale Cap**: Contract mathematically rejects any resale listing where `resalePrice > originalTicketPrice`.
6. **Official Ticket Resale Mechanism**: Built-in smart contract functions govern the fair resale lifecycle.
7. **FIFO Waitlist Allocation**: Integrated queue mechanism ensures returned tickets are exclusively offered to the next eligible waitlist buyer.
8. **On-Chain Ticket Lifecycle History**: Full immutable EVM state history (`Minted` $\to$ `ListedForResale` $\to$ `Resold` $\to$ `Used`).
9. **Blockchain-Based Ticket Authenticity Verification**: Instant public zero-gas queries via `verifyTicket(tokenId)`.
10. **On-Chain Entry Status & Duplicate-Entry Prevention**: Permanent one-way `isUsed` state flag prevents ticket reuse or double entry.

---

## 4. Database and Blockchain Consistency Architecture

### 4.1 The Fundamental Truth
> **A database transaction CANNOT roll back an already-confirmed blockchain transaction.**
> Once a transaction is mined on Ethereum Sepolia, the NFT exists and ETH has transferred. A server crash, database exception, or network timeout cannot undo EVM state. Therefore, our backend must be built around **eventual consistency, asynchronous state tracking, and authoritative blockchain verification.**

### 4.2 Explicit Transaction Lifecycle States

To ensure the Supabase PostgreSQL database never misrepresents reality, every ticket purchase follows strict state transitions:

```
                  [User Initiates Checkout]
                              │
                              ▼
                    ┌───────────────────┐
                    │      PENDING      │  (10-minute reservation lock in DB)
                    └─────────┬─────────┘
                              │
            ┌─────────────────┴─────────────────┐
            │                                   │
   [Tx Mined Successfully]             [Reverted / Rejected / Expired]
   (Receipt verified status == 1)       (User rejects in MetaMask,
            │                            gas fails, or 10 min elapsed)
            ▼                                   │
  ┌───────────────────┐                         ▼
  │     CONFIRMED     │               ┌───────────────────┐
  │ (token_id linked) │               │   FAILED/EXPIRED  │
  └───────────────────┘               │ (Quota released)  │
                                      └───────────────────┘
```

| State | Definition | Trigger |
|---|---|---|
| `PENDING` | Slot temporarily reserved; waiting for on-chain confirmation. | User clicks "Buy Ticket"; backend records `reserved_until = NOW() + 10 min`. |
| `CONFIRMED` | **Authoritative success**. NFT exists on Sepolia, receipt verified. | Web3j verifies transaction receipt (`status == 0x1`), extracts `tokenId`, and confirms buyer address. |
| `FAILED` | Transaction failed on-chain or was rejected by user. | Web3j detects reverted receipt (`status == 0x0`) or user explicitly cancels. |
| `EXPIRED` | Reservation window elapsed without a confirmed on-chain transaction. | Background reconciliation job finds `status = 'PENDING'` and `reserved_until < NOW()`. Quota released. |

### 4.3 Handling Real-World Failure Scenarios

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant UI as React (ethers.js)
    participant API as Spring Boot
    participant Sepolia as Ethereum Sepolia
    participant DB as Supabase PostgreSQL

    Note over Buyer,Sepolia: SCENARIO 1: Happy Path
    Buyer->>UI: Click Buy
    UI->>API: POST /purchase-intent
    API->>DB: INSERT ticket (status: PENDING, lock: 10m)
    UI->>Sepolia: mintTicket() via MetaMask
    Sepolia-->>UI: Tx mined (txHash)
    UI->>API: POST /confirm (txHash)
    API->>Sepolia: Web3j queries getTransactionReceipt(txHash)
    Note over API: Verified status == 0x1 & event emitted
    API->>DB: UPDATE ticket status = CONFIRMED, token_id = 42

    Note over Buyer,Sepolia: SCENARIO 2: MetaMask User Rejection
    Buyer->>UI: Clicks "Reject" in MetaMask
    UI->>API: POST /cancel-intent (ticketId)
    API->>DB: UPDATE ticket status = FAILED (quota unlocked)

    Note over Buyer,Sepolia: SCENARIO 3: Reverted On-Chain Transaction
    UI->>Sepolia: mintTicket() (Out of gas / race condition)
    Sepolia-->>UI: Tx Reverted (status: 0x0)
    UI->>API: POST /confirm (txHash)
    API->>Sepolia: Web3j queries getTransactionReceipt(txHash)
    Note over API: Detected status == 0x0 (revert)
    API->>DB: UPDATE ticket status = FAILED (quota unlocked)

    Note over Buyer,Sepolia: SCENARIO 4: Network Disconnect / Missed Notification
    UI->>Sepolia: mintTicket() confirmed on Sepolia
    Note over UI: Browser crashes before calling /confirm
    Note over API,DB: Scheduled Reconciliation Worker (runs every 60s)
    API->>DB: SELECT * FROM tickets WHERE status = 'PENDING' AND reserved_until < NOW()
    API->>Sepolia: Web3j queries buyer's recent events or txHash
    alt Transaction found & succeeded on-chain
        API->>DB: Self-heal: UPDATE status = CONFIRMED, token_id = 42
    else No transaction mined
        API->>DB: UPDATE status = EXPIRED (quota returned to event)
    end
```

### 4.4 The Golden Rule of Ticket Purchasing
> **Never mark a ticket as successfully purchased (`CONFIRMED`) merely because a transaction was submitted or a `txHash` was supplied by the frontend.**  
> The backend must independently query Ethereum Sepolia using Web3j, verify that the transaction receipt status equals `1` (success), verify that the contract address matches `AegisTicket.sol`, verify that the `TicketMinted` event was logged, and extract the `tokenId` directly from the event parameters.

---

## 5. QR-Based Verification & Threat Model

### 5.1 Dynamic HMAC-SHA256 Architecture
Static QR codes (like a static URL or token ID) are trivial to screenshot and forward. Aegis implements dynamic, cryptographically signed QR codes:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        TICKET OWNER'S DEVICE                           │
│                                                                        │
│   Frontend calls: GET /api/v1/tickets/{id}/dynamic-qr                  │
│   Spring Boot computes HMAC-SHA256 signature using secret key:         │
│     signature = HMAC-SHA256(tokenId + ":" + timestamp + ":" + nonce)   │
│   Returns dynamic payload with 30-second validity window               │
│   React UI renders rolling QR code with countdown timer                │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
                       Scanned by Camera at Door
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                       ORGANIZER SCANNER APP                            │
│                                                                        │
│   Organizer device scans QR code and sends payload to:                 │
│   POST /api/v1/verify/scan                                             │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                     SPRING BOOT BACKEND (Render)                       │
│                                                                        │
│   1. Recomputes HMAC-SHA256 using QR_SECRET_KEY from env.              │
│   2. Validates timestamp freshness (rejects if > 60 seconds old).      │
│   3. Checks that nonce has not been previously consumed.               │
│   4. Queries Sepolia contract via Web3j: verifyTicket(tokenId)         │
│      - Verifies ticket is linked to this event                         │
│      - Verifies ticket is NOT already used (isUsed == false)           │
│   5. On confirmation: calls markAsUsed(tokenId) on Sepolia             │
│   6. Updates Supabase PostgreSQL: tickets.status = 'USED'              │
└────────────────────────────────────────────────────────────────────────┘
```

### 5.2 Threat Model & Honest Security Assessment

| Attack Vector | Vulnerability Level | Aegis Mitigation |
|---|---|---|
| **Static Screenshot Forwarding** | **Fully Mitigated** | Payloads expire after 30–60 seconds. A forwarded screenshot taken minutes prior will be rejected at the gate as expired. |
| **Tampering with Token ID** | **Fully Mitigated** | HMAC-SHA256 signature verification fails immediately if any payload field is altered. |
| **Replay Attacks** | **Fully Mitigated** | Single-use nonce is invalidated immediately upon successful scan. |
| **Live Relay Attack** *(Accomplice streams live screen to gate in real-time)* | **Partially Mitigated** | **Engineering Honesty**: Pure digital QR codes *cannot* physically distinguish between an attendee displaying their phone and an attendee displaying a live video stream from a remote scalper. Aegis mitigates this by enforcing tight 15–30 second refresh windows, binding ticket ownership to the attendee's verified account, and providing attendee name display on the organizer's scanner for visual ID verification if required. |

---

## 6. ERC-721 Transfer Controls & Anti-Bypass Architecture

### 6.1 The Scalping Bypass Threat
Standard ERC-721 implementations provide public `transferFrom(from, to, tokenId)` and `safeTransferFrom(from, to, tokenId)` functions. If left unconstrained, a scalper could sell a ticket for cash off-platform and transfer the NFT directly to the buyer for 0 ETH, completely bypassing the contract's anti-scalping price cap.

### 6.2 OpenZeppelin v5 `_update` Override
In OpenZeppelin Contracts v5, all token balance and ownership changes (mints, transfers, and burns) flow through a single internal hook: `_update(address to, uint256 tokenId, address auth)`.

`AegisTicket.sol` overrides `_update` to enforce strict transfer policy:

```solidity
function _update(
    address to, 
    uint256 tokenId, 
    address auth
) internal override(ERC721, ERC721Enumerable) returns (address) {
    address from = _ownerOf(tokenId);

    // CASE 1: MINTING (from == address(0))
    // Allowed when initiated by mintTicket()
    if (from == address(0)) {
        require(_isApprovedTransfer[tokenId], "Direct minting unauthorized");
        delete _isApprovedTransfer[tokenId];
    }
    // CASE 2: BURNING / CANCELLATION (to == address(0))
    // Allowed for authorized contract cancellations
    else if (to == address(0)) {
        // Allow burning
    }
    // CASE 3: PEER-TO-PEER TRANSFER (from != 0 && to != 0)
    // BLOCKS all direct transfers unless initiated by official buyResaleTicket()
    else {
        require(
            _isApprovedTransfer[tokenId],
            "Direct peer-to-peer transfers disabled. Use official Aegis resale."
        );
        delete _isApprovedTransfer[tokenId];
    }

    return super._update(to, tokenId, auth);
}
```

### 6.3 Matrix of Permitted Operations

| Operation | `from` | `to` | `_isApprovedTransfer` Required? | Outcome |
|---|---|---|---|---|
| **Primary Mint** | `address(0)` | Buyer | Yes (set by `mintTicket`) | ✅ **Permitted** |
| **Official Resale** | Seller | Buyer | Yes (set by `buyResaleTicket`) | ✅ **Permitted** (Face-value capped) |
| **Authorized Burn** | Owner | `address(0)` | Optional / Admin | ✅ **Permitted** |
| **Direct `transferFrom`** | User A | User B | No (flag is `false`) | ❌ **REVERT**: `"Direct peer-to-peer transfers disabled"` |
| **Secondary Market Bypass** | User A | OpenSea | No (flag is `false`) | ❌ **REVERT**: Standard marketplace sales blocked |

---

## 7. FIFO Waitlist Queue Architecture

### 7.1 Avoiding Unbounded Loops in Solidity
Iterating over dynamic arrays in Solidity (`for (uint i = 0; i < waitlist.length; i++)`) is a dangerous anti-pattern:
- As the waitlist grows, the gas required to iterate increases linearly ($O(N)$).
- Once the waitlist reaches several hundred users, transactions will exceed the Ethereum block gas limit, bricking the contract (Denial of Service).

### 7.2 The Aegis Hybrid FIFO Architecture
Aegis splits the waitlist responsibility between **PostgreSQL (relational indexing)** and **Solidity (O(1) permission check)**:

```
┌────────────────────────────────────────────────────────────────────────┐
│                   SUPABASE POSTGRESQL (Relational Queue)               │
│                                                                        │
│   • Manages the queue: position = 1, 2, 3...                           │
│   • O(1) peek next eligible buyer:                                     │
│     SELECT user_id, wallet_address FROM waitlist_entries               │
│     WHERE event_id = :id AND status = 'WAITING'                        │
│     ORDER BY position ASC LIMIT 1;                                     │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
            Seller lists resale ticket for next in line
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                    AEGISTICKET.SOL (Sepolia Smart Contract)            │
│                                                                        │
│   listForResale(tokenId, price, reservedBuyer, reservationDuration)    │
│                                                                        │
│   • Sets: tickets[tokenId].reservedBuyer = 0xNextEligibleBuyer         │
│   • Sets: tickets[tokenId].reservedUntil = block.timestamp + 15 min    │
│   • Zero loops! Pure O(1) storage write.                               │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
            Next buyer calls buyResaleTicket(tokenId)
                                    │
┌───────────────────────────────────▼────────────────────────────────────┐
│                    SMART CONTRACT ENFORCEMENT                          │
│                                                                        │
│   if (ticket.reservedBuyer != address(0) &&                            │
│       block.timestamp <= ticket.reservedUntil) {                       │
│       require(msg.sender == ticket.reservedBuyer,                      │
│               "Ticket temporarily reserved for waitlist buyer");       │
│   }                                                                    │
│   • If buyer purchases: ticket transfers, waitlist advances.           │
│   • If 15 minutes expire: reservation opens or re-lists for #2.        │
└────────────────────────────────────────────────────────────────────────┘
```

This guarantees:
1. **$O(1)$ Gas Complexity**: Listing and buying always cost constant gas regardless of whether 10 or 10,000 fans are waiting.
2. **Strict Priority**: Nobody can jump the queue while the reservation window is active.

---

## 8. Backend Modular Monolith Design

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
│   ├── dto/EventDTO.java, CreateEventRequest.java
│   ├── entity/Event.java
│   └── repository/EventRepository.java
│
├── ticket/                    # Ticket Purchasing & Reconciliation
│   ├── controller/TicketController.java
│   ├── service/TicketService.java, TicketReconciliationService.java
│   ├── dto/TicketDTO.java, PurchaseIntentRequest.java, PurchaseConfirmRequest.java
│   ├── entity/Ticket.java
│   └── repository/TicketRepository.java
│
├── resale/                    # Resale Marketplace & FIFO Waitlist
│   ├── controller/ResaleController.java, WaitlistController.java
│   ├── service/ResaleService.java, WaitlistService.java
│   ├── dto/ResaleListingDTO.java, WaitlistEntryDTO.java
│   ├── entity/ResaleListing.java, WaitlistEntry.java
│   └── repository/ResaleListingRepository.java, WaitlistEntryRepository.java
│
├── verification/              # Dynamic QR Codes & Entry Gate
│   ├── controller/VerificationController.java
│   ├── service/VerificationService.java, QrCryptoService.java
│   ├── dto/QrValidationRequest.java, QrValidationResponse.java, DynamicQrPayload.java
│   └── util/ZxingQrGenerator.java
│
├── blockchain/                # Sepolia Web3j Integration
│   ├── config/Web3jConfig.java
│   ├── service/Web3jService.java, EventListenerService.java
│   └── dto/TxReceiptDTO.java, OnChainTicketStatus.java
│
└── common/                    # Shared Infrastructure
    ├── exception/GlobalExceptionHandler.java, BusinessException.java
    ├── config/WebMvcConfig.java (CORS), OpenApiConfig.java
    └── util/Constants.java, DateTimeUtils.java
```

---

## 9. Frontend Page & Component Architecture

Pure React 18 with JavaScript (ES6+), Vite, and Tailwind CSS:

```
frontend/src/
├── pages/
│   ├── HomePage.jsx             # Hero section, upcoming events, how it works
│   ├── LoginPage.jsx            # Email/password authentication
│   ├── RegisterPage.jsx         # Registration with role selection
│   ├── EventsPage.jsx           # Browse, filter, and search events
│   ├── EventDetailPage.jsx      # Event details, venue, primary ticket checkout
│   ├── MyTicketsPage.jsx        # User wallet: tickets owned, dynamic QR modal, resale
│   ├── ResaleMarketPage.jsx     # Anti-scalping resale market (prices <= face value)
│   ├── WaitlistPage.jsx         # Track position in FIFO waitlist for sold-out events
│   ├── OrganizerDashboard.jsx   # Create events, register on-chain, analytics
│   ├── ScannerPage.jsx          # Mobile camera scanner for door staff
│   └── ProfilePage.jsx          # Profile details, link/verify MetaMask wallet
│
├── components/
│   ├── layout/                  # Navbar, Footer, AppLayout
│   ├── events/                  # EventCard, EventGrid, EventFilter
│   ├── tickets/                 # TicketCard, DynamicQrModal, Timeline
│   ├── resale/                  # ResaleCard, ListResaleModal, WaitlistBanner
│   ├── wallet/                  # ConnectWalletButton, NetworkBadge (Sepolia)
│   └── common/                  # Button, Input, Modal, Loader, Toast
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
│   └── WalletContext.jsx        # Connected address, Sepolia network validation
│
└── hooks/
    ├── useAuth.js               # Auth state hook
    └── useWallet.js             # Wallet connection & network verification hook
```

---

## 10. REST API Endpoint Plan

All endpoints prefixed with `/api/v1`:

### 10.1 Authentication (`/api/v1/auth`)
- `POST /register`: Register user account.
- `POST /login`: Authenticate and receive JWT.
- `POST /wallet/nonce`: Retrieve random challenge string for EIP-191 signature.
- `POST /wallet/verify`: Submit wallet address + signature; links wallet to user.

### 10.2 Events (`/api/v1/events`)
- `GET /`: Search and filter events.
- `GET /{id}`: Retrieve detailed event information.
- `POST /`: Organizer creates new event draft.
- `PUT /{id}/activate`: Record on-chain registration transaction hash.
- `GET /organizer`: List all events managed by the authenticated organizer.

### 10.3 Tickets (`/api/v1/tickets`)
- `POST /purchase-intent`: Reserve ticket slot for 10 minutes (`status = PENDING`).
- `POST /confirm`: Submit transaction hash; backend verifies on Sepolia via Web3j before setting `CONFIRMED`.
- `POST /cancel-intent`: User rejected MetaMask prompt; unlocks reserved slot (`status = FAILED`).
- `GET /my-tickets`: Retrieve all tickets owned by the authenticated user.
- `GET /{id}/dynamic-qr`: Generate a cryptographically signed HMAC dynamic QR payload.

### 10.4 Resale & Waitlist (`/api/v1/resale`, `/api/v1/waitlist`)
- `POST /resale/list`: List an owned ticket for resale (backend verifies price $\le$ original price).
- `GET /resale/listings`: Browse active resale listings.
- `POST /resale/confirm`: Submit resale purchase transaction hash.
- `POST /waitlist/join`: Join the FIFO waitlist for a sold-out event.
- `GET /waitlist/my-status`: View user's current queue position and notification status.

### 10.5 Verification (`/api/v1/verify`)
- `POST /scan`: Organizer scans dynamic QR code; verifies HMAC, expiration, and Sepolia `!isUsed`.
- `POST /mark-used`: Execute on-chain entry confirmation and mark ticket `USED`.

---

## 11. Security & Authentication Model

1. **Passwords**: BCrypt hashed (strength factor 12). Never stored in plain text.
2. **Stateless JWT**: Standard Bearer token with 24-hour expiration containing user ID, email, and role.
3. **Wallet Verification (EIP-191)**: Cryptographic signature verification proves wallet ownership without exposing private keys.
4. **Role-Based Access Control**: `ROLE_USER`, `ROLE_ORGANIZER`, `ROLE_ADMIN`.
5. **CORS Policy**: Configured to accept requests exclusively from approved Vercel production domain and local development (`localhost:5173`).

---

## 12. Environment Configuration & Deployment

### 12.1 Backend Configuration (`backend/.env` / Render)

```env
SERVER_PORT=8080
SPRING_PROFILES_ACTIVE=prod

# Supabase PostgreSQL (Direct JDBC over SSL)
DB_URL=jdbc:postgresql://db.<supabase-project-ref>.supabase.co:5432/postgres?sslmode=require
DB_USERNAME=postgres
DB_PASSWORD=<your-supabase-db-password>

# Security Secrets (Off-Chain)
JWT_SECRET=<min-64-character-random-hex-string>
JWT_EXPIRATION_MS=86400000
QR_SECRET_KEY=<min-32-character-random-secret-for-hmac>

# Sepolia Blockchain (Web3j)
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
CONTRACT_ADDRESS=0x<deployed-aegis-ticket-contract-address>

# CORS
CORS_ALLOWED_ORIGINS=https://aegis-ticketing.vercel.app,http://localhost:5173
```

### 12.2 Frontend Configuration (`frontend/.env` / Vercel)

```env
VITE_API_URL=https://aegis-backend.onrender.com/api/v1
VITE_CONTRACT_ADDRESS=0x<deployed-aegis-ticket-contract-address>
VITE_SEPOLIA_CHAIN_ID=11155111
VITE_SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
```

### 12.3 Blockchain Configuration (`blockchain/.env`)

```env
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-infura-or-alchemy-api-key>
DEPLOYER_PRIVATE_KEY=<your-testnet-wallet-private-key-with-sepolia-eth>
ETHERSCAN_API_KEY=<optional-for-contract-verification>
```
