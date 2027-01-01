// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import "@openzeppelin/contracts/token/ERC721/IERC721Receiver.sol";

interface IAegisTicket {
    function mintTicket(uint256 eventId) external payable returns (uint256);
    function listForResale(uint256 tokenId, uint256 price, address reservedBuyer, uint256 reservationDuration) external;
    function buyResaleTicket(uint256 tokenId) external payable;
    function ownerOf(uint256 tokenId) external view returns (address);
}

/**
 * @title MaliciousSeller
 * @dev Mock test contract that attempts reentrancy attacks and payment failures
 *      during Aegis resale execution to verify security defenses.
 */
contract MaliciousSeller is IERC721Receiver {
    IAegisTicket public aegisTicket;
    uint256 public targetTokenId;
    bool public attemptReentrancy;
    bool public shouldRejectPayment;
    bool public reentrancySucceeded;
    bool public reentrancyReverted;
    string public reentrancyRevertReason;

    constructor(address _aegisTicket) {
        aegisTicket = IAegisTicket(_aegisTicket);
    }

    function onERC721Received(
        address,
        address,
        uint256,
        bytes calldata
    ) external pure override returns (bytes4) {
        return this.onERC721Received.selector;
    }

    function buyTicket(uint256 eventId) external payable returns (uint256) {
        targetTokenId = aegisTicket.mintTicket{value: msg.value}(eventId);
        return targetTokenId;
    }

    function listTicket(uint256 tokenId, uint256 price) external {
        targetTokenId = tokenId;
        aegisTicket.listForResale(tokenId, price, address(0), 0);
    }

    function configureAttack(bool _attemptReentrancy, bool _rejectPayment) external {
        attemptReentrancy = _attemptReentrancy;
        shouldRejectPayment = _rejectPayment;
    }

    // Fallback executed when buyResaleTicket sends ETH payment to this seller contract
    receive() external payable {
        if (shouldRejectPayment) {
            revert("MaliciousSeller: payment rejected");
        }

        if (attemptReentrancy) {
            // Attempt to re-list the ticket while receiving payment
            try aegisTicket.listForResale(targetTokenId, msg.value, address(0), 0) {
                reentrancySucceeded = true;
            } catch Error(string memory reason) {
                // Expected: reentrancy fails because NFT transfer already occurred!
                reentrancyReverted = true;
                reentrancyRevertReason = reason;
            } catch {
                reentrancyReverted = true;
            }
        }
    }
}
