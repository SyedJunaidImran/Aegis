import React, { useState, useEffect, useCallback } from 'react';
import QRCode from 'qrcode';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';
import { ticketApi, resaleApi, waitlistApi } from '../../services/api';
import { AEGIS_TICKET_ABI, CONTRACT_ADDRESS } from '../../utils/contractAbi';
import { formatEther, parseEther, Contract, ZeroAddress } from 'ethers';

import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';
import EventPoster from '../common/EventPoster';

export default function MyTickets({ onBrowseEvents, onOpenAuth }) {
  const { user, isAuthenticated } = useAuth();
  const { account, getSigner, connectWallet, isSepolia, switchNetworkToSepolia } = useWallet();

  const [tickets, setTickets] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);
  const [copiedHash, setCopiedHash] = useState(null);
  const [subTab, setSubTab] = useState('upcoming'); // 'upcoming' | 'past' | 'used'

  // Resale modal state
  const [selectedTicket, setSelectedTicket] = useState(null);
  const [resalePriceEth, setResalePriceEth] = useState('');
  const [nextBuyer, setNextBuyer] = useState(null);
  const [enableWaitlistReservation, setEnableWaitlistReservation] = useState(true);
  const [isListing, setIsListing] = useState(false);

  // Dynamic QR modal state
  const [qrModalTicket, setQrModalTicket] = useState(null);
  const [qrData, setQrData] = useState(null);
  const [qrDataUrl, setQrDataUrl] = useState('');
  const [qrSecondsRemaining, setQrSecondsRemaining] = useState(0);
  const [isGeneratingQr, setIsGeneratingQr] = useState(false);
  const [qrError, setQrError] = useState(null);

  const fetchTickets = useCallback(async () => {
    if (!isAuthenticated) {
      setTickets([]);
      setIsLoading(false);
      return;
    }

    try {
      setIsLoading(true);
      setError(null);
      const data = await ticketApi.getMyTickets(0, 50);
      setTickets(data.content || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch tickets.');
    } finally {
      setIsLoading(false);
    }
  }, [isAuthenticated]);

  useEffect(() => {
    fetchTickets();
  }, [fetchTickets]);

  const handleCopy = (hash) => {
    navigator.clipboard.writeText(hash);
    setCopiedHash(hash);
    setTimeout(() => setCopiedHash(null), 2000);
  };

  const formatPrice = (weiBigInt) => {
    if (!weiBigInt) return '0 ETH';
    try {
      return `${formatEther(weiBigInt.toString())} ETH`;
    } catch {
      return `${weiBigInt} wei`;
    }
  };

  const truncateHash = (hash) => {
    if (!hash) return '';
    return `${hash.slice(0, 8)}...${hash.slice(-6)}`;
  };

  // Dynamic QR countdown timer
  useEffect(() => {
    if (!qrData || !qrModalTicket) return;

    const calculateRemaining = () => {
      const now = Math.floor(Date.now() / 1000);
      return Math.max(0, qrData.expiresAt - now);
    };

    setQrSecondsRemaining(calculateRemaining());

    const interval = setInterval(() => {
      const remaining = calculateRemaining();
      setQrSecondsRemaining(remaining);
      if (remaining <= 0) {
        clearInterval(interval);
      }
    }, 1000);

    return () => clearInterval(interval);
  }, [qrData, qrModalTicket]);

  const handleOpenQrModal = async (ticket) => {
    setQrModalTicket(ticket);
    setQrData(null);
    setQrDataUrl('');
    setQrError(null);
    setIsGeneratingQr(true);

    try {
      const data = await ticketApi.generateQr(ticket.id);
      setQrData(data);
      const url = await QRCode.toDataURL(data.qrPayload, {
        width: 256,
        margin: 2,
        color: {
          dark: '#160D1B',
          light: '#F4EDF7',
        },
      });
      setQrDataUrl(url);
      const now = Math.floor(Date.now() / 1000);
      setQrSecondsRemaining(Math.max(0, data.expiresAt - now));
    } catch (err) {
      console.error('Failed to generate entry QR code:', err);
      setQrError(err.message || 'Failed to generate dynamic admission QR code');
    } finally {
      setIsGeneratingQr(false);
    }
  };

  const openResaleModal = async (ticket) => {
    setSelectedTicket(ticket);
    const faceEth = formatEther(ticket.pricePaid.toString());
    setResalePriceEth(faceEth);
    setNextBuyer(null);
    setEnableWaitlistReservation(true);

    try {
      const buyerData = await waitlistApi.getNextBuyer(ticket.eventId);
      if (buyerData && buyerData.walletAddress) {
        setNextBuyer(buyerData);
      }
    } catch {
      setNextBuyer(null);
    }
  };

  const handleListForResale = async (e) => {
    e.preventDefault();
    if (!selectedTicket) return;

    if (!account) {
      try {
        await connectWallet();
      } catch {
        setError('Please connect your MetaMask wallet.');
        return;
      }
    }

    try {
      setIsListing(true);
      setError(null);
      setSuccessMsg(null);

      if (!CONTRACT_ADDRESS || CONTRACT_ADDRESS === '0x0000000000000000000000000000000000000000') {
        throw new Error('AegisTicket smart contract address is not configured. Set VITE_CONTRACT_ADDRESS in environment.');
      }

      const signer = await getSigner();
      const faceValueWei = BigInt(selectedTicket.pricePaid.toString());
      const askingPriceWei = parseEther(resalePriceEth);

      if (askingPriceWei <= 0n) {
        throw new Error('Resale asking price must be greater than zero.');
      }
      if (askingPriceWei > faceValueWei) {
        throw new Error(
          `Anti-scalping rule: asking price cannot exceed original face value (${formatEther(faceValueWei)} ETH).`
        );
      }

      const contract = new Contract(CONTRACT_ADDRESS, AEGIS_TICKET_ABI, signer);

      let targetBuyer = ZeroAddress;
      let durationSeconds = 0n;

      if (enableWaitlistReservation && nextBuyer?.walletAddress) {
        targetBuyer = nextBuyer.walletAddress;
        durationSeconds = 86400n; // 24-hour exclusivity window
      }

      // 1. Submit on-chain listForResale transaction
      const tx = await contract.listForResale(
        selectedTicket.tokenId,
        askingPriceWei,
        targetBuyer,
        durationSeconds
      );

      // 2. Wait for block confirmation
      const receipt = await tx.wait();
      if (!receipt || receipt.status !== 1) {
        throw new Error('On-chain resale listing transaction was reverted.');
      }

      // 3. Register listing on backend
      await resaleApi.createListing(
        selectedTicket.id,
        askingPriceWei.toString(),
        tx.hash,
        Number(durationSeconds),
        targetBuyer !== ZeroAddress ? targetBuyer : null
      );

      setSuccessMsg(`Ticket #${selectedTicket.tokenId} is now listed for resale at ${resalePriceEth} ETH!`);
      setSelectedTicket(null);
      await fetchTickets();
    } catch (err) {
      console.error('List for resale error:', err);
      const msg = err.reason || err.data?.message || err.message || 'Failed to list ticket for resale.';
      setError(msg);
    } finally {
      setIsListing(false);
    }
  };

  // Categorize tickets into sub-tabs
  const now = new Date();
  const upcomingTickets = tickets.filter((t) => t.status === 'CONFIRMED' || t.status === 'RESALE');
  const usedTickets = tickets.filter((t) => t.status === 'USED');
  const pastTickets = tickets.filter((t) => {
    if (t.status === 'USED') return false;
    if (!t.eventDate) return false;
    return new Date(t.eventDate) < now;
  });

  const displayedTickets =
    subTab === 'upcoming' ? upcomingTickets : subTab === 'used' ? usedTickets : pastTickets;

  if (!isAuthenticated) {
    return (
      <Card className="py-16 text-center p-8 max-w-xl mx-auto space-y-4 border-[#3B2844]">
        <span className="text-4xl block">🔐</span>
        <h3 className="text-lg font-bold text-[#F4EDF7]">Authentication Required</h3>
        <p className="text-xs text-[#9E8CAA]">
          Please sign in to your AEGIS account to inspect your owned NFT passes and generate dynamic QR admission.
        </p>
        <Button variant="primary" size="md" onClick={onOpenAuth}>
          Sign In / Register
        </Button>
      </Card>
    );
  }

  return (
    <div className="w-full max-w-5xl mx-auto space-y-8">
      {/* Top Header (Screen 4 in Reference) */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2">
            <span className="text-2xl">🎫</span>
            <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">My Tickets</h2>
          </div>
          <p className="text-xs sm:text-sm text-[#9E8CAA] mt-1">
            Your owned NFT tickets cryptographically bound to your Ethereum wallet.
          </p>
        </div>

        <Button variant="secondary" size="sm" onClick={fetchTickets} isLoading={isLoading}>
          Refresh Vault
        </Button>
      </div>

      {/* Filter Tabs: Upcoming (N), Past (N), Used (N) */}
      <div className="flex items-center space-x-2 border-b border-[#3B2844] pb-2 text-xs font-bold">
        <button
          onClick={() => setSubTab('upcoming')}
          className={`px-4 py-2 rounded-xl transition ${
            subTab === 'upcoming'
              ? 'bg-[#25182B] text-[#D51BDD] border border-[#D51BDD]/40'
              : 'text-[#9E8CAA] hover:text-white'
          }`}
        >
          Upcoming ({upcomingTickets.length})
        </button>
        <button
          onClick={() => setSubTab('used')}
          className={`px-4 py-2 rounded-xl transition ${
            subTab === 'used'
              ? 'bg-[#25182B] text-[#D51BDD] border border-[#D51BDD]/40'
              : 'text-[#9E8CAA] hover:text-white'
          }`}
        >
          Used ({usedTickets.length})
        </button>
        <button
          onClick={() => setSubTab('past')}
          className={`px-4 py-2 rounded-xl transition ${
            subTab === 'past'
              ? 'bg-[#25182B] text-[#D51BDD] border border-[#D51BDD]/40'
              : 'text-[#9E8CAA] hover:text-white'
          }`}
        >
          Past ({pastTickets.length})
        </button>
      </div>

      {/* Alerts */}
      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex justify-between items-center">
          <span>⚠️ {error}</span>
          <button onClick={() => setError(null)} className="text-white font-mono">✕</button>
        </div>
      )}

      {successMsg && (
        <div className="p-4 rounded-xl bg-[#39D6A0]/15 border border-[#39D6A0]/40 text-[#39D6A0] text-xs flex justify-between items-center">
          <span>🎉 {successMsg}</span>
          <button onClick={() => setSuccessMsg(null)} className="text-white font-mono">✕</button>
        </div>
      )}

      {/* Tickets List (Screen 4) */}
      {isLoading ? (
        <div className="space-y-4">
          {[1, 2].map((i) => (
            <div key={i} className="h-32 rounded-2xl bg-[#25182B] animate-pulse border border-[#3B2844]" />
          ))}
        </div>
      ) : displayedTickets.length === 0 ? (
        <Card className="py-16 text-center text-[#9E8CAA] space-y-3 border-[#3B2844]">
          <span className="text-4xl block">🎟️</span>
          <h3 className="text-base font-bold text-[#F4EDF7]">No tickets found in this tab</h3>
          <p className="text-xs max-w-sm mx-auto">
            Explore our marketplace to mint authentic NFT event passes directly to your MetaMask wallet.
          </p>
          {onBrowseEvents && (
            <Button variant="primary" size="md" onClick={onBrowseEvents} className="mt-2">
              Explore Events →
            </Button>
          )}
        </Card>
      ) : (
        <div className="space-y-4">
          {displayedTickets.map((ticket) => {
            const isConfirmed = ticket.status === 'CONFIRMED';
            const isResale = ticket.status === 'RESALE';
            const isUsed = ticket.status === 'USED';

            const eventDateFormatted = ticket.eventDate
              ? new Date(ticket.eventDate).toLocaleDateString(undefined, {
                  month: 'short',
                  day: 'numeric',
                  year: 'numeric',
                  hour: '2-digit',
                  minute: '2-digit',
                })
              : 'Date TBD';

            return (
              <Card
                key={ticket.id}
                className="p-5 sm:p-6 flex flex-col md:flex-row md:items-center justify-between gap-5 border-[#3B2844] hover:border-[#A76CE8]/50 transition"
              >
                {/* Left: Thumbnail & Details */}
                <div className="flex items-center space-x-4">
                  <div className="w-20 h-20 sm:w-24 sm:h-24 rounded-xl overflow-hidden flex-shrink-0">
                    <EventPoster title={ticket.eventTitle} className="w-full h-full" />
                  </div>

                  <div className="space-y-1">
                    <div className="flex items-center space-x-2">
                      <span className="text-xs font-mono font-bold text-[#A76CE8]">
                        Token #{ticket.tokenId}
                      </span>
                      <Badge
                        status={isUsed ? 'USED' : isResale ? 'ON RESALE' : ticket.status}
                        size="xs"
                      />
                    </div>

                    <h3 className="text-base sm:text-lg font-bold text-[#F4EDF7] truncate max-w-sm">
                      {ticket.eventTitle || 'AEGIS Event Pass'}
                    </h3>

                    <p className="text-xs text-[#9E8CAA]">🗓️ {eventDateFormatted}</p>
                    <p className="text-xs text-[#9E8CAA]">📍 {ticket.eventVenue || 'Main Arena'}</p>
                  </div>
                </div>

                {/* Right: Actions (Screen 4) */}
                <div className="flex flex-wrap md:flex-col items-end justify-center gap-2 pt-2 md:pt-0 border-t md:border-t-0 border-[#3B2844]">
                  {isConfirmed && (
                    <>
                      <Button
                        variant="primary"
                        size="sm"
                        onClick={() => handleOpenQrModal(ticket)}
                        icon={<span>⚡</span>}
                        className="w-full sm:w-auto"
                      >
                        Show QR
                      </Button>
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => openResaleModal(ticket)}
                        className="w-full sm:w-auto"
                      >
                        List on Resale
                      </Button>
                    </>
                  )}

                  {isUsed && (
                    <span className="px-3 py-1.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-xs text-[#9E8CAA] font-mono">
                      ✓ Checked In / Used
                    </span>
                  )}

                  {isResale && (
                    <span className="px-3 py-1.5 rounded-xl bg-[#A76CE8]/15 border border-[#A76CE8]/40 text-xs text-[#A76CE8] font-bold">
                      Listed on Marketplace
                    </span>
                  )}

                  {ticket.transactionHash && (
                    <button
                      onClick={() => handleCopy(ticket.transactionHash)}
                      className="text-[11px] font-mono text-[#9E8CAA] hover:text-[#A76CE8] transition mt-1"
                    >
                      {copiedHash === ticket.transactionHash ? '✓ Copied Tx' : truncateHash(ticket.transactionHash)}
                    </button>
                  )}
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {/* Dynamic Admission QR Modal (Screen 5 in Reference) */}
      {qrModalTicket && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#160D1B]/85 backdrop-blur-sm">
          <div className="bg-[#25182B] border border-[#3B2844] rounded-3xl w-full max-w-md p-6 sm:p-8 space-y-6 shadow-2xl relative">
            <button
              onClick={() => {
                setQrModalTicket(null);
                setQrData(null);
              }}
              className="absolute top-4 right-4 text-[#9E8CAA] hover:text-white text-lg font-mono"
            >
              ✕
            </button>

            {/* Modal Header */}
            <div className="text-center space-y-1">
              <span className="px-3 py-1 rounded-full bg-[#D51BDD]/15 text-[#FF38EA] border border-[#D51BDD]/40 text-xs font-mono font-bold uppercase">
                Dynamic Admission Pass
              </span>
              <h3 className="text-xl font-black text-[#F4EDF7] tracking-tight">{qrModalTicket.eventTitle}</h3>
              <p className="text-xs text-[#9E8CAA]">📍 {qrModalTicket.eventVenue || 'Event Gate'}</p>
            </div>

            {/* QR Viewport with Stylized Brackets (Screen 5) */}
            <div className="relative flex flex-col items-center justify-center p-6 bg-[#160D1B] rounded-2xl border border-[#3B2844]">
              {/* Corner viewfinder brackets */}
              <div className="viewfinder-bracket viewfinder-tl" />
              <div className="viewfinder-bracket viewfinder-tr" />
              <div className="viewfinder-bracket viewfinder-bl" />
              <div className="viewfinder-bracket viewfinder-br" />

              {isGeneratingQr ? (
                <div className="w-56 h-56 flex flex-col items-center justify-center space-y-2 text-[#9E8CAA]">
                  <div className="w-8 h-8 border-3 border-[#D51BDD] border-t-transparent rounded-full animate-spin" />
                  <span className="text-xs font-semibold">Generating Dynamic Pass...</span>
                </div>
              ) : qrError ? (
                <div className="w-56 h-56 flex flex-col items-center justify-center p-4 text-center text-[#FF557A] space-y-2">
                  <span className="text-2xl">⚠️</span>
                  <span className="text-xs font-semibold">{qrError}</span>
                </div>
              ) : qrDataUrl ? (
                <div className="relative">
                  <img
                    src={qrDataUrl}
                    alt="Admission Dynamic QR"
                    className={`w-52 h-52 rounded-xl transition-all duration-300 ${
                      qrSecondsRemaining <= 0 ? 'filter blur-sm grayscale opacity-30' : ''
                    }`}
                  />
                  {qrSecondsRemaining <= 0 && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center p-3 text-center bg-[#160D1B]/90 text-white rounded-xl">
                      <span className="text-2xl">⏱️</span>
                      <p className="text-xs font-bold mt-1 text-[#FF557A]">QR Code Expired</p>
                      <p className="text-[10px] text-[#9E8CAA] mb-2">Dynamic passes rotate every 30s</p>
                      <Button variant="primary" size="sm" onClick={() => handleOpenQrModal(qrModalTicket)}>
                        Refresh Code
                      </Button>
                    </div>
                  )}
                </div>
              ) : null}
            </div>

            {/* Metadata strip */}
            <div className="grid grid-cols-3 gap-2 text-center text-xs font-mono p-3 rounded-xl bg-[#160D1B] border border-[#3B2844]">
              <div>
                <span className="text-[10px] text-[#9E8CAA] block">Ticket ID</span>
                <span className="text-[#F4EDF7] font-bold">#{qrModalTicket.id}</span>
              </div>
              <div>
                <span className="text-[10px] text-[#9E8CAA] block">Token ID</span>
                <span className="text-[#D51BDD] font-bold">#{qrModalTicket.tokenId}</span>
              </div>
              <div>
                <span className="text-[10px] text-[#9E8CAA] block">Valid for</span>
                <span className="text-[#39D6A0] font-bold">30 sec</span>
              </div>
            </div>

            {/* Circular Countdown Arc Timer (Screen 5) */}
            {!qrError && !isGeneratingQr && qrData && (
              <div className="space-y-2 text-center">
                <div className="flex items-center justify-between text-xs font-mono px-2">
                  <span className="text-[#9E8CAA]">QR Refresh Countdown:</span>
                  <span
                    className={`font-black ${
                      qrSecondsRemaining > 10
                        ? 'text-[#39D6A0]'
                        : qrSecondsRemaining > 0
                        ? 'text-[#D9823B] animate-pulse'
                        : 'text-[#FF557A]'
                    }`}
                  >
                    00:{qrSecondsRemaining < 10 ? `0${qrSecondsRemaining}` : qrSecondsRemaining}
                  </span>
                </div>

                <div className="w-full bg-[#160D1B] rounded-full h-1.5 overflow-hidden">
                  <div
                    className={`h-full transition-all duration-1000 ${
                      qrSecondsRemaining > 10
                        ? 'bg-[#39D6A0]'
                        : qrSecondsRemaining > 0
                        ? 'bg-[#D9823B]'
                        : 'bg-[#FF557A]'
                    }`}
                    style={{
                      width: `${Math.min(100, (qrSecondsRemaining / (qrData.validitySeconds || 30)) * 100)}%`,
                    }}
                  />
                </div>

                <p className="text-[11px] text-[#9E8CAA] pt-1">
                  🛡️ QR refreshes automatically to prevent screenshots and scalping.
                </p>
              </div>
            )}

            {/* Modal actions */}
            <div className="flex items-center justify-between pt-2 border-t border-[#3B2844]">
              <button
                type="button"
                onClick={() => {
                  setQrModalTicket(null);
                  setQrData(null);
                }}
                className="px-4 py-2 text-xs font-semibold text-[#9E8CAA] hover:text-white"
              >
                Close
              </button>
              <Button
                variant="primary"
                size="sm"
                onClick={() => handleOpenQrModal(qrModalTicket)}
                disabled={isGeneratingQr}
                icon={<span>🔄</span>}
              >
                Refresh QR
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Resale Listing Modal */}
      {selectedTicket && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#160D1B]/85 backdrop-blur-sm">
          <div className="bg-[#25182B] border border-[#3B2844] rounded-2xl w-full max-w-lg p-6 sm:p-8 space-y-6 shadow-2xl relative">
            <button
              onClick={() => setSelectedTicket(null)}
              className="absolute top-4 right-4 text-[#9E8CAA] hover:text-white text-lg font-mono"
            >
              ✕
            </button>

            <div>
              <h3 className="text-xl font-bold text-[#F4EDF7]">List Ticket for Official Resale</h3>
              <p className="text-xs text-[#9E8CAA] mt-1">
                Pass: Token #{selectedTicket.tokenId} • {selectedTicket.eventTitle}
              </p>
            </div>

            <form onSubmit={handleListForResale} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">
                  Asking Resale Price (ETH)
                </label>
                <div className="relative">
                  <input
                    type="number"
                    step="0.0001"
                    min="0.0001"
                    max={formatEther(selectedTicket.pricePaid.toString())}
                    value={resalePriceEth}
                    onChange={(e) => setResalePriceEth(e.target.value)}
                    required
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-white font-mono text-sm focus:border-[#D51BDD] focus:outline-none"
                  />
                  <span className="absolute right-3.5 top-2.5 text-xs font-mono text-[#9E8CAA]">ETH</span>
                </div>
                <p className="text-[11px] text-[#39D6A0] mt-1">
                  🛡️ Anti-scalping cap: Max price {formatEther(selectedTicket.pricePaid.toString())} ETH (Face Value).
                </p>
              </div>

              {/* FIFO Waitlist Priority Allocation */}
              {nextBuyer ? (
                <div className="p-3.5 rounded-xl bg-[#D51BDD]/10 border border-[#D51BDD]/40 space-y-2">
                  <div className="flex items-center space-x-2 text-[#FF38EA] text-xs font-semibold">
                    <span>✨</span>
                    <span>Eligible FIFO Waitlist Buyer Detected</span>
                  </div>
                  <p className="text-xs text-[#F4EDF7] font-mono">
                    Target: {nextBuyer.walletAddress} (Queue Position #{nextBuyer.position})
                  </p>
                  <label className="flex items-center space-x-2 text-xs text-[#F4EDF7] pt-1 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={enableWaitlistReservation}
                      onChange={(e) => setEnableWaitlistReservation(e.target.checked)}
                      className="rounded bg-[#160D1B] border-[#3B2844] text-[#D51BDD] focus:ring-0"
                    />
                    <span>Grant 24-hour exclusive purchase window to waitlist buyer</span>
                  </label>
                </div>
              ) : (
                <div className="p-3 rounded-xl bg-[#160D1B] border border-[#3B2844] text-xs text-[#9E8CAA]">
                  🌐 No buyers currently waiting in the FIFO queue. Listing will be open to the public immediately.
                </div>
              )}

              <div className="flex items-center justify-end space-x-3 pt-3 border-t border-[#3B2844]">
                <button
                  type="button"
                  onClick={() => setSelectedTicket(null)}
                  className="px-4 py-2 text-xs font-semibold text-[#9E8CAA] hover:text-white"
                >
                  Cancel
                </button>
                <Button variant="primary" size="md" type="submit" isLoading={isListing}>
                  List Ticket On-Chain
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
