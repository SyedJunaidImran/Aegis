import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { BrowserProvider } from 'ethers';
import { authApi } from '../services/api';
import { useAuth } from './AuthContext';

export const SEPOLIA_CHAIN_ID_DECIMAL = 11155111;
export const SEPOLIA_CHAIN_ID_HEX = '0xaa36a7';

export function isSepoliaNetwork(id) {
  if (!id) return false;
  if (typeof id === 'string') {
    const lower = id.toLowerCase();
    return lower === '0xaa36a7' || lower === '11155111';
  }
  if (typeof id === 'number') {
    return id === 11155111;
  }
  if (typeof id === 'bigint') {
    return id === 11155111n;
  }
  return false;
}

export function getNetworkInfo(id) {
  if (!id) return { name: 'Not Connected', isSepolia: false, chainIdHex: null };
  const hex = typeof id === 'number' || typeof id === 'bigint' ? `0x${id.toString(16).toLowerCase()}` : id.toLowerCase();

  if (hex === '0xaa36a7' || id === 11155111 || id === '11155111') {
    return { name: 'Ethereum Sepolia', isSepolia: true, chainIdHex: '0xaa36a7', chainIdDec: 11155111 };
  }
  if (hex === '0x1' || id === 1 || id === '1') {
    return { name: 'Ethereum Mainnet', isSepolia: false, chainIdHex: '0x1', chainIdDec: 1 };
  }
  if (hex === '0x5' || id === 5 || id === '5') {
    return { name: 'Goerli Testnet', isSepolia: false, chainIdHex: '0x5', chainIdDec: 5 };
  }
  if (hex === '0x7a69' || id === 31337 || id === '31337') {
    return { name: 'Hardhat Local (31337)', isSepolia: false, chainIdHex: '0x7a69', chainIdDec: 31337 };
  }
  return { name: `Unknown Network (${id})`, isSepolia: false, chainIdHex: hex, chainIdDec: null };
}

const WalletContext = createContext(null);

export function WalletProvider({ children }) {
  const { user, isAuthenticated, fetchProfile } = useAuth();
  const [account, setAccount] = useState(null);
  const [chainId, setChainId] = useState(null);
  const [isMetaMaskInstalled, setIsMetaMaskInstalled] = useState(false);
  const [isConnecting, setIsConnecting] = useState(false);
  const [isLinking, setIsLinking] = useState(false);
  const [isSwitchingNetwork, setIsSwitchingNetwork] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);

  // Check MetaMask installation on mount
  useEffect(() => {
    const hasEthereum = typeof window !== 'undefined' && Boolean(window.ethereum);
    setIsMetaMaskInstalled(hasEthereum);

    if (hasEthereum) {
      // Check if already connected
      window.ethereum
        .request({ method: 'eth_accounts' })
        .then((accounts) => {
          if (accounts && accounts.length > 0) {
            setAccount(accounts[0]);
          }
        })
        .catch((err) => {
          console.warn('Could not check existing accounts:', err);
        });

      window.ethereum
        .request({ method: 'eth_chainId' })
        .then((id) => setChainId(id))
        .catch((err) => console.warn('Could not check chainId:', err));

      const handleAccountsChanged = (accounts) => {
        if (!accounts || accounts.length === 0) {
          setAccount(null);
        } else {
          setAccount(accounts[0]);
        }
        setError(null);
      };

      const handleChainChanged = (newChainId) => {
        setChainId(newChainId);
        setError(null);
      };

      window.ethereum.on('accountsChanged', handleAccountsChanged);
      window.ethereum.on('chainChanged', handleChainChanged);

      return () => {
        if (window.ethereum?.removeListener) {
          window.ethereum.removeListener('accountsChanged', handleAccountsChanged);
          window.ethereum.removeListener('chainChanged', handleChainChanged);
        }
      };
    }
  }, []);

  const clearMessages = () => {
    setError(null);
    setSuccess(null);
  };

  const connectWallet = async () => {
    clearMessages();
    if (!window.ethereum) {
      const msg = 'MetaMask is not installed. Please install the MetaMask extension to continue.';
      setError(msg);
      throw new Error(msg);
    }

    try {
      setIsConnecting(true);
      const accounts = await window.ethereum.request({ method: 'eth_requestAccounts' });
      if (accounts && accounts.length > 0) {
        setAccount(accounts[0]);
        const id = await window.ethereum.request({ method: 'eth_chainId' });
        setChainId(id);
        return accounts[0];
      }
      throw new Error('No accounts returned from MetaMask.');
    } catch (err) {
      let friendlyMsg = err.message || 'Failed to connect wallet.';
      if (err.code === 4001 || err.message?.includes('User rejected')) {
        friendlyMsg = 'Connection request was rejected in MetaMask.';
      }
      setError(friendlyMsg);
      throw new Error(friendlyMsg);
    } finally {
      setIsConnecting(false);
    }
  };

  const switchNetworkToSepolia = async () => {
    clearMessages();
    if (!window.ethereum) {
      const msg = 'MetaMask is not installed. Please install MetaMask to switch networks.';
      setError(msg);
      throw new Error(msg);
    }

    try {
      setIsSwitchingNetwork(true);
      await window.ethereum.request({
        method: 'wallet_switchEthereumChain',
        params: [{ chainId: SEPOLIA_CHAIN_ID_HEX }],
      });
      const id = await window.ethereum.request({ method: 'eth_chainId' });
      setChainId(id);
      setSuccess('Successfully switched to Ethereum Sepolia!');
    } catch (switchError) {
      if (switchError.code === 4902) {
        try {
          await window.ethereum.request({
            method: 'wallet_addEthereumChain',
            params: [
              {
                chainId: SEPOLIA_CHAIN_ID_HEX,
                chainName: 'Ethereum Sepolia',
                nativeCurrency: {
                  name: 'Sepolia Ether',
                  symbol: 'SEP',
                  decimals: 18,
                },
                rpcUrls: ['https://rpc.sepolia.org'],
                blockExplorerUrls: ['https://sepolia.etherscan.io'],
              },
            ],
          });
          const id = await window.ethereum.request({ method: 'eth_chainId' });
          setChainId(id);
          setSuccess('Added and switched to Ethereum Sepolia!');
        } catch (addError) {
          setError(addError.message || 'Failed to add Sepolia network to MetaMask.');
          throw addError;
        }
      } else {
        let friendly = switchError.message || 'Failed to switch network.';
        if (switchError.code === 4001 || switchError.message?.includes('User rejected')) {
          friendly = 'Network switch request was rejected in MetaMask.';
        }
        setError(friendly);
        throw new Error(friendly);
      }
    } finally {
      setIsSwitchingNetwork(false);
    }
  };

  const linkWallet = async () => {
    clearMessages();

    if (!isAuthenticated) {
      const msg = 'Please log in to your AEGIS account before linking a wallet.';
      setError(msg);
      throw new Error(msg);
    }

    if (user?.walletAddress) {
      const msg = `This account already has a linked wallet (${user.walletAddress}).`;
      setError(msg);
      throw new Error(msg);
    }

    if (!window.ethereum) {
      const msg = 'MetaMask is not installed. Please install MetaMask to link your wallet.';
      setError(msg);
      throw new Error(msg);
    }

    let activeAccount = account;
    if (!activeAccount) {
      try {
        activeAccount = await connectWallet();
      } catch (err) {
        return;
      }
    }

    try {
      setIsLinking(true);

      // 1. Request challenge from backend
      const challenge = await authApi.createWalletChallenge(activeAccount);

      // 2. Request EIP-191 signature via ethers BrowserProvider
      const provider = new BrowserProvider(window.ethereum);
      const signer = await provider.getSigner();
      const signature = await signer.signMessage(challenge.message);

      // 3. Verify signature with backend
      const result = await authApi.verifyWallet(challenge.challengeId, activeAccount, signature);

      // 4. Refresh authenticated profile to reflect linked wallet
      await fetchProfile();

      setSuccess(`Wallet ${result.walletAddress} successfully verified and linked!`);
      return result;
    } catch (err) {
      let friendlyMsg = err.message || 'Failed to link wallet.';
      if (err.code === 4001 || err.code === 'ACTION_REJECTED' || err.message?.includes('User rejected')) {
        friendlyMsg = 'Signature request was rejected in MetaMask.';
      }
      setError(friendlyMsg);
      throw new Error(friendlyMsg);
    } finally {
      setIsLinking(false);
    }
  };

  const getSigner = async () => {
    if (!window.ethereum) {
      throw new Error('MetaMask is not installed. Please install MetaMask to interact with the blockchain.');
    }
    const provider = new BrowserProvider(window.ethereum);
    const network = await provider.getNetwork();
    if (network.chainId !== 11155111n) {
      throw new Error(
        `Wrong Network! Connected to chain ID ${network.chainId}. AEGIS requires Ethereum Sepolia (Chain ID: 11155111 / 0xaa36a7). Please switch networks in MetaMask.`
      );
    }
    return provider.getSigner();
  };

  const networkInfo = getNetworkInfo(chainId);
  const isSepolia = networkInfo.isSepolia;

  const value = {
    account,
    chainId,
    isSepolia,
    networkName: networkInfo.name,
    networkInfo,
    isMetaMaskInstalled,
    isConnecting,
    isLinking,
    isSwitchingNetwork,
    error,
    success,
    connectWallet,
    switchNetworkToSepolia,
    linkWallet,
    getSigner,
    clearMessages,
  };

  return <WalletContext.Provider value={value}>{children}</WalletContext.Provider>;
}

export function useWallet() {
  const context = useContext(WalletContext);
  if (!context) {
    throw new Error('useWallet must be used within a WalletProvider');
  }
  return context;
}
