package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigInteger;

/**
 * Data transfer record containing decoded on-chain TicketResold event data.
 */
@Getter
@Builder
@AllArgsConstructor
public class ResalePurchaseRecord {
    private final Long tokenId;
    private final String sellerWallet;
    private final String buyerWallet;
    private final BigInteger pricePaid;
    private final String transactionHash;
    private final BigInteger blockNumber;
}

