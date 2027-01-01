package com.aegis.blockchain.service;

import com.aegis.blockchain.config.BlockchainConfig;
import com.aegis.blockchain.dto.EventRegistrationRecord;
import com.aegis.blockchain.dto.OnChainTicketReservation;
import com.aegis.blockchain.dto.ResaleListingRecord;
import com.aegis.blockchain.dto.ResalePurchaseRecord;
import com.aegis.blockchain.dto.ResaleReservationUpdateRecord;
import com.aegis.blockchain.dto.TicketMintRecord;
import com.aegis.common.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.EventValues;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.Contract;
import org.web3j.tx.RawTransactionManager;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Service orchestrating server-side blockchain transaction receipt verification,
 * event log decoding, and smart contract state validation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlockchainService {

    private final Web3j web3j;
    private final BlockchainConfig blockchainConfig;

    // EventRegistered(uint256 indexed eventId, address indexed organizer, uint256 maxTickets, uint256 ticketPrice)
    public static final Event EVENT_REGISTERED = new Event(
            "EventRegistered",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(false) {},
                    new TypeReference<Uint256>(false) {}
            )
    );
    public static final String EVENT_REGISTERED_TOPIC = EventEncoder.encode(EVENT_REGISTERED);

    // TicketMinted(uint256 indexed tokenId, uint256 indexed eventId, address indexed buyer, uint256 price)
    public static final Event TICKET_MINTED = new Event(
            "TicketMinted",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(false) {}
            )
    );
    public static final String TICKET_MINTED_TOPIC = EventEncoder.encode(TICKET_MINTED);

    // Transfer(address indexed from, address indexed to, uint256 indexed tokenId)
    public static final Event TRANSFER = new Event(
            "Transfer",
            Arrays.asList(
                    new TypeReference<Address>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(true) {}
            )
    );
    public static final String TRANSFER_TOPIC = EventEncoder.encode(TRANSFER);

    // TicketListedForResale(uint256 indexed tokenId, uint256 price, address indexed reservedBuyer, uint256 reservedUntil)
    public static final Event TICKET_LISTED_FOR_RESALE = new Event(
            "TicketListedForResale",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Uint256>(false) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(false) {}
            )
    );
    public static final String TICKET_LISTED_FOR_RESALE_TOPIC = EventEncoder.encode(TICKET_LISTED_FOR_RESALE);

    // TicketResold(uint256 indexed tokenId, address indexed seller, address indexed buyer, uint256 price)
    public static final Event TICKET_RESOLD = new Event(
            "TicketResold",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(false) {}
            )
    );
    public static final String TICKET_RESOLD_TOPIC = EventEncoder.encode(TICKET_RESOLD);

    // ResaleListingCancelled(uint256 indexed tokenId)
    public static final Event RESALE_LISTING_CANCELLED = new Event(
            "ResaleListingCancelled",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {}
            )
    );
    public static final String RESALE_LISTING_CANCELLED_TOPIC = EventEncoder.encode(RESALE_LISTING_CANCELLED);

    // ResaleReservationUpdated(uint256 indexed tokenId, address indexed previousBuyer, address indexed newBuyer, uint256 newReservedUntil)
    public static final Event RESALE_RESERVATION_UPDATED = new Event(
            "ResaleReservationUpdated",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Address>(true) {},
                    new TypeReference<Uint256>(false) {}
            )
    );
    public static final String RESALE_RESERVATION_UPDATED_TOPIC = EventEncoder.encode(RESALE_RESERVATION_UPDATED);

    // TicketUsed(uint256 indexed tokenId, uint256 indexed eventId)
    public static final Event TICKET_USED = new Event(
            "TicketUsed",
            Arrays.asList(
                    new TypeReference<Uint256>(true) {},
                    new TypeReference<Uint256>(true) {}
            )
    );
    public static final String TICKET_USED_TOPIC = EventEncoder.encode(TICKET_USED);

    /**
     * Retrieves and strictly validates that a transaction receipt is mined, succeeded, and sent to AegisTicket.
     */
    public TransactionReceipt getVerifiedReceipt(String transactionHash) {
        if (transactionHash == null || !transactionHash.matches("^0x[a-fA-F0-9]{64}$")) {
            throw new BadRequestException("Invalid transaction hash format. Must be 0x followed by 64 hexadecimal characters.");
        }

        EthGetTransactionReceipt response;
        try {
            response = web3j.ethGetTransactionReceipt(transactionHash).send();
        } catch (IOException e) {
            log.error("Failed to fetch transaction receipt for hash: {}", transactionHash, e);
            throw new BadRequestException("Failed to communicate with Ethereum RPC network: " + e.getMessage());
        }

        if (response.hasError()) {
            throw new BadRequestException("Ethereum RPC error: " + response.getError().getMessage());
        }

        Optional<TransactionReceipt> receiptOptional = response.getTransactionReceipt();
        if (receiptOptional.isEmpty()) {
            throw new BadRequestException("Transaction has not been mined yet or does not exist on network: " + transactionHash);
        }

        TransactionReceipt receipt = receiptOptional.get();

        // Check transaction status: "0x1" indicates success
        if (!receipt.isStatusOK()) {
            log.warn("Transaction {} reverted on blockchain (status: {})", transactionHash, receipt.getStatus());
            throw new BadRequestException("Blockchain transaction failed or was reverted: " + transactionHash);
        }

        // Validate contract address if configured
        String expectedContract = blockchainConfig.getContractAddress();
        if (expectedContract != null && !isZeroAddress(expectedContract)) {
            boolean addressMatches = false;

            if (receipt.getTo() != null && receipt.getTo().equalsIgnoreCase(expectedContract)) {
                addressMatches = true;
            } else if (receipt.getLogs() != null) {
                // Check if any event log originated from the expected contract
                addressMatches = receipt.getLogs().stream()
                        .anyMatch(l -> l.getAddress() != null && l.getAddress().equalsIgnoreCase(expectedContract));
            }

            if (!addressMatches) {
                log.warn("Transaction {} addressed to {} does not match configured AegisTicket contract {}",
                        transactionHash, receipt.getTo(), expectedContract);
                throw new BadRequestException(String.format(
                        "Transaction target address (%s) does not match the configured AegisTicket contract (%s)",
                        receipt.getTo(), expectedContract));
            }
        }

        return receipt;
    }

    /**
     * Verifies that the transaction successfully registered the specified event on-chain.
     */
    public EventRegistrationRecord verifyEventRegistration(
            String transactionHash,
            Long expectedEventId,
            String expectedOrganizerWallet
    ) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(EVENT_REGISTERED_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(EVENT_REGISTERED, logItem);
                if (eventValues != null) {
                    BigInteger eventIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    String organizerWallet = (String) eventValues.getIndexedValues().get(1).getValue();
                    BigInteger maxTicketsBig = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
                    BigInteger ticketPriceBig = (BigInteger) eventValues.getNonIndexedValues().get(1).getValue();

                    Long eventId = eventIdBig.longValue();
                    String checksumOrganizer = Keys.toChecksumAddress(organizerWallet);

                    if (!eventId.equals(expectedEventId)) {
                        throw new BadRequestException(String.format(
                                "Event ID in transaction log (%d) does not match expected event ID (%d)",
                                eventId, expectedEventId));
                    }

                    if (expectedOrganizerWallet != null) {
                        String checksumExpected = Keys.toChecksumAddress(expectedOrganizerWallet);
                        if (!checksumOrganizer.equalsIgnoreCase(checksumExpected)) {
                            throw new BadRequestException(String.format(
                                    "Organizer wallet in transaction (%s) does not match authenticated organizer (%s)",
                                    checksumOrganizer, checksumExpected));
                        }
                    }

                    log.info("Successfully verified on-chain EventRegistered log for event ID {} (tx: {})",
                            eventId, transactionHash);

                    return EventRegistrationRecord.builder()
                            .eventId(eventId)
                            .organizerWallet(checksumOrganizer)
                            .maxTickets(maxTicketsBig.intValue())
                            .ticketPrice(ticketPriceBig)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                }
            }
        }

        throw new BadRequestException("No valid EventRegistered event log found in transaction receipt: " + transactionHash);
    }

    /**
     * Verifies that the transaction successfully minted a ticket for the specified event on-chain.
     */
    public TicketMintRecord verifyTicketMint(
            String transactionHash,
            Long expectedEventId,
            String expectedBuyerWallet,
            BigInteger expectedPrice
    ) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        // 1. First look for TicketMinted event log
        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(TICKET_MINTED_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TICKET_MINTED, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    BigInteger eventIdBig = (BigInteger) eventValues.getIndexedValues().get(1).getValue();
                    String buyerWallet = (String) eventValues.getIndexedValues().get(2).getValue();
                    BigInteger pricePaidBig = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();

                    Long tokenId = tokenIdBig.longValue();
                    Long eventId = eventIdBig.longValue();
                    String checksumBuyer = Keys.toChecksumAddress(buyerWallet);

                    if (!eventId.equals(expectedEventId)) {
                        throw new BadRequestException(String.format(
                                "Event ID in ticket mint log (%d) does not match expected event ID (%d)",
                                eventId, expectedEventId));
                    }

                    if (expectedBuyerWallet != null) {
                        String checksumExpected = Keys.toChecksumAddress(expectedBuyerWallet);
                        if (!checksumBuyer.equalsIgnoreCase(checksumExpected)) {
                            throw new BadRequestException(String.format(
                                    "Buyer wallet in ticket mint log (%s) does not match authenticated user's wallet (%s)",
                                    checksumBuyer, checksumExpected));
                        }
                    }

                    if (expectedPrice != null && pricePaidBig.compareTo(expectedPrice) != 0) {
                        throw new BadRequestException(String.format(
                                "Price paid in mint log (%s wei) does not match event face-value price (%s wei)",
                                pricePaidBig, expectedPrice));
                    }

                    log.info("Successfully verified on-chain TicketMinted log: token ID #{} for event ID {} (tx: {})",
                            tokenId, eventId, transactionHash);

                    return TicketMintRecord.builder()
                            .tokenId(tokenId)
                            .eventId(eventId)
                            .buyerWallet(checksumBuyer)
                            .pricePaid(pricePaidBig)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                }
            }
        }

        // 2. Fallback: Check ERC-721 Transfer(from=0x0, to=buyer, tokenId) if TicketMinted was not found
        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics != null && topics.size() >= 4 && topics.get(0).equalsIgnoreCase(TRANSFER_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TRANSFER, logItem);
                if (eventValues != null) {
                    String fromAddress = (String) eventValues.getIndexedValues().get(0).getValue();
                    String toAddress = (String) eventValues.getIndexedValues().get(1).getValue();
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(2).getValue();

                    if (isZeroAddress(fromAddress)) {
                        Long tokenId = tokenIdBig.longValue();
                        String checksumTo = Keys.toChecksumAddress(toAddress);

                        if (expectedBuyerWallet != null) {
                            String checksumExpected = Keys.toChecksumAddress(expectedBuyerWallet);
                            if (!checksumTo.equalsIgnoreCase(checksumExpected)) {
                                throw new BadRequestException(String.format(
                                        "Recipient wallet in Transfer log (%s) does not match authenticated user's wallet (%s)",
                                        checksumTo, checksumExpected));
                            }
                        }

                        log.info("Verified fallback ERC-721 Transfer mint log: token ID #{} (tx: {})",
                                tokenId, transactionHash);

                        return TicketMintRecord.builder()
                            .tokenId(tokenId)
                            .eventId(expectedEventId)
                            .buyerWallet(checksumTo)
                            .pricePaid(expectedPrice != null ? expectedPrice : BigInteger.ZERO)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                    }
                }
            }
        }

        throw new BadRequestException("No valid TicketMinted or ERC-721 Transfer mint log found in transaction receipt: " + transactionHash);
    }

    /**
     * Verifies that the transaction successfully listed a ticket for resale on-chain.
     */
    public ResaleListingRecord verifyResaleListing(
            String transactionHash,
            Long expectedTokenId,
            BigInteger expectedPrice
    ) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(TICKET_LISTED_FOR_RESALE_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TICKET_LISTED_FOR_RESALE, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    String reservedBuyer = (String) eventValues.getIndexedValues().get(1).getValue();
                    BigInteger priceBig = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
                    BigInteger reservedUntilBig = (BigInteger) eventValues.getNonIndexedValues().get(1).getValue();

                    Long tokenId = tokenIdBig.longValue();

                    if (!tokenId.equals(expectedTokenId)) {
                        throw new BadRequestException(String.format(
                                "Token ID in resale listing log (%d) does not match expected token ID (%d)",
                                tokenId, expectedTokenId));
                    }

                    if (expectedPrice != null && priceBig.compareTo(expectedPrice) != 0) {
                        throw new BadRequestException(String.format(
                                "Price in resale listing log (%s wei) does not match requested resale price (%s wei)",
                                priceBig, expectedPrice));
                    }

                    String checksumReservedBuyer = null;
                    if (reservedBuyer != null && !isZeroAddress(reservedBuyer)) {
                        checksumReservedBuyer = Keys.toChecksumAddress(reservedBuyer);
                    }

                    log.info("Successfully verified on-chain TicketListedForResale: token ID #{} for {} wei (tx: {})",
                            tokenId, priceBig, transactionHash);

                    return ResaleListingRecord.builder()
                            .tokenId(tokenId)
                            .price(priceBig)
                            .reservedBuyer(checksumReservedBuyer)
                            .reservedUntil(reservedUntilBig != null ? reservedUntilBig.longValue() : 0L)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                }
            }
        }

        throw new BadRequestException("No valid TicketListedForResale event log found in transaction receipt: " + transactionHash);
    }

    /**
     * Verifies that the transaction successfully resold a ticket on-chain.
     */
    public ResalePurchaseRecord verifyResalePurchase(
            String transactionHash,
            Long expectedTokenId,
            String expectedSellerWallet,
            String expectedBuyerWallet,
            BigInteger expectedPrice
    ) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        // 1. Primary check: TicketResold event log
        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(TICKET_RESOLD_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TICKET_RESOLD, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    String sellerWallet = (String) eventValues.getIndexedValues().get(1).getValue();
                    String buyerWallet = (String) eventValues.getIndexedValues().get(2).getValue();
                    BigInteger pricePaidBig = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();

                    Long tokenId = tokenIdBig.longValue();
                    String checksumSeller = Keys.toChecksumAddress(sellerWallet);
                    String checksumBuyer = Keys.toChecksumAddress(buyerWallet);

                    if (!tokenId.equals(expectedTokenId)) {
                        throw new BadRequestException(String.format(
                                "Token ID in TicketResold log (%d) does not match expected token ID (%d)",
                                tokenId, expectedTokenId));
                    }

                    if (expectedSellerWallet != null) {
                        String checksumExpectedSeller = Keys.toChecksumAddress(expectedSellerWallet);
                        if (!checksumSeller.equalsIgnoreCase(checksumExpectedSeller)) {
                            throw new BadRequestException(String.format(
                                    "Seller wallet in TicketResold log (%s) does not match expected seller (%s)",
                                    checksumSeller, checksumExpectedSeller));
                        }
                    }

                    if (expectedBuyerWallet != null) {
                        String checksumExpectedBuyer = Keys.toChecksumAddress(expectedBuyerWallet);
                        if (!checksumBuyer.equalsIgnoreCase(checksumExpectedBuyer)) {
                            throw new BadRequestException(String.format(
                                    "Buyer wallet in TicketResold log (%s) does not match authenticated buyer (%s)",
                                    checksumBuyer, checksumExpectedBuyer));
                        }
                    }

                    if (expectedPrice != null && pricePaidBig.compareTo(expectedPrice) != 0) {
                        throw new BadRequestException(String.format(
                                "Price paid in TicketResold log (%s wei) does not match listing price (%s wei)",
                                pricePaidBig, expectedPrice));
                    }

                    log.info("Successfully verified on-chain TicketResold: token #{} from {} to {} for {} wei (tx: {})",
                            tokenId, checksumSeller, checksumBuyer, pricePaidBig, transactionHash);

                    return ResalePurchaseRecord.builder()
                            .tokenId(tokenId)
                            .sellerWallet(checksumSeller)
                            .buyerWallet(checksumBuyer)
                            .pricePaid(pricePaidBig)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                }
            }
        }

        // 2. Fallback: ERC-721 Transfer(from=seller, to=buyer, tokenId)
        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics != null && topics.size() >= 4 && topics.get(0).equalsIgnoreCase(TRANSFER_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TRANSFER, logItem);
                if (eventValues != null) {
                    String fromAddress = (String) eventValues.getIndexedValues().get(0).getValue();
                    String toAddress = (String) eventValues.getIndexedValues().get(1).getValue();
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(2).getValue();

                    Long tokenId = tokenIdBig.longValue();
                    String checksumFrom = Keys.toChecksumAddress(fromAddress);
                    String checksumTo = Keys.toChecksumAddress(toAddress);

                    if (tokenId.equals(expectedTokenId)) {
                        if (expectedSellerWallet != null) {
                            String checksumExpectedSeller = Keys.toChecksumAddress(expectedSellerWallet);
                            if (!checksumFrom.equalsIgnoreCase(checksumExpectedSeller)) {
                                continue;
                            }
                        }

                        if (expectedBuyerWallet != null) {
                            String checksumExpectedBuyer = Keys.toChecksumAddress(expectedBuyerWallet);
                            if (!checksumTo.equalsIgnoreCase(checksumExpectedBuyer)) {
                                continue;
                            }
                        }

                        log.info("Verified fallback ERC-721 Transfer resale log: token ID #{} from {} to {} (tx: {})",
                                tokenId, checksumFrom, checksumTo, transactionHash);

                        return ResalePurchaseRecord.builder()
                                .tokenId(tokenId)
                                .sellerWallet(checksumFrom)
                                .buyerWallet(checksumTo)
                                .pricePaid(expectedPrice != null ? expectedPrice : BigInteger.ZERO)
                                .transactionHash(transactionHash)
                                .blockNumber(receipt.getBlockNumber())
                                .build();
                    }
                }
            }
        }

        throw new BadRequestException("No valid TicketResold or ERC-721 Transfer log found in transaction receipt: " + transactionHash);
    }

    /**
     * Verifies that the transaction successfully cancelled an active resale listing on-chain.
     */
    public Long verifyResaleListingCancellation(String transactionHash, Long expectedTokenId) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(RESALE_LISTING_CANCELLED_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(RESALE_LISTING_CANCELLED, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    Long tokenId = tokenIdBig.longValue();

                    if (!tokenId.equals(expectedTokenId)) {
                        throw new BadRequestException(String.format(
                                "Token ID in ResaleListingCancelled log (%d) does not match expected token ID (%d)",
                                tokenId, expectedTokenId));
                    }

                    log.info("Successfully verified on-chain ResaleListingCancelled: token ID #{} (tx: {})",
                            tokenId, transactionHash);
                    return tokenId;
                }
            }
        }

        throw new BadRequestException("No valid ResaleListingCancelled event log found in transaction receipt: " + transactionHash);
    }

    /**
     * Verifies that the transaction successfully updated or cleared a resale reservation on-chain.
     */
    public ResaleReservationUpdateRecord verifyResaleReservationUpdate(
            String transactionHash,
            Long expectedTokenId,
            String expectedPreviousBuyer,
            String expectedNewBuyer,
            boolean isClear
    ) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(RESALE_RESERVATION_UPDATED_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(RESALE_RESERVATION_UPDATED, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    String prevBuyer = (String) eventValues.getIndexedValues().get(1).getValue();
                    String newBuyer = (String) eventValues.getIndexedValues().get(2).getValue();
                    BigInteger newReservedUntilBig = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();

                    Long tokenId = tokenIdBig.longValue();
                    String checksumPrev = isZeroAddress(prevBuyer) ? null : Keys.toChecksumAddress(prevBuyer);
                    String checksumNew = isZeroAddress(newBuyer) ? null : Keys.toChecksumAddress(newBuyer);
                    Long newReservedUntil = newReservedUntilBig != null ? newReservedUntilBig.longValue() : 0L;

                    if (!tokenId.equals(expectedTokenId)) {
                        throw new BadRequestException(String.format(
                                "Token ID in ResaleReservationUpdated log (%d) does not match expected token ID (%d)",
                                tokenId, expectedTokenId));
                    }

                    if (expectedPreviousBuyer != null && !isZeroAddress(expectedPreviousBuyer)) {
                        String checksumExpectedPrev = Keys.toChecksumAddress(expectedPreviousBuyer);
                        if (checksumPrev != null && !checksumPrev.equalsIgnoreCase(checksumExpectedPrev)) {
                            throw new BadRequestException(String.format(
                                    "Previous buyer in event log (%s) does not match expected previous buyer (%s)",
                                    checksumPrev, checksumExpectedPrev));
                        }
                    }

                    if (isClear) {
                        if (checksumNew != null && !isZeroAddress(checksumNew)) {
                            throw new BadRequestException("Expected cleared reservation, but new buyer is not zero address: " + checksumNew);
                        }
                        if (newReservedUntil != 0) {
                            throw new BadRequestException("Expected cleared reservation, but newReservedUntil is nonzero: " + newReservedUntil);
                        }
                    } else {
                        if (checksumNew == null || isZeroAddress(checksumNew)) {
                            throw new BadRequestException("New reserved buyer address cannot be zero address for reassignment");
                        }
                        if (expectedNewBuyer != null) {
                            String checksumExpectedNew = Keys.toChecksumAddress(expectedNewBuyer);
                            if (!checksumNew.equalsIgnoreCase(checksumExpectedNew)) {
                                throw new BadRequestException(String.format(
                                        "New reserved buyer in event log (%s) does not match expected buyer (%s)",
                                        checksumNew, checksumExpectedNew));
                            }
                        }
                        if (newReservedUntil <= 0) {
                            throw new BadRequestException("New reservation expiry must be in the future");
                        }
                    }

                    log.info("Successfully verified on-chain ResaleReservationUpdated for token #{} (prev: {}, new: {}, until: {}, tx: {})",
                            tokenId, checksumPrev, checksumNew, newReservedUntil, transactionHash);

                    return ResaleReservationUpdateRecord.builder()
                            .tokenId(tokenId)
                            .previousBuyer(checksumPrev)
                            .newBuyer(checksumNew)
                            .newReservedUntil(newReservedUntil)
                            .transactionHash(transactionHash)
                            .blockNumber(receipt.getBlockNumberRaw() != null ? receipt.getBlockNumber() : BigInteger.ZERO)
                            .build();
                }
            }
        }

        throw new BadRequestException("No valid ResaleReservationUpdated event log found in transaction receipt: " + transactionHash);
    }

    /**
     * Directly queries the smart contract via eth_call to inspect the live on-chain reservation status.
     */
    public OnChainTicketReservation getOnChainTicketReservation(Long tokenId) {
        String contractAddress = blockchainConfig.getContractAddress();
        if (contractAddress == null || isZeroAddress(contractAddress)) {
            return OnChainTicketReservation.builder()
                    .tokenId(tokenId)
                    .reservedBuyer(null)
                    .reservedUntil(0L)
                    .isListedForResale(false)
                    .build();
        }

        Function function = new Function(
                "tickets",
                Arrays.asList(new Uint256(BigInteger.valueOf(tokenId))),
                Arrays.asList(
                        new TypeReference<Uint256>() {},
                        new TypeReference<Bool>() {},
                        new TypeReference<Bool>() {},
                        new TypeReference<Uint256>() {},
                        new TypeReference<Address>() {},
                        new TypeReference<Uint256>() {}
                )
        );

        String encodedFunction = FunctionEncoder.encode(function);
        org.web3j.protocol.core.methods.request.Transaction transaction =
                org.web3j.protocol.core.methods.request.Transaction.createEthCallTransaction(
                        null, contractAddress, encodedFunction);

        try {
            org.web3j.protocol.core.methods.response.EthCall response = web3j.ethCall(
                    transaction,
                    org.web3j.protocol.core.DefaultBlockParameterName.LATEST
            ).send();

            if (response.hasError()) {
                throw new BadRequestException("Ethereum RPC call error: " + response.getError().getMessage());
            }

            List<Type> values = FunctionReturnDecoder.decode(response.getValue(), function.getOutputParameters());
            if (values.size() < 6) {
                throw new BadRequestException("Failed to decode on-chain ticket data for token #" + tokenId);
            }

            boolean isListed = (Boolean) values.get(2).getValue();
            String reservedBuyer = (String) values.get(4).getValue();
            BigInteger reservedUntilBig = (BigInteger) values.get(5).getValue();

            String checksumBuyer = null;
            if (reservedBuyer != null && !isZeroAddress(reservedBuyer)) {
                checksumBuyer = Keys.toChecksumAddress(reservedBuyer);
            }

            return OnChainTicketReservation.builder()
                    .tokenId(tokenId)
                    .isListedForResale(isListed)
                    .reservedBuyer(checksumBuyer)
                    .reservedUntil(reservedUntilBig != null ? reservedUntilBig.longValue() : 0L)
                    .build();
        } catch (IOException e) {
            log.error("Failed to query on-chain ticket reservation for token #{}", tokenId, e);
            throw new BadRequestException("Failed to query smart contract state: " + e.getMessage());
        }
    }

    /**
     * Validates that the on-chain reservation state matches the expected status.
     */
    public void verifyOnChainReservationState(Long tokenId, String expectedReservedBuyer, boolean isReserved) {
        OnChainTicketReservation state = getOnChainTicketReservation(tokenId);
        if (isReserved) {
            if (state.getReservedBuyer() == null) {
                throw new BadRequestException(String.format(
                        "On-chain reservation state mismatch for token #%d: expected reserved buyer %s but contract reports no reservation",
                        tokenId, expectedReservedBuyer));
            }
            if (expectedReservedBuyer != null && !state.getReservedBuyer().equalsIgnoreCase(Keys.toChecksumAddress(expectedReservedBuyer))) {
                throw new BadRequestException(String.format(
                        "On-chain reservation state mismatch for token #%d: expected %s but contract reports %s",
                        tokenId, expectedReservedBuyer, state.getReservedBuyer()));
            }
        } else {
            if (state.getReservedBuyer() != null && !isZeroAddress(state.getReservedBuyer())) {
                throw new BadRequestException(String.format(
                        "On-chain reservation state mismatch for token #%d: expected unreserved/cleared but contract reports reserved buyer %s",
                        tokenId, state.getReservedBuyer()));
            }
        }
    }

    /**
     * Submits an authorized relayer transaction to reassign an expired reservation to the next FIFO waitlist buyer.
     */
    public ResaleReservationUpdateRecord reassignResaleReservation(
            Long tokenId,
            String newReservedBuyerWallet,
            long durationSeconds
    ) {
        String relayerKey = blockchainConfig.getRelayerPrivateKey();
        if (relayerKey == null || relayerKey.isBlank()) {
            throw new BadRequestException("Relayer private key is not configured; cannot reassign reservation on-chain");
        }

        try {
            Credentials credentials = Credentials.create(relayerKey);
            Function function = new Function(
                    "updateResaleReservation",
                    Arrays.asList(
                            new Uint256(BigInteger.valueOf(tokenId)),
                            new Address(newReservedBuyerWallet),
                            new Uint256(BigInteger.valueOf(durationSeconds))
                    ),
                    Collections.emptyList()
            );

            String encodedFunction = FunctionEncoder.encode(function);
            RawTransactionManager txManager = new RawTransactionManager(web3j, credentials, blockchainConfig.getChainId());

            BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();
            BigInteger gasLimit = BigInteger.valueOf(250000);

            EthSendTransaction sendTx = txManager.sendTransaction(
                    gasPrice, gasLimit, blockchainConfig.getContractAddress(), encodedFunction, BigInteger.ZERO);

            if (sendTx.hasError()) {
                throw new BadRequestException("Relayer transaction submission error: " + sendTx.getError().getMessage());
            }

            String txHash = sendTx.getTransactionHash();
            log.info("Submitted on-chain reservation reassignment for token #{} to {} (tx: {})",
                    tokenId, newReservedBuyerWallet, txHash);

            ResaleReservationUpdateRecord record = verifyResaleReservationUpdate(txHash, tokenId, null, newReservedBuyerWallet, false);
            verifyOnChainReservationState(tokenId, newReservedBuyerWallet, true);
            return record;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("Relayer execution failed for token #{}: {}", tokenId, e.getMessage(), e);
            throw new BadRequestException("Relayer execution failed: " + e.getMessage());
        }
    }

    /**
     * Submits an authorized relayer transaction to clear the reservation when the waitlist queue is exhausted.
     */
    public ResaleReservationUpdateRecord clearResaleReservation(Long tokenId) {
        String relayerKey = blockchainConfig.getRelayerPrivateKey();
        if (relayerKey == null || relayerKey.isBlank()) {
            throw new BadRequestException("Relayer private key is not configured; cannot clear reservation on-chain");
        }

        try {
            Credentials credentials = Credentials.create(relayerKey);
            Function function = new Function(
                    "updateResaleReservation",
                    Arrays.asList(
                            new Uint256(BigInteger.valueOf(tokenId)),
                            new Address("0x0000000000000000000000000000000000000000"),
                            new Uint256(BigInteger.ZERO)
                    ),
                    Collections.emptyList()
            );

            String encodedFunction = FunctionEncoder.encode(function);
            RawTransactionManager txManager = new RawTransactionManager(web3j, credentials, blockchainConfig.getChainId());

            BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();
            BigInteger gasLimit = BigInteger.valueOf(200000);

            EthSendTransaction sendTx = txManager.sendTransaction(
                    gasPrice, gasLimit, blockchainConfig.getContractAddress(), encodedFunction, BigInteger.ZERO);

            if (sendTx.hasError()) {
                throw new BadRequestException("Relayer transaction submission error: " + sendTx.getError().getMessage());
            }

            String txHash = sendTx.getTransactionHash();
            log.info("Submitted on-chain reservation clearing for token #{} (tx: {})", tokenId, txHash);

            ResaleReservationUpdateRecord record = verifyResaleReservationUpdate(txHash, tokenId, null, null, true);
            verifyOnChainReservationState(tokenId, null, false);
            return record;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("Relayer clearing failed for token #{}: {}", tokenId, e.getMessage(), e);
            throw new BadRequestException("Relayer clearing failed: " + e.getMessage());
        }
    }

    /**
     * Verifies that the transaction successfully marked the ticket as used for admission on-chain.
     */
    public Long verifyTicketUsed(String transactionHash, Long expectedTokenId) {
        TransactionReceipt receipt = getVerifiedReceipt(transactionHash);

        for (Log logItem : receipt.getLogs()) {
            List<String> topics = logItem.getTopics();
            if (topics == null || topics.isEmpty()) {
                continue;
            }

            if (topics.get(0).equalsIgnoreCase(TICKET_USED_TOPIC)) {
                EventValues eventValues = Contract.staticExtractEventParameters(TICKET_USED, logItem);
                if (eventValues != null) {
                    BigInteger tokenIdBig = (BigInteger) eventValues.getIndexedValues().get(0).getValue();
                    Long tokenId = tokenIdBig.longValue();

                    if (!tokenId.equals(expectedTokenId)) {
                        throw new BadRequestException(String.format(
                                "Token ID in TicketUsed log (%d) does not match expected token ID (%d)",
                                tokenId, expectedTokenId));
                    }

                    log.info("Successfully verified on-chain TicketUsed: token ID #{} (tx: {})",
                            tokenId, transactionHash);
                    return tokenId;
                }
            }
        }

        throw new BadRequestException("No valid TicketUsed event log found in transaction receipt: " + transactionHash);
    }

    /**
     * Queries current NFT ownership directly from the AegisTicket smart contract.
     */
    public String getOnChainTicketOwner(Long tokenId) {
        String contractAddress = blockchainConfig.getContractAddress();
        if (contractAddress == null || isZeroAddress(contractAddress)) {
            return null;
        }

        Function function = new Function(
                "ownerOf",
                Arrays.asList(new Uint256(BigInteger.valueOf(tokenId))),
                Arrays.asList(new TypeReference<Address>() {})
        );

        String encodedFunction = FunctionEncoder.encode(function);
        org.web3j.protocol.core.methods.request.Transaction transaction =
                org.web3j.protocol.core.methods.request.Transaction.createEthCallTransaction(
                        null, contractAddress, encodedFunction);

        try {
            org.web3j.protocol.core.methods.response.EthCall response = web3j.ethCall(
                    transaction,
                    org.web3j.protocol.core.DefaultBlockParameterName.LATEST
            ).send();

            if (response.hasError()) {
                throw new BadRequestException("Ethereum RPC call error: " + response.getError().getMessage());
            }

            List<Type> values = FunctionReturnDecoder.decode(response.getValue(), function.getOutputParameters());
            if (values.isEmpty()) {
                return null;
            }

            String owner = (String) values.get(0).getValue();
            if (owner != null && !isZeroAddress(owner)) {
                return Keys.toChecksumAddress(owner);
            }
            return null;
        } catch (IOException e) {
            log.error("Failed to query on-chain ticket owner for token #{}", tokenId, e);
            throw new BadRequestException("Failed to query smart contract: " + e.getMessage());
        }
    }

    /**
     * Queries whether the ticket is already marked as used on the smart contract.
     */
    public boolean isTicketUsedOnChain(Long tokenId) {
        String contractAddress = blockchainConfig.getContractAddress();
        if (contractAddress == null || isZeroAddress(contractAddress)) {
            return false;
        }

        Function function = new Function(
                "tickets",
                Arrays.asList(new Uint256(BigInteger.valueOf(tokenId))),
                Arrays.asList(
                        new TypeReference<Uint256>() {}, // eventId
                        new TypeReference<Bool>() {},    // isUsed
                        new TypeReference<Bool>() {},    // isListedForResale
                        new TypeReference<Uint256>() {}, // resalePrice
                        new TypeReference<Address>() {}, // reservedBuyer
                        new TypeReference<Uint256>() {}  // reservedUntil
                )
        );

        String encodedFunction = FunctionEncoder.encode(function);
        org.web3j.protocol.core.methods.request.Transaction transaction =
                org.web3j.protocol.core.methods.request.Transaction.createEthCallTransaction(
                        null, contractAddress, encodedFunction);

        try {
            org.web3j.protocol.core.methods.response.EthCall response = web3j.ethCall(
                    transaction,
                    org.web3j.protocol.core.DefaultBlockParameterName.LATEST
            ).send();

            if (response.hasError()) {
                throw new BadRequestException("Ethereum RPC call error: " + response.getError().getMessage());
            }

            List<Type> values = FunctionReturnDecoder.decode(response.getValue(), function.getOutputParameters());
            if (values.size() < 2) {
                return false;
            }

            return (Boolean) values.get(1).getValue();
        } catch (IOException e) {
            log.error("Failed to query on-chain ticket used state for token #{}", tokenId, e);
            throw new BadRequestException("Failed to query smart contract: " + e.getMessage());
        }
    }

    /**
     * Submits an authorized on-chain markAsUsed transaction via the dedicated backend relayer.
     */
    public String recordEntryOnChain(Long tokenId) {
        String relayerKey = blockchainConfig.getRelayerPrivateKey();
        if (relayerKey == null || relayerKey.isBlank()) {
            throw new BadRequestException("Relayer private key is not configured; cannot record entry on-chain");
        }

        try {
            Credentials credentials = Credentials.create(relayerKey);
            Function function = new Function(
                    "markAsUsed",
                    Arrays.asList(new Uint256(BigInteger.valueOf(tokenId))),
                    Collections.emptyList()
            );

            String encodedFunction = FunctionEncoder.encode(function);
            RawTransactionManager txManager = new RawTransactionManager(web3j, credentials, blockchainConfig.getChainId());

            BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();
            BigInteger gasLimit = BigInteger.valueOf(150000);

            EthSendTransaction sendTx = txManager.sendTransaction(
                    gasPrice, gasLimit, blockchainConfig.getContractAddress(), encodedFunction, BigInteger.ZERO);

            if (sendTx.hasError()) {
                throw new BadRequestException("Relayer markAsUsed submission error: " + sendTx.getError().getMessage());
            }

            String txHash = sendTx.getTransactionHash();
            log.info("Submitted on-chain markAsUsed for token #{} (tx: {})", tokenId, txHash);

            verifyTicketUsed(txHash, tokenId);
            return txHash;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("Relayer entry check-in failed for token #{}: {}", tokenId, e.getMessage(), e);
            throw new BadRequestException("Relayer entry check-in failed: " + e.getMessage());
        }
    }

    private boolean isZeroAddress(String address) {
        return address == null || address.equalsIgnoreCase("0x0000000000000000000000000000000000000000");
    }
}

