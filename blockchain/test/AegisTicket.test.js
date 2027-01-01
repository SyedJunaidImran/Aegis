const { expect } = require("chai");
const { ethers } = require("hardhat");
const { time } = require("@nomicfoundation/hardhat-network-helpers");

describe("AegisTicket Smart Contract", function () {
  let aegisTicket;
  let owner;
  let organizer;
  let organizer2;
  let gateOperator;
  let backendRelayer;
  let buyer1;
  let buyer2;
  let waitlistBuyer;
  let unauthorized;
  let waitlistBuyer2;
  let waitlistBuyer3;

  const EVENT_ID = 101;
  const EVENT_ID_2 = 102;
  const MAX_TICKETS = 5;
  const TICKET_PRICE = ethers.parseEther("0.05"); // 0.05 ETH face value

  beforeEach(async function () {
    [
      owner,
      organizer,
      organizer2,
      gateOperator,
      backendRelayer,
      buyer1,
      buyer2,
      waitlistBuyer,
      unauthorized,
      waitlistBuyer2,
      waitlistBuyer3,
    ] = await ethers.getSigners();

    const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
    aegisTicket = await AegisTicketFactory.deploy();
    await aegisTicket.waitForDeployment();

    // Owner authorizes organizer 1 and organizer 2
    await aegisTicket.connect(owner).authorizeOrganizer(organizer.address);
    await aegisTicket.connect(owner).authorizeOrganizer(organizer2.address);

    // Owner authorizes dedicated backend relayer (AEGIS_RELAYER_PRIVATE_KEY)
    await aegisTicket.connect(owner).setAuthorizedRelayer(backendRelayer.address, true);

    // Organizer 1 registers Event 101
    await aegisTicket
      .connect(organizer)
      .registerEvent(EVENT_ID, MAX_TICKETS, TICKET_PRICE);

    // Organizer 2 registers Event 102
    await aegisTicket
      .connect(organizer2)
      .registerEvent(EVENT_ID_2, MAX_TICKETS, TICKET_PRICE);

    // Organizer 1 designates gate operator for Event 101
    await aegisTicket
      .connect(organizer)
      .setGateOperator(EVENT_ID, gateOperator.address, true);
  });

  // =========================================================================
  // 1. Organizer Authorization & Relayer Access Control
  // =========================================================================
  describe("1. Organizer Authorization & Relayer Access Control", function () {
    it("should allow contract owner to authorize a new organizer", async function () {
      const newOrg = unauthorized.address;
      await expect(aegisTicket.connect(owner).authorizeOrganizer(newOrg))
        .to.emit(aegisTicket, "OrganizerAuthorized")
        .withArgs(newOrg);

      expect(await aegisTicket.authorizedOrganizers(newOrg)).to.be.true;
    });

    it("should reject non-owner attempting to authorize an organizer", async function () {
      await expect(
        aegisTicket.connect(unauthorized).authorizeOrganizer(unauthorized.address)
      ).to.be.revertedWithCustomError(aegisTicket, "OwnableUnauthorizedAccount");
    });

    it("should allow contract owner to revoke an authorized organizer", async function () {
      await expect(aegisTicket.connect(owner).revokeOrganizer(organizer.address))
        .to.emit(aegisTicket, "OrganizerRevoked")
        .withArgs(organizer.address);

      expect(await aegisTicket.authorizedOrganizers(organizer.address)).to.be.false;
    });

    it("should allow owner to authorize and revoke dedicated backend relayer", async function () {
      expect(await aegisTicket.authorizedRelayers(backendRelayer.address)).to.be.true;

      await aegisTicket.connect(owner).setAuthorizedRelayer(backendRelayer.address, false);
      expect(await aegisTicket.authorizedRelayers(backendRelayer.address)).to.be.false;
    });

    it("should allow organizer to designate a gate operator", async function () {
      expect(await aegisTicket.gateOperators(EVENT_ID, gateOperator.address)).to.be.true;

      await aegisTicket
        .connect(organizer)
        .setGateOperator(EVENT_ID, gateOperator.address, false);
      expect(await aegisTicket.gateOperators(EVENT_ID, gateOperator.address)).to.be.false;
    });
  });

  // =========================================================================
  // 2. On-Chain Event Registration
  // =========================================================================
  describe("2. On-Chain Event Registration", function () {
    it("should allow authorized organizer to register a valid event", async function () {
      const newEventId = 202;
      const capacity = 100;
      const price = ethers.parseEther("0.1");

      await expect(
        aegisTicket.connect(organizer).registerEvent(newEventId, capacity, price)
      )
        .to.emit(aegisTicket, "EventRegistered")
        .withArgs(newEventId, organizer.address, capacity, price);

      const eventInfo = await aegisTicket.events(newEventId);
      expect(eventInfo.organizer).to.equal(organizer.address);
      expect(eventInfo.maxTickets).to.equal(capacity);
      expect(eventInfo.ticketPrice).to.equal(price);
      expect(eventInfo.isActive).to.be.true;
    });

    it("should reject unauthorized account registering an event", async function () {
      await expect(
        aegisTicket.connect(unauthorized).registerEvent(303, 10, TICKET_PRICE)
      ).to.be.revertedWith("Caller is not an authorized organizer");
    });

    it("should reject duplicate event registration", async function () {
      await expect(
        aegisTicket.connect(organizer).registerEvent(EVENT_ID, 10, TICKET_PRICE)
      ).to.be.revertedWith("Event ID already registered");
    });

    it("should reject zero ticket capacity or zero ticket price", async function () {
      await expect(
        aegisTicket.connect(organizer).registerEvent(404, 0, TICKET_PRICE)
      ).to.be.revertedWith("Capacity must be greater than zero");

      await expect(
        aegisTicket.connect(organizer).registerEvent(405, 50, 0)
      ).to.be.revertedWith("Ticket price must be greater than zero");
    });
  });

  // =========================================================================
  // 3. Primary Ticket Minting (ERC-721)
  // =========================================================================
  describe("3. Primary Ticket Minting & Hardcoded Supply Enforcement", function () {
    it("should mint a ticket NFT when buyer sends exact payment", async function () {
      const initialOrganizerBalance = await ethers.provider.getBalance(organizer.address);

      const tx = await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, {
        value: TICKET_PRICE,
      });

      await expect(tx)
        .to.emit(aegisTicket, "TicketMinted")
        .withArgs(1, EVENT_ID, buyer1.address, TICKET_PRICE);

      // Verify ownership
      expect(await aegisTicket.ownerOf(1)).to.equal(buyer1.address);
      expect(await aegisTicket.balanceOf(buyer1.address)).to.equal(1);

      // Verify ETH payment forwarded to organizer
      const finalOrganizerBalance = await ethers.provider.getBalance(organizer.address);
      expect(finalOrganizerBalance - initialOrganizerBalance).to.equal(TICKET_PRICE);
    });

    it("should reject minting when payment is incorrect", async function () {
      // Underpayment
      await expect(
        aegisTicket.connect(buyer1).mintTicket(EVENT_ID, {
          value: ethers.parseEther("0.02"),
        })
      ).to.be.revertedWith("Exact ticket price must be sent in ETH");

      // Overpayment
      await expect(
        aegisTicket.connect(buyer1).mintTicket(EVENT_ID, {
          value: ethers.parseEther("0.10"),
        })
      ).to.be.revertedWith("Exact ticket price must be sent in ETH");
    });

    it("should enforce maximum ticket supply ceiling directly on-chain", async function () {
      // Mint all 5 tickets
      for (let i = 0; i < MAX_TICKETS; i++) {
        await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
      }

      // 6th ticket must revert (on-chain serial check)
      await expect(
        aegisTicket.connect(buyer2).mintTicket(EVENT_ID, { value: TICKET_PRICE })
      ).to.be.revertedWith("Event is sold out");
    });
  });

  // =========================================================================
  // 4. Controlled Transfers: Direct Transfer Blocking
  // =========================================================================
  describe("4. Controlled Transfers & Anti-Bypass", function () {
    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
    });

    it("should BLOCK direct transferFrom between peers", async function () {
      await expect(
        aegisTicket.connect(buyer1).transferFrom(buyer1.address, buyer2.address, 1)
      ).to.be.revertedWith("Direct transfers disabled. Use official Aegis resale.");
    });

    it("should BLOCK direct safeTransferFrom between peers", async function () {
      await expect(
        aegisTicket
          .connect(buyer1)
          ["safeTransferFrom(address,address,uint256)"](buyer1.address, buyer2.address, 1)
      ).to.be.revertedWith("Direct transfers disabled. Use official Aegis resale.");
    });
  });

  // =========================================================================
  // 5. Anti-Scalping: Face-Value Resale Price Enforcement
  // =========================================================================
  describe("5. Anti-Scalping Resale Price Enforcement", function () {
    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
    });

    it("should allow listing at exact original face value", async function () {
      await expect(
        aegisTicket
          .connect(buyer1)
          .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0)
      )
        .to.emit(aegisTicket, "TicketListedForResale")
        .withArgs(1, TICKET_PRICE, ethers.ZeroAddress, 0);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isListedForResale).to.be.true;
      expect(ticket.resalePrice).to.equal(TICKET_PRICE);
    });

    it("should allow listing below original face value (discounted resale)", async function () {
      const discountPrice = ethers.parseEther("0.03");
      await expect(
        aegisTicket
          .connect(buyer1)
          .listForResale(1, discountPrice, ethers.ZeroAddress, 0)
      ).to.not.be.reverted;

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.resalePrice).to.equal(discountPrice);
    });

    it("should STRICTLY REVERT when listing even 1 wei above face value", async function () {
      const scalpPrice = TICKET_PRICE + 1n; // 1 wei above face value

      await expect(
        aegisTicket
          .connect(buyer1)
          .listForResale(1, scalpPrice, ethers.ZeroAddress, 0)
      ).to.be.revertedWith("Anti-scalping: resale price cannot exceed original face value");
    });

    it("should reject non-owner attempting to list a ticket", async function () {
      await expect(
        aegisTicket
          .connect(unauthorized)
          .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0)
      ).to.be.revertedWith("Caller is not ticket owner");
    });

    it("should allow owner to cancel an active resale listing", async function () {
      await aegisTicket
        .connect(buyer1)
        .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0);

      await expect(aegisTicket.connect(buyer1).cancelResaleListing(1))
        .to.emit(aegisTicket, "ResaleListingCancelled")
        .withArgs(1);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isListedForResale).to.be.false;
      expect(ticket.resalePrice).to.equal(0);
    });
  });

  // =========================================================================
  // 6. Official Resale Execution, Payment Ordering & Reentrancy Defenses
  // =========================================================================
  describe("6. Official Resale Execution & Security Defenses", function () {
    const RESALE_PRICE = ethers.parseEther("0.04");

    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
      await aegisTicket
        .connect(buyer1)
        .listForResale(1, RESALE_PRICE, ethers.ZeroAddress, 0);
    });

    it("should complete official resale: transfer NFT to buyer and ETH to seller", async function () {
      const initialSellerBalance = await ethers.provider.getBalance(buyer1.address);

      const tx = await aegisTicket.connect(buyer2).buyResaleTicket(1, {
        value: RESALE_PRICE,
      });

      await expect(tx)
        .to.emit(aegisTicket, "TicketResold")
        .withArgs(1, buyer1.address, buyer2.address, RESALE_PRICE);

      // Verify new NFT owner is buyer2
      expect(await aegisTicket.ownerOf(1)).to.equal(buyer2.address);

      // Verify seller received resale payment
      const finalSellerBalance = await ethers.provider.getBalance(buyer1.address);
      expect(finalSellerBalance - initialSellerBalance).to.equal(RESALE_PRICE);

      // Verify listing state cleared
      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isListedForResale).to.be.false;
      expect(ticket.resalePrice).to.equal(0);
    });

    it("should reject seller buying their own resale ticket", async function () {
      await expect(
        aegisTicket.connect(buyer1).buyResaleTicket(1, { value: RESALE_PRICE })
      ).to.be.revertedWith("Seller cannot purchase own ticket");
    });

    it("should reject purchase with incorrect payment amount", async function () {
      await expect(
        aegisTicket.connect(buyer2).buyResaleTicket(1, {
          value: ethers.parseEther("0.02"),
        })
      ).to.be.revertedWith("Exact resale price must be sent in ETH");
    });

    it("should prevent malicious seller from reentrancy attack during payment callback", async function () {
      // Deploy MaliciousSeller contract
      const MaliciousSellerFactory = await ethers.getContractFactory("MaliciousSeller");
      const maliciousSeller = await MaliciousSellerFactory.deploy(await aegisTicket.getAddress());
      await maliciousSeller.waitForDeployment();

      // MaliciousSeller buys ticket 2
      await maliciousSeller.buyTicket(EVENT_ID, { value: TICKET_PRICE });
      expect(await aegisTicket.ownerOf(2)).to.equal(await maliciousSeller.getAddress());

      // MaliciousSeller lists ticket 2 for resale
      await maliciousSeller.listTicket(2, RESALE_PRICE);

      // Configure MaliciousSeller to attempt re-listing ticket 2 upon receiving ETH
      await maliciousSeller.configureAttack(true, false);

      // Buyer purchases resale ticket from malicious seller
      const tx = await aegisTicket.connect(buyer2).buyResaleTicket(2, { value: RESALE_PRICE });
      await tx.wait();

      // Verify NFT was safely transferred to buyer2 despite reentrancy attempt
      expect(await aegisTicket.ownerOf(2)).to.equal(buyer2.address);

      // Verify that the reentrancy attack failed inside MaliciousSeller's fallback
      expect(await maliciousSeller.reentrancyReverted()).to.be.true;
      expect(await maliciousSeller.reentrancySucceeded()).to.be.false;
    });

    it("should revert entire transaction and roll back NFT transfer if seller payment fails", async function () {
      const MaliciousSellerFactory = await ethers.getContractFactory("MaliciousSeller");
      const maliciousSeller = await MaliciousSellerFactory.deploy(await aegisTicket.getAddress());
      await maliciousSeller.waitForDeployment();

      // MaliciousSeller buys ticket 2
      await maliciousSeller.buyTicket(EVENT_ID, { value: TICKET_PRICE });
      await maliciousSeller.listTicket(2, RESALE_PRICE);

      // Configure MaliciousSeller to REJECT ETH payments
      await maliciousSeller.configureAttack(false, true);

      // Buyer attempts to buy ticket 2 -> Must revert because payment transfer fails
      await expect(
        aegisTicket.connect(buyer2).buyResaleTicket(2, { value: RESALE_PRICE })
      ).to.be.revertedWith("Payment transfer to seller failed");

      // Verify NFT transfer was rolled back: seller still owns the ticket
      expect(await aegisTicket.ownerOf(2)).to.equal(await maliciousSeller.getAddress());

      // Verify listing state was rolled back: ticket is still listed
      const ticket = await aegisTicket.tickets(2);
      expect(ticket.isListedForResale).to.be.true;
      expect(ticket.resalePrice).to.equal(RESALE_PRICE);
    });
  });

  // =========================================================================
  // 7. On-Chain FIFO Reservation Reassignment & Security Hardening
  // =========================================================================
  describe("7. On-Chain FIFO Reservation Reassignment & Security Hardening", function () {
    const PRIORITY_DURATION = 900; // 15 minutes in seconds
    const NEW_DURATION = 1800; // 30 minutes in seconds

    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
      await aegisTicket
        .connect(buyer1)
        .listForResale(1, TICKET_PRICE, waitlistBuyer.address, PRIORITY_DURATION);
    });

    it("1. Authorized relayer can reassign an expired reservation", async function () {
      // Advance time past the initial 15-minute window
      await time.increase(PRIORITY_DURATION + 1);

      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION)
      )
        .to.emit(aegisTicket, "ResaleReservationUpdated");

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.reservedBuyer).to.equal(waitlistBuyer2.address);
      expect(ticket.reservedUntil).to.be.gt(await time.latest());
    });

    it("2. Unauthorized wallet cannot reassign a reservation", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      await expect(
        aegisTicket
          .connect(unauthorized)
          .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION)
      ).to.be.revertedWith("Caller is not authorized to update reservation");
    });

    it("3. Organizer without the required authorization cannot reassign", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      // Organizer is authorized for event registration, but NOT as relayer/owner
      await expect(
        aegisTicket
          .connect(organizer)
          .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION)
      ).to.be.revertedWith("Caller is not authorized to update reservation");
    });

    it("4. Reassignment before expiry is rejected", async function () {
      // Advance time by only 500s (within the 900s window)
      await time.increase(500);

      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION)
      ).to.be.revertedWith("Previous reservation has not expired");
    });

    it("5. Reassignment to the zero address with a nonzero duration is rejected", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, ethers.ZeroAddress, NEW_DURATION)
      ).to.be.revertedWith("Reservation duration must be zero when clearing");
    });

    it("6. Invalid reservation duration is rejected", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      // Nonzero buyer with zero duration
      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, waitlistBuyer2.address, 0)
      ).to.be.revertedWith("Reservation duration must be greater than zero");
    });

    it("7. New reserved buyer alone can purchase during the new reservation", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      await aegisTicket
        .connect(backendRelayer)
        .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION);

      // waitlistBuyer2 purchases successfully
      await expect(
        aegisTicket.connect(waitlistBuyer2).buyResaleTicket(1, { value: TICKET_PRICE })
      )
        .to.emit(aegisTicket, "TicketResold")
        .withArgs(1, buyer1.address, waitlistBuyer2.address, TICKET_PRICE);

      expect(await aegisTicket.ownerOf(1)).to.equal(waitlistBuyer2.address);
    });

    it("8. Previous buyer cannot purchase after reassignment", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      await aegisTicket
        .connect(backendRelayer)
        .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION);

      // Previous buyer (waitlistBuyer) attempts to purchase -> strictly rejected
      await expect(
        aegisTicket.connect(waitlistBuyer).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.be.revertedWith("Ticket is temporarily reserved for waitlist buyer");
    });

    it("9. Unrelated wallet cannot purchase after the previous reservation expires but before reassignment", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      // Unrelated wallet attempts direct purchase while expired reservation is awaiting reassignment
      await expect(
        aegisTicket.connect(buyer2).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.be.revertedWith("Reservation expired and awaiting reassignment");
    });

    it("10. Public purchase is rejected while reassignment is pending", async function () {
      await time.increase(PRIORITY_DURATION + 100);

      // Even the original reserved buyer cannot purchase once expired
      await expect(
        aegisTicket.connect(waitlistBuyer).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.be.revertedWith("Reservation expired and awaiting reassignment");

      // Random public caller is rejected
      await expect(
        aegisTicket.connect(unauthorized).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.be.revertedWith("Reservation expired and awaiting reassignment");
    });

    it("11. Public purchase succeeds after authorized reservation clearing", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      // Relayer clears reservation when waitlist queue is exhausted
      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, ethers.ZeroAddress, 0)
      )
        .to.emit(aegisTicket, "ResaleReservationUpdated")
        .withArgs(1, waitlistBuyer.address, ethers.ZeroAddress, 0);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.reservedBuyer).to.equal(ethers.ZeroAddress);
      expect(ticket.reservedUntil).to.equal(0);

      // Now public purchase succeeds for any buyer
      await expect(
        aegisTicket.connect(buyer2).buyResaleTicket(1, { value: TICKET_PRICE })
      )
        .to.emit(aegisTicket, "TicketResold")
        .withArgs(1, buyer1.address, buyer2.address, TICKET_PRICE);

      expect(await aegisTicket.ownerOf(1)).to.equal(buyer2.address);
    });

    it("12. A second expired reservation can be reassigned to the next FIFO buyer", async function () {
      // 1. Expire Buyer 1
      await time.increase(PRIORITY_DURATION + 1);

      // 2. Reassign to Buyer 2
      await aegisTicket
        .connect(backendRelayer)
        .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION);

      // 3. Expire Buyer 2
      await time.increase(NEW_DURATION + 1);

      // 4. Reassign to Buyer 3
      await expect(
        aegisTicket
          .connect(backendRelayer)
          .updateResaleReservation(1, waitlistBuyer3.address, NEW_DURATION)
      )
        .to.emit(aegisTicket, "ResaleReservationUpdated");

      // 5. Buyer 3 purchases successfully
      await expect(
        aegisTicket.connect(waitlistBuyer3).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.emit(aegisTicket, "TicketResold");

      expect(await aegisTicket.ownerOf(1)).to.equal(waitlistBuyer3.address);
    });

    it("13. Existing resale price-cap enforcement remains intact", async function () {
      const scalpPrice = TICKET_PRICE + ethers.parseEther("0.01");
      await aegisTicket.connect(buyer2).mintTicket(EVENT_ID, { value: TICKET_PRICE });

      await expect(
        aegisTicket
          .connect(buyer2)
          .listForResale(2, scalpPrice, waitlistBuyer.address, PRIORITY_DURATION)
      ).to.be.revertedWith("Anti-scalping: resale price cannot exceed original face value");
    });

    it("14. Existing reentrancy and payment rollback protections remain intact", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      // Reassign to waitlistBuyer2
      await aegisTicket
        .connect(backendRelayer)
        .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION);

      // Payment incorrect rejects
      await expect(
        aegisTicket.connect(waitlistBuyer2).buyResaleTicket(1, {
          value: ethers.parseEther("0.01"),
        })
      ).to.be.revertedWith("Exact resale price must be sent in ETH");

      // Seller cannot purchase own ticket
      await expect(
        aegisTicket.connect(buyer1).buyResaleTicket(1, { value: TICKET_PRICE })
      ).to.be.revertedWith("Seller cannot purchase own ticket");
    });

    it("15. Existing ticket ownership and transfer behavior remains correct", async function () {
      await time.increase(PRIORITY_DURATION + 1);

      await aegisTicket
        .connect(backendRelayer)
        .updateResaleReservation(1, waitlistBuyer2.address, NEW_DURATION);

      await aegisTicket.connect(waitlistBuyer2).buyResaleTicket(1, { value: TICKET_PRICE });

      // Direct peer-to-peer transfer remains blocked
      await expect(
        aegisTicket.connect(waitlistBuyer2).transferFrom(waitlistBuyer2.address, buyer2.address, 1)
      ).to.be.revertedWith("Direct transfers disabled. Use official Aegis resale.");

      // Ticket verification view remains accurate
      const verification = await aegisTicket.verifyTicket(1);
      expect(verification.owner).to.equal(waitlistBuyer2.address);
      expect(verification.isUsed).to.be.false;
      expect(verification.isListedForResale).to.be.false;
    });
  });

  // =========================================================================
  // 8. Verification & Entry (Atomic Duplicate Prevention & Nonexistent Checks)
  // =========================================================================
  describe("8. Verification & Entry (Atomic Duplicate Prevention & Nonexistent Checks)", function () {
    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
    });

    it("should return accurate verification info via public view", async function () {
      const [ownerAddr, eventId, price, isUsed, isListed] =
        await aegisTicket.verifyTicket(1);

      expect(ownerAddr).to.equal(buyer1.address);
      expect(eventId).to.equal(EVENT_ID);
      expect(price).to.equal(TICKET_PRICE);
      expect(isUsed).to.be.false;
      expect(isListed).to.be.false;
    });

    it("should allow authorized organizer to mark ticket as used", async function () {
      await expect(aegisTicket.connect(organizer).markAsUsed(1))
        .to.emit(aegisTicket, "TicketUsed")
        .withArgs(1, EVENT_ID);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isUsed).to.be.true;
    });

    it("should allow authorized gate operator to mark ticket as used", async function () {
      await expect(aegisTicket.connect(gateOperator).markAsUsed(1))
        .to.emit(aegisTicket, "TicketUsed")
        .withArgs(1, EVENT_ID);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isUsed).to.be.true;
    });

    it("should allow authorized backend relayer to mark ticket as used", async function () {
      await expect(aegisTicket.connect(backendRelayer).markAsUsed(1))
        .to.emit(aegisTicket, "TicketUsed")
        .withArgs(1, EVENT_ID);

      const ticket = await aegisTicket.tickets(1);
      expect(ticket.isUsed).to.be.true;
    });

    it("should REJECT relayer attempting to check in a nonexistent token ID", async function () {
      await expect(
        aegisTicket.connect(backendRelayer).markAsUsed(9999)
      ).to.be.revertedWith("Token does not exist or has been burned");
    });

    it("should REJECT relayer attempting to check in a burned token", async function () {
      // Organizer cancels/burns ticket 1
      await aegisTicket.connect(organizer).cancelTicket(1);

      // Relayer attempts to check in burned ticket 1
      await expect(
        aegisTicket.connect(backendRelayer).markAsUsed(1)
      ).to.be.revertedWith("Token does not exist or has been burned");
    });

    it("should reject unauthorized account calling markAsUsed", async function () {
      await expect(
        aegisTicket.connect(unauthorized).markAsUsed(1)
      ).to.be.revertedWith("Caller is not authorized to verify entry");
    });

    it("should ATOMICALLY REVERT on duplicate check-in (calling markAsUsed twice)", async function () {
      // First scan: success
      await aegisTicket.connect(organizer).markAsUsed(1);

      // Second scan (concurrent / duplicate attempt): REVERT
      await expect(
        aegisTicket.connect(organizer).markAsUsed(1)
      ).to.be.revertedWith("Ticket already used for entry");
    });

    it("should reject reselling an already used ticket", async function () {
      await aegisTicket.connect(organizer).markAsUsed(1);

      await expect(
        aegisTicket
          .connect(buyer1)
          .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0)
      ).to.be.revertedWith("Cannot resell an already used ticket");
    });

    it("should reject using a ticket while it is actively listed for resale", async function () {
      await aegisTicket
        .connect(buyer1)
        .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0);

      await expect(
        aegisTicket.connect(organizer).markAsUsed(1)
      ).to.be.revertedWith("Cannot use ticket while listed for resale");
    });
  });

  // =========================================================================
  // 9. Ticket Cancellation & Burning (Strict Lifecycle Checks)
  // =========================================================================
  describe("9. Ticket Cancellation & Burning", function () {
    beforeEach(async function () {
      await aegisTicket.connect(buyer1).mintTicket(EVENT_ID, { value: TICKET_PRICE });
    });

    it("should allow event organizer to cancel and burn an unused ticket", async function () {
      await expect(aegisTicket.connect(organizer).cancelTicket(1))
        .to.emit(aegisTicket, "TicketCancelled")
        .withArgs(1, EVENT_ID, buyer1.address);

      // Token should no longer exist
      await expect(aegisTicket.ownerOf(1)).to.be.revertedWithCustomError(
        aegisTicket,
        "ERC721NonexistentToken"
      );
    });

    it("should allow contract owner to cancel and burn an unused ticket", async function () {
      await expect(aegisTicket.connect(owner).cancelTicket(1))
        .to.emit(aegisTicket, "TicketCancelled")
        .withArgs(1, EVENT_ID, buyer1.address);

      await expect(aegisTicket.ownerOf(1)).to.be.revertedWithCustomError(
        aegisTicket,
        "ERC721NonexistentToken"
      );
    });

    it("should reject non-organizer attempting to cancel another organizer's ticket", async function () {
      // Organizer 2 is authorized for Event 102, but ticket 1 is for Event 101 (Organizer 1)
      await expect(
        aegisTicket.connect(organizer2).cancelTicket(1)
      ).to.be.revertedWith("Caller is not authorized to cancel this ticket");
    });

    it("should reject unauthorized caller attempting to cancel a ticket", async function () {
      await expect(
        aegisTicket.connect(unauthorized).cancelTicket(1)
      ).to.be.revertedWith("Caller is not authorized to cancel this ticket");
    });

    it("should STRICTLY REVERT when attempting to cancel an already used ticket", async function () {
      // Mark ticket as used at gate
      await aegisTicket.connect(organizer).markAsUsed(1);

      // Attempt to cancel/burn used ticket must be blocked
      await expect(
        aegisTicket.connect(organizer).cancelTicket(1)
      ).to.be.revertedWith("Cannot cancel or burn an already used ticket");
    });

    it("should clear resale state if cancelled while listed", async function () {
      await aegisTicket
        .connect(buyer1)
        .listForResale(1, TICKET_PRICE, ethers.ZeroAddress, 0);

      await expect(aegisTicket.connect(organizer).cancelTicket(1)).to.emit(
        aegisTicket,
        "TicketCancelled"
      );

      await expect(aegisTicket.ownerOf(1)).to.be.revertedWithCustomError(
        aegisTicket,
        "ERC721NonexistentToken"
      );
    });
  });
});
