import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';
import { resaleApi } from '../../services/api';
import { AEGIS_TICKET_ABI, CONTRACT_ADDRESS } from '../../utils/contractAbi';
import { formatEther, Contract } from 'ethers';

import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';
import EventPoster from '../common/EventPoster';

export default function ResaleMarketplace({ onOpenAuth }) {
  const { user, isAuthenticated } = useAuth();
  const { account, getSigner, connectWallet, isSepolia } = useWallet();

  const [listings, setListings] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [purchasingListingId, setPurchasingListingId] = useState(null);
  const [purchaseTxHash, setPurchaseTxHash] = useState(null);
  const [successMessage, setSuccessMessage] = useState(null);

  const fetchListings = useCallback(async () => {
    try {
      setIsLoading(true);
      setError(null);
      const data = await resaleApi.listResales(0, 50);
      setListings(data.content || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch resale listings.');
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchListings();
  }, [fetchListings]);

  const formatPrice = (weiBigInt) => {
    if (!weiBigInt) return '0 ETH';
    try {
      return `${formatEther(weiBigInt.toString())} ETH`;
    } catch {
      return `${weiBigInt} wei`;
    }
  };

  const truncateAddress = (addr) => {
    if (!addr) return '';
    return `${addr.slice(0, 6)}...${addr.slice(-4)}`;
  };

  const handleBuyResale = async (listing) => {
    if (!isAuthenticated) {
      onOpenAuth?.();
      return;
    }

    if (!account) {
      try {
        await connectWallet();
      } catch (err) {
        setError('Please connect your MetaMask wallet.');
        return;
      }
    }

    try {
      setPurchasingListingId(listing.id);
      setError(null);
      setSuccessMessage(null);
      setPurchaseTxHash(null);

      if (!CONTRACT_ADDRESS || CONTRACT_ADDRESS === '0x0000000000000000000000000000000000000000') {
        throw new Error('AegisTicket smart contract address is not configured. Set VITE_CONTRACT_ADDRESS in environment.');
      }

      const signer = await getSigner();
      const contract = new Contract(CONTRACT_ADDRESS, AEGIS_TICKET_ABI, signer);
      const priceWei = BigInt(listing.resalePrice.toString());

      // Submit buyResaleTicket on smart contract
      const tx = await contract.buyResaleTicket(listing.tokenId, {
        value: priceWei,
      });

      setPurchaseTxHash(tx.hash);

      // Wait for on-chain block mining
      const receipt = await tx.wait();
      if (!receipt || receipt.status !== 1) {
        throw new Error('On-chain resale transaction was reverted.');
      }

      // Synchronize with Aegis backend
      await resaleApi.purchaseResale(listing.id, tx.hash);

      setSuccessMessage(`Successfully purchased Ticket #${listing.tokenId} on official resale!`);
      await fetchListings();
    } catch (err) {
      console.error('Resale purchase error:', err);
      const msg = err.reason || err.data?.message || err.message || 'Resale purchase failed.';
      setError(msg);
    } finally {
      setPurchasingListingId(null);
    }
  };

  const filteredListings = listings.filter((l) => {
    const q = searchQuery.toLowerCase();
    return (
      l.eventTitle?.toLowerCase().includes(q) ||
      l.sellerWalletAddress?.toLowerCase().includes(q) ||
      l.tokenId?.toString().includes(q)
    );
  });

  return (
    <div className="w-full max-w-7xl mx-auto space-y-8">
      {/* Top Header (Screen 7 in Reference) */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2">
            <span className="text-2xl">🔄</span>
            <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">
              Official Resale Marketplace
            </h2>
          </div>
          <p className="text-sm text-[#9E8CAA] mt-1">
            Buy and sell tickets safely at or below face value with smart contract anti-scalping enforcement.
          </p>
        </div>

        <Button variant="secondary" size="sm" onClick={fetchListings} isLoading={isLoading}>
          Refresh Listings
        </Button>
      </div>

      {/* Anti-Scalping Trust Callout */}
      <div className="p-4 rounded-2xl bg-[#D51BDD]/10 border border-[#D51BDD]/30 flex items-center justify-between">
        <div className="flex items-center space-x-3 text-xs">
          <span className="text-lg">🛡️</span>
          <div>
            <span className="font-bold text-[#FF38EA] block">Strict Anti-Scalping Price Cap:</span>
            <span className="text-[#F4EDF7]">
              Every ticket on AEGIS is capped at its original face-value price. Scalpers and bot resellers are mathematically prevented from inflating prices.
            </span>
          </div>
        </div>
      </div>

      {/* Alerts */}
      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex justify-between items-center">
          <span>⚠️ {error}</span>
          <button onClick={() => setError(null)} className="text-white font-mono">✕</button>
        </div>
      )}

      {successMessage && (
        <div className="p-4 rounded-xl bg-[#39D6A0]/15 border border-[#39D6A0]/40 text-[#39D6A0] text-xs flex justify-between items-center">
          <div>
            <p className="font-bold">🎉 {successMessage}</p>
            {purchaseTxHash && (
              <p className="text-[11px] font-mono mt-0.5 break-all">Tx: {purchaseTxHash}</p>
            )}
          </div>
          <button onClick={() => setSuccessMessage(null)} className="text-white font-mono">✕</button>
        </div>
      )}

      {/* Search Input */}
      <div className="relative w-full max-w-md">
        <input
          type="text"
          placeholder="Search resale listings by event or seller..."
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          className="w-full pl-9 pr-4 py-2.5 rounded-xl bg-[#25182B] border border-[#3B2844] text-xs text-[#F4EDF7] placeholder-[#9E8CAA] focus:outline-none focus:border-[#D51BDD] transition"
        />
        <svg
          className="w-4 h-4 text-[#9E8CAA] absolute left-3 top-3"
          fill="none"
          viewBox="0 0 24 24"
          stroke="currentColor"
        >
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z" />
        </svg>
      </div>

      {/* Listings Table / Cards (Screen 7 in Reference) */}
      {isLoading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-20 rounded-2xl bg-[#25182B] animate-pulse border border-[#3B2844]" />
          ))}
        </div>
      ) : filteredListings.length === 0 ? (
        <Card className="py-16 text-center text-[#9E8CAA] space-y-2 border-[#3B2844]">
          <span className="text-4xl block">🔄</span>
          <h3 className="text-base font-bold text-[#F4EDF7]">No active resale listings</h3>
          <p className="text-xs">
            Tickets listed for resale by attendees will appear here. All listings are verified on-chain.
          </p>
        </Card>
      ) : (
        <Card className="overflow-hidden border-[#3B2844] shadow-2xl">
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[11px] uppercase tracking-wider text-[#9E8CAA] bg-[#1C1123] border-b border-[#3B2844]">
                <tr>
                  <th className="py-3.5 px-4">Event</th>
                  <th className="py-3.5 px-4">Seller</th>
                  <th className="py-3.5 px-4">Price</th>
                  <th className="py-3.5 px-4">Status</th>
                  <th className="py-3.5 px-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#3B2844]/60">
                {filteredListings.map((listing) => {
                  const isUserSeller =
                    (account && listing.sellerWalletAddress?.toLowerCase() === account.toLowerCase()) ||
                    (user && listing.sellerId === user.id);

                  const isReservedForMe =
                    account &&
                    listing.reservedBuyerWallet &&
                    listing.reservedBuyerWallet.toLowerCase() === account.toLowerCase();

                  const isReservedForOther =
                    listing.reservedBuyerWallet &&
                    (!account || listing.reservedBuyerWallet.toLowerCase() !== account.toLowerCase());

                  const isPendingReassignment = listing.status === 'PENDING_REASSIGNMENT';
                  const isPurchasing = purchasingListingId === listing.id;

                  return (
                    <tr key={listing.id} className="hover:bg-[#32203A]/40 transition">
                      {/* Event Column */}
                      <td className="py-4 px-4">
                        <div className="flex items-center space-x-3">
                          <div className="w-12 h-12 rounded-xl overflow-hidden flex-shrink-0">
                            <EventPoster title={listing.eventTitle} className="w-full h-full" />
                          </div>
                          <div>
                            <p className="font-bold text-[#F4EDF7] text-sm">{listing.eventTitle}</p>
                            <span className="text-[11px] font-mono text-[#A76CE8]">
                              Token #{listing.tokenId}
                            </span>
                          </div>
                        </div>
                      </td>

                      {/* Seller Column */}
                      <td className="py-4 px-4 font-mono text-[#9E8CAA]">
                        {truncateAddress(listing.sellerWalletAddress)}
                      </td>

                      {/* Price Column */}
                      <td className="py-4 px-4">
                        <span className="font-mono font-bold text-sm text-[#39D6A0]">
                          {formatPrice(listing.resalePrice)}
                        </span>
                        {listing.originalPrice && (
                          <span className="text-[10px] text-[#9E8CAA] line-through block font-mono">
                            {formatPrice(listing.originalPrice)}
                          </span>
                        )}
                      </td>

                      {/* Status Column */}
                      <td className="py-4 px-4">
                        {isPendingReassignment ? (
                          <Badge status="WAITING" size="xs">Reassigning</Badge>
                        ) : isReservedForMe ? (
                          <Badge status="OFFERED" size="xs">Reserved for You</Badge>
                        ) : isReservedForOther ? (
                          <Badge status="RESERVED" size="xs">Reserved</Badge>
                        ) : (
                          <Badge status="ACTIVE" size="xs">Active</Badge>
                        )}
                      </td>

                      {/* Action Column */}
                      <td className="py-4 px-4 text-right">
                        {isUserSeller ? (
                          <span className="text-xs text-[#9E8CAA] italic">Your Listing</span>
                        ) : isReservedForOther ? (
                          <span className="text-xs text-[#9E8CAA] italic">Waitlist Queue</span>
                        ) : isPendingReassignment ? (
                          <span className="text-xs text-[#A76CE8]">Updating</span>
                        ) : (
                          <Button
                            variant="primary"
                            size="sm"
                            disabled={isPurchasing}
                            isLoading={isPurchasing}
                            onClick={() => handleBuyResale(listing)}
                          >
                            Buy Ticket
                          </Button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  );
}
