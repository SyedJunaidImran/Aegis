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
6. [Entry Verification & Backend Relayer Architecture](#6-entry-verification--backend-relayer-architecture)
7. [ERC-721 Transfer Controls & Anti-Bypass Architecture](#7-erc-721-transfer-controls--anti-bypass-architecture)
8. [FIFO Waitlist Queue Architecture](#8-fifo-waitlist-queue-architecture)
9. [Ticket Supply Enforcement & Late-Mining Recovery](#9-ticket-supply-enforcement--late-mining-recovery)
10. [Backend Modular Monolith Design](#10-backend-modular-monolith-design)
11. [Frontend Page & Component Architecture](#11-frontend-page--component-architecture)
12. [REST API Endpoint Plan](#12-rest-api-endpoint-plan)
13. [Security & Authentication Model](#13-security--authentication-model)
14. [Environment Configuration & Deployment](#14-environment-configuration--deployment)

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
│  • Backend Relayer signs entry check-in transactions gas-free for attendees │
│  • Server-side nonce tracking with TTL for dynamic QR verification          │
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
                               │    - Hardcoded maximum ticket supply         │
                               │    - Face-value resale price enforcement     │
                               │    - Controlled transfer authorization       │
                               │    - Atomic gate entry status (isUsed)       │
                               └──────────────────────────────────────────────┘
```

---

## 2. Technology Stack & Division of Responsibilities

### 2.1 The Three Core Pillars of Integration

| Component | Technology | Exact Responsibilities | Boundaries |
|---|---|---|---|
| **Frontend Web3 Client** | **ethers.js v6** + MetaMask | • Request wallet connection & track active account.<br>• Prompt user to sign EIP-191 authentication challenge.<br>• Prompt user to sign and broadcast transactions (`mintTicket`, `listForResale`, `buyResaleTicket`). | Does **not** hold backend secrets; never writes directly to PostgreSQL; never manages private keys. |
| **Backend Node Client** | **Web3j** (Java 21) | • Read on-chain state directly from Ethereum Sepolia.<br>• Query transaction receipts by `txHash` to verify execution status (`0x1` vs `0x0`).<br>• Relayer wallet executes `markAsUsed(tokenId)` on Sepolia.<br>• Scheduled reconciliation synchronizes database records. | Relayer private key holds gas funds ONLY for gate check-ins; never holds user assets or custody. |
| **On-Chain Trust Authority** | **Solidity Smart Contract** (`AegisTicket.sol`) | • The single, unalterable authority for ticket existence, NFT token ID ownership, and transfer permissions.<br>• Hardcodes maximum ticket supply capacity.<br>• Enforces that no resale listing can exceed original face value.<br>• Atomic one-way gate entry status (`isUsed = true`). | Does **not** store personal information (passwords, emails, QR secrets). |

---

## 3. The 10 Mandatory Blockchain Features

1. **ERC-721 NFT-Based Issuance**: Distinct token IDs minted per ticket with verifiable on-chain metadata.
2. **On-Chain Event Registration**: Authorized organizers register events with capacity and immutable original ticket prices.
3. **Organizer Wallet Authorization**: Smart contract access control (`onlyOwner`) whitelists organizer addresses and backend relayers.
4. **Smart-Contract-Controlled Transfers**: Standard unrestricted `transferFrom` is blocked in `_update` to stop secondary black-market trading.
5. **Smart-Contract-Enforced Original Face-Value Resale Cap**: Contract mathematically rejects any resale listing where `resalePrice > originalTicketPrice`.
6. **Official Ticket Resale Mechanism**: Built-in smart contract functions govern the fair resale lifecycle.
7. **FIFO Waitlist Allocation**: Integrated queue mechanism ensures returned tickets are exclusively offered to the next eligible waitlist buyer without loops.
8. **On-Chain Ticket Lifecycle History**: Full immutable EVM state history (`Minted` $\to$ `ListedForResale` $\to$ `Resold` $\to$ `Used`).
9. **Blockchain-Based Ticket Authenticity Verification**: Instant public zero-gas queries via `verifyTicket(tokenId)`.
10. **On-Chain Entry Status & Atomic Duplicate-Entry Prevention**: Permanent one-way `isUsed` state flag prevents ticket reuse or concurrent check-in races.

---

## 4. Database and Blockchain Consistency Architecture

### 4.1 The Fundamental Truth
> **A database transaction CANNOT roll back an already-confirmed blockchain transaction.**
> Once a transaction is mined on Ethereum Sepolia, the NFT exists and ETH has transferred. The database is a secondary cache and application coordination layer; the blockchain is the authoritative source of truth.

### 4.2 Explicit Transaction Lifecycle States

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

### 4.3 The Golden Rule of Ticket Purchasing
> **Never mark a ticket as successfully purchased (`CONFIRMED`) merely because a transaction was submitted or a `txHash` was supplied by the frontend.**  
> The backend must independently query Ethereum Sepolia using Web3j, verify that the transaction receipt status equals `1` (success), verify that the contract address matches `AegisTicket.sol`, verify that the `TicketMinted` event was logged, and extract the `tokenId` directly from the event parameters.

---

## 5. QR-Based Verification & Threat Model

### 5.1 Dynamic HMAC-SHA256 Payload & Server-Side Nonce Tracking

1. **Payload Structure**:
   $$\text{QR Payload} = \text{tokenId} + ":" + \text{eventId} + ":" + \text{timestamp} + ":" + \text{nonce} + ":" + \text{signature}$$
   $$\text{signature} = \text{HMAC-SHA256}(\text{tokenId} + ":" + \text{eventId} + ":" + \text{timestamp} + ":" + \text{nonce}, \text{QR\_SECRET\_KEY})$$
2. **Server-Side Nonce Tracking with Expiration**:
   - The Spring Boot backend maintains a table/cache of consumed nonces (`used_nonces` table with columns: `nonce`, `token_id`, `consumed_at`, `expires_at`).
   - Every incoming scan verifies:
     1. Signature matches recomputed HMAC using `QR_SECRET_KEY` (stored strictly in backend env).
     2. Timestamp is fresh (current server time minus payload timestamp is $\le 30$ seconds).
     3. Nonce does **not** exist in the used nonces cache.
   - Upon verification, the nonce is immediately inserted into `used_nonces` with a TTL equal to the window length (e.g. 5 minutes). Any attempt to resubmit the same QR payload is rejected as `"Nonce already used"`.

### 5.2 Honest Security Assessment: Limitations of QR Codes

> **Academic & Technical Honesty**:
> Rotating dynamic QR codes **significantly mitigate casual screenshot forwarding and offline sharing**, but they **CANNOT completely eliminate real-time live relay attacks**.
>
> If a bad actor video-calls an accomplice at the door or streams their rotating screen in real-time, the accomplice's phone will display a currently valid QR code.
>
> **Mitigations implemented by Aegis**:
> 1. Ultra-short rotation window (15–30 seconds).
> 2. Atomic nonce consumption on first scan.
> 3. Gate Scanner display: Upon scanning, the scanner displays the registered attendee's full name, allowing door staff to perform an identity cross-check if required.

---

## 6. Entry Verification & Backend Relayer Architecture

### 6.1 Multi-Tier Entry Authorization in `AegisTicket.sol`
Calling `markAsUsed(tokenId)` is restricted to three authorized entities:
1. **The Event Organizer's Wallet** (`events[eventId].organizer == msg.sender`).
2. **Authorized Gate Operators** (`gateOperators[eventId][msg.sender] == true`).
3. **The Authorized Backend Relayer** (`authorizedRelayers[msg.sender] == true`).

### 6.2 The Gasless Backend Relayer Flow
Door staff mobile devices should not need to hold Sepolia ETH to scan tickets. Aegis provides an automated backend relayer:

```
[Attendee Phone]                     [Scanner Phone]                [Spring Boot Backend]             [Sepolia Contract]
       │                                    │                                 │                               │
       │─── Present Dynamic QR ────────────>│                                 │                               │
       │                                    │─── POST /api/v1/verify/scan ───>│                               │
       │                                    │    (payload string)             │                               │
       │                                    │                                 │── 1. Verify HMAC & Nonce ─────│
       │                                    │                                 │── 2. Web3j verifyTicket() ───>│
       │                                    │                                 │<─ Confirm isUsed == false ────│
       │                                    │                                 │── 3. Relayer signs tx ───────>│
       │                                    │                                 │   markAsUsed(tokenId)         │
       │                                    │                                 │<─ Wait for Tx Receipt 0x1 ────│
       │                                    │                                 │── 4. DB: status = USED ───────│
       │                                    │<── Return Admission Granted ────│                               │
```

### 6.3 Relayer Key Management
- The relayer private key (`ORGANIZER_GATE_PRIVATE_KEY`) is stored strictly in backend environment variables.
- The relayer wallet holds only small amounts of testnet ETH specifically to sponsor gate transactions.
- It has **zero administrative authority** over contract ownership, organizer roles, or user funds.
- **Atomic Duplicate Entry Prevention**: The smart contract enforces:
  ```solidity
  require(!ticket.isUsed, "Ticket already used for entry");
  ticket.isUsed = true;
  ```
  Because Ethereum EVM transactions are executed serially, two scanner devices attempting to check in the same ticket at the exact same second will result in the first transaction succeeding and the second transaction reverting atomically.

---

## 7. ERC-721 Transfer Controls & Anti-Bypass Architecture

`AegisTicket.sol` overrides OpenZeppelin v5's internal `_update()` hook:

```solidity
function _update(
    address to, 
    uint256 tokenId, 
    address auth
) internal override(ERC721, ERC721Enumerable) returns (address) {
    address from = _ownerOf(tokenId);

    // 1. MINTING: Allowed only through official mintTicket()
    if (from == address(0)) {
        require(_isApprovedTransfer[tokenId], "Direct minting unauthorized");
        delete _isApprovedTransfer[tokenId];
    }
    // 2. BURNING: Allowed for authorized cancellations
    else if (to == address(0)) {
        // Permitted
    }
    // 3. PEER-TO-PEER TRANSFERS: BLOCKED unless routed through official resale
    else {
        require(
            _isApprovedTransfer[tokenId],
            "Direct transfers disabled. Use official Aegis resale."
        );
        delete _isApprovedTransfer[tokenId];
    }

    return super._update(to, tokenId, auth);
}
```

- **Minting**: Allowed (`from == 0`).
- **Official Resale**: Allowed (`_isApprovedTransfer` set internally by `buyResaleTicket()`).
- **Burning / Cancellation**: Allowed (`to == 0`).
- **Direct `transferFrom` / Secondary Marketplace Sales**: Strictly **reverted**.

---

## 8. FIFO Waitlist Queue Architecture

### 8.1 Zero-Loop On-Chain Enforcement
To avoid unbounded gas costs, the smart contract does NOT iterate over queues:
1. **Relational Queue in Supabase PostgreSQL**: Stores waitlist records ordered by an immutable sequence:
   ```sql
   SELECT * FROM waitlist_entries
   WHERE event_id = :id AND status = 'WAITING'
   ORDER BY position ASC, joined_at ASC
   LIMIT 1;
   ```
2. **Anti-Tampering Controls**:
   - `position` is generated by an auto-incrementing sequence.
   - `joined_at` is set by `DEFAULT NOW()` in PostgreSQL and cannot be altered by update endpoints.
   - The public waitlist API allows any user to verify their position relative to others, preventing silent backend manipulation.
3. **On-Chain Enforcement**:
   - The resale listing sets `reservedBuyer` to the top candidate's wallet and `reservedUntil = block.timestamp + 15 minutes`.
   - The contract rejects any other buyer while `block.timestamp <= reservedUntil`.
   - After expiration, the ticket opens to the next eligible candidate or the public.

---

## 9. Ticket Supply Enforcement & Late-Mining Recovery

### 9.1 Hardcoded Smart Contract Supply Cap
The smart contract enforces a hard ceiling on ticket supply:
```solidity
require(eventItem.ticketsMinted < eventItem.maxTickets, "Event is sold out");
```
- Database reservations are **temporary application-level locks**, NOT proof of on-chain availability.
- The blockchain is the sole arbiter of whether a ticket exists.

### 9.2 Concurrent Minting Race Condition
Suppose an event has 1 remaining ticket (`ticketsMinted = 99, maxTickets = 100`). Two users submit minting transactions simultaneously:
1. The EVM executes transactions serially in block ordering.
2. Transaction 1 executes: `ticketsMinted` becomes 100. Ticket is minted.
3. Transaction 2 executes in the same or next block: `ticketsMinted < maxTickets` evaluates to `100 < 100` (FALSE).
4. Transaction 2 **reverts**. User 2's ETH is automatically refunded by the EVM (minus gas).
5. The backend reconciliation service detects the revert and sets User 2's database record to `FAILED`.

### 9.3 Late-Mining Recovery Scenario
Suppose User A initiates checkout. The backend creates a 10-minute reservation lock.
- User A's transaction is broadcast to the Sepolia mempool, but severe gas congestion delays mining.
- At minute 10, the backend reservation expires and marks the database record `EXPIRED`.
- At minute 11, the Sepolia transaction is finally included in a block. Because the event was not sold out, the contract successfully mints the NFT to User A.
- **Recovery Workflow**:
  1. The backend reconciliation service (`TicketReconciliationService`) queries Sepolia events and sees a `TicketMinted` event for User A.
  2. The backend recognizes that on-chain reality supersedes the expired off-chain reservation.
  3. The backend self-heals: it updates User A's ticket status from `EXPIRED` to `CONFIRMED`, binds `token_id`, and increments `tickets_sold`.

---

## 10. Backend Modular Monolith Design

```
com.aegis
├── auth/                      # Authentication & Security (JWT, EIP-191)
├── user/                      # User Profile & Wallet Linking
├── event/                     # Event Management & On-Chain Registration
├── ticket/                    # Ticket Purchasing & Web3j Reconciliation
├── resale/                    # Resale Marketplace & FIFO Waitlist
├── verification/              # Dynamic QR Codes, Used Nonce Cache & Relayer
├── blockchain/                # Sepolia Web3j Integration & Contract Wrappers
└── common/                    # Exceptions, CORS, Utilities
```

---

## 11. Frontend Page & Component Architecture

Pure React 18 with JavaScript (ES6+), Vite, and Tailwind CSS (11 pages matching all user journeys).

---

## 12. REST API Endpoint Plan

All endpoints prefixed with `/api/v1`:
- `/auth`: Registration, login, wallet nonce challenge, signature verification.
- `/events`: Search, discovery, organizer event creation, on-chain activation.
- `/tickets`: Purchase intent (10-min reservation), purchase confirmation (Web3j verification), dynamic QR generation.
- `/resale` & `/waitlist`: Listing, buying, FIFO queue status, priority window checks.
- `/verify`: Gate scanner endpoint (HMAC verification, nonce consumption, relayer entry execution).

---

## 13. Security & Authentication Model

- BCrypt (12 rounds) for passwords.
- Stateless 24-hour Bearer JWTs.
- EIP-191 cryptographic wallet signature verification.
- RBAC: `ROLE_USER`, `ROLE_ORGANIZER`, `ROLE_ADMIN`.
- Relayer private key restricted to gas-sponsoring entry calls.

---

## 14. Environment Configuration & Deployment

Documented in `backend/.env.example`, `frontend/.env.example`, and `blockchain/.env.example`.
