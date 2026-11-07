# Aegis

**A Blockchain-Powered Anti-Scalping Event Ticketing and Fair Resale Platform**

---

## Overview

Aegis is a university portfolio project that combines traditional web technologies with blockchain to solve the real-world problem of ticket scalping. It uses NFT-based tickets (ERC-721) on the Ethereum Sepolia testnet to guarantee ticket authenticity, enforce fair resale prices, and prevent duplicate entry at events.

### The Problem

Ticket scalping hurts genuine fans:
- Bots buy tickets in seconds and resell them at inflated prices.
- Buyers have no way to verify if a ticket is genuine.
- Duplicate or counterfeit tickets cause problems at the door.

### The Solution

Aegis solves these problems by:
- **Minting tickets as NFTs** — each ticket is a unique, verifiable token on the blockchain.
- **Enforcing resale price caps** — the smart contract prevents resale above a maximum price set by the organizer.
- **Using a FIFO waitlist** — when tickets are resold, the first person in the waitlist gets priority.
- **QR-based verification** — each ticket has a QR code that is verified against blockchain data at entry.
- **On-chain lifecycle tracking** — every ticket's history (minted → sold → transferred → used) is recorded immutably.

---

## Technology Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React, JavaScript, Vite, Tailwind CSS |
| **Backend** | Java 21, Spring Boot, Spring Security, Spring Data JPA, PostgreSQL, Flyway |
| **Blockchain** | Solidity, Hardhat, OpenZeppelin, ERC-721, Ethereum Sepolia Testnet |
| **Integration** | ethers.js, MetaMask |

---

## Architecture

Aegis follows a **three-layer architecture**:

```
┌─────────────────────────────────────────────────┐
│                   Frontend                      │
│         React + Vite + Tailwind CSS             │
│        (User Interface & MetaMask)              │
└──────────────────┬──────────────────────────────┘
                   │ REST API + ethers.js
┌──────────────────▼──────────────────────────────┐
│                   Backend                       │
│      Spring Boot Modular Monolith               │
│   (Auth, Events, Tickets, Resale, Verify)       │
│              + PostgreSQL                       │
└──────────────────┬──────────────────────────────┘
                   │ ethers / JSON-RPC
┌──────────────────▼──────────────────────────────┐
│                 Blockchain                      │
│    Solidity Smart Contract (ERC-721)            │
│         Ethereum Sepolia Testnet                │
└─────────────────────────────────────────────────┘
```

---

## Project Structure

```
Aegis/
├── backend/                  # Spring Boot application
│   └── src/
│       ├── main/
│       │   ├── java/com/aegis/
│       │   └── resources/
│       └── test/
├── frontend/                 # React + Vite application
│   └── src/
│       ├── components/
│       ├── pages/
│       ├── services/
│       └── context/
├── blockchain/               # Hardhat + Solidity
│   ├── contracts/
│   ├── scripts/
│   └── test/
├── docs/                     # Project documentation
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   └── SMART_CONTRACTS.md
└── README.md
```

---

## Key Features

### Blockchain Features
1. NFT-based ticket issuance using ERC-721
2. Organizer wallet authorization
3. On-chain event registration
4. Smart-contract-controlled ticket transfers
5. Smart-contract-enforced resale price restrictions
6. Official resale and FIFO waitlist
7. On-chain ticket lifecycle history
8. Blockchain-based ticket authenticity verification
9. On-chain ticket entry status and duplicate-entry prevention

### Application Features
1. User registration and login (JWT-based)
2. Event marketplace (browse and search events)
3. Organizer dashboard (create and manage events)
4. Ticket purchasing (with MetaMask integration)
5. Ticket resale (within smart contract price limits)
6. Waitlist management (FIFO queue for sold-out events)
7. QR-based ticket verification (entry scanning)

---

## Getting Started

### Prerequisites

- Java 21 (JDK)
- Node.js 18+ and npm
- PostgreSQL 15+
- MetaMask browser extension
- Git

### Quick Start

Detailed setup instructions will be added as the project is implemented. The general flow is:

1. Clone the repository
2. Set up PostgreSQL database
3. Configure environment variables
4. Start the backend (`./mvnw spring-boot:run`)
5. Deploy smart contracts to Sepolia (`npx hardhat run scripts/deploy.js --network sepolia`)
6. Start the frontend (`npm run dev`)

---

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — System design, module breakdown, and data flow
- [Database Design](docs/DATABASE_DESIGN.md) — Entity-relationship diagram and table definitions
- [Smart Contracts](docs/SMART_CONTRACTS.md) — Contract design, functions, and blockchain interactions

---

## Development Status

This project is under active development as a university portfolio project.

| Phase | Status |
|---|---|
| Project Setup & Architecture | ✅ Complete |
| Smart Contract Development | ⬜ Pending |
| Backend Implementation | ⬜ Pending |
| Frontend Implementation | ⬜ Pending |
| Integration & Testing | ⬜ Pending |
| Deployment | ⬜ Pending |

---

## License

This project is developed for educational purposes as part of a university Computer Science degree.

---

## Author

Solo-developed university portfolio project — Third Year Computer Science.
