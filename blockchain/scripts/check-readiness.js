const { ethers } = require("ethers");
const fs = require("fs");
const path = require("path");
require("dotenv").config({ path: path.join(__dirname, "..", ".env") });

async function main() {
  console.log("==================================================================");
  console.log("AEGIS — Sepolia Deployment Readiness Check");
  console.log("==================================================================");

  const envPath = path.join(__dirname, "..", ".env");
  const envExists = fs.existsSync(envPath);

  console.log(`Checking config file : ${envPath}`);
  console.log(`Config file exists   : ${envExists ? "YES ✓" : "NO ✗ (blockchain/.env is missing)"}`);

  if (!envExists) {
    console.log("\n[ACTION REQUIRED]: Please create blockchain/.env with your RPC URL and Deployer Private Key.");
    process.exit(1);
  }

  const rpcUrl = process.env.SEPOLIA_RPC_URL ? process.env.SEPOLIA_RPC_URL.trim() : "";
  let rawPrivateKey = process.env.DEPLOYER_PRIVATE_KEY ? process.env.DEPLOYER_PRIVATE_KEY.trim() : "";

  // Sanitize RPC display (hide API keys if present)
  let maskedRpc = "Not Configured";
  if (rpcUrl) {
    try {
      const urlObj = new URL(rpcUrl);
      maskedRpc = `${urlObj.protocol}//${urlObj.host}/***`;
    } catch {
      maskedRpc = rpcUrl.slice(0, 15) + "...";
    }
  }

  console.log(`Configured RPC       : ${maskedRpc}`);

  if (!rpcUrl || rpcUrl.includes("your_infura_or_alchemy_key_here")) {
    console.error("\n[ERROR] SEPOLIA_RPC_URL is missing or still contains placeholder in blockchain/.env.");
    process.exit(1);
  }

  // 1. Verify RPC Connection & Chain ID
  console.log("\n1. Testing RPC Connection...");
  let provider;
  let chainId;
  try {
    provider = new ethers.JsonRpcProvider(rpcUrl);
    const network = await provider.getNetwork();
    chainId = Number(network.chainId);
    console.log(`Connected Chain ID   : ${chainId} (0x${chainId.toString(16)})`);

    if (chainId !== 11155111) {
      console.error(`\n[ERROR] Wrong network! Expected Sepolia Chain ID 11155111 (0xaa36a7), but connected to ${chainId}.`);
      process.exit(1);
    }
    console.log(`Network Verification : PASSED ✓ Connected to Ethereum Sepolia Testnet`);
  } catch (err) {
    console.error(`\n[ERROR] Failed to connect to Sepolia RPC endpoint:`, err.message);
    process.exit(1);
  }

  // 2. Validate Deployer Private Key format (WITHOUT ever printing it)
  console.log("\n2. Validating Deployer Account...");
  if (!rawPrivateKey || rawPrivateKey.includes("your_deployer_wallet_private_key")) {
    console.error("\n[ERROR] DEPLOYER_PRIVATE_KEY is missing or contains placeholder in blockchain/.env.");
    process.exit(1);
  }

  if (!rawPrivateKey.startsWith("0x")) {
    rawPrivateKey = `0x${rawPrivateKey}`;
  }

  if (rawPrivateKey.length !== 66 || !/^0x[0-9a-fA-F]{64}$/.test(rawPrivateKey)) {
    console.error("\n[ERROR] DEPLOYER_PRIVATE_KEY is not a valid 32-byte hex string (must be 64 hex characters).");
    process.exit(1);
  }

  // 3. Derive Public Wallet Address (NEVER printing the private key)
  let deployerWallet;
  try {
    deployerWallet = new ethers.Wallet(rawPrivateKey, provider);
  } catch (err) {
    console.error("\n[ERROR] Failed to instantiate wallet from DEPLOYER_PRIVATE_KEY:", err.message);
    process.exit(1);
  }

  const deployerAddress = deployerWallet.address;
  console.log(`Deployer Address     : ${deployerAddress}`);

  // 4. Query On-Chain Balance
  console.log("\n3. Querying On-Chain Sepolia ETH Balance...");
  try {
    const balanceWei = await provider.getBalance(deployerAddress);
    const balanceEth = ethers.formatEther(balanceWei);
    console.log(`Deployer Balance     : ${balanceEth} Sepolia ETH (${balanceWei.toString()} wei)`);

    if (balanceWei === 0n) {
      console.error(`\n[WARNING] Deployer wallet has 0 ETH. Deployment requires gas fees.`);
      process.exit(1);
    }

    console.log(`Balance Status       : SUFFICIENT ✓ (Funded for contract deployment)`);
  } catch (err) {
    console.error(`\n[ERROR] Failed to query deployer balance:`, err.message);
    process.exit(1);
  }

  console.log("\n------------------------------------------------------------------");
  console.log("DEPLOYMENT READINESS VERIFIED ✓");
  console.log("------------------------------------------------------------------");
  console.log(`- Network            : Ethereum Sepolia (Chain ID: 11155111 / 0xaa36a7)`);
  console.log(`- Deployer Address   : ${deployerAddress}`);
  console.log(`- Ready to Deploy    : YES (Awaiting user confirmation)`);
  console.log("==================================================================");
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});

