const { ethers, network } = require("hardhat");
const fs = require("fs");
const path = require("path");

async function main() {
  const contractAddress = "0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b";
  console.log("==================================================================");
  console.log("AEGIS On-Chain Event Registration Inspector (Sepolia)");
  console.log("==================================================================");
  console.log(`Contract Address : ${contractAddress}`);

  const currentNetwork = await ethers.provider.getNetwork();
  console.log(`Connected Network: ${network.name} (Chain ID: ${currentNetwork.chainId})`);

  const AegisTicketFactory = await ethers.getContractFactory("AegisTicket");
  const contract = AegisTicketFactory.attach(contractAddress);

  // 1. Query events(15) and surrounding IDs
  for (let id = 1; id <= 20; id++) {
    try {
      const eventInfo = await contract.events(id);
      if (eventInfo && eventInfo.organizer !== ethers.ZeroAddress) {
        console.log(`\nFound registered event on-chain:`);
        console.log(`  Event ID      : ${eventInfo.eventId.toString()}`);
        console.log(`  Organizer     : ${eventInfo.organizer}`);
        console.log(`  Max Tickets   : ${eventInfo.maxTickets.toString()}`);
        console.log(`  Tickets Minted: ${eventInfo.ticketsMinted.toString()}`);
        console.log(`  Ticket Price  : ${ethers.formatEther(eventInfo.ticketPrice)} ETH (${eventInfo.ticketPrice.toString()} wei)`);
        console.log(`  Is Active     : ${eventInfo.isActive}`);
      }
    } catch (e) {
      // not registered or error
    }
  }

  // 2. Query EventRegistered event logs
  console.log("\n------------------------------------------------------------------");
  console.log("Querying EventRegistered logs from Sepolia...");
  console.log("------------------------------------------------------------------");

  const currentBlock = await ethers.provider.getBlockNumber();
  console.log(`Current Sepolia Block: ${currentBlock}`);

  // Deployment was around block 12092000. Search from block 12090000 to latest.
  const fromBlock = Math.max(0, currentBlock - 10000);
  console.log(`Scanning blocks from ${fromBlock} to ${currentBlock}...`);

  const filter = contract.filters.EventRegistered();
  const logs = await contract.queryFilter(filter, fromBlock, currentBlock);

  console.log(`Found ${logs.length} EventRegistered log(s):`);
  for (const log of logs) {
    console.log(`\n- EventRegistered:`);
    console.log(`  Event ID       : ${log.args.eventId.toString()}`);
    console.log(`  Organizer      : ${log.args.organizer}`);
    console.log(`  Max Tickets    : ${log.args.maxTickets.toString()}`);
    console.log(`  Ticket Price   : ${ethers.formatEther(log.args.ticketPrice)} ETH (${log.args.ticketPrice.toString()} wei)`);
    console.log(`  Tx Hash        : ${log.transactionHash}`);
    console.log(`  Block Number   : ${log.blockNumber}`);

    const receipt = await ethers.provider.getTransactionReceipt(log.transactionHash);
    console.log(`  Gas Used       : ${receipt.gasUsed.toString()}`);
    console.log(`  Status         : ${receipt.status === 1 ? "SUCCESS (1)" : "FAILED (0)"}`);
  }

  // Also query transaction history of deployer
  console.log("\n------------------------------------------------------------------");
  console.log("Inspector Complete.");
  console.log("==================================================================");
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

