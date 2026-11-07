# Aegis — Smart Contract Design (`AegisTicket.sol`)

> **Document Focus**: Full technical design, Solidity implementation, access control, anti-scalping mechanisms, and testing strategy for the Aegis smart contract.  
> **Blockchain Target**: Ethereum Sepolia Testnet  
> **Author**: 3rd-year CS student portfolio project — simple, rock-solid, and easily explainable.

---

## Table of Contents

1. [Role Division: ethers.js vs. Web3j vs. Solidity](#1-role-division-ethersjs-vs-web3j-vs-solidity)
2. [The 10 Mandatory Blockchain Capabilities](#2-the-10-mandatory-blockchain-capabilities)
3. [Contract Architecture & OpenZeppelin v5 Inheritance](#3-contract-architecture--openzeppelin-v5-inheritance)
4. [Data Structures & State Variables](#4-data-structures--state-variables)
5. [Anti-Scalping: Smart-Contract-Enforced Face-Value Cap](#5-anti-scalping-smart-contract-enforced-face-value-cap)
6. [Controlled Transfers: OpenZeppelin v5 `_update` Override](#6-controlled-transfers-openzeppelin-v5-_update-override)
7. [FIFO Waitlist: Loop-Free $O(1)$ Allocation](#7-fifo-waitlist-loop-free-o1-allocation)
8. [Complete Function Reference](#8-complete-function-reference)
9. [Events & Off-Chain Indexing (Web3j)](#9-events--off-chain-indexing-web3j)
10. [Automated Test Suite Specification](#10-automated-test-suite-specification)

---

## 1. Role Division: ethers.js vs. Web3j vs. Solidity

To avoid confusion during technical reviews, Aegis establishes clear boundaries for each blockchain component:

| Component | Technology | Primary Role |
|---|---|---|
| **Frontend Web3 Client** | **ethers.js v6** + MetaMask | Connects to user wallet, prompts user for transaction approvals (`mintTicket`, `listForResale`, `buyResaleTicket`), and broadcasts signed transactions to Sepolia. |
| **Backend Web3 Client** | **Web3j** (Java 21) | Reads contract state, monitors events, queries transaction receipts by `txHash`, and reconciles database state. **Never marks a ticket confirmed without a verified receipt.** |
| **On-Chain Truth Authority**| **Solidity Smart Contract** (`AegisTicket.sol`) | The single immutable authority for ticket existence, NFT token ID ownership, anti-scalping price caps, and gate entry status (`isUsed`). |

---

## 2. The 10 Mandatory Blockchain Capabilities

`AegisTicket.sol` natively satisfies all 10 mandatory project requirements:

| # | Feature | Contract Implementation |
|---|---|---|
| **1** | **ERC-721 NFT-Based Issuance** | Inherits OpenZeppelin `ERC721Enumerable`; each ticket is a distinct token ID |
| **2** | **On-Chain Event Registration** | `registerEvent()` records event ID, organizer address, capacity, and original price |
| **3** | **Organizer Wallet Authorization** | Access control mapping `authorizedOrganizers` managed via `onlyOwner` |
| **4** | **Controlled Ticket Transfers** | Overrides OpenZeppelin v5 `_update()` to block standard `transferFrom` without approval |
| **5** | **Original Face-Value Resale Cap** | `require(price <= events[eventId].ticketPrice)` hardcoded in `listForResale()` |
| **6** | **Official Ticket Resale Mechanism** | `listForResale()`, `buyResaleTicket()`, and `cancelResaleListing()` |
| **7** | **FIFO Waitlist Allocation Support** | `reservedBuyer` & `reservedUntil` grant exclusive purchase priority with zero loops |
| **8** | **On-Chain Ticket Lifecycle** | Tracks state transitions: Minted $\to$ Listed $\to$ Resold $\to$ Used |
| **9** | **Ticket Authenticity Verification** | `verifyTicket(tokenId)` public view function returning owner, event, and used status |
| **10**| **On-Chain Entry & Duplicate Prevention** | `markAsUsed(tokenId)` sets permanent one-way `isUsed = true` flag |

---

## 3. Contract Architecture & OpenZeppelin v5 Inheritance

We implement **one unified smart contract** (`AegisTicket.sol`) rather than fragmenting logic across multiple contracts:

```
AegisTicket.sol
├── OpenZeppelin ERC721           (Core NFT standard: ownership, metadata)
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
        address reservedBuyer;    // Optional: waitlist beneficiary address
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
    event TicketListedForResale(uint256 indexed tokenId, uint256 price, address indexed reservedBuyer, uint256 reservedUntil);
    event TicketResold(uint256 indexed tokenId, address indexed seller, address indexed buyer, uint256 price);
    event ResaleListingCancelled(uint256 indexed tokenId);
    event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId);
    event OrganizerAuthorized(address indexed organizer);
    event OrganizerRevoked(address indexed organizer);
}
```

---

## 5. Anti-Scalping: Smart-Contract-Enforced Face-Value Cap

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
    require(price > 0, "Resale price must be greater than zero");

    uint256 reservedUntil = 0;
    if (reservedBuyer != address(0)) {
        reservedUntil = block.timestamp + reservationDuration;
    }

    tickets[tokenId].isListedForResale = true;
    tickets[tokenId].resalePrice = price;
    tickets[tokenId].reservedBuyer = reservedBuyer;
    tickets[tokenId].reservedUntil = reservedUntil;

    emit TicketListedForResale(tokenId, price, reservedBuyer, reservedUntil);
}
```

### Why This is 100% Tamper-Proof
- Even if a seller alters the frontend or calls the contract directly via Etherscan, the EVM execution reverts if `price > ticketPrice`.
- Profit from scalping is physically prevented by the blockchain.

---

## 6. Controlled Transfers: OpenZeppelin v5 `_update` Override

### 6.1 The Scalping Bypass Problem
Standard ERC-721 contracts allow users to call `transferFrom` or `safeTransferFrom`. Scalpers could bypass the anti-scalping price cap by selling tickets for cash/crypto off-platform and doing a direct transfer for 0 ETH.

### 6.2 The `_update` Solution
In OpenZeppelin Contracts v5, all token transfers, mints, and burns flow through internal `_update()`. We override this hook to enforce transfer controls:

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
    // Allowed for authorized cancellations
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

---

## 7. FIFO Waitlist: Loop-Free $O(1)$ Allocation

### 7.1 The Threat of On-Chain Loops
Iterating over dynamic arrays in Solidity (`for (uint i = 0; i < waitlist.length; i++)`) is a serious vulnerability:
- Gas cost scales linearly with waitlist size ($O(N)$).
- A large waitlist will hit the 30,000,000 block gas limit, causing transactions to revert and permanently bricking the contract.

### 7.2 The Aegis $O(1)$ Solution
Aegis eliminates loops entirely:
1. **Relational Queue in Supabase PostgreSQL**: Tracks the waitlist positions (`position = 1, 2, 3...`).
2. **Next Eligible Buyer Identified**: Backend identifies the top waitlist candidate ($O(1)$ database query).
3. **Targeted On-Chain Reservation**: When the resale ticket is listed, `reservedBuyer` is set to that user's address with an expiry window (`reservedUntil`):
   ```solidity
   // Inside buyResaleTicket(tokenId)
   if (ticket.reservedBuyer != address(0) && block.timestamp <= ticket.reservedUntil) {
       require(
           msg.sender == ticket.reservedBuyer,
           "Ticket is temporarily reserved for waitlist buyer"
       );
   }
   ```
4. **Outcome**: Constant $O(1)$ gas cost on-chain. If the waitlist buyer purchases, the ticket transfers. If they fail to purchase within 15 minutes, the reservation expires and the ticket opens to the public or the next waitlist candidate.

---

## 8. Complete Function Reference

### 8.1 Administrative Functions
- `authorizeOrganizer(address organizer) external onlyOwner`: Whitelist an organizer wallet address.
- `revokeOrganizer(address organizer) external onlyOwner`: Revoke organizer privileges.

### 8.2 Event Functions
- `registerEvent(uint256 eventId, uint256 maxTickets, uint256 ticketPrice) external`: Authorized organizer creates event on-chain.

### 8.3 Ticket Functions
- `mintTicket(uint256 eventId) external payable returns (uint256)`: Buyer purchases primary ticket. Checks exact ETH payment, mints NFT, forwards ETH to organizer.
- `listForResale(uint256 tokenId, uint256 price, address reservedBuyer, uint256 reservationDuration) external`: Token owner lists ticket. Enforces `price <= ticketPrice`.
- `buyResaleTicket(uint256 tokenId) external payable`: Buyer purchases resale ticket. Checks payment, respects `reservedBuyer` priority, forwards payment to seller, executes controlled transfer.
- `cancelResaleListing(uint256 tokenId) external`: Owner removes ticket from resale.

### 8.4 Verification Functions
- `verifyTicket(uint256 tokenId) external view returns (address owner, uint256 eventId, uint256 ticketPrice, bool isUsed, bool isListedForResale)`: Public view function for gate scanner or explorer check.
- `markAsUsed(uint256 tokenId) external`: Authorized organizer scans ticket, sets `isUsed = true`. Irreversible duplicate-entry prevention.

---

## 9. Events & Off-Chain Indexing (Web3j)

The Spring Boot backend listens for these events to update Supabase PostgreSQL:

```
Smart Contract (Sepolia)                Spring Boot Backend (Web3j)
         │                                         │
         │  emit TicketMinted(tokenId, buyer)      │
         ├────────────────────────────────────────>│  Update Supabase PostgreSQL:
         │                                         │  tickets.token_id = tokenId
         │                                         │  tickets.status = 'CONFIRMED'
         │                                         │
         │  emit TicketResold(tokenId, to, price)  │
         ├────────────────────────────────────────>│  Update Supabase PostgreSQL:
         │                                         │  tickets.owner_id = newUserId
         │                                         │  resale_listings.status = 'SOLD'
```

---

## 10. Automated Test Suite Specification

The automated Hardhat test suite (`blockchain/test/AegisTicket.test.js`) verifies all 10 features:

### Test Cases
1. **Access Control**:
   - `onlyOwner` can authorize and revoke organizers.
   - Non-owner calling `authorizeOrganizer` reverts.
   - Unauthorized wallet calling `registerEvent` reverts.
2. **Event Registration**:
   - Authorized organizer can register event.
   - Duplicate `eventId` registration reverts.
   - Zero capacity or zero price reverts.
3. **Primary Minting**:
   - Buyer can mint ticket with exact ETH value.
   - Underpayment or overpayment reverts.
   - Minting beyond `maxTickets` reverts with `"Event is sold out"`.
   - ETH is correctly forwarded to the organizer wallet.
4. **Transfer Controls (`_update` override)**:
   - Calling standard `transferFrom()` directly reverts with `"Direct peer-to-peer transfers disabled"`.
   - Calling standard `safeTransferFrom()` directly reverts.
   - Minting (`from == address(0)`) succeeds.
   - Resale transfer via `buyResaleTicket()` succeeds.
5. **Anti-Scalping Resale Cap**:
   - Listing at original face value succeeds.
   - Listing at lower price succeeds.
   - Listing at even 1 wei above original face value **strictly reverts** with `"Anti-scalping: resale price cannot exceed original face value"`.
6. **Official Resale Execution**:
   - Resale buyer receives NFT; seller receives ETH payment.
   - Seller cannot purchase their own resale ticket.
   - Resale state is cleared upon completion.
7. **FIFO Waitlist Reservation**:
   - Non-reserved buyer attempting to buy during active priority window reverts.
   - Designated `reservedBuyer` successfully buys during priority window.
   - Any buyer can purchase after `reservedUntil` timestamp expires.
8. **Entry Verification & Duplicate Prevention**:
   - `verifyTicket` returns accurate owner, event, and `isUsed` state.
   - Authorized organizer calls `markAsUsed` successfully.
   - Non-organizer calling `markAsUsed` reverts.
   - Calling `markAsUsed` a second time reverts with `"Ticket already used for entry"`.
   - Reselling an already-used ticket reverts with `"Cannot resell an already used ticket"`.
