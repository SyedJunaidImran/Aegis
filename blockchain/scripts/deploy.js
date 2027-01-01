const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

async function main() {
  console.log("==================================================================");
  console.log("AEGIS Smart Contract Deployment — Ethereum Sepolia Testnet");
  console.log("==================================================================");

  // 1. Verify target network
  const currentNetwork = await ethers.provider.getNetwork();
  const currentChainId = Number(currentNetwork.chainId);
  console.log(`Target Network: ${network.name}`);
  console.log(`Detected Chain ID: ${currentChainId} (0x${currentChainId.toString(16)})`);

  if (network.name === "sepolia" && currentChainId !== 11155111) {
    throw new Error(
      `Network mismatch! Expected Sepolia Chain ID 11155111 (0xaa36a7), but connected to ${currentChainId}. Aborting deployment.`
    );
  }

  // 2. Identify Deployer Account
  const [deployer] = await ethers.getSigners();
  if (!deployer) {
    throw new Error("No deployer account configured. Check DEPLOYER_PRIVATE_KEY in blockchain/.env.");
  }

  const deployerAddress = await deployer.getAddress();
  const balanceWei = await ethers.provider.getBalance(deployerAddress);
  const balanceEth = ethers.formatEther(balanceWei);

  console.log(`Deployer Wallet: ${deployerAddress}`);
  console.log(`Deployer Balance: ${balanceEth} ETH`);

  if (balanceWei === 0n && network.name !== "hardhat") {
    throw new Error(
      `Deployer wallet ${deployerAddress} has 0 ETH. Please acquire Sepolia test ETH from a faucet before deploying.`
    );
  }

  // 3. Deploy AegisTicket contract
  console.log("\nDeploying AegisTicket smart contract...");
  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket", deployer);
  const aegisTicket = await AegisTicketFactory.deploy();

  console.log("Waiting for deployment transaction to be mined...");
  await aegisTicket.waitForDeployment();

  const contractAddress = await aegisTicket.getAddress();
  const deployTx = aegisTicket.deploymentTransaction();
  const txHash = deployTx ? deployTx.hash : "N/A";

  console.log("\n------------------------------------------------------------------");
  console.log("DEPLOYMENT SUCCESSFUL!");
  console.log("------------------------------------------------------------------");
  console.log(`Contract Address  : ${contractAddress}`);
  console.log(`Transaction Hash  : ${txHash}`);
  console.log(`Etherscan Explorer: https://sepolia.etherscan.io/address/${contractAddress}`);
  console.log(`Tx Explorer       : https://sepolia.etherscan.io/tx/${txHash}`);

  // 4. Verify on-chain initial permissions & basic metadata
  const owner = await aegisTicket.owner();
  const name = await aegisTicket.name();
  const symbol = await aegisTicket.symbol();

  console.log(`\nVerified On-Chain State:`);
  console.log(`- Token Name      : ${name}`);
  console.log(`- Token Symbol    : ${symbol}`);
  console.log(`- Contract Owner  : ${owner} (${owner.toLowerCase() === deployerAddress.toLowerCase() ? "Matches Deployer ✓" : "Mismatch!"})`);

  // 5. Persist deployment record
  const deploymentsDir = path.join(__dirname, "..", "deployments");
  if (!fs.existsSync(deploymentsDir)) {
    fs.mkdirSync(deploymentsDir, { recursive: true });
  }

  const deploymentRecord = {
    network: network.name,
    chainId: currentChainId,
    chainIdHex: `0x${currentChainId.toString(16)}`,
    contractAddress: contractAddress,
    deployerAddress: deployerAddress,
    transactionHash: txHash,
    deployedAt: new Date().toISOString(),
    contractName: "AegisTicket",
    compiler: "0.8.24",
    initialOwner: owner,
  };

  const recordPath = path.join(deploymentsDir, `${network.name}.json`);
  fs.writeFileSync(recordPath, JSON.stringify(deploymentRecord, null, 2), "utf8");
  console.log(`\nDeployment details saved to: ${recordPath}`);
  console.log("==================================================================");

  return deploymentRecord;
}

if (require.main === module) {
  main()
    .then(() => process.exit(0))
    .catch((error) => {
      console.error("\n[DEPLOYMENT FAILED]:", error.message);
      process.exit(1);
    });
}

module.exports = main;

