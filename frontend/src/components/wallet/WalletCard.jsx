import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';

import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';

export default function WalletCard({ onOpenAuth }) {
  const { user, isAuthenticated } = useAuth();
  const {
    account,
    chainId,
    isSepolia,
    networkName,
    isMetaMaskInstalled,
    isConnecting,
    isLinking,
    isSwitchingNetwork,
    error,
    success,
    connectWallet,
    switchNetworkToSepolia,
    linkWallet,
    clearMessages,
  } = useWallet();

  const [copied, setCopied] = useState(false);

  const handleCopy = (text) => {
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const truncateAddress = (addr) => {
    if (!addr) return '';
    return `${addr.slice(0, 10)}...${addr.slice(-8)}`;
  };

  return (
    <div className="w-full max-w-3xl mx-auto space-y-6">
      {/* Alerts */}
      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex items-start justify-between">
          <div className="flex items-start space-x-2">
            <span>⚠️</span>
            <span>{error}</span>
          </div>
          <button onClick={clearMessages} className="text-white font-mono ml-4">
            ✕
          </button>
        </div>
      )}

      {success && (
        <div className="p-4 rounded-xl bg-[#39D6A0]/15 border border-[#39D6A0]/40 text-[#39D6A0] text-xs flex items-start justify-between">
          <div className="flex items-start space-x-2">
            <span>✅</span>
            <span>{success}</span>
          </div>
          <button onClick={clearMessages} className="text-white font-mono ml-4">
            ✕
          </button>
        </div>
      )}

      {/* Main Card */}
      <Card className="overflow-hidden border-[#3B2844] shadow-2xl">
        {/* Card Header */}
        <div className="p-6 sm:p-8 border-b border-[#3B2844] bg-[#1C1123]/60">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <div className="flex items-center space-x-2">
                <span className="text-2xl">🔐</span>
                <h1 className="text-xl sm:text-2xl font-black text-[#F4EDF7] tracking-tight">
                  Cryptographic Identity & Wallet Link
                </h1>
              </div>
              <p className="text-xs sm:text-sm text-[#9E8CAA] mt-1">
                AEGIS anti-scalping protocol cryptographically binds event tickets to authenticated users and their verified Ethereum wallet.
              </p>
            </div>

            <div>
              {isAuthenticated && user?.walletAddress ? (
                <Badge status="VERIFIED" size="md">Wallet Bound</Badge>
              ) : isAuthenticated ? (
                <Badge status="WAITING" size="md">Wallet Required</Badge>
              ) : (
                <Badge status="EXPIRED" size="md">Not Signed In</Badge>
              )}
            </div>
          </div>
        </div>

        {/* Card Body */}
        <div className="p-6 sm:p-8 space-y-6">
          {/* Section 1: User Account State */}
          <div className="rounded-2xl bg-[#160D1B] border border-[#3B2844] p-5">
            <h2 className="text-xs uppercase tracking-wider font-bold text-[#A76CE8] mb-3">
              1. AEGIS User Identity
            </h2>

            {isAuthenticated ? (
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs">
                <div>
                  <span className="text-[#9E8CAA] block mb-1">Full Name</span>
                  <span className="text-sm font-bold text-[#F4EDF7]">{user.fullName}</span>
                </div>
                <div>
                  <span className="text-[#9E8CAA] block mb-1">Email Address</span>
                  <span className="text-sm font-bold text-[#F4EDF7]">{user.email}</span>
                </div>
                <div>
                  <span className="text-[#9E8CAA] block mb-1">Platform Role</span>
                  <span className="inline-block px-2.5 py-0.5 rounded text-xs font-mono font-bold bg-[#25182B] text-[#D51BDD] border border-[#3B2844]">
                    {user.role}
                  </span>
                </div>
              </div>
            ) : (
              <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 text-xs">
                <p className="text-[#9E8CAA]">You are currently browsing as a guest. Please sign in to link a wallet.</p>
                <Button variant="primary" size="sm" onClick={onOpenAuth}>
                  Sign In / Register
                </Button>
              </div>
            )}
          </div>

          {/* Section 2: Wallet Linking Status */}
          <div className="rounded-2xl bg-[#160D1B] border border-[#3B2844] p-5 space-y-4">
            <h2 className="text-xs uppercase tracking-wider font-bold text-[#A76CE8]">
              2. Bound Ethereum Wallet
            </h2>

            {user?.walletAddress ? (
              <div className="p-4 rounded-xl bg-[#25182B] border border-[#39D6A0]/40 space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-bold text-[#39D6A0] flex items-center space-x-1.5">
                    <span>✓</span>
                    <span>Verified & Bound to Account</span>
                  </span>
                  <button
                    onClick={() => handleCopy(user.walletAddress)}
                    className="text-[11px] font-mono text-[#A76CE8] hover:text-white"
                  >
                    {copied ? 'Copied!' : 'Copy Address'}
                  </button>
                </div>
                <p className="font-mono text-sm text-[#F4EDF7] break-all">{user.walletAddress}</p>
                <p className="text-[11px] text-[#9E8CAA]">
                  🛡️ This wallet is permanently linked 1-to-1 to your AEGIS identity. All NFT tickets you purchase will be issued directly to this address.
                </p>
              </div>
            ) : (
              <div className="space-y-4">
                {!isMetaMaskInstalled ? (
                  <div className="p-4 rounded-xl bg-[#D9823B]/10 border border-[#D9823B]/40 text-xs text-[#D9823B] space-y-2">
                    <p className="font-bold">🦊 MetaMask Extension Required</p>
                    <p className="text-[#9E8CAA]">
                      MetaMask is not detected in your browser. Install the MetaMask extension to sign EIP-191 challenges and link your wallet.
                    </p>
                    <a
                      href="https://metamask.io/download/"
                      target="_blank"
                      rel="noreferrer"
                      className="inline-block text-[#D51BDD] hover:underline font-bold"
                    >
                      Install MetaMask Extension →
                    </a>
                  </div>
                ) : (
                  <div className="space-y-4">
                    <div className="p-4 rounded-xl bg-[#25182B] border border-[#3B2844] space-y-2 text-xs">
                      <div className="flex justify-between items-center">
                        <span className="text-[#9E8CAA]">Active MetaMask Account:</span>
                        {account ? (
                          <span className="font-mono font-bold text-[#39D6A0]">{truncateAddress(account)}</span>
                        ) : (
                          <span className="text-[#9E8CAA] italic">Not connected</span>
                        )}
                      </div>
                      {chainId && (
                        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 pt-2 border-t border-[#3B2844] text-[11px]">
                          <span className="text-[#9E8CAA]">Blockchain Network:</span>
                          <div className="flex items-center space-x-2">
                            <span
                              className={`w-2 h-2 rounded-full ${
                                isSepolia ? 'bg-[#39D6A0]' : 'bg-[#FF557A] animate-pulse'
                              }`}
                            ></span>
                            <span
                              className={`font-mono font-semibold ${
                                isSepolia ? 'text-[#39D6A0]' : 'text-[#FF557A]'
                              }`}
                            >
                              {chainId} • {networkName}
                            </span>
                          </div>
                        </div>
                      )}
                    </div>

                    {/* Network Warning & Switch button if not on Sepolia */}
                    {account && !isSepolia && (
                      <div className="p-3.5 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                        <div className="space-y-1">
                          <p className="font-bold text-[#FF557A]">⚠️ Wrong Network Detected</p>
                          <p className="text-[11px] text-[#F4EDF7]/80">
                            MetaMask is connected to <span className="font-mono font-bold text-white">{networkName} ({chainId})</span>. AEGIS requires Ethereum Sepolia (Chain ID: 11155111 / 0xaa36a7).
                          </p>
                        </div>
                        <Button
                          variant="danger"
                          size="sm"
                          isLoading={isSwitchingNetwork}
                          onClick={() => switchNetworkToSepolia().catch(() => {})}
                        >
                          Switch to Sepolia (0xaa36a7)
                        </Button>
                      </div>
                    )}

                    <div className="flex flex-wrap gap-3">
                      {!account ? (
                        <Button
                          variant="secondary"
                          size="md"
                          isLoading={isConnecting}
                          onClick={() => connectWallet().catch(() => {})}
                        >
                          Connect MetaMask
                        </Button>
                      ) : (
                        <Button
                          variant="primary"
                          size="md"
                          isLoading={isLinking}
                          disabled={!isAuthenticated}
                          onClick={() => linkWallet().catch(() => {})}
                        >
                          Sign EIP-191 Challenge & Link Wallet
                        </Button>
                      )}
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Section 3: Protocol Explanation */}
          <div className="p-4 rounded-2xl bg-[#1C1123] border border-[#3B2844] text-xs text-[#9E8CAA] space-y-1.5">
            <p className="font-bold text-[#F4EDF7]">Why is wallet verification required?</p>
            <p>
              To eliminate ticket scalping bots and counterfeit passes, AEGIS requires a cryptographic challenge-response signature (EIP-191). This confirms you own the private keys and creates a 1-to-1 account lock.
            </p>
          </div>
        </div>
      </Card>
    </div>
  );
}
