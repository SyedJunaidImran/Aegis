package com.aegis.blockchain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Record holding on-chain ticket reservation status directly queried from the smart contract.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OnChainTicketReservation {
    private Long tokenId;
    private String reservedBuyer;
    private Long reservedUntil;
    private Boolean isListedForResale;
}

