package com.aegis.blockchain.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BlockchainConfig Security Tests")
class BlockchainConfigTest {

    @Test
    @DisplayName("Should strip API keys from RPC URL paths and query strings")
    void shouldStripApiKeysFromRpcUrl() {
        String alchemyUrl = "https://eth-sepolia.g.alchemy.com/v2/SUPER_SECRET_KEY_12345";
        String infuraUrl = "https://sepolia.infura.io/v3/INFURA_SECRET_67890?token=XYZ";

        assertThat(BlockchainConfig.sanitizeRpcHost(alchemyUrl))
                .isEqualTo("eth-sepolia.g.alchemy.com")
                .doesNotContain("SUPER_SECRET_KEY_12345");

        assertThat(BlockchainConfig.sanitizeRpcHost(infuraUrl))
                .isEqualTo("sepolia.infura.io")
                .doesNotContain("INFURA_SECRET_67890")
                .doesNotContain("XYZ");
    }

    @Test
    @DisplayName("Should strip embedded credentials and preserve host and port")
    void shouldStripCredentialsAndPreserveHostAndPort() {
        String urlWithCreds = "https://user:secretPass@rpc.internal.example:8545/private/path?key=abc";
        assertThat(BlockchainConfig.sanitizeRpcHost(urlWithCreds))
                .isEqualTo("rpc.internal.example:8545")
                .doesNotContain("user")
                .doesNotContain("secretPass")
                .doesNotContain("private")
                .doesNotContain("abc");
    }

    @Test
    @DisplayName("Should handle blank and malformed RPC URLs safely")
    void shouldHandleInvalidUrlsSafely() {
        assertThat(BlockchainConfig.sanitizeRpcHost(null)).isEqualTo("<unconfigured>");
        assertThat(BlockchainConfig.sanitizeRpcHost("   ")).isEqualTo("<unconfigured>");
        assertThat(BlockchainConfig.sanitizeRpcHost("not a valid url with spaces")).isEqualTo("<invalid-rpc-url>");
        assertThat(BlockchainConfig.sanitizeRpcHost("https://rpc.sepolia.org")).isEqualTo("rpc.sepolia.org");
    }
}
