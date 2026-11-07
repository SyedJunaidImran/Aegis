# Aegis — System Architecture

> This document describes the complete system architecture of Aegis. It is written in beginner-friendly language so that a third-year CS student can understand and explain every part.

---

## Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Three-Layer Design](#three-layer-design)
3. [Backend Module Design](#backend-module-design)
4. [Frontend Page & Component Structure](#frontend-page--component-structure)
5. [Blockchain Interaction Workflow](#blockchain-interaction-workflow)
6. [API Endpoint Plan](#api-endpoint-plan)
7. [Security Architecture](#security-architecture)
8. [Development & Dependency Requirements](#development--dependency-requirements)

---

## Architecture Overview

Aegis uses a **three-layer architecture** — each layer has a clear responsibility:

```
   ┌─────────────────────────────────────────────────────────┐
   │                      FRONTEND                           │
   │              React + Vite + Tailwind CSS                │
   │                                                         │
   │  • Renders the user interface                           │
   │  • Talks to the backend via REST API                    │
   │  • Talks to the blockchain via MetaMask + ethers.js     │
   └────────────────────────┬────────────────────────────────┘
                            │
              REST API (JSON over HTTP)
                            │
   ┌────────────────────────▼────────────────────────────────┐
   │                      BACKEND                            │
   │            Spring Boot Modular Monolith                 │
   │                                                         │
   │  • Handles authentication & authorization               │
   │  • Manages users, events, tickets, waitlists            │
   │  • Stores data in PostgreSQL                            │
   │  • Interacts with the blockchain via Web3j / ethers     │
   └───────────┬────────────────────────────┬────────────────┘
               │                            │
        PostgreSQL                   JSON-RPC (Sepolia)
               │                            │
   ┌───────────▼──────┐    ┌────────────────▼────────────────┐
   │    DATABASE      │    │          BLOCKCHAIN             │
   │   PostgreSQL     │    │    Solidity Smart Contract      │
   │                  │    │         (ERC-721)               │
   │  • User data     │    │                                 │
   │  • Event data    │    │  • Ticket NFTs                  │
   │  • Waitlists     │    │  • Ownership rules              │
   │  • App state     │    │  • Resale restrictions          │
   └──────────────────┘    │  • Entry validation             │
                           └─────────────────────────────────┘
```

### Why This Design?

- **Separation of concerns**: Each layer does one thing well.
- **The blockchain is NOT a database**: We only store what _must_ be trustless on-chain (ticket ownership, transfers, entry status). Everything else (user profiles, passwords, waitlists) stays in PostgreSQL where it's fast, cheap, and private.
- **Modular monolith**: The backend is one Spring Boot application, but internally it's organized into modules (auth, event, ticket, resale, verification). This is simpler than microservices but still well-organized.

---

## Three-Layer Design

### Layer 1: Frontend (React)

**What it does**: Everything the user sees and interacts with.

| Responsibility | How |
|---|---|
| Show pages (events, tickets, dashboard) | React Router |
| Style the UI | Tailwind CSS |
| Call the backend | Axios / fetch → REST API |
| Connect to MetaMask | ethers.js |
| Sign transactions | MetaMask popup → sends to Sepolia |

**Key principle**: The frontend never holds private keys or secrets. MetaMask handles all wallet operations in the user's browser.

### Layer 2: Backend (Spring Boot)

**What it does**: Business logic, data storage, and blockchain coordination.

| Responsibility | How |
|---|---|
| User registration & login | Spring Security + JWT |
| Event CRUD operations | Spring Data JPA + PostgreSQL |
| Ticket purchase coordination | Service layer + blockchain calls |
| Resale & waitlist management | Service layer + PostgreSQL |
| QR code generation | ZXing library |
| Blockchain event listening | Web3j (optional, for syncing) |

**Key principle**: The backend is the "source of truth" for application data. It coordinates between the user, the database, and the blockchain.

### Layer 3: Blockchain (Solidity on Sepolia)

**What it does**: Enforces trustless rules that no one — not even the platform owner — can cheat.

| Responsibility | How |
|---|---|
| Mint ticket NFTs | ERC-721 `mint()` |
| Track ticket ownership | ERC-721 `ownerOf()` |
| Enforce resale price caps | Custom modifier in contract |
| Record entry/scan status | Mapping in contract |
| Prevent duplicate entry | `require(!isUsed[tokenId])` |

**Key principle**: Once a rule is in the smart contract, it cannot be changed by anyone. This is why ticket authenticity and resale caps are on-chain — they're trustless guarantees.

---

## Backend Module Design

The Spring Boot application is organized into these modules (Java packages under `com.aegis`):

```
com.aegis
├── auth/                  # Authentication & authorization
│   ├── controller/        # Login, register, wallet-link endpoints
│   ├── service/           # JWT generation, password hashing, wallet verification
│   ├── dto/               # LoginRequest, RegisterRequest, AuthResponse
│   ├── entity/            # (uses User entity from user module)
│   └── security/          # JwtFilter, SecurityConfig
│
├── user/                  # User management
│   ├── controller/        # User profile endpoints
│   ├── service/           # User CRUD, wallet linking
│   ├── dto/               # UserDTO, WalletLinkRequest
│   ├── entity/            # User
│   └── repository/        # UserRepository
│
├── event/                 # Event management
│   ├── controller/        # Event CRUD, search, organizer endpoints
│   ├── service/           # Event creation, on-chain registration
│   ├── dto/               # EventDTO, CreateEventRequest
│   ├── entity/            # Event
│   └── repository/        # EventRepository
│
├── ticket/                # Ticket operations
│   ├── controller/        # Purchase, view tickets
│   ├── service/           # Minting coordination, ticket queries
│   ├── dto/               # TicketDTO, PurchaseRequest
│   ├── entity/            # Ticket
│   └── repository/        # TicketRepository
│
├── resale/                # Resale & waitlist
│   ├── controller/        # List for resale, buy resale, join waitlist
│   ├── service/           # Resale logic, waitlist FIFO
│   ├── dto/               # ResaleListingDTO, WaitlistDTO
│   ├── entity/            # ResaleListing, WaitlistEntry
│   └── repository/        # ResaleListingRepository, WaitlistEntryRepository
│
├── verification/          # Ticket verification & entry
│   ├── controller/        # QR scan, verify ticket
│   ├── service/           # QR generation, on-chain verification
│   └── dto/               # VerificationResult, QRPayload
│
├── blockchain/            # Blockchain interaction layer
│   ├── service/           # ContractService (calls smart contract)
│   ├── config/            # Web3 provider configuration
│   └── dto/               # BlockchainTransactionResult
│
└── common/                # Shared utilities
    ├── exception/         # Custom exceptions, global error handler
    ├── config/            # CORS, app-wide config
    └── util/              # Helpers
```

### Module Interaction Rules

1. **Controllers** only call their own module's **Service**.
2. **Services** can call other module's **Services** (e.g., `TicketService` calls `BlockchainService`).
3. **Repositories** are only used by their own module's **Service**.
4. The `blockchain` module is the ONLY module that talks to the smart contract.

---

## Frontend Page & Component Structure

```
src/
├── main.jsx                    # App entry point
├── App.jsx                     # Router setup
│
├── pages/                      # Full page components (one per route)
│   ├── HomePage.jsx            # Landing page with featured events
│   ├── LoginPage.jsx           # Login form
│   ├── RegisterPage.jsx        # Registration form
│   ├── EventsPage.jsx          # Event marketplace (browse/search)
│   ├── EventDetailPage.jsx     # Single event details + buy tickets
│   ├── MyTicketsPage.jsx       # User's owned tickets
│   ├── ResaleMarketPage.jsx    # Browse resale listings
│   ├── WaitlistPage.jsx        # User's waitlist entries
│   ├── OrganizerDashboard.jsx  # Organizer: create/manage events
│   ├── ScannerPage.jsx         # QR code scanner for entry
│   └── ProfilePage.jsx         # User profile + wallet link
│
├── components/                 # Reusable UI components
│   ├── layout/
│   │   ├── Navbar.jsx
│   │   ├── Footer.jsx
│   │   └── Layout.jsx
│   ├── events/
│   │   ├── EventCard.jsx
│   │   └── EventForm.jsx
│   ├── tickets/
│   │   ├── TicketCard.jsx
│   │   └── QRCodeDisplay.jsx
│   ├── resale/
│   │   ├── ResaleListingCard.jsx
│   │   └── ResaleForm.jsx
│   ├── common/
│   │   ├── Button.jsx
│   │   ├── Modal.jsx
│   │   ├── LoadingSpinner.jsx
│   │   └── Alert.jsx
│   └── wallet/
│       ├── ConnectWallet.jsx
│       └── WalletStatus.jsx
│
├── services/                   # API and blockchain calls
│   ├── api.js                  # Axios instance + interceptors
│   ├── authService.js          # Login, register, token management
│   ├── eventService.js         # Event CRUD API calls
│   ├── ticketService.js        # Ticket API calls
│   ├── resaleService.js        # Resale API calls
│   └── blockchainService.js    # ethers.js contract interactions
│
├── context/                    # React Context providers
│   ├── AuthContext.jsx         # Auth state (user, token, role)
│   └── WalletContext.jsx       # Wallet connection state
│
├── hooks/                      # Custom React hooks
│   ├── useAuth.js
│   └── useWallet.js
│
└── utils/                      # Helper functions
    ├── constants.js            # API URLs, contract addresses
    └── formatters.js           # Date, price, address formatting
```

### Page Routing Plan

| Route | Page | Auth Required? | Description |
|---|---|---|---|
| `/` | HomePage | No | Landing page |
| `/login` | LoginPage | No | User login |
| `/register` | RegisterPage | No | User registration |
| `/events` | EventsPage | No | Browse events |
| `/events/:id` | EventDetailPage | No | Event details + buy |
| `/my-tickets` | MyTicketsPage | Yes | User's tickets |
| `/resale` | ResaleMarketPage | No | Resale marketplace |
| `/waitlist` | WaitlistPage | Yes | User's waitlist entries |
| `/organizer` | OrganizerDashboard | Yes (Organizer) | Manage events |
| `/scanner` | ScannerPage | Yes (Organizer) | Scan tickets |
| `/profile` | ProfilePage | Yes | Profile & wallet |

---

## Blockchain Interaction Workflow

### How the Three Layers Work Together

Here's what happens step-by-step when a user buys a ticket:

```
  User clicks            Frontend sends         Backend validates
  "Buy Ticket"    →      purchase request   →   & prepares data
  in browser              to backend API         (checks seat available,
                                                  user authenticated)
       │
       │                                              │
       ▼                                              ▼
  MetaMask pops up  ←─────────────────────  Backend returns transaction
  asking user to                             data (contract address,
  confirm & sign                             function to call, params)
       │
       │
       ▼
  Signed transaction  ──────────────────→  Ethereum Sepolia Network
  sent to blockchain                       processes transaction
       │
       │
       ▼
  Transaction confirmed  ──────────────→  Backend listens for event
  on blockchain                            or frontend notifies backend
       │                                   with transaction hash
       ▼
  Backend updates PostgreSQL
  (links ticket record to NFT token ID)
```

### Key Blockchain Interactions

| Action | Who Initiates | What Happens On-Chain |
|---|---|---|
| Register Event | Organizer (via backend) | `registerEvent(eventId, maxTickets, price, maxResalePrice)` |
| Mint/Buy Ticket | Buyer (via MetaMask) | `mintTicket(eventId)` → ERC-721 token minted to buyer |
| List for Resale | Seller (via MetaMask) | `listForResale(tokenId, price)` → validates price ≤ max |
| Buy Resale Ticket | Buyer (via MetaMask) | `buyResaleTicket(tokenId)` → transfers NFT + payment |
| Verify Ticket | Organizer (via backend) | `verifyTicket(tokenId)` → returns owner + used status |
| Mark as Used | Organizer (via backend) | `markAsUsed(tokenId)` → prevents re-entry |

### Wallet Signature Verification

When a user links their wallet to their Aegis account:
1. Backend generates a random nonce (challenge message).
2. Frontend asks MetaMask to sign this nonce.
3. User signs in MetaMask (no transaction, just a signature).
4. Frontend sends the signature to the backend.
5. Backend recovers the wallet address from the signature.
6. If it matches the claimed address, the wallet is linked.

This proves the user owns the wallet **without ever seeing their private key**.

---

## API Endpoint Plan

### Authentication

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/register` | Register new user |
| POST | `/api/auth/login` | Login (returns JWT) |
| POST | `/api/auth/wallet/nonce` | Get nonce for wallet signature |
| POST | `/api/auth/wallet/verify` | Verify wallet signature & link |

### Users

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/users/me` | Get current user profile |
| PUT | `/api/users/me` | Update profile |

### Events

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/events` | List all events (with search/filter) |
| GET | `/api/events/{id}` | Get event details |
| POST | `/api/events` | Create event (Organizer only) |
| PUT | `/api/events/{id}` | Update event (Organizer only) |
| GET | `/api/events/organizer` | List organizer's own events |

### Tickets

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/tickets/purchase` | Initiate ticket purchase |
| GET | `/api/tickets/my-tickets` | Get user's tickets |
| GET | `/api/tickets/{id}` | Get ticket details |
| GET | `/api/tickets/{id}/qr` | Get QR code for ticket |
| POST | `/api/tickets/confirm` | Confirm purchase (after blockchain tx) |

### Resale

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/resale/list` | List ticket for resale |
| GET | `/api/resale/listings` | Browse resale listings |
| POST | `/api/resale/buy` | Buy a resale ticket |
| DELETE | `/api/resale/{id}` | Cancel resale listing |

### Waitlist

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/waitlist/join` | Join waitlist for an event |
| GET | `/api/waitlist/my-entries` | Get user's waitlist entries |
| DELETE | `/api/waitlist/{id}` | Leave waitlist |

### Verification

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/verify/scan` | Verify ticket by QR data |
| POST | `/api/verify/mark-used` | Mark ticket as used (entry) |
| GET | `/api/verify/status/{tokenId}` | Check ticket on-chain status |

---

## Security Architecture

### Authentication Flow

```
  User              Frontend           Backend              Database
   │                   │                  │                     │
   │  Login (email,    │                  │                     │
   │  password)        │                  │                     │
   │──────────────────>│  POST /login     │                     │
   │                   │─────────────────>│  Verify password    │
   │                   │                  │────────────────────>│
   │                   │                  │<────────────────────│
   │                   │  JWT token       │                     │
   │                   │<─────────────────│                     │
   │  Store token      │                  │                     │
   │  in memory        │                  │                     │
   │<──────────────────│                  │                     │
   │                   │                  │                     │
   │  Later requests   │                  │                     │
   │──────────────────>│  Authorization:  │                     │
   │                   │  Bearer <JWT>    │                     │
   │                   │─────────────────>│  Validate JWT       │
   │                   │                  │  Extract user       │
   │                   │  Response        │                     │
   │                   │<─────────────────│                     │
```

### Security Rules

1. **Passwords**: BCrypt hashed, never stored in plain text.
2. **JWT tokens**: Short-lived (e.g., 24 hours), stored in memory (not localStorage for XSS safety — though localStorage is acceptable for a portfolio project).
3. **Private keys**: NEVER stored by the application. MetaMask handles all signing.
4. **Wallet verification**: Uses cryptographic signature verification (EIP-191).
5. **Role-based access**: Users have roles (USER, ORGANIZER, ADMIN) checked by Spring Security.
6. **CORS**: Configured to allow only the frontend origin.
7. **Environment variables**: All secrets (DB password, JWT secret, RPC URL) in `.env` files, never committed.

---

## Development & Dependency Requirements

### Required Software

| Tool | Version | Purpose |
|---|---|---|
| Java JDK | 21 | Backend runtime |
| Maven | 3.9+ | Backend build tool (Maven Wrapper included) |
| Node.js | 18+ | Frontend & blockchain tooling |
| npm | 9+ | Package management |
| PostgreSQL | 15+ | Application database |
| Git | 2.40+ | Version control |
| MetaMask | Latest | Browser wallet extension |

### Backend Dependencies (Maven)

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-web` | REST API |
| `spring-boot-starter-security` | Authentication & authorization |
| `spring-boot-starter-data-jpa` | Database ORM |
| `spring-boot-starter-validation` | Request validation |
| `postgresql` | PostgreSQL JDBC driver |
| `flyway-core` | Database migrations |
| `jjwt` | JWT token handling |
| `web3j` | Java Ethereum client (blockchain calls) |
| `zxing` | QR code generation |
| `lombok` | Boilerplate reduction |
| `spring-boot-starter-test` | Testing |

### Frontend Dependencies (npm)

| Dependency | Purpose |
|---|---|
| `react` + `react-dom` | UI framework |
| `react-router-dom` | Client-side routing |
| `axios` | HTTP client |
| `ethers` | Blockchain interaction |
| `tailwindcss` | Utility-first CSS |
| `react-qr-code` | QR code display |
| `html5-qrcode` | QR code scanning |
| `react-hot-toast` | Toast notifications |

### Blockchain Dependencies (npm — Hardhat project)

| Dependency | Purpose |
|---|---|
| `hardhat` | Smart contract development framework |
| `@openzeppelin/contracts` | ERC-721 base contracts |
| `@nomicfoundation/hardhat-toolbox` | Testing + deployment utilities |
| `dotenv` | Environment variable management |

### Environment Variables Needed

```env
# Backend (.env or application.yml)
DB_URL=jdbc:postgresql://localhost:5432/aegis
DB_USERNAME=aegis_user
DB_PASSWORD=<your-password>
JWT_SECRET=<random-256-bit-secret>
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-key>
CONTRACT_ADDRESS=<deployed-contract-address>

# Blockchain (blockchain/.env)
SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-key>
DEPLOYER_PRIVATE_KEY=<deployer-wallet-private-key>

# Frontend (.env)
VITE_API_URL=http://localhost:8080/api
VITE_CONTRACT_ADDRESS=<deployed-contract-address>
VITE_SEPOLIA_RPC_URL=https://sepolia.infura.io/v3/<your-key>
```

> **Security reminder**: Never commit `.env` files to Git. They are already listed in `.gitignore`.
