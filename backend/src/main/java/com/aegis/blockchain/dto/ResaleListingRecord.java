package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigInteger;

/**
 * Data transfer record containing decoded on-chain TicketListedForResale event data.
 */
@Getter
@Builder
@AllArgsConstructor
public class ResaleListingRecord {
    private final Long tokenId;
    private final BigInteger price;
    private final String reservedBuyer;
    private final Long reservedUntil;
    private final String transactionHash;
    private final BigInteger blockNumber;
}

