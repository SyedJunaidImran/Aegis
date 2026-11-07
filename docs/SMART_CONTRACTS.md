# Aegis — Smart Contract Design (`AegisTicket.sol`)

> **Document Focus**: Full technical design, Solidity implementation, access control, anti-scalping mechanisms, and testing strategy for the Aegis smart contract.  
> **Blockchain Target**: Ethereum Sepolia Testnet  
> **Author**: 3rd-year CS student portfolio project — simple, rock-solid, and easily explainable.

---

## Table of Contents

1. [Why Use a Smart Contract for Event Ticketing?](#1-why-use-a-smart-contract-for-event-ticketing)
2. [The 10 Mandatory Blockchain Capabilities](#2-the-10-mandatory-blockchain-capabilities)
3. [Contract Architecture & OpenZeppelin Inheritance](#3-contract-architecture--openzeppelin-inheritance)
4. [Data Structures & State Variables](#4-data-structures--state-variables)
5. [Anti-Scalping: Smart-Contract-Enforced Face-Value Cap](#5-anti-scalping-smart-contract-enforced-face-value-cap)
6. [Controlling Transfers: Blocking Secondary Market Scalping](#6-controlling-transfers-blocking-secondary-market-scalping)
7. [Complete Function Reference](#7-complete-function-reference)
8. [Events & Off-Chain Indexing (Web3j)](#8-events--off-chain-indexing-web3j)
9. [Hardhat Compilation, Testing & Deployment](#9-hardhat-compilation-testing--deployment)

---

## 1. Why Use a Smart Contract for Event Ticketing?

In traditional web2 ticketing platforms (like Ticketmaster or StubHub), the database is private and centralized:
- The platform or scalpers can manipulate pricing, supply, or ticket ownership behind closed doors.
- Resale markups of 500% to 1000% are rampant because secondary platforms profit from high percentage fees.
- Buyers cannot independently verify whether a ticket is authentic before arriving at the venue.

By deploying **`AegisTicket.sol`** on Ethereum Sepolia:
1. **Immutable Code**: Once deployed, the rules of the contract cannot be changed by anyone—not even the developer or platform administrators.
2. **Mathematical Anti-Scalping**: The contract itself rejects any resale transaction where the asking price exceeds the original face value.
3. **Provable Authenticity**: Anyone with an internet connection can verify who owns a ticket, what event it belongs to, and whether it has already been used for entry.

---

## 2. The 10 Mandatory Blockchain Capabilities

`AegisTicket.sol` natively satisfies all 10 mandatory project requirements:

| # | Feature | Contract Implementation |
|---|---|---|
| **1** | **ERC-721 NFT-Based Issuance** | Inherits OpenZeppelin `ERC721Enumerable`; each ticket is a distinct token ID |
| **2** | **On-Chain Event Registration** | `registerEvent()` records event ID, organizer address, capacity, and original price |
| **3** | **Organizer Wallet Authorization** | Access control mapping `authorizedOrganizers` managed via `onlyOwner` |
| **4** | **Controlled Ticket Transfers** | Overrides `_update()` to block standard `transferFrom` without smart contract approval |
| **5** | **Original Face-Value Resale Cap** | `require(price <= events[eventId].ticketPrice)` hardcoded in `listForResale()` |
| **6** | **Official Ticket Resale Mechanism** | `listForResale()`, `buyResaleTicket()`, and `cancelResaleListing()` |
| **7** | **FIFO Waitlist Allocation Support** | `buyResaleTicket()` supports an optional `reservedBuyer` parameter for waitlist priority |
| **8** | **On-Chain Ticket Lifecycle** | Tracks state transitions: Minted $\to$ Listed $\to$ Resold $\to$ Used |
| **9** | **Ticket Authenticity Verification** | `verifyTicket(tokenId)` public view function returning owner, event, and used status |
| **10**| **On-Chain Entry & Duplicate Prevention** | `markAsUsed(tokenId)` sets permanent one-way `isUsed = true` flag |

---

## 3. Contract Architecture & OpenZeppelin Inheritance

We implement **one unified smart contract** (`AegisTicket.sol`) rather than fragmenting logic across multiple contracts:

```
AegisTicket.sol
├── OpenZeppelin ERC721           (Core NFT standard: ownership, approvals)
├── OpenZeppelin ERC721Enumerable (On-chain token enumeration & indexing)
└── OpenZeppelin Ownable          (Contract deployer administrative controls)
```

### Why One Unified Contract?
- **Simplicity & Clarity**: As a solo university project, one contract makes testing, debugging, and explaining during portfolio evaluations straightforward.
- **Gas Efficiency**: Eliminates expensive cross-contract calls (`delegatecall` / external contract calls).
- **Atomic Operations**: Minting, resale escrow, payment distribution, and entry verification occur within the same state boundaries.

---

## 4. Data Structures & State Variables

```solidity
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "@openzeppelin/contracts/token/ERC721/ERC721.sol";
import "@openzeppelin/contracts/token/ERC721/extensions/ERC721Enumerable.sol";
import "@openzeppelin/contracts/access/Ownable.sol";

contract AegisTicket is ERC721, ERC721Enumerable, Ownable {

    // ──────────────── Data Structures ────────────────

    struct EventInfo {
        uint256 eventId;          // Matches backend event ID
        address organizer;        // Authorized organizer wallet
        uint256 maxTickets;       // Total ticket supply capacity
        uint256 ticketsMinted;    // Current tickets minted counter
        uint256 ticketPrice;      // Original face-value price in wei
        bool isActive;            // Event active for purchasing
    }

    struct TicketInfo {
        uint256 eventId;          // Associated event
        bool isUsed;              // Scanned at venue gate (one-way flag)
        bool isListedForResale;   // Currently offered on official resale
        uint256 resalePrice;      // Listed resale price in wei (<= ticketPrice)
        address reservedBuyer;    // Optional: waitlist beneficiary (address(0) for public)
        uint256 reservedUntil;    // Expiration timestamp of waitlist priority window
    }

    // ──────────────── State Storage ────────────────

    uint256 private _nextTokenId;

    // eventId => EventInfo
    mapping(uint256 => EventInfo) public events;

    // tokenId => TicketInfo
    mapping(uint256 => TicketInfo) public tickets;

    // organizerAddress => isAuthorized
    mapping(address => bool) public authorizedOrganizers;

    // Internal flag to allow transfers ONLY through approved platform operations
    mapping(uint256 => bool) private _isApprovedTransfer;

    // ──────────────── Events (Logs) ────────────────

    event EventRegistered(uint256 indexed eventId, address indexed organizer, uint256 maxTickets, uint256 ticketPrice);
    event TicketMinted(uint256 indexed tokenId, uint256 indexed eventId, address indexed buyer, uint256 price);
    event TicketListedForResale(uint256 indexed tokenId, uint256 price, address indexed reservedBuyer);
    event TicketResold(uint256 indexed tokenId, address indexed seller, address indexed buyer, uint256 price);
    event ResaleListingCancelled(uint256 indexed tokenId);
    event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId);
    event OrganizerAuthorized(address indexed organizer);
    event OrganizerRevoked(address indexed organizer);
}
```

---

## 5. Anti-Scalping: Smart-Contract-Enforced Face-Value Cap

### The Problem with Traditional Resale
In existing systems, a scalper purchases a ticket for 0.05 ETH and immediately lists it on a secondary site for 0.50 ETH.

### The Aegis Smart Contract Solution
In `AegisTicket.sol`, when any user attempts to list a ticket for resale:

```solidity
function listForResale(
    uint256 tokenId, 
    uint256 price, 
    address reservedBuyer, 
    uint256 reservationDuration
) external {
    require(ownerOf(tokenId) == msg.sender, "Caller is not ticket owner");
    require(!tickets[tokenId].isUsed, "Cannot resell an already used ticket");
    require(!tickets[tokenId].isListedForResale, "Ticket is already listed");

    uint256 eventId = tickets[tokenId].eventId;
    
    // ══════════════════════════════════════════════════════════════
    // MANDATORY ANTI-SCALPING CHECK: ORIGINAL FACE-VALUE CAP
    // ══════════════════════════════════════════════════════════════
    require(
        price <= events[eventId].ticketPrice, 
        "Anti-scalping: resale price cannot exceed original face value"
    );

    tickets[tokenId].isListedForResale = true;
    tickets[tokenId].resalePrice = price;
    tickets[tokenId].reservedBuyer = reservedBuyer;
    tickets[tokenId].reservedUntil = block.timestamp + reservationDuration;

    emit TicketListedForResale(tokenId, price, reservedBuyer);
}
```

### Why This is 100% Tamper-Proof
- Even if a seller modifies the frontend or calls the contract directly via Etherscan, the EVM execution reverts if `price > ticketPrice`.
- Profit from scalping is physically prevented by the blockchain.

---

## 6. Controlling Transfers: Blocking Secondary Market Scalping

If users were free to call standard ERC-721 `transferFrom(from, to, tokenId)`, scalpers could agree to take payments in fiat off-platform (e.g., PayPal/Venmo for 10x the price) and then transfer the NFT directly to the buyer's wallet.

To prevent this exploit, `AegisTicket.sol` overrides OpenZeppelin v5's internal `_update()` function:

```solidity
function _update(
    address to, 
    uint256 tokenId, 
    address auth
) internal override(ERC721, ERC721Enumerable) returns (address) {
    address from = _ownerOf(tokenId);

    // Allow minting (from == address(0)) or burning (to == address(0))
    if (from != address(0) && to != address(0)) {
        // Transfer is only permitted if initiated by official smart contract resale
        require(
            _isApprovedTransfer[tokenId], 
            "Direct peer-to-peer transfers disabled. Use official Aegis resale."
        );
        // Clear flag after single use
        delete _isApprovedTransfer[tokenId];
    }

    return super._update(to, tokenId, auth);
}
```

---

## 7. Complete Function Reference

### 7.1 Administrative Functions

#### `authorizeOrganizer(address organizer)`
- **Caller**: Contract Owner (`onlyOwner`)
- **Action**: Whitelists an organizer wallet address.
- **Why**: Ensures only approved organizers can create official events and scan tickets.

#### `revokeOrganizer(address organizer)`
- **Caller**: Contract Owner (`onlyOwner`)
- **Action**: Removes an organizer wallet address from the whitelist.

---

### 7.2 Event Functions

#### `registerEvent(uint256 eventId, uint256 maxTickets, uint256 ticketPrice)`
- **Caller**: Authorized Organizer (`require(authorizedOrganizers[msg.sender])`)
- **Checks**:
  - `events[eventId].organizer == address(0)` (event ID not already registered)
  - `maxTickets > 0`
  - `ticketPrice > 0`
- **Action**: Stores event metadata on-chain and sets `isActive = true`.

---

### 7.3 Primary Ticket Minting

#### `mintTicket(uint256 eventId) external payable returns (uint256)`
- **Caller**: Any public buyer via MetaMask
- **Checks**:
  - Event exists and is active (`events[eventId].isActive`)
  - Correct payment submitted (`msg.value == events[eventId].ticketPrice`)
  - Quota not exceeded (`events[eventId].ticketsMinted < events[eventId].maxTickets`)
- **Flow**:
  1. Increment `_nextTokenId`.
  2. Set `_isApprovedTransfer[tokenId] = true`.
  3. Call internal `_safeMint(msg.sender, tokenId)`.
  4. Initialize `tickets[tokenId]` record.
  5. Increment `events[eventId].ticketsMinted`.
  6. Forward ETH payment to organizer (`payable(events[eventId].organizer).transfer(msg.value)`).
  7. Emit `TicketMinted(tokenId, eventId, msg.sender, msg.value)`.
  8. Return `tokenId`.

---

### 7.4 Official Resale & Waitlist Functions

#### `listForResale(uint256 tokenId, uint256 price, address reservedBuyer, uint256 reservationDuration)`
- **Caller**: Current ticket owner (`ownerOf(tokenId) == msg.sender`)
- **Checks**:
  - `!tickets[tokenId].isUsed`
  - `!tickets[tokenId].isListedForResale`
  - `price <= events[eventId].ticketPrice` (Anti-Scalping Rule)
- **Action**: Marks ticket as listed, stores asking price and optional waitlist beneficiary.

#### `buyResaleTicket(uint256 tokenId) external payable`
- **Caller**: Any buyer, or the designated waitlist beneficiary
- **Checks**:
  - Ticket is listed for resale
  - Correct payment submitted (`msg.value == tickets[tokenId].resalePrice`)
  - Waitlist priority check: If `reservedBuyer != address(0)` and `block.timestamp <= reservedUntil`, only `msg.sender == reservedBuyer` may purchase. Once the reservation expires, it opens to the public.
  - Buyer is not current seller (`msg.sender != seller`)
- **Flow**:
  1. Record current seller address.
  2. Clear resale listing state (`isListedForResale = false`, `resalePrice = 0`).
  3. Transfer ETH payment to seller (`payable(seller).transfer(msg.value)`).
  4. Set `_isApprovedTransfer[tokenId] = true`.
  5. Call internal `_transfer(seller, msg.sender, tokenId)`.
  6. Emit `TicketResold(tokenId, seller, msg.sender, msg.value)`.

#### `cancelResaleListing(uint256 tokenId) external`
- **Caller**: Ticket owner (`ownerOf(tokenId) == msg.sender`)
- **Action**: Cancels active resale listing and restores standard ownership state.

---

### 7.5 Gate Entry & Duplicate Prevention

#### `verifyTicket(uint256 tokenId) external view returns (address owner, uint256 eventId, bool isUsed)`
- **Caller**: Public view (zero gas cost)
- **Returns**: Current owner address, associated event ID, and whether ticket has been used.

#### `markAsUsed(uint256 tokenId) external`
- **Caller**: Authorized Event Organizer (`require(msg.sender == events[tickets[tokenId].eventId].organizer)`)
- **Checks**:
  - `!tickets[tokenId].isUsed` (prevents double entry!)
  - `!tickets[tokenId].isListedForResale`
- **Flow**:
  1. Set `tickets[tokenId].isUsed = true`.
  2. Emit `TicketUsed(tokenId, eventId)`.

---

## 8. Events & Off-Chain Indexing (Web3j)

Solidity events allow the Spring Boot backend to stay synchronized with Ethereum Sepolia with low latency:

```
Smart Contract (Sepolia)                Spring Boot Backend (Web3j)
         │                                         │
         │  emit TicketMinted(tokenId, buyer)      │
         ├────────────────────────────────────────>│  Update Supabase PostgreSQL:
         │                                         │  tickets.token_id = tokenId
         │                                         │  tickets.status = 'MINTED'
         │                                         │
         │  emit TicketResold(tokenId, to, price)  │
         ├────────────────────────────────────────>│  Update Supabase PostgreSQL:
         │                                         │  tickets.owner_id = newUserId
         │                                         │  resale_listings.status = 'SOLD'
```

---

## 9. Hardhat Compilation, Testing & Deployment

### Directory Structure
```
blockchain/
├── contracts/
│   └── AegisTicket.sol
├── scripts/
│   └── deploy.js
├── test/
│   └── AegisTicket.test.js
├── .env.example
├── hardhat.config.js
└── package.json
```

### Essential Hardhat Commands

```bash
# 1. Compile contract and generate JSON ABI artifacts
npx hardhat compile

# 2. Run automated Mocha/Chai test suite
npx hardhat test

# 3. Start local Hardhat EVM node for development
npx hardhat node

# 4. Deploy to Ethereum Sepolia Testnet
npx hardhat run scripts/deploy.js --network sepolia
```

### Automated Test Coverage Checklist
The test suite in `blockchain/test/AegisTicket.test.js` covers:
1. Contract deployment & owner assignment.
2. Whitelisting and revoking organizer authorization.
3. Event registration by authorized organizers (and rejection of unauthorized callers).
4. Ticket minting with exact payment, excess payment rejection, and sold-out capacity enforcement.
5. **Anti-scalping verification**: Listing at original face value succeeds; listing even 1 wei above face value reverts.
6. Resale purchase: ETH transfers to seller, NFT transfers to buyer.
7. **Direct transfer blocking**: Calling standard `transferFrom` reverts with custom error message.
8. Waitlist reservation: Only designated buyer can purchase before expiration.
9. Gate entry: Authorized organizer marks ticket as used.
10. **Duplicate-entry prevention**: Attempting to call `markAsUsed()` a second time reverts.
