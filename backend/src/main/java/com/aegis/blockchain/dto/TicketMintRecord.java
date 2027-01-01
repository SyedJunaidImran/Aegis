package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigInteger;

/**
 * Verified blockchain ticket minting data extracted from TicketMinted log.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketMintRecord {

    private Long tokenId;
    private Long eventId;
    private String buyerWallet;
    private BigInteger pricePaid;
    private String transactionHash;
    private BigInteger blockNumber;
}

