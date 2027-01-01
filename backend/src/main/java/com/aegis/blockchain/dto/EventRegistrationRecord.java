package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigInteger;

/**
 * Verified blockchain event registration data extracted from EventRegistered log.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventRegistrationRecord {

    private Long eventId;
    private String organizerWallet;
    private Integer maxTickets;
    private BigInteger ticketPrice;
    private String transactionHash;
    private BigInteger blockNumber;
}

