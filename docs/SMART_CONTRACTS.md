# Aegis — Smart Contract Design

> This document describes the Solidity smart contract that powers Aegis's on-chain ticketing. Written for a third-year CS student who understands basic blockchain concepts but is new to Solidity development.

---

## Table of Contents

1. [Why a Smart Contract?](#why-a-smart-contract)
2. [Contract Architecture](#contract-architecture)
3. [Contract Design](#contract-design)
4. [Function Reference](#function-reference)
5. [Events (Logs)](#events-logs)
6. [Access Control](#access-control)
7. [Resale Price Enforcement](#resale-price-enforcement)
8. [Ticket Lifecycle On-Chain](#ticket-lifecycle-on-chain)
9. [Security Considerations](#security-considerations)
10. [Deployment Plan](#deployment-plan)

---

## Why a Smart Contract?

A smart contract is a program that lives on the blockchain. Once deployed, **nobody can change its rules** — not even the person who deployed it. This is exactly what we need for anti-scalping:

| Problem | Smart Contract Solution |
|---|---|
| Scalpers resell at 10× price | Contract enforces max resale price |
| Fake tickets | Each ticket is a unique NFT — verifiable on-chain |
| Duplicate entry | Contract tracks `isUsed` per token — can't use twice |
| Unauthorized transfers | Contract only allows transfers through approved functions |
| "Trust us" promises | Code is law — the rules are visible and immutable |

---

## Contract Architecture

We use **one main contract** that handles everything:

```
AegisTicket.sol
├── Inherits: ERC721 (OpenZeppelin)
├── Inherits: ERC721Enumerable (OpenZeppelin)  
├── Inherits: Ownable (OpenZeppelin)
│
├── Event Registration
│   └── registerEvent()
│
├── Ticket Minting
│   └── mintTicket()
│
├── Resale System
│   ├── listForResale()
│   ├── buyResaleTicket()
│   └── cancelResaleListing()
│
├── Verification
│   ├── verifyTicket()
│   └── markAsUsed()
│
└── Transfer Controls
    └── _update() override — blocks unapproved transfers
```

### Why One Contract?

- **Simplicity**: Easier to understand, test, and debug.
- **Lower gas costs**: No cross-contract calls.
- **Portfolio appropriate**: Multiple interacting contracts add complexity without proportional benefit for this project.
- **All features are tightly coupled**: Events, tickets, resale, and verification all relate to the same NFT tokens.

### Why ERC-721?

- ERC-721 is the standard for **non-fungible tokens** (NFTs).
- Each ticket is unique (different seat, different event, different owner).
- OpenZeppelin provides a battle-tested implementation we inherit from.
- ERC-721 gives us: `ownerOf()`, `transferFrom()`, `balanceOf()`, token tracking — all for free.

---

## Contract Design

### Data Structures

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
        address organizer;        // Organizer's wallet address
        uint256 maxTickets;       // Maximum tickets for this event
        uint256 ticketsMinted;    // How many minted so far
        uint256 ticketPrice;      // Price in wei
        uint256 maxResalePrice;   // Maximum resale price in wei
        bool isActive;            // Whether event is open for sales
    }

    struct TicketInfo {
        uint256 eventId;          // Which event this ticket is for
        bool isUsed;              // Has this ticket been scanned/used?
        bool isListedForResale;   // Is this ticket currently on resale?
        uint256 resalePrice;      // Current resale price (0 if not listed)
    }

    // ──────────────── State Variables ────────────────

    uint256 private _nextTokenId;                          // Counter for token IDs
    mapping(uint256 => EventInfo) public events;           // eventId → event data
    mapping(uint256 => TicketInfo) public tickets;         // tokenId → ticket data
    mapping(address => bool) public authorizedOrganizers;  // who can create events
    
    // ──────────────── Events (Logs) ────────────────

    event EventRegistered(uint256 indexed eventId, address indexed organizer, uint256 maxTickets);
    event TicketMinted(uint256 indexed tokenId, uint256 indexed eventId, address indexed buyer);
    event TicketListedForResale(uint256 indexed tokenId, uint256 price);
    event TicketResold(uint256 indexed tokenId, address indexed from, address indexed to, uint256 price);
    event ResaleListingCancelled(uint256 indexed tokenId);
    event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId);
    event OrganizerAuthorized(address indexed organizer);
    event OrganizerRevoked(address indexed organizer);
}
```

### Why These Design Choices?

- **`EventInfo` struct**: Groups all event data together. Uses `uint256` for prices (standard in Solidity — prices are in wei, the smallest ETH unit).
- **`TicketInfo` struct**: Tracks per-ticket state. `isUsed` and `isListedForResale` are booleans for gas efficiency.
- **`mapping` not `array`**: Mappings are O(1) lookup. We don't need to iterate all events or tickets on-chain (that's what PostgreSQL is for).
- **`authorizedOrganizers` mapping**: Only approved wallets can create events. The contract owner manages this list.
- **Solidity `event`s**: These are blockchain logs. They're cheap to emit and can be read by the backend to sync state. Not to be confused with "events" in the ticketing sense.

---

## Function Reference

### Administrative Functions

#### `authorizeOrganizer(address organizer)`
- **Who can call**: Contract owner only
- **What it does**: Adds a wallet to the authorized organizers list
- **Why**: Prevents random wallets from creating events

#### `revokeOrganizer(address organizer)`
- **Who can call**: Contract owner only
- **What it does**: Removes a wallet from the authorized organizers list

---

### Event Functions

#### `registerEvent(uint256 eventId, uint256 maxTickets, uint256 ticketPrice, uint256 maxResalePrice)`
- **Who can call**: Authorized organizers only
- **What it does**: Registers a new event on-chain
- **Checks**:
  - Caller is an authorized organizer
  - `eventId` doesn't already exist
  - `maxTickets > 0`
  - `maxResalePrice >= ticketPrice` (resale cap can't be below original price — or it can be, your choice, but usually ≥)
- **Emits**: `EventRegistered`

---

### Ticket Functions

#### `mintTicket(uint256 eventId) payable`
- **Who can call**: Anyone with a wallet
- **What it does**: Mints a new ticket NFT to the caller
- **Checks**:
  - Event exists and is active
  - `msg.value == ticketPrice` (correct payment)
  - `ticketsMinted < maxTickets` (not sold out)
- **Flow**:
  1. Increment `_nextTokenId`
  2. Mint ERC-721 token to `msg.sender`
  3. Store `TicketInfo` for the new token
  4. Increment `ticketsMinted`
  5. Transfer ETH to organizer
  6. Emit `TicketMinted`
- **Returns**: `tokenId`

---

### Resale Functions

#### `listForResale(uint256 tokenId, uint256 price)`
- **Who can call**: Token owner only
- **What it does**: Lists a ticket for resale
- **Checks**:
  - Caller owns the token
  - Ticket is not already listed
  - Ticket is not used
  - `price <= maxResalePrice` ← **This is the anti-scalping rule**
- **Emits**: `TicketListedForResale`

#### `buyResaleTicket(uint256 tokenId) payable`
- **Who can call**: Anyone with a wallet
- **What it does**: Buys a resale ticket
- **Checks**:
  - Ticket is listed for resale
  - `msg.value == resalePrice`
  - Buyer is not the seller
- **Flow**:
  1. Transfer ETH to seller
  2. Transfer NFT from seller to buyer (using `_transfer`)
  3. Clear resale listing
  4. Emit `TicketResold`

#### `cancelResaleListing(uint256 tokenId)`
- **Who can call**: Token owner only
- **What it does**: Removes a ticket from resale
- **Emits**: `ResaleListingCancelled`

---

### Verification Functions

#### `verifyTicket(uint256 tokenId) view returns (address owner, uint256 eventId, bool isUsed)`
- **Who can call**: Anyone (it's a read-only function — no gas cost)
- **What it does**: Returns ticket info for verification
- **Use case**: QR scanner reads token ID → backend calls this → confirms ticket is valid

#### `markAsUsed(uint256 tokenId)`
- **Who can call**: Event organizer only (the organizer of the ticket's event)
- **What it does**: Marks a ticket as used (scanned at entry)
- **Checks**:
  - Caller is the organizer of the ticket's event
  - Ticket is not already used
  - Ticket is not listed for resale (must delist first)
- **Emits**: `TicketUsed`
- **Why on-chain**: This is the duplicate-entry prevention. Once `isUsed = true`, it can never be set back to `false`.

---

## Events (Logs)

Blockchain events (logs) are how the backend stays in sync with the smart contract. When something happens on-chain, the contract emits an event that the backend can listen for.

### How the Backend Uses Events

```
Smart Contract                    Backend (Web3j listener)
     │                                   │
     │  emit TicketMinted(tokenId,       │
     │       eventId, buyer)             │
     │──────────────────────────────────>│
     │                                   │  Update tickets table:
     │                                   │  Set token_id, status=MINTED
     │                                   │
     │  emit TicketResold(tokenId,       │
     │       from, to, price)            │
     │──────────────────────────────────>│
     │                                   │  Update owner_id in tickets
     │                                   │  Update resale_listings status
```

### Event Index

| Event | When Emitted | Backend Action |
|---|---|---|
| `EventRegistered` | New event registered on-chain | Store `blockchain_event_id` |
| `TicketMinted` | New ticket purchased | Set `token_id`, status → MINTED |
| `TicketListedForResale` | Ticket listed for resale | Create resale listing record |
| `TicketResold` | Resale completed | Update owner, notify waitlist |
| `ResaleListingCancelled` | Resale cancelled | Update listing status |
| `TicketUsed` | Ticket scanned at entry | Set ticket status → USED |
| `OrganizerAuthorized` | New organizer approved | Update user role if needed |

---

## Access Control

### Who Can Do What?

```
┌────────────────────────────────────────────────────────────┐
│                    Contract Owner                          │
│  (The wallet that deployed the contract)                   │
│                                                            │
│  Can: authorizeOrganizer, revokeOrganizer                  │
│  Cannot: mint tickets, use tickets, bypass resale rules    │
└────────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────────┐
│                  Authorized Organizers                     │
│  (Wallets approved by contract owner)                      │
│                                                            │
│  Can: registerEvent, markAsUsed (their events only)        │
│  Cannot: authorize other organizers, bypass resale rules   │
└────────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────────┐
│                    Ticket Holders                          │
│  (Anyone who owns a ticket NFT)                            │
│                                                            │
│  Can: listForResale, cancelResaleListing                   │
│  Cannot: transfer directly (must use resale), set any      │
│          price (capped by maxResalePrice)                   │
└────────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────────┐
│                      Buyers                                │
│  (Anyone with a wallet and ETH)                            │
│                                                            │
│  Can: mintTicket, buyResaleTicket                           │
│  Cannot: mint beyond maxTickets, buy below/above price     │
└────────────────────────────────────────────────────────────┘
```

---

## Resale Price Enforcement

This is the **core anti-scalping mechanism**. Here's how it works:

### The Rule
```
resalePrice <= event.maxResalePrice
```

### Example
1. Organizer creates event: ticket price = 0.1 ETH, max resale = 0.15 ETH.
2. Alice buys a ticket for 0.1 ETH (gets NFT #42).
3. Alice wants to resell. She can set any price from 0 to 0.15 ETH.
4. Alice tries to list at 0.5 ETH → **REJECTED by smart contract**.
5. Alice lists at 0.12 ETH → ✅ Accepted.
6. Bob buys the resale ticket for 0.12 ETH.
7. 0.12 ETH goes to Alice. NFT #42 transfers to Bob.

### Why This Works
- The price check is in the smart contract. No one can bypass it.
- Not even the platform backend can override this — it's code on the blockchain.
- The organizer sets the maximum at event creation time, and it's immutable after that.

---

## Ticket Lifecycle On-Chain

```
                    mintTicket()
                         │
                         ▼
                    ┌─────────┐
                    │ MINTED  │ ─── NFT exists, owned by buyer
                    └────┬────┘
                         │
              ┌──────────┼──────────┐
              │          │          │
         listForResale() │     markAsUsed()
              │          │          │
              ▼          │          ▼
        ┌──────────┐     │    ┌──────────┐
        │  RESALE  │     │    │   USED   │ ─── Entry scanned, final state
        └────┬─────┘     │    └──────────┘
             │           │
     ┌───────┼───────┐   │
     │               │   │
 buyResale()    cancelResale()
     │               │   │
     ▼               └───┘
┌──────────┐
│ MINTED   │ ─── New owner, can resell or use
└──────────┘
```

### Key Rules
- A **USED** ticket can never go back to any other state (immutable).
- A **RESALE** ticket cannot be used — must be delisted first.
- Direct ERC-721 `transferFrom()` is **blocked** — tickets can only move through `buyResaleTicket()`.

---

## Security Considerations

### 1. Blocking Direct Transfers

Standard ERC-721 includes `transferFrom()` and `safeTransferFrom()`. If we leave these enabled, people could bypass the resale system. We override `_update()` (OpenZeppelin v5's transfer hook) to block unauthorized transfers:

```solidity
function _update(address to, uint256 tokenId, address auth) 
    internal override(ERC721, ERC721Enumerable) returns (address) 
{
    // Only allow transfers through our controlled functions
    // (minting and resale purchase set an internal flag)
    require(_isApprovedTransfer[tokenId], "Direct transfers disabled");
    delete _isApprovedTransfer[tokenId];
    return super._update(to, tokenId, auth);
}
```

### 2. Reentrancy Protection

When sending ETH (to organizer on mint, to seller on resale), we follow the **checks-effects-interactions** pattern:
1. Check all conditions
2. Update state (clear listing, transfer token)
3. Send ETH last

For extra safety, we can use OpenZeppelin's `ReentrancyGuard`.

### 3. Integer Overflow

Solidity 0.8+ has built-in overflow checking. `uint256` won't silently wrap around — the transaction will revert.

### 4. Front-Running Mitigation

For a portfolio project, basic front-running protection isn't critical. But we note: `buyResaleTicket()` specifies the exact price with `msg.value`, so a front-runner can't change the price between the buyer's decision and their transaction.

### 5. Gas Optimization

- Use `uint256` for all numbers (it's actually the cheapest type in the EVM).
- Minimize storage writes (each `SSTORE` costs 20,000 gas).
- Use events for data that only needs to be read off-chain.

---

## Deployment Plan

### Step 1: Local Development (Hardhat)

```bash
# In the blockchain/ directory
npx hardhat compile          # Compile the contract
npx hardhat test             # Run tests
npx hardhat node             # Start local blockchain
npx hardhat run scripts/deploy.js --network localhost  # Deploy locally
```

### Step 2: Sepolia Testnet Deployment

```bash
# Prerequisites:
# 1. Get Sepolia ETH from a faucet (free test ETH)
# 2. Set up Infura/Alchemy account for RPC URL
# 3. Add deployer private key to .env

npx hardhat run scripts/deploy.js --network sepolia
```

### Step 3: Post-Deployment

After deployment:
1. Copy the contract address from the deployment output.
2. Add it to the backend's `.env` (`CONTRACT_ADDRESS=0x...`).
3. Add it to the frontend's `.env` (`VITE_CONTRACT_ADDRESS=0x...`).
4. The ABI (contract interface) is auto-generated in `blockchain/artifacts/`.
5. Copy the ABI JSON to the frontend for ethers.js.

### Hardhat Configuration

```javascript
// blockchain/hardhat.config.js
require("@nomicfoundation/hardhat-toolbox");
require("dotenv").config();

module.exports = {
  solidity: "0.8.20",
  networks: {
    sepolia: {
      url: process.env.SEPOLIA_RPC_URL,
      accounts: [process.env.DEPLOYER_PRIVATE_KEY]
    }
  }
};
```

### Deployment Script

```javascript
// blockchain/scripts/deploy.js
const hre = require("hardhat");

async function main() {
  const AegisTicket = await hre.ethers.getContractFactory("AegisTicket");
  const aegisTicket = await AegisTicket.deploy();
  await aegisTicket.waitForDeployment();
  
  const address = await aegisTicket.getAddress();
  console.log("AegisTicket deployed to:", address);
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
```

---

## Testing Strategy

### What to Test

| Test | What It Verifies |
|---|---|
| `should register an event` | Organizer can create events |
| `should reject unauthorized event registration` | Non-organizers can't create events |
| `should mint a ticket` | Ticket minting works with correct payment |
| `should reject minting with wrong price` | Price validation works |
| `should reject minting when sold out` | Max tickets enforced |
| `should list ticket for resale` | Owner can list |
| `should reject resale above max price` | **Anti-scalping rule enforced** |
| `should complete resale purchase` | NFT and ETH transfer correctly |
| `should block direct transfers` | `transferFrom` blocked |
| `should mark ticket as used` | Entry scanning works |
| `should reject double entry` | Can't use ticket twice |

### Testing Framework

Tests are written in JavaScript using Hardhat's testing framework (Mocha + Chai + ethers.js):

```javascript
// blockchain/test/AegisTicket.test.js
const { expect } = require("chai");
const { ethers } = require("hardhat");

describe("AegisTicket", function () {
  it("should reject resale above max price", async function () {
    // ... setup ...
    await expect(
      aegisTicket.connect(seller).listForResale(tokenId, tooHighPrice)
    ).to.be.revertedWith("Price exceeds maximum resale price");
  });
});
```
