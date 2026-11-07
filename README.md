# Aegis

**A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform**

---

## Overview

Aegis is a university portfolio project designed and built by a third-year Computer Science student. It solves the real-world problem of ticket scalping by combining a robust Spring Boot modular monolith with ERC-721 NFT smart contracts deployed on the Ethereum Sepolia testnet.

Aegis guarantees ticket authenticity, strictly enforces an original face-value resale price limit directly on-chain, coordinates a fair FIFO waitlist, and prevents duplicate venue entry using cryptographically secured QR codes and on-chain entry tracking.

### The Problem

Traditional event ticketing is plagued by unfair practices:
- **Scalper Bots**: Bots purchase bulk tickets within seconds of release and resell them at 3x–10x markup on secondary markets.
- **Counterfeit Tickets**: Buyers have no verifiable way to confirm if a digital or PDF ticket is legitimate before arriving at the venue.
- **Double Entry Fraud**: Duplicated barcodes and screenshots allow multiple people to attempt entry with the same ticket.

### The Aegis Solution

1. **NFT-Based Tickets**: Every ticket is an ERC-721 token minted on the Ethereum Sepolia blockchain, providing transparent, tamper-proof proof of ownership.
2. **On-Chain Face-Value Resale Cap**: The smart contract mathematically prohibits any ticket from being listed or resold above its original primary issuance price (`resalePrice <= originalTicketPrice`). Scalping for profit is fundamentally impossible.
3. **Smart-Contract-Controlled Transfers**: Unrestricted peer-to-peer transfers are blocked on-chain. Tickets can only change ownership through the official smart contract resale mechanism, preventing off-platform black-market trades.
4. **FIFO Waitlist Allocation**: When an event sells out, genuine buyers join a First-In, First-Out (FIFO) waitlist. When a ticket is listed for resale, waitlist members receive priority allocation.
5. **Cryptographic QR Verification**: Entry tickets generate dynamic, HMAC-signed QR codes with off-chain secrets. Once scanned at the door, the ticket is permanently recorded as used on-chain, preventing duplicate entry.

---

## Approved Technology Stack & Hosting

| Layer | Technology | Hosting Platform | Notes |
|---|---|---|---|
| **Frontend** | React, JavaScript, Vite, Tailwind CSS | **Vercel** | SPA client; no TypeScript; pure JavaScript |
| **Backend** | Java 21, Spring Boot 3.x, Spring Security, Spring Data JPA, Flyway | **Render** | Modular monolith web service; no Node.js backend |
| **Database** | PostgreSQL | **Supabase** | Managed PostgreSQL instance accessed strictly via standard JDBC |
| **Blockchain** | Solidity (^0.8.20), Hardhat, OpenZeppelin ERC-721 | **Ethereum Sepolia Testnet** | Decentralized, immutable trust layer |
| **Web3 Integration** | ethers.js v6, MetaMask | Browser Extension | Client-side wallet connection & transaction signing |

> [!IMPORTANT]
> **Strict Architectural Boundaries**:
> - **Supabase**: Used **ONLY** as a managed PostgreSQL database over standard JDBC (`jdbc:postgresql://...`). We do **NOT** use Supabase Auth, Supabase Edge Functions, or Supabase client libraries/APIs.
> - **No Node.js Backend**: Node.js and npm are used exclusively as local build tools for Hardhat and Vite. Spring Boot is the single application backend.
> - **No TypeScript**: The frontend is written purely in standard JavaScript (ES6+).
> - **No Unnecessary Complexity**: No DAO governance, staking tokens, AI, multi-chain bridges, or microservices.

---

## Architecture

Aegis follows a clean **three-layer architecture**:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        FRONTEND (Vercel)                               │
│                   React + JavaScript + Vite + Tailwind                 │
│                                                                        │
│    • Public Marketplace & Event Discovery                              │
│    • Organizer Management Dashboard                                    │
│    • User Ticket Wallet & Dynamic QR Code Display                      │
│    • MetaMask Integration via ethers.js (Transaction Signing)          │
└───────────────────┬──────────────────────────────────┬─────────────────┘
                    │ REST API (JWT Authenticated)      │
                    │                                  │ Web3 JSON-RPC
┌───────────────────▼──────────────────────────┐       │ (User signed txs)
│            BACKEND (Render)                  │       │
│      Spring Boot Modular Monolith            │       │
│                                              │       │
│   • Auth & Wallet Signature Verification     │       │
│   • Event & Ticket Management                │       │
│   • FIFO Waitlist Coordination               │       │
│   • Dynamic HMAC QR Secret Generation        │       │
│   • Web3j Sepolia Sync & Reconciliation      │       │
└───────────────────┬──────────────────────────┘       │
                    │ Standard JDBC                    │
                    │ Connection                       │
┌───────────────────▼──────────────┐       ┌───────────▼─────────────────┐
│     DATABASE (Supabase)          │       │    BLOCKCHAIN (Sepolia)     │
│     Managed PostgreSQL           │       │    AegisTicket.sol (ERC-721)│
│                                  │       │                             │
│  • Users, Profiles, Roles        │       │  • NFT Ticket Issuance      │
│  • Event Metadata & Venue Details│       │  • On-Chain Event Registry  │
│  • Resale & Waitlist State       │       │  • Face-Value Price Cap     │
│  • Flyway Versioned Migrations   │       │  • Entry Status (isUsed)    │
└──────────────────────────────────┘       └─────────────────────────────┘
```

---

## 10 Mandatory Blockchain Features

Aegis implements 10 core blockchain capabilities within its smart contract:

1. **ERC-721 NFT Ticket Issuance**: Tickets are uniquely minted non-fungible tokens with verifiable token IDs.
2. **On-Chain Event Registration**: Authorized organizers register events with ticket capacity and immutable face-value pricing on-chain.
3. **Organizer Wallet Authorization**: Smart contract access control ensures only approved organizer wallets can create events and validate ticket entry.
4. **Smart-Contract-Controlled Ticket Transfers**: Standard unrestricted `transferFrom` functions are blocked to prevent off-platform secondary scalping.
5. **Smart-Contract-Enforced Original Face-Value Resale Limit**: Resale price cannot exceed the original ticket issue price (`resalePrice <= ticketPrice`), eliminating ticket scalping by mathematical rule.
6. **Official Ticket Resale Mechanism**: Built-in smart contract functions govern the fair resale lifecycle.
7. **FIFO Waitlist Allocation**: Backend queue guarantees first-in, first-out access for sold-out events when resale tickets appear.
8. **On-Chain Ticket Lifecycle History**: Full immutable history of each ticket (Minted → Listed → Resold → Used).
9. **Blockchain-Based Ticket Authenticity Verification**: Instant public verification of ticket validity and genuine ownership directly from the Sepolia network.
10. **On-Chain Ticket Entry Status & Duplicate-Entry Prevention**: Permanent one-way `isUsed` state flag prevents ticket reuse or double entry.

---

## Repository Structure

```
Aegis/
├── backend/                  # Java 21 & Spring Boot Modular Monolith
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/aegis/
│   │   │   │   ├── auth/           # JWT & wallet signature authentication
│   │   │   │   ├── user/           # User management
│   │   │   │   ├── event/          # Event creation & discovery
│   │   │   │   ├── ticket/         # Purchasing & minting coordination
│   │   │   │   ├── resale/         # Official resale & FIFO waitlist
│   │   │   │   ├── verification/   # Dynamic HMAC QR verification & entry
│   │   │   │   ├── blockchain/     # Web3j Sepolia client & reconciliation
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

## Getting Started

### Prerequisites

- **Java JDK 21**
- **Node.js 18+ & npm** (for Vite & Hardhat)
- **Supabase Account** (free tier PostgreSQL database)
- **MetaMask Browser Extension** (configured for Ethereum Sepolia Testnet)
- **Git**

### Quick Setup

1. **Clone the repository**:
   ```bash
   git clone <repo-url>
   cd Aegis
   ```

2. **Configure Database**:
   - Create a free project on [Supabase](https://supabase.com).
   - Retrieve your PostgreSQL JDBC URL and credentials from Project Settings > Database.
   - Populate `backend/.env` with your Supabase credentials.

3. **Deploy Smart Contracts**:
   - Add your Sepolia RPC URL (Infura/Alchemy) and deployer wallet private key in `blockchain/.env`.
   - Run local tests: `cd blockchain && npx hardhat test`
   - Deploy to Sepolia: `npx hardhat run scripts/deploy.js --network sepolia`
   - Copy the deployed contract address to `backend/.env` and `frontend/.env`.

4. **Run Backend**:
   - From `backend/`: `./mvnw spring-boot:run` (or run in IntelliJ IDEA/VS Code).

5. **Run Frontend**:
   - From `frontend/`: `npm install && npm run dev`

---

## Development Status

| Phase | Milestone | Status |
|---|---|---|
| **Phase 0** | Architecture, Database Design, & Repo Foundation | ✅ Complete |
| **Phase 1** | Smart Contract Development, Hardhat Tests & Sepolia Prep | ⏳ Up Next |
| **Phase 2** | Spring Boot Backend Setup, Supabase DB & Flyway Migrations | ⬜ Pending |
| **Phase 3** | Backend Features (Auth, Events, Tickets, Resale, QR Verify) | ⬜ Pending |
| **Phase 4** | React Frontend Implementation & MetaMask Integration | ⬜ Pending |
| **Phase 5** | End-to-End Integration, Deployment (Vercel & Render) & Testing | ⬜ Pending |

---

## Author

Solo-developed university portfolio project by a third-year Computer Science & Engineering student.
