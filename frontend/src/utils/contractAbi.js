/**
 * Human-readable ABI for AegisTicket.sol smart contract client operations.
 * Compatible with ethers.js v6.
 */
export const AEGIS_TICKET_ABI = [
  // Functions
  "function registerEvent(uint256 eventId, uint256 maxTickets, uint256 ticketPrice) external",
  "function mintTicket(uint256 eventId) external payable returns (uint256)",
  "function listForResale(uint256 tokenId, uint256 price, address reservedBuyer, uint256 reservationDuration) external",
  "function cancelResaleListing(uint256 tokenId) external",
  "function updateResaleReservation(uint256 tokenId, address newReservedBuyer, uint256 reservationDuration) external",
  "function buyResaleTicket(uint256 tokenId) external payable",
  "function markAsUsed(uint256 tokenId) external",
  "function cancelTicket(uint256 tokenId) external",
  "function authorizeOrganizer(address organizer) external",
  "function revokeOrganizer(address organizer) external",
  "function setGateOperator(uint256 eventId, address operator, bool authorized) external",
  "function setAuthorizedRelayer(address relayer, bool authorized) external",
  "function verifyTicket(uint256 tokenId) external view returns (address owner, uint256 eventId, uint256 ticketPrice, bool isUsed, bool isListedForResale)",
  "function owner() external view returns (address)",
  "function ownerOf(uint256 tokenId) external view returns (address)",
  "function balanceOf(address owner) external view returns (uint256)",
  "function authorizedOrganizers(address organizer) external view returns (bool)",
  "function authorizedRelayers(address relayer) external view returns (bool)",
  "function gateOperators(uint256 eventId, address operator) external view returns (bool)",
  "function events(uint256 eventId) external view returns (uint256 eventId, address organizer, uint256 maxTickets, uint256 ticketsMinted, uint256 ticketPrice, bool isActive)",
  "function tickets(uint256 tokenId) external view returns (uint256 eventId, bool isUsed, bool isListedForResale, uint256 resalePrice, address reservedBuyer, uint256 reservedUntil)",

  // Events
  "event EventRegistered(uint256 indexed eventId, address indexed organizer, uint256 maxTickets, uint256 ticketPrice)",
  "event TicketMinted(uint256 indexed tokenId, uint256 indexed eventId, address indexed buyer, uint256 price)",
  "event TicketListedForResale(uint256 indexed tokenId, uint256 price, address indexed reservedBuyer, uint256 reservedUntil)",
  "event TicketResold(uint256 indexed tokenId, address indexed seller, address indexed buyer, uint256 price)",
  "event ResaleListingCancelled(uint256 indexed tokenId)",
  "event ResaleReservationUpdated(uint256 indexed tokenId, address indexed previousBuyer, address indexed newBuyer, uint256 newReservedUntil)",
  "event TicketUsed(uint256 indexed tokenId, uint256 indexed eventId)",
  "event TicketCancelled(uint256 indexed tokenId, uint256 indexed eventId, address indexed owner)",
  "event OrganizerAuthorized(address indexed organizer)",
  "event OrganizerRevoked(address indexed organizer)",
  "event GateOperatorSet(uint256 indexed eventId, address indexed operator, bool authorized)",
  "event RelayerSet(address indexed relayer, bool authorized)"
];

export const CONTRACT_ADDRESS =
  import.meta.env.VITE_CONTRACT_ADDRESS || "0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b";

export const SEPOLIA_CHAIN_ID = 11155111;
export const SEPOLIA_CHAIN_ID_HEX = "0xaa36a7";

