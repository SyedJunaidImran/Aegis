import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Interface } from 'ethers';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const frontendDir = path.resolve(__dirname, '..');
const abiJsPath = path.join(frontendDir, 'src', 'utils', 'contractAbi.js');
const artifactPath = path.resolve(
  frontendDir,
  '..',
  'blockchain',
  'artifacts',
  'contracts',
  'AegisTicket.sol',
  'AegisTicket.json'
);

if (!fs.existsSync(artifactPath)) {
  console.error(
    `[ABI CHECK] Compiled artifact not found at ${artifactPath}.\n` +
      'Run `npx hardhat compile` in blockchain/ first to verify frontend ABI parity.'
  );
  process.exit(1);
}

const artifact = JSON.parse(fs.readFileSync(artifactPath, 'utf8'));
const abiJs = fs.readFileSync(abiJsPath, 'utf8');

const entries = [...abiJs.matchAll(/^\s*"((?:function|event) [^"]+)"/gm)].map((m) => m[1]);
if (entries.length === 0) {
  console.error('[ABI CHECK] No ABI entries found in frontend/src/utils/contractAbi.js');
  process.exit(1);
}

const compiledIface = new Interface(artifact.abi);
const frontendIface = new Interface(entries);

let mismatches = 0;

for (const frag of frontendIface.fragments) {
  if (frag.type === 'function') {
    let compiled;
    try {
      compiled = compiledIface.getFunction(frag.name);
    } catch {
      compiled = null;
    }
    if (!compiled) {
      console.error(`[MISMATCH] Missing function in compiled ABI: ${frag.format('full')}`);
      mismatches++;
      continue;
    }
    const sigMatch = frag.format('sighash') === compiled.format('sighash');
    const mutMatch = frag.stateMutability === compiled.stateMutability;
    const outTypesMatch =
      JSON.stringify(frag.outputs.map((o) => o.type)) ===
      JSON.stringify(compiled.outputs.map((o) => o.type));

    if (!sigMatch || !mutMatch || !outTypesMatch) {
      console.error(`[MISMATCH] Function mismatch: ${frag.name}`);
      console.error(`  Frontend: ${frag.format('full')}`);
      console.error(`  Compiled: ${compiled.format('full')}`);
      mismatches++;
    }
  } else if (frag.type === 'event') {
    let compiled;
    try {
      compiled = compiledIface.getEvent(frag.name);
    } catch {
      compiled = null;
    }
    if (!compiled) {
      console.error(`[MISMATCH] Missing event in compiled ABI: ${frag.format('full')}`);
      mismatches++;
      continue;
    }
    const sigMatch = frag.format('sighash') === compiled.format('sighash');
    const idxMatch =
      JSON.stringify(frag.inputs.map((i) => `${Boolean(i.indexed)}:${i.type}`)) ===
      JSON.stringify(compiled.inputs.map((i) => `${Boolean(i.indexed)}:${i.type}`));

    if (!sigMatch || !idxMatch) {
      console.error(`[MISMATCH] Event mismatch: ${frag.name}`);
      console.error(`  Frontend: ${frag.format('full')}`);
      console.error(`  Compiled: ${compiled.format('full')}`);
      mismatches++;
    }
  }
}

if (mismatches > 0) {
  console.error(`\n[ABI CHECK FAILED] Found ${mismatches} ABI mismatch(es).`);
  process.exit(1);
}

console.log(`[ABI CHECK PASSED] All ${entries.length} entries in contractAbi.js match AegisTicket.json (signatures, types, indexed flags, state mutability).`);
