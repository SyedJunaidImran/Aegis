// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import "@openzeppelin/contracts/token/ERC721/ERC721.sol";
import "@openzeppelin/contracts/access/Ownable.sol";

/**
 * @title AegisTicket
 * @dev ERC-721 based event ticketing smart contract with on-chain anti-scalping,
 *      controlled transfers, original face-value resale caps, backend relayer support,
 *      strict cancellation/burning, and atomic duplicate-entry prevention.
 */
contract AegisTicket is ERC721, Ownable {

    // ──────────────── Data Structures ────────────────

    struct EventInfo {
        uint256 eventId;          // Matches off-chain backend event ID
        address organizer;        // Authorized organizer wallet address
        uint256 maxTickets;       // Total ticket quota / capacity (hard ceiling)
        uint256 ticketsMinted;    // Number of tickets minted so far
        uint256 ticketPrice;      // Original face-value price in wei
        bool isActive;            // Whether event is active for minting
    }

    struct TicketInfo {
        uint256 eventId;          // Event ID this ticket belongs to
        bool isUsed;              // Gate entry flag (true = scanned, irreversible)
        bool isListedForResale;   // Whether currently listed on official resale
        uint256 resalePrice;      // Asking price in wei (capped at original ticketPrice)
        address reservedBuyer;    // Optional: waitlist beneficiary address
        uint256 reservedUntil;    // Expiration timestamp for waitlist exclusivity
    }

    // ──────────────── State Variables ────────────────

    uint256 private _nextTokenId;

    // eventId => EventInfo
    mapping(uint256 => EventInfo) public events;

    // tokenId => TicketInfo
    mapping(uint256 => TicketInfo) public tickets;

    // organizerAddress => isAuthorized
    mapping(address => bool) public authorizedOrganizers;

    // eventId => gateOperatorAddress => isAuthorized
    mapping(uint256 => mapping(address => bool)) public gateOperators;

    // relayerAddress => isAuthorized (backend relayer for gas-sponsored entry scans)
    mapping(address => bool) public authorizedRelayers;

    // Internal flag: only allow transfers via official contract operations
    mapping(uint256 => bool) private _isApprovedTransfer;

    // ──────────────── Events (Logs) ────────────────

    event EventRegistered(
        uint256 indexed eventId,
        address indexed organizer,
        uint256 maxTickets,
        uint256 ticketPrice
    );

    event TicketMinted(
        uint256 indexed tokenId,
        uint256 indexed eventId,
        address indexed buyer,
        uint256 price
    );

    event TicketListedForResale(
        uint256 indexed tokenId,
        uint256 price,
        address indexed reservedBuyer,
        uint256 reservedUntil
    );

    event TicketResold(
        uint256 indexed tokenId,
        address indexed seller,
        address indexed buyer,
        uint256 price
    );

    event ResaleListingCancelled(uint256 indexed tokenId);

    event ResaleReservationUpdated(
        uint256 indexed tokenId,
        address indexed previousBuyer,
        address indexed newBuyer,
        uint256 newReservedUntil
    );

    event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId);

    event TicketCancelled(uint256 indexed tokenId, uint256 indexed eventId, address indexed owner);

    event OrganizerAuthorized(address indexed organizer);
    event OrganizerRevoked(address indexed organizer);

    event GateOperatorSet(uint256 indexed eventId, address indexed operator, bool authorized);
    event RelayerSet(address indexed relayer, bool authorized);

    // ──────────────── Constructor ────────────────

    constructor() ERC721("Aegis Ticket", "AEGIS") Ownable(msg.sender) {
        _nextTokenId = 1;
    }

    // ──────────────── 1. Access Control & Authorization ────────────────

    /**
     * @dev Contract owner authorizes an event organizer wallet.
     * @param organizer Wallet address of the organizer.
     */
    function authorizeOrganizer(address organizer) external onlyOwner {
        require(organizer != address(0), "Invalid organizer address");
        require(!authorizedOrganizers[organizer], "Organizer already authorized");

        authorizedOrganizers[organizer] = true;
        emit OrganizerAuthorized(organizer);
    }

    /**
     * @dev Contract owner revokes an event organizer wallet.
     * @param organizer Wallet address of the organizer.
     */
    function revokeOrganizer(address organizer) external onlyOwner {
        require(authorizedOrganizers[organizer], "Organizer is not authorized");

        authorizedOrganizers[organizer] = false;
        emit OrganizerRevoked(organizer);
    }

    /**
     * @dev Organizer or Contract Owner assigns an authorized gate operator for an event.
     * @param eventId The event identifier.
     * @param operator Wallet address of the gate scanner operator.
     * @param authorized True to authorize, false to revoke.
     */
    function setGateOperator(
        uint256 eventId,
        address operator,
        bool authorized
    ) external {
        require(
            msg.sender == events[eventId].organizer || msg.sender == owner(),
            "Not authorized to manage gate operators"
        );
        require(operator != address(0), "Invalid operator address");

        gateOperators[eventId][operator] = authorized;
        emit GateOperatorSet(eventId, operator, authorized);
    }

    /**
     * @dev Contract owner authorizes a dedicated backend relayer wallet (AEGIS_RELAYER_PRIVATE_KEY)
     *      for gas-sponsored entry scans. Relayer credentials must never be mixed with organizer keys.
     * @param relayer Wallet address of the backend relayer.
     * @param authorized True to authorize, false to revoke.
     */
    function setAuthorizedRelayer(address relayer, bool authorized) external onlyOwner {
        require(relayer != address(0), "Invalid relayer address");

        authorizedRelayers[relayer] = authorized;
        emit RelayerSet(relayer, authorized);
    }

    // ──────────────── 2. On-Chain Event Registration ────────────────

    /**
     * @dev Authorized organizer registers a new event on-chain with hard supply limits.
     * @param eventId Off-chain unique event identifier.
     * @param maxTickets Total maximum tickets available (hard cap).
     * @param ticketPrice Original face-value price in wei.
     */
    function registerEvent(
        uint256 eventId,
        uint256 maxTickets,
        uint256 ticketPrice
    ) external {
        require(authorizedOrganizers[msg.sender], "Caller is not an authorized organizer");
        require(events[eventId].organizer == address(0), "Event ID already registered");
        require(maxTickets > 0, "Capacity must be greater than zero");
        require(ticketPrice > 0, "Ticket price must be greater than zero");

        events[eventId] = EventInfo({
            eventId: eventId,
            organizer: msg.sender,
            maxTickets: maxTickets,
            ticketsMinted: 0,
            ticketPrice: ticketPrice,
            isActive: true
        });

        emit EventRegistered(eventId, msg.sender, maxTickets, ticketPrice);
    }

    // ──────────────── 3. Primary Ticket Minting (ERC-721) ────────────────

    /**
     * @dev Buyer purchases and mints a primary ticket NFT.
     *      Hardcoded supply enforcement prevents concurrent minting from exceeding capacity.
     * @param eventId The event ID to purchase a ticket for.
     * @return tokenId The newly minted ERC-721 token ID.
     */
    function mintTicket(uint256 eventId) external payable returns (uint256) {
        EventInfo storage eventItem = events[eventId];

        require(eventItem.organizer != address(0), "Event does not exist");
        require(eventItem.isActive, "Event is not active for minting");
        require(msg.value == eventItem.ticketPrice, "Exact ticket price must be sent in ETH");

        // ══════════════════════════════════════════════════════════════
        // ON-CHAIN SUPPLY CEILING (ATOMIC SERIAL EXECUTION)
        // ══════════════════════════════════════════════════════════════
        require(eventItem.ticketsMinted < eventItem.maxTickets, "Event is sold out");

        uint256 tokenId = _nextTokenId;
        _nextTokenId++;

        // Initialize ticket metadata
        tickets[tokenId] = TicketInfo({
            eventId: eventId,
            isUsed: false,
            isListedForResale: false,
            resalePrice: 0,
            reservedBuyer: address(0),
            reservedUntil: 0
        });

        eventItem.ticketsMinted++;

        // Allow minting transfer in _update hook
        _isApprovedTransfer[tokenId] = true;
        _safeMint(msg.sender, tokenId);

        // Forward payment to the event organizer
        (bool success, ) = payable(eventItem.organizer).call{value: msg.value}("");
        require(success, "Payment transfer to organizer failed");

        emit TicketMinted(tokenId, eventId, msg.sender, msg.value);

        return tokenId;
    }

    // ──────────────── 4. Official Ticket Resale & Anti-Scalping ────────────────

    /**
     * @dev Ticket holder lists their ticket on official resale.
     *      Enforces STRICT ORIGINAL FACE-VALUE RESALE PRICE LIMIT.
     *      Supports loop-free FIFO waitlist priority reservation.
     * @param tokenId The NFT token ID.
     * @param price Asking price in wei (MUST be <= original ticketPrice).
     * @param reservedBuyer Optional: wallet address of FIFO waitlist buyer (address(0) for public).
     * @param reservationDuration Exclusivity window for waitlist buyer in seconds.
     */
    function listForResale(
        uint256 tokenId,
        uint256 price,
        address reservedBuyer,
        uint256 reservationDuration
    ) external {
        require(ownerOf(tokenId) == msg.sender, "Caller is not ticket owner");
        require(!tickets[tokenId].isUsed, "Cannot resell an already used ticket");
        require(!tickets[tokenId].isListedForResale, "Ticket is already listed for resale");

        uint256 eventId = tickets[tokenId].eventId;
        uint256 originalPrice = events[eventId].ticketPrice;

        // ══════════════════════════════════════════════════════════════
        // MANDATORY ANTI-SCALPING CHECK: ORIGINAL FACE-VALUE CAP
        // ══════════════════════════════════════════════════════════════
        require(
            price <= originalPrice,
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

    /**
     * @dev Cancels an active resale listing.
     * @param tokenId The NFT token ID.
     */
    function cancelResaleListing(uint256 tokenId) external {
        require(ownerOf(tokenId) == msg.sender, "Caller is not ticket owner");
        require(tickets[tokenId].isListedForResale, "Ticket is not listed for resale");

        tickets[tokenId].isListedForResale = false;
        tickets[tokenId].resalePrice = 0;
        tickets[tokenId].reservedBuyer = address(0);
        tickets[tokenId].reservedUntil = 0;

        emit ResaleListingCancelled(tokenId);
    }

    /**
     * @dev Updates or clears the FIFO waitlist reservation for an official resale listing.
     *      Restricted to: Authorized Backend Relayer or Contract Owner.
     *      Allows reassigning an expired reservation to the next FIFO waitlist buyer,
     *      or clearing the reservation to open the listing to the public when the queue is exhausted.
     * @param tokenId The NFT token ID.
     * @param newReservedBuyer Address of next waitlist buyer (or address(0) to clear reservation).
     * @param reservationDuration Exclusivity window in seconds (must be 0 if clearing).
     */
    function updateResaleReservation(
        uint256 tokenId,
        address newReservedBuyer,
        uint256 reservationDuration
    ) external {
        require(
            authorizedRelayers[msg.sender] || msg.sender == owner(),
            "Caller is not authorized to update reservation"
        );

        TicketInfo storage ticket = tickets[tokenId];
        require(ticket.isListedForResale, "Ticket is not listed for resale");

        // Require that previous reservation exists and has expired before reassignment
        require(ticket.reservedBuyer != address(0), "No active or expired reservation to update");
        require(
            block.timestamp >= ticket.reservedUntil,
            "Previous reservation has not expired"
        );

        address previousBuyer = ticket.reservedBuyer;
        uint256 newReservedUntil = 0;

        if (newReservedBuyer != address(0)) {
            require(reservationDuration > 0, "Reservation duration must be greater than zero");
            require(newReservedBuyer != ownerOf(tokenId), "Seller cannot be reserved buyer");
            newReservedUntil = block.timestamp + reservationDuration;
        } else {
            require(reservationDuration == 0, "Reservation duration must be zero when clearing");
        }

        ticket.reservedBuyer = newReservedBuyer;
        ticket.reservedUntil = newReservedUntil;

        emit ResaleReservationUpdated(tokenId, previousBuyer, newReservedBuyer, newReservedUntil);
    }

    /**
     * @dev Purchases a ticket listed on official resale.
     *      Strictly enforces FIFO waitlist exclusivity while block.timestamp < reservedUntil.
     *      Expired reservations awaiting reassignment revert all purchases.
     *      Public purchases are permitted only when reservation is explicitly cleared.
     *      Transfers NFT before sending payment, preventing reentrant seller exploitation.
     * @param tokenId The NFT token ID.
     */
    function buyResaleTicket(uint256 tokenId) external payable {
        TicketInfo storage ticket = tickets[tokenId];

        require(ticket.isListedForResale, "Ticket is not listed for resale");
        require(msg.value == ticket.resalePrice, "Exact resale price must be sent in ETH");

        address seller = ownerOf(tokenId);
        require(msg.sender != seller, "Seller cannot purchase own ticket");

        // ══════════════════════════════════════════════════════════════
        // FIFO WAITLIST PRIORITY CHECK (ON-CHAIN ENFORCEMENT)
        // ══════════════════════════════════════════════════════════════
        if (ticket.reservedBuyer != address(0)) {
            require(
                block.timestamp < ticket.reservedUntil,
                "Reservation expired and awaiting reassignment"
            );
            require(
                msg.sender == ticket.reservedBuyer,
                "Ticket is temporarily reserved for waitlist buyer"
            );
        }

        uint256 paymentAmount = msg.value;

        // 1. Clear resale listing state (checks-effects pattern)
        ticket.isListedForResale = false;
        ticket.resalePrice = 0;
        ticket.reservedBuyer = address(0);
        ticket.reservedUntil = 0;

        // 2. Transfer NFT to buyer BEFORE sending ETH payment.
        // This ensures the seller no longer owns the token during the payment callback,
        // preventing reentrancy attacks or unauthorized token manipulation.
        _isApprovedTransfer[tokenId] = true;
        _transfer(seller, msg.sender, tokenId);

        // 3. Send payment to seller; if call fails, entire transaction reverts
        // and both state updates and NFT transfer are automatically rolled back.
        (bool success, ) = payable(seller).call{value: paymentAmount}("");
        require(success, "Payment transfer to seller failed");

        emit TicketResold(tokenId, seller, msg.sender, paymentAmount);
    }

    // ──────────────── 5. Verification & Entry (Atomic Duplicate Prevention) ────────────────

    /**
     * @dev Public view function to verify ticket authenticity and ownership.
     * @param tokenId The NFT token ID.
     */
    function verifyTicket(uint256 tokenId)
        external
        view
        returns (
            address owner,
            uint256 eventId,
            uint256 ticketPrice,
            bool isUsed,
            bool isListedForResale
        )
    {
        owner = ownerOf(tokenId);
        TicketInfo memory ticket = tickets[tokenId];
        EventInfo memory eventItem = events[ticket.eventId];

        return (
            owner,
            ticket.eventId,
            eventItem.ticketPrice,
            ticket.isUsed,
            ticket.isListedForResale
        );
    }

    /**
     * @dev Marks ticket as used for venue admission.
     *      Restricted to: Event Organizer, Authorized Gate Operator, or Authorized Backend Relayer.
     *      Verifies token existence to prevent checking in nonexistent or burned tickets.
     *      Atomic on-chain state transition prevents concurrent duplicate check-ins.
     * @param tokenId The NFT token ID.
     */
    function markAsUsed(uint256 tokenId) external {
        // ══════════════════════════════════════════════════════════════
        // NONEXISTENT / BURNED TOKEN VALIDATION
        // Prevents relayers or organizers from marking nonexistent or burned tokens.
        // ══════════════════════════════════════════════════════════════
        require(_ownerOf(tokenId) != address(0), "Token does not exist or has been burned");

        TicketInfo storage ticket = tickets[tokenId];
        uint256 eventId = ticket.eventId;

        address organizer = events[eventId].organizer;

        // Permission check: Organizer OR Event Gate Operator OR Backend Relayer
        require(
            msg.sender == organizer ||
            gateOperators[eventId][msg.sender] ||
            authorizedRelayers[msg.sender],
            "Caller is not authorized to verify entry"
        );

        // ══════════════════════════════════════════════════════════════
        // ATOMIC ON-CHAIN DUPLICATE ENTRY PREVENTION
        // ══════════════════════════════════════════════════════════════
        require(!ticket.isUsed, "Ticket already used for entry");
        require(!ticket.isListedForResale, "Cannot use ticket while listed for resale");

        ticket.isUsed = true;

        emit TicketUsed(tokenId, eventId);
    }

    // ──────────────── 6. Ticket Cancellation & Burning ────────────────

    /**
     * @dev Burns and cancels a ticket. Restricted to Event Organizer or Contract Owner.
     *      Strict lifecycle rule: An already used ticket can NEVER be cancelled, burned, or re-validated.
     * @param tokenId The NFT token ID to cancel.
     */
    function cancelTicket(uint256 tokenId) external {
        require(_ownerOf(tokenId) != address(0), "Token does not exist or has been burned");

        TicketInfo storage ticket = tickets[tokenId];
        uint256 eventId = ticket.eventId;
        address organizer = events[eventId].organizer;

        require(
            msg.sender == organizer || msg.sender == owner(),
            "Caller is not authorized to cancel this ticket"
        );
        require(!ticket.isUsed, "Cannot cancel or burn an already used ticket");

        address ticketOwner = ownerOf(tokenId);

        // Clear resale state if listed
        if (ticket.isListedForResale) {
            ticket.isListedForResale = false;
            ticket.resalePrice = 0;
            ticket.reservedBuyer = address(0);
            ticket.reservedUntil = 0;
        }

        // Execute internal burn (to address(0))
        _burn(tokenId);

        emit TicketCancelled(tokenId, eventId, ticketOwner);
    }

    // ──────────────── 7. Transfer Controls (Anti-Bypass Protection) ────────────────

    /**
     * @dev Hook override to block arbitrary peer-to-peer transfers (transferFrom / safeTransferFrom).
     *      Only allows transfers approved by official minting and resale operations, or authorized burning.
     */
    function _update(
        address to,
        uint256 tokenId,
        address auth
    ) internal override(ERC721) returns (address) {
        address from = _ownerOf(tokenId);

        // CASE 1: Minting (from == address(0))
        if (from == address(0)) {
            require(_isApprovedTransfer[tokenId], "Direct minting unauthorized");
            delete _isApprovedTransfer[tokenId];
        }
        // CASE 2: Burning / Cancellation (to == address(0))
        else if (to == address(0)) {
            require(!tickets[tokenId].isUsed, "Cannot burn an already used ticket");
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
}
