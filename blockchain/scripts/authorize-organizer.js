const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

/**
 * AEGIS Helper Script: Authorize an Event Organizer Wallet on Sepolia
 * Must be executed by the contract owner.
 */
async function main() {
  const [signer] = await ethers.getSigners();
  const organizerToAuthorize = process.env.ORGANIZER_ADDRESS || process.env.TARGET_ORGANIZER || signer.address;

  if (!organizerToAuthorize || !ethers.isAddress(organizerToAuthorize)) {
    console.error("Usage: ORGANIZER_ADDRESS=<0xAddress> npx hardhat run scripts/authorize-organizer.js --network sepolia");
    process.exit(1);
  }

  // Read contract address
  let contractAddress = process.env.CONTRACT_ADDRESS;
  if (!contractAddress || contractAddress === "0x0000000000000000000000000000000000000000") {
    const deploymentRecordPath = path.join(__dirname, "..", "deployments", "sepolia.json");
    if (fs.existsSync(deploymentRecordPath)) {
      const record = JSON.parse(fs.readFileSync(deploymentRecordPath, "utf8"));
      contractAddress = record.contractAddress;
    }
  }

  console.log("==================================================================");
  console.log("AEGIS Smart Contract: Authorize Event Organizer");
  console.log("==================================================================");
  const currentNetwork = await ethers.provider.getNetwork();
  const currentChainId = Number(currentNetwork.chainId);
  console.log(`Connected Network  : ${network.name}`);
  console.log(`Chain ID           : ${currentChainId} (0x${currentChainId.toString(16)})`);
  console.log(`Contract Address   : ${contractAddress}`);
  console.log(`Caller / Owner     : ${signer.address}`);
  console.log(`Target Organizer   : ${organizerToAuthorize}`);

  if (currentChainId !== 11155111) {
    console.error(`\n[ERROR] Wrong network! Expected Sepolia chain ID 11155111, got ${currentChainId}`);
    process.exit(1);
  }

  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
  const contract = AegisTicketFactory.attach(contractAddress);

  // Verify owner
  const contractOwner = await contract.owner();
  if (contractOwner.toLowerCase() !== signer.address.toLowerCase()) {
    console.error(`\n[ERROR] Caller ${signer.address} is not the contract owner (${contractOwner}). Transaction would revert.`);
    process.exit(1);
  }
  console.log(`Owner Match        : YES ✓ (${contractOwner})`);

  // Check current status
  const isAlreadyAuthorized = await contract.authorizedOrganizers(organizerToAuthorize);
  console.log(`Pre-Check Status   : authorizedOrganizers(${organizerToAuthorize}) = ${isAlreadyAuthorized}`);
  if (isAlreadyAuthorized) {
    console.log("\n[SUCCESS] Wallet is already authorized as an organizer on-chain.");
    return;
  }

  console.log("\nBroadcasting authorizeOrganizer transaction to Sepolia...");
  const tx = await contract.authorizeOrganizer(organizerToAuthorize);
  console.log(`Transaction Hash   : ${tx.hash}`);
  console.log("Waiting for block confirmation...");
  const receipt = await tx.wait();
  console.log(`Confirmed in block : ${receipt.blockNumber}`);
  console.log(`Gas Used           : ${receipt.gasUsed.toString()}`);

  // Post-transaction verification
  const finalStatus = await contract.authorizedOrganizers(organizerToAuthorize);
  console.log(`Post-Check Status  : authorizedOrganizers(${organizerToAuthorize}) = ${finalStatus}`);

  if (finalStatus !== true) {
    console.error("\n[ERROR] Post-transaction verification failed: authorizedOrganizers is still false!");
    process.exit(1);
  }

  console.log("\n[SUCCESS] Wallet successfully authorized as an AEGIS Event Organizer on Sepolia! ✓");
}

if (require.main === module) {
  main()
    .then(() => process.exit(0))
    .catch((err) => {
      console.error("\n[ERROR]", err.message);
      process.exit(1);
    });
}

module.exports = main;

