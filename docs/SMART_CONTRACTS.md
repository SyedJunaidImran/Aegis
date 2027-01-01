# Aegis — Smart Contract Design (`AegisTicket.sol`)

> **Document Focus**: Full technical design, Solidity implementation, access control, anti-scalping mechanisms, relayer architecture, and testing strategy for the Aegis smart contract.  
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
7. [Entry Verification & Backend Relayer Architecture](#7-entry-verification--backend-relayer-architecture)
8. [FIFO Waitlist: Loop-Free $O(1)$ Allocation](#8-fifo-waitlist-loop-free-o1-allocation)
9. [Hardcoded Supply Cap & Concurrent Minting](#9-hardcoded-supply-cap--concurrent-minting)
10. [Complete Function Reference Explained](#10-complete-function-reference-explained)
11. [Events & Off-Chain Indexing (Web3j)](#11-events--off-chain-indexing-web3j)
12. [Automated Test Suite Specification](#12-automated-test-suite-specification)

---

## 1. Role Division: ethers.js vs. Web3j vs. Solidity

| Component | Technology | Primary Role |
|---|---|---|
| **Frontend Web3 Client** | **ethers.js v6** + MetaMask | Connects to user wallet, prompts user for transaction approvals (`mintTicket`, `listForResale`, `buyResaleTicket`), and broadcasts signed transactions to Sepolia. |
| **Backend Web3 Client** | **Web3j** (Java 21) | Reads contract state, monitors events, queries transaction receipts by `txHash`, executes entry check-in via relayer key, and reconciles database state. **Never marks a ticket confirmed without a verified receipt.** |
| **On-Chain Truth Authority**| **Solidity Smart Contract** (`AegisTicket.sol`) | The single immutable authority for ticket existence, NFT token ID ownership, anti-scalping price caps, hard supply limits, and atomic gate entry status (`isUsed`). |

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
| **10**| **On-Chain Entry & Duplicate Prevention** | `markAsUsed(tokenId)` sets permanent one-way `isUsed = true` flag atomically |

---

## 3. Contract Architecture & OpenZeppelin v5 Inheritance

```
AegisTicket.sol
├── OpenZeppelin ERC721           (Core NFT standard: ownership, metadata)
├── OpenZeppelin ERC721Enumerable (On-chain token enumeration & indexing)
└── OpenZeppelin Ownable          (Contract deployer administrative controls)
```

---

## 4. Data Structures & State Variables

```solidity
// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "@openzeppelin/contracts/token/ERC721/ERC721.sol";
import "@openzeppelin/contracts/token/ERC721/extensions/ERC721Enumerable.sol";
import "@openzeppelin/contracts/access/Ownable.sol";

contract AegisTicket is ERC721, ERC721Enumerable, Ownable {

    struct EventInfo {
        uint256 eventId;          // Matches backend event ID
        address organizer;        // Authorized organizer wallet
        uint256 maxTickets;       // Total ticket supply capacity (hard cap)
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

    uint256 private _nextTokenId;

    mapping(uint256 => EventInfo) public events;
    mapping(uint256 => TicketInfo) public tickets;
    mapping(address => bool) public authorizedOrganizers;
    mapping(uint256 => mapping(address => bool)) public gateOperators;
    mapping(address => bool) public authorizedRelayers;
    mapping(uint256 => bool) private _isApprovedTransfer;

    // Events
    event EventRegistered(uint256 indexed eventId, address indexed organizer, uint256 maxTickets, uint256 ticketPrice);
    event TicketMinted(uint256 indexed tokenId, uint256 indexed eventId, address indexed buyer, uint256 price);
    event TicketListedForResale(uint256 indexed tokenId, uint256 price, address indexed reservedBuyer, uint256 reservedUntil);
    event TicketResold(uint256 indexed tokenId, address indexed seller, address indexed buyer, uint256 price);
    event ResaleListingCancelled(uint256 indexed tokenId);
    event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId);
    event OrganizerAuthorized(address indexed organizer);
    event OrganizerRevoked(address indexed organizer);
    event GateOperatorSet(uint256 indexed eventId, address indexed operator, bool authorized);
    event RelayerSet(address indexed relayer, bool authorized);
}
```

---

## 5. Anti-Scalping: Smart-Contract-Enforced Face-Value Cap

In `listForResale()`:
```solidity
uint256 eventId = tickets[tokenId].eventId;
uint256 originalPrice = events[eventId].ticketPrice;

require(
    price <= originalPrice, 
    "Anti-scalping: resale price cannot exceed original face value"
);
require(price > 0, "Resale price must be greater than zero");
```
- No user, organizer, or admin can list a ticket above its primary issue price.
- Secondary scalping is mathematically barred at the EVM bytecode level.

---

## 6. Controlled Transfers: OpenZeppelin v5 `_update` Override

```solidity
function _update(
    address to, 
    uint256 tokenId, 
    address auth
) internal override(ERC721, ERC721Enumerable) returns (address) {
    address from = _ownerOf(tokenId);

    // CASE 1: Minting (from == address(0))
    if (from == address(0)) {
        require(_isApprovedTransfer[tokenId], "Direct minting unauthorized");
        delete _isApprovedTransfer[tokenId];
    }
    // CASE 2: Burning (to == address(0))
    else if (to == address(0)) {
        // Burning permitted for cancellations
    }
    // CASE 3: Peer-to-peer transfer (from != 0 && to != 0)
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

---

## 7. Entry Verification & Backend Relayer Architecture

### Multi-Tier Caller Permission in `markAsUsed()`
```solidity
function markAsUsed(uint256 tokenId) external {
    TicketInfo storage ticket = tickets[tokenId];
    uint256 eventId = ticket.eventId;
    address organizer = events[eventId].organizer;

    require(
        msg.sender == organizer ||
        gateOperators[eventId][msg.sender] ||
        authorizedRelayers[msg.sender],
        "Caller is not authorized to verify entry"
    );

    require(!ticket.isUsed, "Ticket already used for entry");
    require(!ticket.isListedForResale, "Cannot use ticket while listed for resale");

    // Atomic one-way state transition
    ticket.isUsed = true;

    emit TicketUsed(tokenId, eventId);
}
```

### Key Technical Aspects:
1. **Gasless Scanning for Gate Staff**: The Spring Boot backend acts as an authorized relayer (`authorizedRelayers[relayer] = true`), submitting the transaction and paying gas so staff phones do not need crypto wallets.
2. **Atomic Duplicate Prevention**: The state check `require(!ticket.isUsed)` and the assignment `ticket.isUsed = true` execute in a single atomic transaction. Two scanners submitting for the same ticket concurrently will have the second transaction revert immediately.

---

## 8. FIFO Waitlist: Loop-Free $O(1)$ Allocation

Solidity loops are strictly avoided to prevent block gas limit DoS attacks.
- PostgreSQL manages queue order (`position = 1, 2, 3...`).
- When a ticket is listed, the contract sets:
  ```solidity
  tickets[tokenId].reservedBuyer = reservedBuyer;
  tickets[tokenId].reservedUntil = block.timestamp + reservationDuration;
  ```
- In `buyResaleTicket()`:
  ```solidity
  if (ticket.reservedBuyer != address(0) && block.timestamp <= ticket.reservedUntil) {
      require(
          msg.sender == ticket.reservedBuyer,
          "Ticket is temporarily reserved for waitlist buyer"
      );
  }
  ```
- **Constant $O(1)$ gas complexity**: Only the designated waitlist address can purchase before expiration. Once expired, it opens to the next eligible candidate or the public.

---

## 9. Hardcoded Supply Cap & Concurrent Minting

```solidity
require(eventItem.ticketsMinted < eventItem.maxTickets, "Event is sold out");
```
- **Atomic Serial Execution**: The EVM executes transactions serially. If two buyers attempt to buy the last ticket simultaneously, the first transaction increments `ticketsMinted` to `maxTickets`. The second transaction evaluates `ticketsMinted < maxTickets` to `false` and reverts.
- **Refunds**: Reverted transactions automatically refund the buyer's ETH.
- **Off-Chain Reservation Expiration Recovery**: If User A's off-chain database reservation expired after 10 minutes, but their transaction was pending in the Sepolia mempool and mines at minute 11, the contract accepts the mint (provided the event is not sold out). The backend reconciliation worker detects the on-chain mint and restores User A's record to `CONFIRMED`.

---

## 10. Complete Function Reference Explained

### `authorizeOrganizer(address organizer)`
- **Who calls**: Contract deployer (`onlyOwner`).
- **What it does**: Grants an organizer wallet permission to register events.

### `setGateOperator(uint256 eventId, address operator, bool authorized)`
- **Who calls**: Event organizer or contract owner.
- **What it does**: Grants a staff member's wallet address authority to scan tickets for a specific event.

### `setAuthorizedRelayer(address relayer, bool authorized)`
- **Who calls**: Contract deployer (`onlyOwner`).
- **What it does**: Whitelists the backend relayer address to submit gas-sponsored entry transactions.

### `registerEvent(uint256 eventId, uint256 maxTickets, uint256 ticketPrice)`
- **Who calls**: Authorized organizer.
- **What it does**: Creates an event record with a hardcoded ticket supply ceiling and fixed face-value price.

### `mintTicket(uint256 eventId) payable`
- **Who calls**: Public buyer.
- **What it does**: Verifies exact payment, enforces capacity limit, mints ERC-721 NFT, and forwards ETH directly to organizer.

### `listForResale(uint256 tokenId, uint256 price, address reservedBuyer, uint256 reservationDuration)`
- **Who calls**: Ticket NFT owner.
- **What it does**: Lists ticket for resale. Reverts if price exceeds original face value. Optionally reserves for waitlist buyer.

### `buyResaleTicket(uint256 tokenId) payable`
- **Who calls**: Buyer (or reserved waitlist candidate).
- **What it does**: Verifies payment, enforces waitlist reservation window, forwards ETH to seller, and executes controlled NFT transfer.

### `cancelResaleListing(uint256 tokenId)`
- **Who calls**: Ticket NFT owner.
- **What it does**: Delists ticket from resale.

### `verifyTicket(uint256 tokenId) view`
- **Who calls**: Anyone (free read call).
- **What it does**: Returns current owner, event ID, face-value price, and `isUsed` status.

### `markAsUsed(uint256 tokenId)`
- **Who calls**: Organizer, Gate Operator, or Backend Relayer.
- **What it does**: Atomically sets `isUsed = true`, preventing duplicate admission.

---

## 11. Events & Off-Chain Indexing (Web3j)

- `EventRegistered(eventId, organizer, maxTickets, ticketPrice)`
- `TicketMinted(tokenId, eventId, buyer, price)`
- `TicketListedForResale(tokenId, price, reservedBuyer, reservedUntil)`
- `TicketResold(tokenId, seller, buyer, price)`
- `ResaleListingCancelled(tokenId)`
- `TicketUsed(tokenId, eventId)`
- `GateOperatorSet(eventId, operator, authorized)`
- `RelayerSet(relayer, authorized)`

---

## 12. Automated Test Suite Specification

Hardhat automated tests (`blockchain/test/AegisTicket.test.js`) cover:
1. Owner authorizations (organizer, backend relayer).
2. Organizer gate operator assignments.
3. Event registration validation (duplicate prevention, capacity $> 0$).
4. Primary minting and on-chain supply ceiling enforcement.
5. Direct transfer blocking (`transferFrom` and `safeTransferFrom` revert).
6. Anti-scalping face-value resale cap enforcement ($+1$ wei reverts).
7. Resale purchase and atomic payment forwarding.
8. Loop-free FIFO waitlist priority reservation and expiration.
9. Gate entry verification via organizer, gate operator, and backend relayer.
10. Atomic duplicate check-in prevention (`markAsUsed` called twice reverts).
