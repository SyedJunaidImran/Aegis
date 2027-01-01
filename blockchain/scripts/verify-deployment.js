const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

async function main() {
  console.log("==================================================================");
  console.log("AEGIS Smart Contract Sepolia Verification");
  console.log("==================================================================");

  // Read contract address from deployment record or environment
  let targetAddress = process.env.CONTRACT_ADDRESS;

  if (!targetAddress || targetAddress === "0x0000000000000000000000000000000000000000") {
    const deploymentRecordPath = path.join(__dirname, "..", "deployments", "sepolia.json");
    if (fs.existsSync(deploymentRecordPath)) {
      try {
        const record = JSON.parse(fs.readFileSync(deploymentRecordPath, "utf8"));
        targetAddress = record.contractAddress;
        console.log(`Loaded contract address from deployments/sepolia.json: ${targetAddress}`);
      } catch (err) {
        // continue
      }
    }
  }

  if (!targetAddress || targetAddress === "0x0000000000000000000000000000000000000000") {
    console.log("Status: NO DEPLOYMENT DETECTED");
    console.log("No valid contract address specified in CONTRACT_ADDRESS or deployments/sepolia.json.");
    return;
  }

  const currentNetwork = await ethers.provider.getNetwork();
  const currentChainId = Number(currentNetwork.chainId);
  console.log(`Connected Network : ${network.name}`);
  console.log(`Chain ID          : ${currentChainId} (0x${currentChainId.toString(16)})`);
  console.log(`Target Address    : ${targetAddress}`);

  // Check bytecode at target address
  const code = await ethers.provider.getCode(targetAddress);
  if (!code || code === "0x" || code === "0x0") {
    console.error(`\n[ERROR] No contract bytecode found at ${targetAddress}! It is either an empty wallet (EOA) or uninitialized address.`);
    return;
  }

  console.log(`Bytecode Size     : ${(code.length - 2) / 2} bytes (Active Contract ✓)`);

  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
  const contract = AegisTicketFactory.attach(targetAddress);

  try {
    const name = await contract.name();
    const symbol = await contract.symbol();
    const owner = await contract.owner();
    const isOwnerOrganizer = await contract.authorizedOrganizers(owner);
    const isOwnerRelayer = await contract.authorizedRelayers(owner);

    console.log(`Token Name        : ${name}`);
    console.log(`Token Symbol      : ${symbol}`);
    console.log(`Contract Owner    : ${owner}`);
    console.log(`Owner is Org?     : ${isOwnerOrganizer}`);
    console.log(`Owner is Relayer? : ${isOwnerRelayer}`);
    console.log(`Verification      : PASSED ✓ Contract is valid and operational on-chain.`);
  } catch (err) {
    console.error(`\n[ERROR] Failed to query AegisTicket methods at ${targetAddress}:`, err.message);
  }
}

if (require.main === module) {
  main()
    .then(() => process.exit(0))
    .catch((err) => {
      console.error(err);
      process.exit(1);
    });
}

module.exports = main;

