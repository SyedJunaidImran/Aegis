package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigInteger;

/**
 * Record holding verified on-chain ResaleReservationUpdated event log data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResaleReservationUpdateRecord {
    private Long tokenId;
    private String previousBuyer;
    private String newBuyer;
    private Long newReservedUntil;
    private String transactionHash;
    private BigInteger blockNumber;
}

