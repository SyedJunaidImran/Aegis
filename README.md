# Aegis

**A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform**

---

## Overview

Aegis is a university portfolio project designed and built by a third-year Computer Science student. It solves the real-world problem of ticket scalping by combining a robust Spring Boot modular monolith with ERC-721 NFT smart contracts deployed on the Ethereum Sepolia testnet.

Aegis guarantees ticket authenticity, strictly enforces an original face-value resale price limit directly on-chain, coordinates a fair loop-free FIFO waitlist, and prevents duplicate venue entry using cryptographically secured dynamic QR codes and on-chain entry tracking.

### The Problem

Traditional event ticketing is plagued by unfair practices:
- **Scalper Bots**: Bots purchase bulk tickets within seconds of release and resell them at 3x–10x markup on secondary markets.
- **Counterfeit Tickets**: Buyers have no verifiable way to confirm if a digital or PDF ticket is legitimate before arriving at the venue.
- **Double Entry Fraud**: Duplicated barcodes and screenshots allow multiple people to attempt entry with the same ticket.

### The Aegis Solution

1. **NFT-Based Tickets**: Every ticket is an ERC-721 token minted on Ethereum Sepolia, providing transparent, tamper-proof proof of ownership.
2. **On-Chain Face-Value Resale Cap**: The smart contract mathematically prohibits any ticket from being listed or resold above its original primary issuance price (`resalePrice <= originalTicketPrice`). Scalping for profit is fundamentally impossible.
3. **Smart-Contract-Controlled Transfers**: Unrestricted peer-to-peer transfers are blocked in the ERC-721 `_update` hook. Tickets can only change ownership through the official smart contract resale mechanism, preventing off-platform black-market trades.
4. **Loop-Free FIFO Waitlist**: Sold-out events queue buyers in a relational waitlist. Resale tickets grant exclusive purchase priority to the next eligible buyer via $O(1)$ on-chain reservations, avoiding dangerous unbounded loops.
5. **Cryptographic Dynamic QR Verification**: Entry tickets generate dynamic, HMAC-SHA256 signed QR codes with off-chain secrets. Once scanned at the door, the ticket is permanently recorded as used on-chain, preventing duplicate entry.

---

## Approved Technology Stack & Hosting

| Layer | Technology | Hosting Platform | Notes |
|---|---|---|---|
| **Frontend** | React, JavaScript, Vite, Tailwind CSS | **Vercel** | SPA client; pure JavaScript (no TypeScript) |
| **Backend** | Java 21, Spring Boot 3.x, Spring Security, Spring Data JPA, Flyway | **Render** | Modular monolith web service; no Node.js backend |
| **Database** | PostgreSQL 15+ | **Supabase** | Managed PostgreSQL instance accessed strictly via standard JDBC |
| **Blockchain** | Solidity (^0.8.20), Hardhat, OpenZeppelin ERC-721 | **Ethereum Sepolia Testnet** | Decentralized, immutable trust layer |
| **Integration** | ethers.js v6 (frontend), Web3j (backend) | Browser / Server | ethers.js signs user txs; Web3j verifies receipts & reconciles state |

> [!IMPORTANT]
> **Strict Architectural Boundaries**:
> - **Blockchain Role Division**: ethers.js handles client-side MetaMask connections and user transactions; Web3j handles backend blockchain reads and receipt verification; Solidity smart contracts remain the single authority for ownership, resale limits, and entry status.
> - **Supabase**: Used **ONLY** as a managed PostgreSQL database over standard JDBC (`jdbc:postgresql://...`). We do **NOT** use Supabase Auth, Supabase Edge Functions, or Supabase client libraries/APIs.
> - **No Node.js Backend**: Node.js and npm are used exclusively as local build tools for Hardhat and Vite. Spring Boot is the single application backend.
> - **No TypeScript**: The frontend is written purely in standard JavaScript (ES6+).
> - **No Unnecessary Complexity**: No DAO governance, staking tokens, AI, multi-chain bridges, or microservices.

---

## 10 Mandatory Blockchain Features

Aegis implements 10 core blockchain capabilities within its smart contract:

1. **ERC-721 NFT Ticket Issuance**: Tickets are uniquely minted non-fungible tokens with verifiable token IDs.
2. **On-Chain Event Registration**: Authorized organizers register events with ticket capacity and immutable face-value pricing on-chain.
3. **Organizer Wallet Authorization**: Smart contract access control (`onlyOwner`) ensures only approved organizer wallets can create events and validate ticket entry.
4. **Smart-Contract-Controlled Ticket Transfers**: Standard OpenZeppelin `transferFrom` functions are blocked in `_update` to prevent off-platform secondary scalping.
5. **Smart-Contract-Enforced Original Face-Value Resale Limit**: Resale price cannot exceed the original ticket issue price (`resalePrice <= ticketPrice`), eliminating ticket scalping by mathematical rule.
6. **Official Ticket Resale Mechanism**: Built-in smart contract functions govern the fair resale lifecycle.
7. **FIFO Waitlist Allocation**: Loop-free $O(1)$ on-chain reservation guarantees priority access for the next eligible waitlist buyer without unbounded gas consumption.
8. **On-Chain Ticket Lifecycle History**: Full immutable history of each ticket (Minted $\to$ Listed $\to$ Resold $\to$ Used).
9. **Blockchain-Based Ticket Authenticity Verification**: Instant public verification of ticket validity and genuine ownership directly from the Sepolia network.
10. **On-Chain Ticket Entry Status & Duplicate-Entry Prevention**: Permanent one-way `isUsed` state flag prevents ticket reuse or double entry.

---

## Database & Blockchain Consistency

> **Core Principle**: A database transaction cannot roll back an already-confirmed blockchain transaction.
> Never mark a ticket as successfully purchased (`CONFIRMED`) merely because a transaction was submitted.

### Explicit Lifecycle States:
- **`PENDING`**: Reservation lock active (10 minutes) while waiting for user to sign and mine transaction.
- **`CONFIRMED`**: Web3j independently queried Sepolia, verified receipt status `0x1`, and extracted `tokenId`.
- **`FAILED`**: User rejected MetaMask prompt or transaction reverted on-chain. Quota unlocked.
- **`EXPIRED`**: 10-minute reservation elapsed without confirmation. Background worker returns slot to event quota.

---

## Repository Structure

```
Aegis/
├── backend/                  # Java 21 & Spring Boot Modular Monolith (Render)
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/aegis/
│   │   │   │   ├── auth/           # JWT & wallet signature authentication
│   │   │   │   ├── user/           # User management & profiles
│   │   │   │   ├── event/          # Event creation & discovery
│   │   │   │   ├── ticket/         # Purchasing & Web3j state reconciliation
│   │   │   │   ├── resale/         # Official resale & FIFO waitlist
│   │   │   │   ├── verification/   # Dynamic HMAC QR verification & entry
│   │   │   │   ├── blockchain/     # Web3j Sepolia client & contract service
│   │   │   │   └── common/         # Global exceptions, security & configs
│   │   │   └── resources/
│   │   │       ├── db/migration/   # Flyway versioned SQL migrations
│   │   │       └── application.yml # Spring Boot configuration
│   │   └── test/
│   ├── .env.example          # Backend environment template (Supabase DB, RPC)
│   └── pom.xml               # Maven configuration
│
├── frontend/                 # React + JavaScript + Vite SPA (Vercel)
│   ├── public/
│   ├── src/
│   │   ├── components/       # Reusable UI components (events, tickets, wallet)
│   │   ├── context/          # AuthContext & WalletContext
│   │   ├── hooks/            # useAuth, useWallet custom hooks
│   │   ├── pages/            # 11 application views
│   │   ├── services/         # Axios REST client & ethers.js contract service
│   │   └── utils/            # Formatters, constants, and ABIs
│   ├── .env.example          # Frontend environment template
│   ├── index.html
│   ├── package.json
│   └── vite.config.js
│
├── blockchain/               # Solidity & Hardhat (Sepolia Testnet)
│   ├── contracts/            # AegisTicket.sol (ERC-721 + anti-scalping)
│   ├── scripts/              # deploy.js & verification scripts
│   ├── test/                 # Hardhat Mocha/Chai automated tests
│   ├── .env.example          # Hardhat environment template (RPC URL, private key)
│   ├── hardhat.config.js
│   └── package.json
│
├── docs/                     # Project Documentation
│   ├── ARCHITECTURE.md       # Comprehensive system architecture & workflows
│   ├── DATABASE_DESIGN.md    # Supabase PostgreSQL schema, ERD, and Flyway strategy
│   └── SMART_CONTRACTS.md    # Smart contract specification, methods, & tests
│
└── README.md
```

---

## Documentation Links

- [System Architecture](docs/ARCHITECTURE.md) — Detailed design, security model, consistency/failure handling, and API endpoints.
- [Database Design](docs/DATABASE_DESIGN.md) — Supabase PostgreSQL schema, JPA mappings, and Flyway migration scripts.
- [Smart Contract Design](docs/SMART_CONTRACTS.md) — `AegisTicket.sol` architecture, functions, access control, and Hardhat test suite.

---

## Development Status

| Phase | Milestone | Status |
|---|---|---|
| **Phase 0** | Architecture, Database Design, & Repo Foundation | ✅ Complete |
| **Phase 0.5**| Final Architectural Clarifications (Consistency, QR, Transfers, Waitlist) | ✅ Complete |
| **Phase 1** | Smart Contract Development, Hardhat Tests & Sepolia Prep | ⏳ Awaiting Approval |
| **Phase 2** | Spring Boot Backend Setup, Supabase DB & Flyway Migrations | ⬜ Pending |
| **Phase 3** | Backend Features (Auth, Events, Tickets, Resale, QR Verify) | ⬜ Pending |
| **Phase 4** | React Frontend Implementation & MetaMask Integration | ⬜ Pending |
| **Phase 5** | End-to-End Integration, Deployment (Vercel & Render) & Testing | ⬜ Pending |

---

## Author

Solo-developed university portfolio project by a third-year Computer Science & Engineering student.
