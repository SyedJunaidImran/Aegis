const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

/**
 * AEGIS Helper Script: Authorize a Backend Relayer Wallet on Sepolia
 * Must be executed by the contract owner.
 */
async function main() {
  const relayerToAuthorize = process.env.RELAYER_ADDRESS || process.env.TARGET_RELAYER;

  if (!relayerToAuthorize || !ethers.isAddress(relayerToAuthorize)) {
    console.error("Usage: RELAYER_ADDRESS=<0xAddress> npx hardhat run scripts/authorize-relayer.js --network sepolia");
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

  const [signer] = await ethers.getSigners();
  console.log("==================================================================");
  console.log("AEGIS Smart Contract: Authorize Backend Relayer");
  console.log("==================================================================");
  console.log(`Connected Network  : ${network.name}`);
  console.log(`Contract Address   : ${contractAddress}`);
  console.log(`Caller / Owner     : ${signer.address}`);
  console.log(`Target Relayer     : ${relayerToAuthorize}`);

  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
  const contract = AegisTicketFactory.attach(contractAddress);

  // Check current status
  const isAlreadyAuthorized = await contract.authorizedRelayers(relayerToAuthorize);
  if (isAlreadyAuthorized) {
    console.log("\n[SUCCESS] Wallet is already authorized as a relayer on-chain.");
    return;
  }

  console.log("\nBroadcasting setAuthorizedRelayer transaction to Sepolia...");
  const tx = await contract.setAuthorizedRelayer(relayerToAuthorize, true);
  console.log(`Transaction Hash   : ${tx.hash}`);
  console.log("Waiting for block confirmation...");
  const receipt = await tx.wait();
  console.log(`Confirmed in block : ${receipt.blockNumber}`);
  console.log("\n[SUCCESS] Wallet successfully authorized as an AEGIS Backend Relayer on Sepolia!");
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

