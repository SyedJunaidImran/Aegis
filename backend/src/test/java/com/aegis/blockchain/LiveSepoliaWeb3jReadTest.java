package com.aegis.blockchain;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthGetCode;
import org.web3j.protocol.http.HttpService;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Disabled("Manual live Sepolia network verification")
public class LiveSepoliaWeb3jReadTest {

    private static final String RPC_URL = "https://ethereum-sepolia-rpc.publicnode.com";
    private static final String CONTRACT_ADDRESS = "0x002B6Bf069900AD34CE4bC7Cdc05bb4CBafc981b";
    private static final String EXPECTED_OWNER = "0xCD1aeE86c074729cf2167570aE7Cd4e9f02385BA";

    @Test
    @DisplayName("Verify Web3j reads deployed AegisTicket contract on Sepolia")
    void testLiveContractRead() throws Exception {
        Web3j web3j = Web3j.build(new HttpService(RPC_URL));

        // 1. Verify Chain ID
        BigInteger chainId = web3j.ethChainId().send().getChainId();
        assertEquals(BigInteger.valueOf(11155111L), chainId, "Chain ID must match Sepolia 11155111");

        // 2. Verify Bytecode
        EthGetCode codeResp = web3j.ethGetCode(CONTRACT_ADDRESS, DefaultBlockParameterName.LATEST).send();
        assertNotNull(codeResp.getCode());
        assertTrue(codeResp.getCode().length() > 100, "Contract bytecode must exist");

        // 3. Query Token Name
        Function nameFunc = new Function("name", Collections.emptyList(),
                Collections.singletonList(new TypeReference<Utf8String>() {}));
        String nameCall = FunctionEncoder.encode(nameFunc);
        EthCall nameResp = web3j.ethCall(Transaction.createEthCallTransaction(null, CONTRACT_ADDRESS, nameCall),
                DefaultBlockParameterName.LATEST).send();
        List<Type> nameVals = FunctionReturnDecoder.decode(nameResp.getValue(), nameFunc.getOutputParameters());
        assertFalse(nameVals.isEmpty());
        assertEquals("Aegis Ticket", nameVals.get(0).getValue());

        // 4. Query Contract Owner
        Function ownerFunc = new Function("owner", Collections.emptyList(),
                Collections.singletonList(new TypeReference<Address>() {}));
        String ownerCall = FunctionEncoder.encode(ownerFunc);
        EthCall ownerResp = web3j.ethCall(Transaction.createEthCallTransaction(null, CONTRACT_ADDRESS, ownerCall),
                DefaultBlockParameterName.LATEST).send();
        List<Type> ownerVals = FunctionReturnDecoder.decode(ownerResp.getValue(), ownerFunc.getOutputParameters());
        assertFalse(ownerVals.isEmpty());
        assertTrue(EXPECTED_OWNER.equalsIgnoreCase((String) ownerVals.get(0).getValue()));

        // 5. Query authorizedOrganizers for owner
        Function authOrgFunc = new Function("authorizedOrganizers",
                Collections.singletonList(new Address(EXPECTED_OWNER)),
                Collections.singletonList(new TypeReference<Bool>() {}));
        String authOrgCall = FunctionEncoder.encode(authOrgFunc);
        EthCall authOrgResp = web3j.ethCall(Transaction.createEthCallTransaction(null, CONTRACT_ADDRESS, authOrgCall),
                DefaultBlockParameterName.LATEST).send();
        List<Type> authOrgVals = FunctionReturnDecoder.decode(authOrgResp.getValue(), authOrgFunc.getOutputParameters());
        assertFalse(authOrgVals.isEmpty());
        System.out.println("Live Web3j Check - Contract Owner: " + ownerVals.get(0).getValue());
        System.out.println("Live Web3j Check - Token Name: " + nameVals.get(0).getValue());
        System.out.println("Live Web3j Check - Is Owner Authorized Organizer? " + authOrgVals.get(0).getValue());
    }
}
