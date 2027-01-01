package com.aegis.blockchain.config;

import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

import java.net.URI;

/**
 * Spring configuration providing Web3j client and Sepolia blockchain parameters.
 */
@Configuration
@Getter
public class BlockchainConfig {

    private static final Logger log = LoggerFactory.getLogger(BlockchainConfig.class);

    @Value("${aegis.blockchain.rpc-url:https://rpc.sepolia.org}")
    private String rpcUrl;

    @Value("${aegis.blockchain.contract-address:0x0000000000000000000000000000000000000000}")
    private String contractAddress;

    @Value("${aegis.blockchain.relayer-private-key:}")
    private String relayerPrivateKey;

    @Value("${aegis.blockchain.chain-id:11155111}")
    private long chainId;

    @Bean
    public Web3j web3j() {
        log.info("Initializing Web3j Ethereum Sepolia client (RPC host: {}, Chain ID: {}, Contract Address: {})",
                sanitizeRpcHost(rpcUrl), chainId, contractAddress);
        return Web3j.build(new HttpService(rpcUrl));
    }

    /**
     * Extracts only the host (and non-default port if specified) from an RPC URL
     * so API keys in paths/queries and embedded URL credentials are never logged.
     */
    public static String sanitizeRpcHost(String url) {
        if (url == null || url.isBlank()) {
            return "<unconfigured>";
        }
        try {
            URI uri = URI.create(url.trim());
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "<invalid-rpc-url>";
            }
            int port = uri.getPort();
            return port > 0 ? host + ":" + port : host;
        } catch (IllegalArgumentException e) {
            return "<invalid-rpc-url>";
        }
    }
}

