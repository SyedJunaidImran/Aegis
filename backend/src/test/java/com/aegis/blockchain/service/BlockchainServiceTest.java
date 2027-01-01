package com.aegis.blockchain.service;

import com.aegis.blockchain.config.BlockchainConfig;
import com.aegis.blockchain.dto.EventRegistrationRecord;
import com.aegis.blockchain.dto.ResaleListingRecord;
import com.aegis.blockchain.dto.ResalePurchaseRecord;
import com.aegis.blockchain.dto.TicketMintRecord;
import com.aegis.common.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.web3j.abi.TypeEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.Request;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BlockchainServiceTest {

    @Mock
    private Web3j web3j;

    @Mock
    private BlockchainConfig blockchainConfig;

    @Mock
    private Request<?, EthGetTransactionReceipt> ethReceiptRequest;

    private BlockchainService blockchainService;

    private final String contractAddress = "0x71C95911E9a5D330f4D621842EC243EE1343292e";
    private final String validTxHash = "0x1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
    private final String organizerAddress = "0x2222222222222222222222222222222222222222";
    private final String buyerAddress = "0x3333333333333333333333333333333333333333";

    @BeforeEach
    void setUp() {
        blockchainService = new BlockchainService(web3j, blockchainConfig);
        lenient().when(blockchainConfig.getContractAddress()).thenReturn(contractAddress);
    }

    private void mockReceiptResponse(TransactionReceipt receipt) throws IOException {
        EthGetTransactionReceipt response = new EthGetTransactionReceipt();
        response.setResult(receipt);
        when(web3j.ethGetTransactionReceipt(eq(validTxHash))).thenReturn((Request) ethReceiptRequest);
        when(ethReceiptRequest.send()).thenReturn(response);
    }

    private Log createEventRegisteredLog(Long eventId, String organizer, int maxTickets, BigInteger price) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.EVENT_REGISTERED_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(eventId));
        String topic2 = "0x" + TypeEncoder.encode(new Address(organizer));
        logItem.setTopics(Arrays.asList(topic0, topic1, topic2));

        String data = "0x" + TypeEncoder.encode(new Uint256(maxTickets)) + TypeEncoder.encode(new Uint256(price));
        logItem.setData(data);

        return logItem;
    }

    private Log createTicketMintedLog(Long tokenId, Long eventId, String buyer, BigInteger price) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.TICKET_MINTED_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(tokenId));
        String topic2 = "0x" + TypeEncoder.encode(new Uint256(eventId));
        String topic3 = "0x" + TypeEncoder.encode(new Address(buyer));
        logItem.setTopics(Arrays.asList(topic0, topic1, topic2, topic3));

        String data = "0x" + TypeEncoder.encode(new Uint256(price));
        logItem.setData(data);

        return logItem;
    }

    private Log createTicketListedForResaleLog(Long tokenId, BigInteger price, String reservedBuyer, Long reservedUntil) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.TICKET_LISTED_FOR_RESALE_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(tokenId));
        String topic2 = "0x" + TypeEncoder.encode(new Address(reservedBuyer != null ? reservedBuyer : "0x0000000000000000000000000000000000000000"));
        logItem.setTopics(Arrays.asList(topic0, topic1, topic2));

        String data = "0x" + TypeEncoder.encode(new Uint256(price)) + TypeEncoder.encode(new Uint256(reservedUntil != null ? reservedUntil : 0L));
        logItem.setData(data);

        return logItem;
    }

    private Log createTicketResoldLog(Long tokenId, String seller, String buyer, BigInteger price) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.TICKET_RESOLD_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(tokenId));
        String topic2 = "0x" + TypeEncoder.encode(new Address(seller));
        String topic3 = "0x" + TypeEncoder.encode(new Address(buyer));
        logItem.setTopics(Arrays.asList(topic0, topic1, topic2, topic3));

        String data = "0x" + TypeEncoder.encode(new Uint256(price));
        logItem.setData(data);

        return logItem;
    }

    private Log createResaleCancelledLog(Long tokenId) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.RESALE_LISTING_CANCELLED_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(tokenId));
        logItem.setTopics(Arrays.asList(topic0, topic1));
        logItem.setData("0x");

        return logItem;
    }

    @Test
    @DisplayName("1. Successfully verify on-chain event registration log")
    void testVerifyEventRegistrationSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64"); // 100 in hex
        receipt.setTo(contractAddress);

        Log eventLog = createEventRegisteredLog(101L, organizerAddress, 500, BigInteger.valueOf(50000000000000000L));
        receipt.setLogs(List.of(eventLog));

        mockReceiptResponse(receipt);

        EventRegistrationRecord record = blockchainService.verifyEventRegistration(validTxHash, 101L, organizerAddress);

        assertNotNull(record);
        assertEquals(101L, record.getEventId());
        assertEquals(organizerAddress, record.getOrganizerWallet());
        assertEquals(500, record.getMaxTickets());
        assertEquals(BigInteger.valueOf(50000000000000000L), record.getTicketPrice());
        assertEquals(validTxHash, record.getTransactionHash());
    }

    @Test
    @DisplayName("2. Successfully verify on-chain ticket mint log and extract token ID")
    void testVerifyTicketMintSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x65");
        receipt.setTo(contractAddress);

        BigInteger price = BigInteger.valueOf(75000000000000000L);
        Log mintLog = createTicketMintedLog(42L, 101L, buyerAddress, price);
        receipt.setLogs(List.of(mintLog));

        mockReceiptResponse(receipt);

        TicketMintRecord record = blockchainService.verifyTicketMint(validTxHash, 101L, buyerAddress, price);

        assertNotNull(record);
        assertEquals(42L, record.getTokenId());
        assertEquals(101L, record.getEventId());
        assertEquals(buyerAddress, record.getBuyerWallet());
        assertEquals(price, record.getPricePaid());
    }

    @Test
    @DisplayName("3. Reject reverted or failed transaction (status == 0x0)")
    void testRejectRevertedTransaction() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x0"); // Reverted
        receipt.setTransactionHash(validTxHash);
        receipt.setTo(contractAddress);

        mockReceiptResponse(receipt);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.getVerifiedReceipt(validTxHash));
        assertTrue(ex.getMessage().contains("failed or was reverted"));
    }

    @Test
    @DisplayName("4. Reject transaction receipt not found on network (null / pending)")
    void testRejectPendingOrNotFoundTransaction() throws Exception {
        EthGetTransactionReceipt response = new EthGetTransactionReceipt();
        response.setResult(null); // Not mined or pending
        when(web3j.ethGetTransactionReceipt(eq(validTxHash))).thenReturn((Request) ethReceiptRequest);
        when(ethReceiptRequest.send()).thenReturn(response);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.getVerifiedReceipt(validTxHash));
        assertTrue(ex.getMessage().contains("not been mined yet"));
    }

    @Test
    @DisplayName("5. Reject transaction addressed to wrong contract")
    void testRejectWrongContractAddress() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setTo("0x9999999999999999999999999999999999999999"); // Wrong contract
        receipt.setLogs(List.of());

        mockReceiptResponse(receipt);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.getVerifiedReceipt(validTxHash));
        assertTrue(ex.getMessage().contains("does not match the configured AegisTicket contract"));
    }

    @Test
    @DisplayName("6. Reject event registration with mismatched event ID in log")
    void testRejectMismatchedEventIdInRegistration() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        // Emitted for event 999 instead of expected 101
        Log eventLog = createEventRegisteredLog(999L, organizerAddress, 500, BigInteger.valueOf(50000000000000000L));
        receipt.setLogs(List.of(eventLog));

        mockReceiptResponse(receipt);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.verifyEventRegistration(validTxHash, 101L, organizerAddress));
        assertTrue(ex.getMessage().contains("does not match expected event ID"));
    }

    @Test
    @DisplayName("7. Reject ticket mint with mismatched buyer wallet")
    void testRejectMismatchedBuyerWalletInMint() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        BigInteger price = BigInteger.valueOf(75000000000000000L);
        // Minted to different wallet
        Log mintLog = createTicketMintedLog(42L, 101L, "0x4444444444444444444444444444444444444444", price);
        receipt.setLogs(List.of(mintLog));

        mockReceiptResponse(receipt);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.verifyTicketMint(validTxHash, 101L, buyerAddress, price));
        assertTrue(ex.getMessage().contains("does not match authenticated user's wallet"));
    }

    @Test
    @DisplayName("8. Reject ticket mint when receipt has no minting logs")
    void testRejectNoMintingLogsFound() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);
        receipt.setLogs(List.of()); // No logs

        mockReceiptResponse(receipt);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> blockchainService.verifyTicketMint(validTxHash, 101L, buyerAddress, BigInteger.valueOf(100)));
        assertTrue(ex.getMessage().contains("No valid TicketMinted or ERC-721 Transfer mint log found"));
    }

    @Test
    @DisplayName("9. Reject invalid transaction hash format")
    void testRejectInvalidTransactionHashFormat() {
        assertThrows(BadRequestException.class, () -> blockchainService.getVerifiedReceipt("invalid-hash"));
        assertThrows(BadRequestException.class, () -> blockchainService.getVerifiedReceipt(null));
        assertThrows(BadRequestException.class, () -> blockchainService.getVerifiedReceipt("0x1234")); // Too short
    }

    @Test
    @DisplayName("10. Successfully verify on-chain TicketListedForResale log")
    void testVerifyResaleListingSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        BigInteger price = BigInteger.valueOf(45000000000000000L);
        Long reservedUntil = 1770000000L;
        Log listingLog = createTicketListedForResaleLog(77L, price, buyerAddress, reservedUntil);
        receipt.setLogs(List.of(listingLog));

        mockReceiptResponse(receipt);

        ResaleListingRecord record = blockchainService.verifyResaleListing(validTxHash, 77L, price);
        assertNotNull(record);
        assertEquals(77L, record.getTokenId());
        assertEquals(price, record.getPrice());
        assertEquals(reservedUntil, record.getReservedUntil());
    }

    @Test
    @DisplayName("11. Successfully verify on-chain TicketResold log")
    void testVerifyResalePurchaseSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        BigInteger price = BigInteger.valueOf(45000000000000000L);
        Log resoldLog = createTicketResoldLog(77L, organizerAddress, buyerAddress, price);
        receipt.setLogs(List.of(resoldLog));

        mockReceiptResponse(receipt);

        ResalePurchaseRecord record = blockchainService.verifyResalePurchase(validTxHash, 77L, organizerAddress, buyerAddress, price);
        assertNotNull(record);
        assertEquals(77L, record.getTokenId());
        assertEquals(price, record.getPricePaid());
    }

    @Test
    @DisplayName("12. Successfully verify on-chain ResaleListingCancelled log")
    void testVerifyResaleListingCancellationSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        Log cancelLog = createResaleCancelledLog(77L);
        receipt.setLogs(List.of(cancelLog));

        mockReceiptResponse(receipt);

        Long tokenId = blockchainService.verifyResaleListingCancellation(validTxHash, 77L);
        assertEquals(77L, tokenId);
    }

    private Log createResaleReservationUpdatedLog(Long tokenId, String prevBuyer, String newBuyer, Long newReservedUntil) {
        Log logItem = new Log();
        logItem.setAddress(contractAddress);

        String topic0 = BlockchainService.RESALE_RESERVATION_UPDATED_TOPIC;
        String topic1 = "0x" + TypeEncoder.encode(new Uint256(tokenId));
        String topic2 = "0x" + TypeEncoder.encode(new Address(prevBuyer != null ? prevBuyer : "0x0000000000000000000000000000000000000000"));
        String topic3 = "0x" + TypeEncoder.encode(new Address(newBuyer != null ? newBuyer : "0x0000000000000000000000000000000000000000"));
        logItem.setTopics(Arrays.asList(topic0, topic1, topic2, topic3));

        String data = "0x" + TypeEncoder.encode(new Uint256(newReservedUntil != null ? newReservedUntil : 0L));
        logItem.setData(data);

        return logItem;
    }

    @Test
    @DisplayName("13. Successfully verify on-chain ResaleReservationUpdated log for reassignment")
    void testVerifyResaleReservationUpdateSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        Long reservedUntil = 1770000000L;
        Log updateLog = createResaleReservationUpdatedLog(77L, organizerAddress, buyerAddress, reservedUntil);
        receipt.setLogs(List.of(updateLog));

        mockReceiptResponse(receipt);

        com.aegis.blockchain.dto.ResaleReservationUpdateRecord record =
                blockchainService.verifyResaleReservationUpdate(validTxHash, 77L, organizerAddress, buyerAddress, false);
        assertNotNull(record);
        assertEquals(77L, record.getTokenId());
        assertEquals(reservedUntil, record.getNewReservedUntil());
    }

    @Test
    @DisplayName("14. Successfully verify on-chain ResaleReservationUpdated log for clearing reservation")
    void testVerifyResaleReservationClearSuccess() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        Log clearLog = createResaleReservationUpdatedLog(77L, buyerAddress, null, 0L);
        receipt.setLogs(List.of(clearLog));

        mockReceiptResponse(receipt);

        com.aegis.blockchain.dto.ResaleReservationUpdateRecord record =
                blockchainService.verifyResaleReservationUpdate(validTxHash, 77L, buyerAddress, null, true);
        assertNotNull(record);
        assertEquals(77L, record.getTokenId());
        assertEquals(0L, record.getNewReservedUntil());
    }

    @Test
    @DisplayName("15. ResaleReservationUpdated log rejects mismatched token ID")
    void testVerifyResaleReservationMismatchedTokenIdThrows() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        Log updateLog = createResaleReservationUpdatedLog(77L, organizerAddress, buyerAddress, 1770000000L);
        receipt.setLogs(List.of(updateLog));

        mockReceiptResponse(receipt);

        assertThrows(BadRequestException.class, () ->
                blockchainService.verifyResaleReservationUpdate(validTxHash, 99L, organizerAddress, buyerAddress, false));
    }

    @Test
    @DisplayName("16. ResaleReservationUpdated log rejects mismatched buyer address")
    void testVerifyResaleReservationMismatchedBuyerThrows() throws Exception {
        TransactionReceipt receipt = new TransactionReceipt();
        receipt.setStatus("0x1");
        receipt.setTransactionHash(validTxHash);
        receipt.setBlockNumber("0x64");
        receipt.setTo(contractAddress);

        Log updateLog = createResaleReservationUpdatedLog(77L, organizerAddress, buyerAddress, 1770000000L);
        receipt.setLogs(List.of(updateLog));

        mockReceiptResponse(receipt);

        assertThrows(BadRequestException.class, () ->
                blockchainService.verifyResaleReservationUpdate(validTxHash, 77L, organizerAddress, "0x9999999999999999999999999999999999999999", false));
    }

    @Test
    @DisplayName("17. On-chain reservation state mismatch rejected")
    void testOnChainReservationStateMismatchRejected() throws Exception {
        org.web3j.protocol.core.Request ethCallRequest = mock(org.web3j.protocol.core.Request.class);
        org.web3j.protocol.core.methods.response.EthCall ethCallResponse = new org.web3j.protocol.core.methods.response.EthCall();

        // Encode returned values: eventId(10), isUsed(false), isListed(true), price(0.045), reservedBuyer(0x2222...), reservedUntil(1770000000)
        String encodedReturn = "0x"
                + TypeEncoder.encode(new Uint256(10))
                + TypeEncoder.encode(new org.web3j.abi.datatypes.Bool(false))
                + TypeEncoder.encode(new org.web3j.abi.datatypes.Bool(true))
                + TypeEncoder.encode(new Uint256(BigInteger.valueOf(45000000000000000L)))
                + TypeEncoder.encode(new Address(organizerAddress))
                + TypeEncoder.encode(new Uint256(1770000000L));
        ethCallResponse.setResult(encodedReturn);

        when(web3j.ethCall(any(), any())).thenReturn((org.web3j.protocol.core.Request) ethCallRequest);
        when(ethCallRequest.send()).thenReturn(ethCallResponse);

        // Expect buyerAddress, but contract reports organizerAddress -> must throw
        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                blockchainService.verifyOnChainReservationState(77L, buyerAddress, true));
        assertTrue(ex.getMessage().contains("On-chain reservation state mismatch"));
    }
}

