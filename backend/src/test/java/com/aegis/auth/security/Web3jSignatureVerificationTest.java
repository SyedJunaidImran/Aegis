package com.aegis.auth.security;

import org.junit.jupiter.api.Test;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

public class Web3jSignatureVerificationTest {

    @Test
    void testEip191SignatureRecovery() throws Exception {
        // Generate a test ECKeyPair
        BigInteger privateKey = new BigInteger("1234567890123456789012345678901234567890123456789012345678901234", 16);
        ECKeyPair keyPair = ECKeyPair.create(privateKey);
        String expectedAddress = "0x" + Keys.getAddress(keyPair);

        String message = "AEGIS Authentication Challenge\nNonce: abcdef123456";
        byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);

        // Sign using Web3j's Sign.signPrefixedMessage (which implements EIP-191 exactly like ethers.js signMessage)
        Sign.SignatureData signatureData = Sign.signPrefixedMessage(messageBytes, keyPair);

        // Format signature into standard 65-byte hex string (r + s + v)
        byte[] signatureBytes = new byte[65];
        System.arraycopy(signatureData.getR(), 0, signatureBytes, 0, 32);
        System.arraycopy(signatureData.getS(), 0, signatureBytes, 32, 32);
        signatureBytes[64] = signatureData.getV()[0];
        String signatureHex = Numeric.toHexString(signatureBytes);

        // Now test recovery from signatureHex:
        byte[] decoded = Numeric.hexStringToByteArray(signatureHex);
        byte[] r = Arrays.copyOfRange(decoded, 0, 32);
        byte[] s = Arrays.copyOfRange(decoded, 32, 64);
        byte v = decoded[64];
        if (v < 27) {
            v += 27;
        }

        Sign.SignatureData parsedSig = new Sign.SignatureData(v, r, s);
        BigInteger recoveredKey = Sign.signedPrefixedMessageToKey(messageBytes, parsedSig);
        String recoveredAddress = "0x" + Keys.getAddress(recoveredKey);

        assertEquals(expectedAddress.toLowerCase(), recoveredAddress.toLowerCase());
    }
}

