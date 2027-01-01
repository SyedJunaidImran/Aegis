const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

/**
 * AEGIS Pre-Transaction Check: Authorize Event Organizer
 * Read-only script that verifies current state without broadcasting any transaction.
 */
async function main() {
  const targetOrganizer = "0xCD1aeE86c074729cf2167570aE7Cd4e9f02385BA";
  const expectedContract = "0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b";

  console.log("==================================================================");
  console.log("AEGIS Pre-Authorization State Check (Read-Only)");
  console.log("==================================================================");

  const currentNetwork = await ethers.provider.getNetwork();
  const chainId = Number(currentNetwork.chainId);
  console.log(`Network Name         : ${network.name}`);
  console.log(`Chain ID             : ${chainId} (0x${chainId.toString(16)})`);
  console.log(`Target Contract      : ${expectedContract}`);

  // 1. Verify contract bytecode
  const code = await ethers.provider.getCode(expectedContract);
  if (!code || code === "0x") {
    console.error("[ERROR] No contract bytecode found at target address!");
    process.exit(1);
  }
  console.log(`Bytecode Size        : ${(code.length - 2) / 2} bytes (Active ✓)`);

  // 2. Attach to contract
  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
  const contract = AegisTicketFactory.attach(expectedContract);

  // 3. Verify Contract Owner
  const owner = await contract.owner();
  console.log(`Contract Owner       : ${owner}`);
  const isOwnerMatch = owner.toLowerCase() === targetOrganizer.toLowerCase();
  console.log(`Owner == Deployer?   : ${isOwnerMatch ? "YES ✓" : "NO ✗"}`);

  // 4. Verify Deployer Signer Address & Balance
  const [signer] = await ethers.getSigners();
  console.log(`Deployer Signer      : ${signer.address}`);
  const isSignerMatch = signer.address.toLowerCase() === targetOrganizer.toLowerCase();
  console.log(`Signer == Expected?  : ${isSignerMatch ? "YES ✓" : "NO ✗"}`);

  const balance = await ethers.provider.getBalance(signer.address);
  console.log(`Deployer Balance     : ${ethers.formatEther(balance)} Sepolia ETH`);

  // 5. Query authorizedOrganizers(deployerAddress)
  const isAuthorized = await contract.authorizedOrganizers(targetOrganizer);
  console.log(`Current Auth Status  : authorizedOrganizers(${targetOrganizer}) = ${isAuthorized}`);

  console.log("------------------------------------------------------------------");
  if (!isAuthorized && isOwnerMatch && isSignerMatch) {
    console.log("READY FOR AUTHORIZATION: Contract owner matches deployer, status is false, and signer is ready.");
  } else if (isAuthorized) {
    console.log("ALREADY AUTHORIZED: Wallet is already authorized as an organizer on-chain.");
  } else {
    console.log("WARNING: Verification mismatch detected. Review details above.");
  }
  console.log("==================================================================");
}

if (require.main === module) {
  main()
    .then(() => process.exit(0))
    .catch((err) => {
      console.error("[ERROR]", err.message);
      process.exit(1);
    });
}

module.exports = main;

