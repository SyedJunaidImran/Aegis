<h1 align="center">AEGIS</h1>

<h3 align="center">Blockchain-Powered Anti-Scalping Event Ticketing & Fair Resale Platform</h3>

<p align="center">
  <img src="https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring_Boot-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/React-20232A?style=for-the-badge&logo=react&logoColor=61DAFB" alt="React" />
  <img src="https://img.shields.io/badge/PostgreSQL-316192?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Solidity-363636?style=for-the-badge&logo=solidity&logoColor=white" alt="Solidity" />
  <img src="https://img.shields.io/badge/Ethereum-3C3C3D?style=for-the-badge&logo=ethereum&logoColor=white" alt="Ethereum" />
  <img src="https://img.shields.io/badge/Hardhat-FFF100?style=for-the-badge&logo=ethereum&logoColor=black" alt="Hardhat" />
</p>

<p align="center">
  <a href="#overview">Overview</a> •
  <a href="#application-preview">Screenshots</a> •
  <a href="#key-features">Features</a> •
  <a href="#system-architecture">Architecture</a> •
  <a href="#getting-started">Installation</a> •
  <a href="#testing">Testing</a>
</p>

<p align="center">
  <a href="https://sepolia.etherscan.io/address/0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b">
    <img src="https://img.shields.io/badge/View_Smart_Contract-Etherscan-627EEA?style=flat-square&logo=ethereum&logoColor=white" alt="View Smart Contract on Etherscan" />
  </a>
  <img src="https://img.shields.io/badge/Network-Sepolia-845EF7?style=flat-square" alt="Sepolia Network" />
  <img src="https://img.shields.io/badge/Token_Standard-ERC--721-blue?style=flat-square" alt="ERC-721 Token Standard" />
  <img src="https://img.shields.io/badge/Tests_Passed-249-success?style=flat-square" alt="249 Tests Passed" />
</p>

---

<p align="center">
  <a href="docs/screenshots/landing-page.png">
    <img src="docs/screenshots/landing-page.png" alt="AEGIS Landing Page — Anti-Scalping ERC-721 Event Ticketing Platform" width="100%" />
  </a>
</p>

## Overview

AEGIS is a full-stack blockchain-powered event ticketing platform designed to combat ticket scalping, unauthorized resale, counterfeit tickets and duplicate event entry.

Every ticket is represented as a unique **ERC-721 NFT** on Ethereum, providing independently verifiable ownership. Smart contracts enforce resale price restrictions and buyer reservations, while a Spring Boot backend manages authentication, event management, FIFO waitlisting and dynamic QR-based admission.

AEGIS combines blockchain-based ownership verification with conventional backend engineering to deliver a fair and transparent ticketing experience.

> **The core idea:** A ticket purchased for 0.0001 ETH cannot be listed for resale through AEGIS at even 1 wei above its original face value.

### Project Highlights

| | |
|---|---|
| **Architecture** | Full-stack hybrid Web3 application |
| **Backend** | Java 21 and Spring Boot |
| **Frontend** | React, Vite and Tailwind CSS |
| **Blockchain** | Ethereum Sepolia |
| **Token Standard** | ERC-721 |
| **Database** | PostgreSQL via Supabase |
| **Automated Tests** | 249 passed |
| **ABI Compatibility** | 33/33 entries verified |

---

## Application Preview

<p align="center">
  <em>Screenshots captured from an isolated local demo environment using simulated fixtures, placeholder wallet addresses, and a non-usable placeholder QR code.</em>
</p>

<table>
  <tr>
    <td align="center" width="50%">
      <h4>Event Marketplace</h4>
      <a href="docs/screenshots/event-marketplace.png">
        <img src="docs/screenshots/event-marketplace.png" alt="AEGIS Event Marketplace showing categorized events with on-chain ticket availability and ETH prices" width="100%" />
      </a>
    </td>
    <td align="center" width="50%">
      <h4>Event Details &amp; Booking</h4>
      <a href="docs/screenshots/event-details.png">
        <img src="docs/screenshots/event-details.png" alt="AEGIS Event Details page with ERC-721 booking panel and anti-scalping guarantees" width="100%" />
      </a>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <h4>Organizer Dashboard</h4>
      <a href="docs/screenshots/organizer-dashboard.png">
        <img src="docs/screenshots/organizer-dashboard.png" alt="AEGIS Organizer Dashboard displaying event metrics, sales trajectory chart, and event table" width="100%" />
      </a>
    </td>
    <td align="center" width="50%">
      <h4>My Tickets &amp; NFT Ownership</h4>
      <a href="docs/screenshots/my-tickets.png">
        <img src="docs/screenshots/my-tickets.png" alt="AEGIS My Tickets vault showing confirmed and resale-listed ERC-721 passes" width="100%" />
      </a>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <h4>Official Resale Marketplace</h4>
      <a href="docs/screenshots/resale-marketplace.png">
        <img src="docs/screenshots/resale-marketplace.png" alt="AEGIS Official Resale Marketplace enforcing face-value price caps and waitlist reservations" width="100%" />
      </a>
    </td>
    <td align="center" width="50%">
      <h4>FIFO Waitlist</h4>
      <a href="docs/screenshots/fifo-waitlist.png">
        <img src="docs/screenshots/fifo-waitlist.png" alt="AEGIS FIFO Waitlist showing active queue position #1 OFFERED and position #3 WAITING" width="100%" />
      </a>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <h4>Dynamic QR Ticket <em>(Non-Usable Demo)</em></h4>
      <a href="docs/screenshots/dynamic-qr.png">
        <img src="docs/screenshots/dynamic-qr.png" alt="AEGIS Dynamic Admission Pass modal displaying a simulated non-usable rotating QR code and 30-second countdown" width="100%" />
      </a>
    </td>
    <td align="center" width="50%">
      <h4>Gate Verification Scanner</h4>
      <a href="docs/screenshots/gate-scanner.png">
        <img src="docs/screenshots/gate-scanner.png" alt="AEGIS Gate Scanner showing camera viewfinder and simulated Entry Verified admission result" width="100%" />
      </a>
    </td>
  </tr>
</table>

<details>
<summary><strong>Additional Screenshot — MetaMask Wallet Integration</strong></summary>

<p align="center">
  <h4>Cryptographic Identity &amp; MetaMask Wallet Link</h4>
  <a href="docs/screenshots/wallet-integration.png">
    <img src="docs/screenshots/wallet-integration.png" alt="AEGIS Cryptographic Identity and MetaMask Wallet Link showing a verified simulated wallet bound on Sepolia" width="80%" />
  </a>
</p>

</details>

---

## The Problem

Traditional event ticketing platforms face several challenges, particularly during high-demand events.

| Problem | AEGIS Solution |
|---|---|
| Ticket scalping and inflated resale prices | Smart-contract-enforced resale price ceiling |
| Counterfeit tickets | Verifiable ERC-721 NFT ownership |
| Unauthorized ticket transfers | Restricted peer-to-peer transfers |
| Unfair access to resale tickets | FIFO waitlist with timed reservations |
| Duplicate ticket entry | Atomic on-chain ticket consumption |
| Copied or reused QR codes | Dynamic QR codes with single-use nonces |
| Limited ownership transparency | Publicly verifiable blockchain records |

---

## Key Features

### Event Management

- Organizer dashboard for creating and managing events.
- Blockchain-based event registration.
- Ticket capacity and pricing management.
- Event discovery and availability tracking.
- Role-based organizer authorization.

### NFT-Based Ticketing

- Unique ERC-721 NFT for every purchased ticket.
- MetaMask wallet integration.
- Blockchain-based ownership verification.
- Smart contract enforcement of ticket supply.
- Transaction receipt and event-log verification.
- Synchronization between Ethereum and PostgreSQL.

### Anti-Scalping Mechanism

- Resale prices capped at the original ticket price.
- Independent validation at backend and smart contract levels.
- Restricted direct ERC-721 transfers.
- Official resale marketplace for controlled ownership transfers.
- Prevention of resale for used tickets.

### FIFO Waitlist

- Waitlist eligibility restricted to sold-out events.
- Sequential queue position allocation.
- Database locking for concurrent waitlist requests.
- Time-bound reservations for eligible buyers.
- On-chain reservation enforcement.
- Reservation expiry and reassignment.
- Rejoining customers move to the end of the queue.

### Dynamic QR & Gate Verification

- Time-bound QR passes with a default 30-second validity period.
- HMAC-SHA256 payload signing.
- Cryptographically random single-use nonces.
- Replay and duplicate-scan protection.
- Camera-based gate scanner.
- Event-specific organizer authorization.
- On-chain ticket usage verification.

### Authentication & Authorization

- JWT-based authentication.
- BCrypt password hashing.
- Role-Based Access Control (RBAC).
- MetaMask wallet ownership verification.
- EIP-191 signed-message authentication challenges.
- Expiring, single-use wallet verification challenges.

---

## Technology Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React 18, JavaScript, Vite, Tailwind CSS |
| **Backend** | Java 21, Spring Boot 3, Spring Security |
| **Database** | PostgreSQL, Supabase, Spring Data JPA, Hibernate |
| **Database Migration** | Flyway |
| **Blockchain** | Ethereum Sepolia, Solidity |
| **Smart Contracts** | OpenZeppelin, ERC-721 |
| **Web3 Integration** | ethers.js, Web3j, MetaMask |
| **Authentication** | JWT, BCrypt, EIP-191 |
| **QR Verification** | HMAC-SHA256, QRCode, Html5Qrcode |
| **Testing** | JUnit 5, Mockito, Spring Boot Test, Hardhat |
| **Build Tools** | Maven, npm, Vite, Hardhat |

---

## System Architecture

AEGIS follows a hybrid architecture that combines a modular Spring Boot backend with Ethereum smart contracts.

```mermaid
flowchart TD
    U["Customer"] --> UI
    O["Organizer"] --> UI
    A["Administrator"] --> UI

    UI["React Frontend"]
    UI -->|"REST API / JWT"| API
    UI -->|"ethers.js"| MM["MetaMask"]

    API["Spring Boot Backend"]

    API --> AUTH["Authentication"]
    API --> EVENT["Event Management"]
    API --> TICKET["Ticket Management"]
    API --> RESALE["Resale and Waitlist"]
    API --> QR["QR Verification"]

    AUTH --> DB
    EVENT --> DB
    TICKET --> DB
    RESALE --> DB
    QR --> DB

    DB[("PostgreSQL / Supabase")]

    API -->|"Web3j"| ETH
    MM -->|"Signed Transactions"| ETH

    ETH["Ethereum Sepolia"]
    ETH --> SC["AegisTicket.sol"]
```

### On-Chain vs Off-Chain Responsibilities

AEGIS separates blockchain operations from application-level data management to reduce unnecessary blockchain transactions and gas consumption.

| On-Chain — Ethereum | Off-Chain — PostgreSQL |
|---|---|
| NFT ownership | User accounts and profiles |
| Ticket minting | Event descriptions and metadata |
| Ticket supply enforcement | Authentication and authorization |
| Resale price restrictions | FIFO queue ordering |
| Buyer reservation enforcement | Resale listing records |
| Ticket transfer restrictions | QR nonce management |
| Ticket usage status | Application data synchronization |
| Transaction history | Dashboard and marketplace queries |

---

## How It Works

### 1. NFT Ticket Purchase

```mermaid
sequenceDiagram
    participant C as Customer
    participant F as React
    participant M as MetaMask
    participant S as Smart Contract
    participant B as Spring Boot
    participant D as PostgreSQL

    C->>F: Select event and buy ticket
    F->>M: Request transaction approval
    M->>S: mintTicket(eventId)
    S->>S: Validate payment and availability
    S-->>M: Mint NFT and emit TicketMinted
    M-->>F: Transaction hash
    F->>B: Submit transaction hash
    B->>S: Verify receipt and event logs
    S-->>B: Return transaction details
    B->>D: Save confirmed ticket
    B-->>F: Purchase confirmed
    F-->>C: Display NFT in My Tickets
```

The backend verifies the transaction receipt, contract address, buyer wallet and emitted blockchain events before confirming the purchase in PostgreSQL.

### 2. Anti-Scalping & Official Resale

Consider a ticket purchased for **0.0001 ETH**.

| Resale Price | Result |
|---|---|
| 0.00005 ETH | ✅ Allowed |
| 0.00008 ETH | ✅ Allowed |
| 0.0001 ETH | ✅ Allowed |
| 0.000100000000000001 ETH | ❌ Rejected |
| 0.0002 ETH | ❌ Rejected |
| 0 ETH | ❌ Rejected |

The following rule is enforced by both the backend and smart contract.

```text
0 < Resale Price ≤ Original Ticket Price
```

Direct peer-to-peer NFT transfers are restricted, requiring ownership transfers to follow the official resale mechanism.

The price ceiling applies to payments processed through the contract. External side payments remain outside its visibility.

### 3. FIFO Waitlist & Fair Resale

When an event sells out, interested customers can join a First In, First Out waiting list.

```mermaid
flowchart TD
    A["Event Sold Out"] --> B["Customers Join Waitlist"]
    B --> C["Assign FIFO Queue Positions"]
    C --> D["Ticket Listed for Resale"]
    D --> E["Reserve for First Eligible Buyer"]
    E --> F{"Purchased Before Expiry?"}

    F -->|Yes| G["Transfer NFT Ownership"]
    F -->|No| H["Reservation Expires"]

    H --> I{"Another Eligible Buyer?"}
    I -->|Yes| J["Reassign Reservation"]
    J --> E
    I -->|No| K["Clear Reservation"]
    K --> L["Public Resale"]
```

#### Example

| Customer | Queue Position | Initial Status |
|---|---:|---|
| Customer A | 1 | OFFERED |
| Customer B | 2 | WAITING |
| Customer C | 3 | WAITING |

Customer A receives the first opportunity to purchase the available ticket.

If the reservation expires, the next eligible customer receives the offer after an authorized on-chain reassignment.

Until reassignment or clearing succeeds, the expired reservation remains locked against public purchases.

**PostgreSQL determines who comes next. The smart contract enforces who can purchase.**

Reservation processing is triggered by relevant marketplace and purchase requests.

### 4. Dynamic QR & Gate Admission

```mermaid
flowchart TD
    A["Ticket Owner Requests QR"] --> B["Verify NFT Ownership"]
    B --> C["Generate Random Nonce"]
    C --> D["Sign QR Payload with HMAC-SHA256"]
    D --> E["Display Dynamic QR"]
    E --> F["Organizer Scans QR"]
    F --> G{"Valid Signature and Timestamp?"}

    G -->|No| H["Reject Entry"]
    G -->|Yes| I{"Unused Nonce and Eligible Ticket?"}

    I -->|No| H
    I -->|Yes| J["Record Entry On-Chain"]

    J --> K{"Transaction Confirmed?"}
    K -->|Yes| L["Mark Ticket USED"]
    L --> M["Grant Admission"]
    K -->|No| N["Rollback and Reject Admission"]
```

Each generated QR payload contains:

- Ticket ID
- Event ID
- Random nonce
- Issued timestamp
- Expiration timestamp
- HMAC-SHA256 signature

The combination of short-lived QR codes, nonce validation and on-chain ticket consumption protects against repeated admission attempts.

---

## Smart Contract

The core blockchain functionality is implemented in [AegisTicket.sol](blockchain/contracts/AegisTicket.sol) using Solidity and OpenZeppelin ERC-721.

### Contract Functions

| Function | Responsibility |
|---|---|
| `authorizeOrganizer()` | Authorize an organizer wallet |
| `registerEvent()` | Register event capacity and ticket price |
| `mintTicket()` | Mint an NFT ticket |
| `listForResale()` | Create an official resale listing |
| `buyResaleTicket()` | Execute an authorized resale purchase |
| `cancelResaleListing()` | Remove an existing listing |
| `updateResaleReservation()` | Reassign or clear expired reservations |
| `verifyTicket()` | Retrieve ticket information |
| `markAsUsed()` | Record successful event admission |
| `cancelTicket()` | Cancel and burn an eligible ticket |

### Blockchain Deployment

| Property | Details |
|---|---|
| Network | Ethereum Sepolia Testnet |
| Chain ID | `11155111` |
| Token Standard | ERC-721 |
| Language | Solidity |
| Development Framework | Hardhat |
| Contract Address | `0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b` |

**Explore the blockchain integration**

- [View Deployed Smart Contract](https://sepolia.etherscan.io/address/0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b)
- [View Successful NFT Mint Transaction](https://sepolia.etherscan.io/tx/0x5f23976b1b989b0d2185fcc41d7c4da660ad2624b41b395f6b19da083e50b715)
- [View Solidity Source Code](blockchain/contracts/AegisTicket.sol)
- [View Smart Contract Tests](blockchain/test/AegisTicket.test.js)

---

## Security & Engineering Decisions

| Mechanism | Purpose |
|---|---|
| JWT Authentication | Stateless API authentication |
| BCrypt | Secure password hashing |
| RBAC | Restrict access according to user roles |
| EIP-191 Signatures | Verify wallet ownership |
| HMAC-SHA256 | Detect QR payload modification |
| Single-Use Nonces | Prevent QR replay |
| Pessimistic Locking | Serialize concurrent queue operations |
| Database Constraints | Prevent duplicate records |
| ERC-721 Transfer Restrictions | Enforce official resale |
| Transaction Receipt Verification | Validate blockchain operations |
| ABI Consistency Checks | Detect frontend and contract interface mismatches |
| Flyway Migrations | Maintain version-controlled database schemas |
| Integer Wei Precision | Avoid floating-point errors in blockchain payments |

---

## Project Structure

```text
Aegis/
├── backend/
│   ├── src/main/java/com/aegis/
│   │   ├── auth/
│   │   ├── blockchain/
│   │   ├── common/
│   │   ├── event/
│   │   ├── resale/
│   │   ├── ticket/
│   │   ├── user/
│   │   └── verification/
│   ├── src/main/resources/
│   │   └── db/migration/
│   ├── src/test/
│   ├── .env.example
│   └── pom.xml
│
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── services/
│   │   └── utils/
│   ├── scripts/
│   ├── .env.example
│   └── package.json
│
├── blockchain/
│   ├── contracts/
│   │   └── AegisTicket.sol
│   ├── scripts/
│   ├── deployments/
│   ├── test/
│   ├── hardhat.config.js
│   └── package.json
│
├── docs/
│   ├── screenshots/
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   └── SMART_CONTRACTS.md
│
├── .gitignore
└── README.md
```

---

## Getting Started

<details>
<summary><strong>1. Prerequisites</strong></summary>

Install the following tools:

- Java 21
- Node.js and npm
- PostgreSQL 15+ or Supabase PostgreSQL
- Git
- MetaMask browser extension

For blockchain interactions, configure MetaMask to use the Ethereum Sepolia test network.

</details>

<details>
<summary><strong>2. Clone the Repository</strong></summary>

```bash
git clone https://github.com/SyedJunaidImran/Aegis.git
cd Aegis
```

</details>

<details>
<summary><strong>3. Environment Configuration</strong></summary>

Copy the respective `.env.example` files into `.env` files.

| Component | Configuration Template |
|---|---|
| Backend | [backend/.env.example](backend/.env.example) |
| Frontend | [frontend/.env.example](frontend/.env.example) |
| Blockchain | [blockchain/.env.example](blockchain/.env.example) |

#### Backend

```env
DB_URL=your_postgresql_jdbc_url
DB_USERNAME=your_database_username
DB_PASSWORD=your_database_password

JWT_SECRET=your_secure_jwt_secret
QR_SECRET_KEY=your_secure_qr_secret

SEPOLIA_RPC_URL=your_sepolia_rpc_url
SEPOLIA_CHAIN_ID=11155111
CONTRACT_ADDRESS=your_contract_address
```

Use independent JWT and QR signing secrets of at least 32 bytes each.

Ensure the backend process receives the required environment variables.

An authorized and funded testnet relayer is required for relayer-managed blockchain operations.

#### Frontend

```env
VITE_API_URL=http://localhost:8080/api/v1
VITE_CONTRACT_ADDRESS=your_contract_address
```

Refer to the included environment templates for additional configuration.

Never expose private keys, database passwords or signing secrets through `VITE_*` variables.

</details>

<details>
<summary><strong>4. Blockchain Setup</strong></summary>

From the repository root:

```bash
cd blockchain
npm ci
npx hardhat compile
```

AEGIS has an existing Sepolia deployment. A new contract deployment is optional.

</details>

<details>
<summary><strong>5. Start the Backend</strong></summary>

From the repository root:

```bash
cd backend
./mvnw spring-boot:run
```

Windows PowerShell:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Backend runs at `http://localhost:8080`.

</details>

<details>
<summary><strong>6. Start the Frontend</strong></summary>

From the repository root, open a separate terminal:

```bash
cd frontend
npm ci
npm run dev
```

Open the application at:

**http://localhost:5173**

</details>

---

## Testing

AEGIS includes automated testing across the Spring Boot backend and Solidity smart contracts.

### Recorded Test Results

| Test Suite | Passed | Failed | Skipped |
|---|---:|---:|---:|
| Spring Boot Backend | 194 | 0 | 1 |
| Hardhat Smart Contracts | 55 | 0 | 0 |
| **Total** | **249** | **0** | **1** |

| Additional Verification | Result |
|---|---|
| Backend Compilation | ✅ Passed |
| Frontend Production Build | ✅ Passed |
| Solidity Compilation | ✅ Passed |
| Frontend ABI Compatibility | ✅ 33/33 Matched |

### Testing Coverage

- Authentication and role-based authorization
- NFT minting and ownership verification
- Ticket supply enforcement
- Anti-scalping price boundaries
- Unauthorized transfer rejection
- FIFO queue ordering
- Concurrent waitlist requests
- Reservation expiry and reassignment
- Relayer failure handling
- QR signature validation
- Nonce replay prevention
- Concurrent gate admission protection
- Duplicate ticket usage rejection

<details>
<summary><strong>Run Automated Tests</strong></summary>

#### Backend Tests

```bash
cd backend
./mvnw test
```

Windows:

```powershell
cd backend
.\mvnw.cmd test
```

#### Smart Contract Tests

```bash
cd blockchain
npx hardhat compile
npx hardhat test --network hardhat
```

#### Frontend Build & ABI Verification

Compile the smart contract before running ABI verification.

```bash
cd frontend
npm run verify:abi
npm run build
```

</details>

Primary NFT minting has been demonstrated on Ethereum Sepolia. Resale settlement, FIFO reservation reassignment and gate admission have been validated through local Hardhat tests and mocked backend integrations.

---

## Documentation

Additional technical documentation is available below.

| Document | Description |
|---|---|
| [System Architecture](docs/ARCHITECTURE.md) | Application architecture and component interactions |
| [Database Design](docs/DATABASE_DESIGN.md) | Database schema and entity relationships |
| [Smart Contracts](docs/SMART_CONTRACTS.md) | Blockchain architecture and contract functionality |

---

## Current Limitations

- Blockchain operations depend on network availability and gas fees.
- Reservation expiry processing is triggered by relevant API requests.
- Gate admission requires connectivity to the database and blockchain RPC.
- Relayer-managed operations require an authorized, funded testnet wallet.
- Development tooling has outstanding dependency advisories. Keep the Vite development server restricted to localhost and review dependency audits before deployment.

## Future Enhancements

- Layer-2 blockchain integration for reduced transaction costs.
- Automated background processing of expired reservations.
- Real-time ticket and waitlist notifications.
- Offline-capable ticket verification.
- Advanced organizer analytics.
- Continuous integration using GitHub Actions.

---

## Author

**Syed Junaid Imran**

B.Tech Computer Science and Engineering  
Presidency University, Bengaluru

[![GitHub](https://img.shields.io/badge/GitHub-SyedJunaidImran-181717?style=for-the-badge&logo=github)](https://github.com/SyedJunaidImran)

---

<p align="center">
  <strong>AEGIS</strong>
  <br/>
  Fair ticket pricing. Verifiable ownership. Secure event admission.
</p>
