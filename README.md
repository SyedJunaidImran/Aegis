# AEGIS — Blockchain-Powered Anti-Scalping Event Ticketing & Fair Resale Platform

![Java](https://img.shields.io/badge/Java-21%20LTS-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-JavaScript-61DAFB?logo=react&logoColor=black)
![Vite](https://img.shields.io/badge/Vite-5.4-646CFF?logo=vite&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3.4-06B6D4?logo=tailwindcss&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Supabase-4169E1?logo=postgresql&logoColor=white)
![Solidity](https://img.shields.io/badge/Solidity-ERC--721-363636?logo=solidity&logoColor=white)
![Ethereum](https://img.shields.io/badge/Network-Ethereum%20Sepolia-627EEA?logo=ethereum&logoColor=white)

AEGIS is a full-stack, hybrid Web3 event ticketing platform designed to prevent ticket scalping, eliminate static barcode duplication, and enforce fair secondary-market resale using Ethereum ERC-721 smart contracts, a modular Spring Boot backend, managed PostgreSQL (Supabase), and dynamic rotating QR passes.

## Table of Contents

1. [Project Overview](#project-overview)
2. [Problem Statement](#problem-statement)
3. [Key Features](#key-features)
4. [Technology Stack](#technology-stack)
5. [System Architecture](#system-architecture)
6. [On-Chain vs. Off-Chain Responsibilities](#on-chain-vs-off-chain-responsibilities)
7. [Smart Contract Architecture](#smart-contract-architecture)
8. [Core Workflows](#core-workflows)
9. [Security Architecture](#security-architecture)
10. [Project Structure](#project-structure)
11. [Prerequisites & Installation](#prerequisites--installation)
12. [Environment Configuration](#environment-configuration)
13. [Running the Platform](#running-the-platform)
14. [Existing Sepolia Integration](#existing-sepolia-integration)
15. [Automated Testing](#automated-testing)
16. [Current Limitations & Future Enhancements](#current-limitations--future-enhancements)

---

## Project Overview

AEGIS combines **on-chain ownership and rule enforcement** (`AegisTicket.sol`, OpenZeppelin ERC-721 on Ethereum Sepolia) with an **off-chain modular Spring Boot monolith** and **PostgreSQL (Supabase)** for event discovery, authentication, FIFO queue coordination, and dynamic QR admission verification.

- **Direct P2P transfers are restricted on-chain** — secondary sales must flow through the official resale contract path.
- **Resale prices are capped on-chain and in the backend** at or below original face value.
- **Sold-out resale inventory follows a FIFO waitlist** with timed buyer exclusivity enforced by both PostgreSQL and the smart contract.
- **Venue entry uses rotating 30-second HMAC-SHA256 QR codes** with single-use nonces and atomic on-chain `markAsUsed`.

---

## Problem Statement

Conventional centralized ticketing systems face four systemic problems:

- **Predatory Scalping & Markups:** Secondary markets allow tickets to be resold at arbitrary prices far above face value.
- **Unrestricted Peer-to-Peer Transfers:** Naive NFT ticketing implementations allow holders to sell off-chain for inflated prices and call standard ERC-721 `transferFrom`.
- **Static Barcode Cloning:** Static PDF/image QR codes can be screenshotted and sold to multiple buyers; only the first scan enters.
- **Unfair Resale Access:** Sold-out events lack deterministic, auditable priority queues when tickets re-enter circulation.

---

## Key Features

- **Dual-Layer Authentication & MetaMask Integration:** Email/password registration and login (`BCrypt`), stateless JWT Bearer authentication, role-based access control (`ROLE_USER`, `ROLE_ORGANIZER`, `ROLE_ADMIN`), and **EIP-191 MetaMask wallet linking** via single-use expiring challenges (`wallet_challenges`).
- **Event Management:** Organizer event creation, update, cancellation, pagination, and on-chain registration verification (`EventRegistered` log parsing via Web3j).
- **ERC-721 NFT Ticketing:** Client-side MetaMask `mintTicket(eventId)` transaction verified server-side via Web3j receipt and event-log decoding (`TicketMinted`) before transactional DB synchronization.
- **Smart-Contract-Enforced Anti-Scalping:** Direct ERC-721 peer-to-peer transfers (`transferFrom`, `safeTransferFrom`) are blocked in `_update`; official resale enforces `price <= originalTicketPrice` both on-chain and in the backend.
- **FIFO Waitlist & Fair Resale:** Eligibility guard requiring events to be sold out before joining; atomic queue positioning; lazy just-in-time expiry evaluation calling relayer-authorized `updateResaleReservation` to reassign to the next waiting buyer or clear to public resale when the queue is exhausted.
- **Dynamic QR Verification & Replay Protection:** 32-byte `SecureRandom` nonce, HMAC-SHA256 signature verified in constant time (`MessageDigest.isEqual`), 30-second TTL, single-use `used_nonces` replay protection (with scheduled cleanup via `NonceCleanupService`), organizer/event authorization, and on-chain `markAsUsed` execution via dedicated backend relayer.
- **Frontend SPA:** Event dashboard, event details, organizer dashboard, My Tickets with rotating QR pass modal, resale marketplace, waitlist tracker, MetaMask wallet card, and camera-based gate scanner (`GateScanner.jsx`).

---

## Technology Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React 18 (JavaScript), Vite 5.4, Tailwind CSS 3.4, `ethers.js` v6, MetaMask (EIP-1193), `qrcode`, `html5-qrcode` |
| **Backend** | Java 21 LTS, Spring Boot 3.3.4 (modular monolith), Spring Security, JWT (`JJWT`), BCrypt, Spring Data JPA, HikariCP |
| **Database** | PostgreSQL (managed via **Supabase** for DB hosting), Flyway migrations (`V1`–`V8`) |
| **Blockchain** | Solidity (`^0.8.24`), OpenZeppelin ERC-721 (`Ownable`), Hardhat 2.30, Ethereum **Sepolia** testnet (Chain ID `11155111`) |
| **Web3 Bridge** | `Web3j` (backend receipt verification, state reads, relayer tx signing), `ethers.js` v6 (frontend wallet tx signing) |

---

## System Architecture

```mermaid
flowchart TB
    subgraph Client["Client Layer — React SPA (JavaScript + Vite + Tailwind CSS)"]
        UI["Customer & Organizer Views<br/>EventDashboard / MyTickets / ResaleMarketplace / WaitlistView / GateScanner"]
        MM["MetaMask Wallet<br/>(EIP-1193 / EIP-191 + ethers.js)"]
    end

    subgraph Backend["Application Layer — Spring Boot Modular Monolith (Java 21)"]
        SEC["Auth & Security<br/>JWT + BCrypt + RBAC + EIP-191"]
        EVT["Event & Ticket Services<br/>Inventory & Purchase Sync"]
        RSL["Resale & Waitlist Services<br/>Price Cap + FIFO + Expiry"]
        QRS["Verification Services<br/>HMAC-SHA256 QR + Nonce Guard"]
        BC["BlockchainService (Web3j)<br/>Receipt Logs + State Reads + Relayer"]
    end

    subgraph DB["Persistence Layer — PostgreSQL (Supabase)"]
        PG[("Flyway Schema V1–V8<br/>users, events, tickets,<br/>resale_listings, waitlist_entries,<br/>used_nonces, wallet_challenges")]
    end

    subgraph Chain["Blockchain Layer — Ethereum Sepolia (Chain ID: 11155111)"]
        SC["AegisTicket.sol<br/>(OpenZeppelin ERC-721)<br/>Mint / Resale / Reservation / markAsUsed"]
    end

    UI <-->|"HTTPS REST + JWT Bearer"| SEC
    UI <-->|"HTTPS REST + JWT Bearer"| EVT
    UI <-->|"HTTPS REST + JWT Bearer"| RSL
    UI <-->|"HTTPS REST + JWT Bearer"| QRS
    UI <-->|"Sign tx & EIP-191 msg"| MM
    MM <-->|"JSON-RPC (Sepolia)"| SC

    EVT --> BC
    RSL --> BC
    QRS --> BC
    SEC & EVT & RSL & QRS <-->|"JDBC / SSL (JPA)"| PG
    BC <-->|"Web3j HTTP JSON-RPC"| SC
```

---

## On-Chain vs. Off-Chain Responsibilities

| Responsibility | On-Chain (`AegisTicket.sol`) | Off-Chain (Spring Boot + PostgreSQL) |
|---|---|---|
| Account Auth & Roles | Authorized organizer, gate operator, and relayer addresses | Email/password, BCrypt, JWT, `ROLE_USER` / `ROLE_ORGANIZER` / `ROLE_ADMIN`, EIP-191 challenge verification |
| Event Catalog & Metadata | `eventId`, `maxTickets`, `ticketPrice`, `organizer`, sold count | Title, description, venue, event date, artwork metadata, filtering, pagination |
| Ticket Ownership | ERC-721 `ownerOf(tokenId)` source of truth | Synchronized `tickets` table for fast querying (`GET /api/v1/tickets/me`) |
| Primary Minting | Exact ETH payment & supply cap (`mintTicket`) | `verifyTicketMint` receipt/log validation, replay check, DB sync |
| Resale & Price Ceiling | Transfer lock, price ceiling, payment settlement (`buyResaleTicket`) | Listing records, seller checks, ceiling pre-validation, receipt sync |
| FIFO Waitlist Queue | Single active `reservedBuyer` & `reservedUntil` timestamp enforcement | Full FIFO queue ordering (`waitlist_entries`), eligibility guards, leave/rejoin tail logic |
| Gate Admission | Atomic `isUsed` state (`markAsUsed`) preventing duplicate use | Dynamic 30s HMAC-SHA256 QR, `used_nonces` replay check, organizer-to-event authorization |

---

## Smart Contract Architecture

Compiled artifact verified against `frontend/src/utils/contractAbi.js` via `npm run verify:abi` (33/33 functions and events matching signatures, types, indexed fields, and state mutability):

| Function | Purpose |
|---|---|
| `authorizeOrganizer(address)` / `revokeOrganizer(address)` | Owner-controlled organizer allowlist |
| `setAuthorizedRelayer(address, bool)` | Owner-controlled backend relayer allowlist |
| `setGateOperator(uint256, address, bool)` | Per-event gate operator authorization |
| `registerEvent(uint256, uint256, uint256)` | Registers event ID, max capacity, and face-value price |
| `mintTicket(uint256)` | Payable primary ERC-721 mint enforcing exact price and supply cap |
| `listForResale(uint256, uint256, address, uint256)` | Lists ticket with optional waitlist buyer reservation |
| `cancelResaleListing(uint256)` | Cancels an active listing |
| `updateResaleReservation(uint256, address, uint256)` | Relayer/owner reassignment or clearing after reservation expiry |
| `buyResaleTicket(uint256)` | Payable resale execution enforcing reservation exclusivity & payment |
| `verifyTicket(uint256)` | Public view returning `(owner, eventId, ticketPrice, isUsed, isListedForResale)` |
| `markAsUsed(uint256)` | Marks ticket consumed for entry; reverts on duplicate/nonexistent/burned |
| `cancelTicket(uint256)` | Cancels and burns an unused ticket |

**Key Emitted Events:** `EventRegistered`, `TicketMinted`, `TicketListedForResale`, `ResaleListingCancelled`, `ResaleReservationUpdated`, `TicketResold`, `TicketUsed`, `TicketCancelled(tokenId, eventId, owner)`, `OrganizerAuthorized`, `OrganizerRevoked`, `GateOperatorSet`, `RelayerSet(relayer, authorized)`, `Transfer`.

---

## Core Workflows

### 1. NFT Ticket Purchase Workflow
1. User authenticates with JWT and links a MetaMask wallet via EIP-191 challenge (`POST /api/v1/auth/wallet/challenge` → `verify`).
2. User calls `mintTicket(eventId)` on Sepolia via MetaMask sending the exact ticket price in wei.
3. Frontend submits the transaction hash to `POST /api/v1/events/{eventId}/tickets/purchase`.
4. Backend `BlockchainService.verifyTicketMint` checks receipt status, contract address, `TicketMinted` event log, buyer wallet, and replay protection.
5. Within a `@Transactional` boundary, PostgreSQL records the ticket (`CONFIRMED`) and increments `tickets_sold`.

### 2. Anti-Scalping & Fair Resale Mechanism
- Direct ERC-721 peer-to-peer transfers (`transferFrom` / `safeTransferFrom`) are blocked on-chain.
- Resale listings (`POST /api/v1/tickets/{ticketId}/resale` + `listForResale`) enforce `resalePrice <= originalFaceValue` on both backend and smart contract.
- Purchases flow through `buyResaleTicket(tokenId)`, clearing listing state before transferring the NFT and paying the seller to prevent reentrancy exploitation.

### 3. FIFO Waitlist & Reservation Mechanism
- Customers can join an event's waitlist (`POST /api/v1/events/{eventId}/waitlist`) only when the event is sold out (`ticketsSold >= maxTickets`).
- Queue positions are assigned sequentially under pessimistic event locking; leaving and rejoining places the user at the tail of the queue.
- When a resale listing is created or an existing reservation expires, the earliest eligible `WAITING` buyer is assigned `OFFERED` status with a timed exclusivity window.
- On-chain, expired non-zero reservations **revert all purchases** until the authorized relayer/owner calls `updateResaleReservation` to reassign to the next buyer or clear to `address(0)` (public resale).
- If the relayer call fails, the listing remains safely `RESERVED` and is never exposed publicly prematurely.

### 4. Dynamic QR Verification & Replay Protection
- Ticket owner requests `POST /api/v1/tickets/{ticketId}/qr`. Backend checks ticket ownership, `CONFIRMED` status, on-chain `isUsed`, and on-chain `ownerOf(tokenId)` before issuing a JSON payload containing `{ ticketId, eventId, nonce, issuedAt, expiresAt, signature }`.
- Nonce is 32 random bytes (`SecureRandom`, 64-char hex); TTL defaults to **30 seconds**.
- Gate staff (`ROLE_ORGANIZER` for own events or `ROLE_ADMIN`) submit scans to `POST /api/v1/entry/verify`.
- Backend verifies HMAC-SHA256 in constant time (`MessageDigest.isEqual`), checks expiry, atomically inserts the nonce into `used_nonces` (preventing sequential and concurrent replay), calls relayer `markAsUsed(tokenId)`, and updates DB status to `USED` (rolling back if the relayer call fails).

---

## Security Architecture

- **Password & Session Security:** BCrypt hashing, stateless HMAC-signed JWTs, role- and event-scoped authorization.
- **No Hardcoded Runtime Secrets:**
  - `QrService` requires `QR_SECRET_KEY` (`aegis.qr.secret`, minimum 32 bytes) with startup and runtime validation and no hardcoded fallback.
  - `DemoEventSeeder` is disabled by default (`matchIfMissing = false`). When explicitly enabled and no organizer account exists yet, `AEGIS_DEMO_ORGANIZER_PASSWORD` (minimum 12 characters) is required; existing organizer accounts are never modified or reset.
  - `BlockchainConfig` sanitizes RPC URLs before logging so only host (and optional port) appears in logs — API keys in paths/queries and URL credentials are never logged.
  - `SupabaseVerifier` requires explicit `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` configuration via environment variables or arguments, with no hardcoded host or project-reference defaults and redacted output.
- **Wallet Proof-of-Control:** EIP-191 `personal_sign` with expiring single-use DB-backed nonces (`wallet_challenges`).
- **Cryptographic QR Integrity:** HMAC-SHA256, constant-time comparison, 30s TTL, DB unique-key replay guard (`used_nonces`), and scheduled expired-nonce cleanup.
- **Database Integrity:** Flyway schema validation (`ddl-auto: validate`), unique constraints (`token_id`, `wallet_address`, `(event_id, user_id)`, `used_nonces.nonce`), `NUMERIC(78, 0)` wei precision, and pessimistic write locks for inventory/queue operations.
- **Frontend Bundle Hygiene:** Only public `VITE_API_URL` and `VITE_CONTRACT_ADDRESS` values are referenced in `frontend/src/`; no private keys or secrets are exposed to the browser bundle.

---

## Project Structure

```text
Aegis/
├── .gitignore
├── README.md
├── backend/
│   ├── .env.example
│   ├── mvnw / mvnw.cmd
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/aegis/
│       │   │   ├── AegisApplication.java
│       │   │   ├── auth/            # Auth & EIP-191 wallet linking, JWT, SecurityConfig
│       │   │   ├── blockchain/      # BlockchainConfig & Web3j BlockchainService
│       │   │   ├── common/          # Exceptions, SupabaseVerifier
│       │   │   ├── event/           # Event CRUD, on-chain registration, DemoEventSeeder
│       │   │   ├── resale/          # Resale marketplace & FIFO waitlist
│       │   │   ├── ticket/          # Primary purchase sync & My Tickets
│       │   │   ├── user/            # User entity & repository
│       │   │   └── verification/    # Dynamic QR, gate check-in, nonce cleanup
│       │   └── resources/
│       │       ├── application.yml
│       │       └── db/migration/    # Flyway V1–V8 SQL migrations
│       └── test/                    # Isolated JUnit 5 & Spring Boot tests (H2)
├── blockchain/
│   ├── .env.example
│   ├── hardhat.config.js
│   ├── package.json / package-lock.json
│   ├── contracts/AegisTicket.sol
│   ├── deployments/                 # Public deployment metadata
│   ├── scripts/                     # Deployment & authorization scripts
│   └── test/AegisTicket.test.js     # Hardhat test suite
├── docs/
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   └── SMART_CONTRACTS.md
└── frontend/
    ├── .env.example
    ├── package.json / package-lock.json
    ├── scripts/verify-abi.mjs       # Automated ABI drift check against compiled artifact
    ├── public/images/events/        # 14 SVG event poster assets
    └── src/
        ├── components/              # Auth, Events, Entry, Resale, Tickets, Wallet, Layout
        ├── context/                 # AuthContext, WalletContext
        ├── services/api.js          # Backend API client
        └── utils/contractAbi.js     # ethers.js v6 contract ABI & network constants
```

---

## Prerequisites & Installation

- **Java 21 LTS**
- **Node.js** & **npm**
- **PostgreSQL 15+** (local instance or Supabase managed PostgreSQL)
- **MetaMask** browser extension configured for Ethereum **Sepolia** testnet

---

## Environment Configuration

Copy each `.env.example` template to `.env` inside its respective directory and supply your own values:

- `backend/.env.example` → `backend/.env`
  - Required: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (≥32 bytes), `QR_SECRET_KEY` (≥32 bytes), `SEPOLIA_RPC_URL`, `SEPOLIA_CHAIN_ID`, `CONTRACT_ADDRESS`
  - Optional: `AEGIS_RELAYER_PRIVATE_KEY` (dedicated minimally funded testnet relayer only), `CORS_ALLOWED_ORIGINS`, `AEGIS_SEEDING_DEMO_EVENTS_ENABLED` (default `false`), `AEGIS_DEMO_ORGANIZER_EMAIL`, `AEGIS_DEMO_ORGANIZER_PASSWORD` (required ≥12 chars if seeding enabled and no organizer exists yet)
- `frontend/.env.example` → `frontend/.env`
  - `VITE_API_URL`, `VITE_CONTRACT_ADDRESS`, `VITE_SEPOLIA_CHAIN_ID`, `VITE_SEPOLIA_RPC_URL`
  - All `VITE_*` variables are exposed to the browser bundle — never put private keys or secrets here.
- `blockchain/.env.example` → `blockchain/.env`
  - `SEPOLIA_RPC_URL`, `DEPLOYER_PRIVATE_KEY` (testnet deployment scripts only), optional `ETHERSCAN_API_KEY`, `CONTRACT_ADDRESS`

All real `.env` files are excluded by `.gitignore`.

---

## Running the Platform

Run each component in its own terminal:

```bash
# 1. Blockchain (Hardhat)
cd blockchain
npm install
npx hardhat compile

# 2. Backend (Spring Boot)
cd ../backend
./mvnw spring-boot:run   # Windows: .\mvnw.cmd spring-boot:run

# 3. Frontend (Vite + React)
cd ../frontend
npm install
npm run dev
```

---

## Existing Sepolia Integration

- **Network:** Ethereum Sepolia testnet (Chain ID `11155111`)
- **Deployed Contract Address:** `0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b` (configure via `CONTRACT_ADDRESS` / `VITE_CONTRACT_ADDRESS`)
- **Note:** Primary minting integration has been verified on Sepolia in prior development; resale settlement, waitlist reassignment, and gate `markAsUsed` check-ins have been thoroughly validated on the local Hardhat EVM and mocked backend integration tests.

---

## Automated Testing

```bash
# Smart contract tests (local simulated Hardhat EVM)
cd blockchain && npx hardhat compile && npx hardhat test

# Backend unit & integration tests (isolated H2 in-memory PostgreSQL-compatibility mode)
cd backend && ./mvnw test   # Windows: .\mvnw.cmd test

# Frontend ABI drift check (requires `npx hardhat compile` in blockchain/ first) & production build
cd frontend && npm run verify:abi && npm run build
```

### Verified Test Results

| Suite | Result |
|---|---|
| **Backend (`.\mvnw.cmd test`)** | **195 tests run, 0 failures, 0 errors, 1 skipped** (`BUILD SUCCESS`) |
| **Smart Contracts (`npx hardhat test`)** | **55 passing (3s)** — 18 Solidity files compiled (`evm target: cancun`) |
| **Frontend ABI Check (`npm run verify:abi`)** | **33/33 entries verified** against compiled `AegisTicket.json` |
| **Frontend Production Build (`npm run build`)** | **Success** (`dist/` built cleanly in 7.52s) |

---

## Current Limitations & Future Enhancements

- **Testnet Gas & Relayer Requirement:** Relayer-managed reservation updates and gate check-ins require a funded testnet relayer wallet and RPC uptime. Migrating to an Ethereum Layer-2 rollup (Arbitrum/Base) would significantly lower gas fees.
- **Lazy Waitlist Expiry:** Reservation expiry is evaluated on-demand during API requests rather than by a background scheduler. Adding an explicit scheduler or worker queue is planned for production.
- **Online Gate Verification:** Gate check-in currently requires live connectivity to PostgreSQL and Sepolia RPC. Offline asymmetric verification is a planned enhancement.
- **Dev Tooling Advisories:** Remaining `npm audit` items are strictly development/build-time dependencies (`vite`/`esbuild` in frontend; Hardhat/toolbox transitive deps in blockchain) whose upstream fixes require breaking major-version upgrades (`vite@8`, `@nomicfoundation/hardhat-toolbox@7`, `hardhat@3`). They are not bundled into the production application runtime. For safe local development, keep the Vite dev server bound to localhost only (do not expose it with `--host` on untrusted networks) and never run untrusted build scripts.
