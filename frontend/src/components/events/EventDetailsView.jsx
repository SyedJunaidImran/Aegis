import React, { useState } from 'react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import EventPoster from '../common/EventPoster';
import { formatEther } from 'ethers';

export default function EventDetailsView({
  event,
  onBack,
  onBuyTicket,
  onJoinWaitlist,
  waitlistStatus,
  isProcessing,
  actionStatusText,
  isOrganizer,
  onRegisterOnChain,
  onCancelEvent,
}) {
  const [activeTab, setActiveTab] = useState('about');
  const [quantity, setQuantity] = useState(1);

  if (!event) return null;

  const isSoldOut = event.status === 'SOLD_OUT' || (event.ticketsSold >= event.maxTickets);
  const isCancelled = event.status === 'CANCELLED';
  const remaining = Math.max(0, (event.maxTickets || 0) - (event.ticketsSold || 0));

  const formattedDate = event.eventDate
    ? new Date(event.eventDate).toLocaleDateString(undefined, {
        weekday: 'long',
        year: 'numeric',
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    : 'Date TBD';

  const formatPrice = (weiBigInt) => {
    if (!weiBigInt) return '0 ETH';
    try {
      return `${formatEther(weiBigInt.toString())} ETH`;
    } catch {
      return `${weiBigInt} wei`;
    }
  };

  return (
    <div className="w-full max-w-7xl mx-auto space-y-6">
      {/* Breadcrumb Navigation */}
      <div className="flex items-center space-x-2 text-xs font-semibold text-[#9E8CAA]">
        <button onClick={onBack} className="hover:text-[#F4EDF7] transition flex items-center space-x-1">
          <span>←</span>
          <span>Explore</span>
        </button>
        <span>/</span>
        <span className="text-[#F4EDF7] font-bold truncate max-w-xs">{event.title}</span>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left Column: Event Overview, Banner & Tabs */}
        <div className="lg:col-span-8 space-y-6">
          {/* Main Event Poster Banner */}
          <div className="relative rounded-2xl overflow-hidden border border-[#3B2844] shadow-2xl">
            <EventPoster title={event.title} className="w-full h-72 sm:h-80" />

            {/* Bottom info overlay */}
            <div className="p-6 bg-gradient-to-t from-[#25182B] via-[#25182B]/95 to-transparent space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h1 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">{event.title}</h1>
                <Badge status={isSoldOut ? 'SOLD OUT' : isCancelled ? 'CANCELLED' : event.status} size="md" />
              </div>

              {/* Event Metadata */}
              <div className="flex flex-wrap items-center gap-y-2 gap-x-6 text-xs text-[#9E8CAA]">
                <div className="flex items-center space-x-2">
                  <span>🗓️</span>
                  <span className="text-[#F4EDF7] font-medium">{formattedDate}</span>
                </div>
                <div className="flex items-center space-x-2">
                  <span>📍</span>
                  <span className="text-[#F4EDF7] font-medium">{event.venue}</span>
                </div>
                <div className="flex items-center space-x-2">
                  <span>👥</span>
                  <span>{event.maxTickets} Capacity</span>
                </div>
                <span className="px-2.5 py-0.5 rounded-full text-xs font-mono font-bold bg-[#39D6A0]/15 text-[#39D6A0] border border-[#39D6A0]/40">
                  {remaining} Left
                </span>
              </div>
            </div>
          </div>

          {/* Details Tabs: About, Venue, Rules */}
          <div className="rounded-2xl bg-[#25182B] border border-[#3B2844] p-6 space-y-4 shadow-xl">
            <div className="flex items-center space-x-4 border-b border-[#3B2844] pb-3 text-xs font-bold uppercase tracking-wider">
              <button
                onClick={() => setActiveTab('about')}
                className={`pb-1 transition border-b-2 ${
                  activeTab === 'about'
                    ? 'border-[#D51BDD] text-[#D51BDD]'
                    : 'border-transparent text-[#9E8CAA] hover:text-[#F4EDF7]'
                }`}
              >
                About Event
              </button>
              <button
                onClick={() => setActiveTab('venue')}
                className={`pb-1 transition border-b-2 ${
                  activeTab === 'venue'
                    ? 'border-[#D51BDD] text-[#D51BDD]'
                    : 'border-transparent text-[#9E8CAA] hover:text-[#F4EDF7]'
                }`}
              >
                Venue & Entry
              </button>
              <button
                onClick={() => setActiveTab('rules')}
                className={`pb-1 transition border-b-2 ${
                  activeTab === 'rules'
                    ? 'border-[#D51BDD] text-[#D51BDD]'
                    : 'border-transparent text-[#9E8CAA] hover:text-[#F4EDF7]'
                }`}
              >
                Anti-Scalping Rules
              </button>
            </div>

            {/* Tab Contents */}
            {activeTab === 'about' && (
              <div className="text-sm text-[#F4EDF7]/90 leading-relaxed space-y-3">
                <p>{event.description || 'No detailed description provided for this event.'}</p>
                <p className="text-xs text-[#9E8CAA]">
                  Organized by verified AEGIS partner:{' '}
                  <span className="font-mono text-[#A76CE8]">{event.organizerName || event.organizerEmail || 'Organizer'}</span>
                </p>
              </div>
            )}

            {activeTab === 'venue' && (
              <div className="space-y-3 text-sm text-[#F4EDF7]/90">
                <div className="p-4 rounded-xl bg-[#160D1B] border border-[#3B2844] space-y-1">
                  <p className="font-bold text-[#F4EDF7]">📍 {event.venue}</p>
                  <p className="text-xs text-[#9E8CAA]">
                    Gates open 90 minutes prior to scheduled event time. Have your dynamic QR code ready on your mobile device.
                  </p>
                </div>
              </div>
            )}

            {activeTab === 'rules' && (
              <div className="space-y-2 text-xs text-[#9E8CAA]">
                <div className="p-3.5 rounded-xl bg-[#160D1B] border border-[#3B2844] space-y-1.5">
                  <p className="font-bold text-[#F4EDF7]">🛡️ Anti-Scalping Protections:</p>
                  <ul className="list-disc list-inside space-y-1">
                    <li>Tickets are minted as unique ERC-721 NFTs on Ethereum Sepolia.</li>
                    <li>Direct wallet-to-wallet transfers are disabled by smart contract.</li>
                    <li>Resale is strictly permitted only through the official marketplace capped at face value.</li>
                    <li>Dynamic 30-second QR codes prevent screenshots and counterfeit passes.</li>
                  </ul>
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Right Column: Ticket Booking Card (Matching Screen 3) */}
        <div className="lg:col-span-4 space-y-6">
          <div className="rounded-2xl bg-[#25182B] border border-[#3B2844] p-6 space-y-5 shadow-2xl sticky top-24">
            <div className="flex items-center justify-between border-b border-[#3B2844] pb-4">
              <span className="text-xs uppercase font-bold text-[#9E8CAA] tracking-wider">Ticket Booking</span>
              <span className="text-xl font-black text-[#F4EDF7] font-mono">
                {formatPrice(event.ticketPrice)}
              </span>
            </div>

            {/* Quantity Selector */}
            <div className="space-y-2">
              <div className="flex justify-between text-xs text-[#9E8CAA]">
                <span>Quantity</span>
                <span>Max 1 ticket per transaction</span>
              </div>
              <div className="flex items-center justify-between p-3 rounded-xl bg-[#160D1B] border border-[#3B2844]">
                <button
                  type="button"
                  disabled={quantity <= 1}
                  onClick={() => setQuantity(Math.max(1, quantity - 1))}
                  className="w-8 h-8 rounded-lg bg-[#25182B] text-white font-bold hover:bg-[#32203A] disabled:opacity-40"
                >
                  -
                </button>
                <span className="font-mono font-bold text-base text-white">{quantity}</span>
                <button
                  type="button"
                  disabled={quantity >= 1}
                  onClick={() => setQuantity(quantity + 1)}
                  className="w-8 h-8 rounded-lg bg-[#25182B] text-white font-bold hover:bg-[#32203A] disabled:opacity-40"
                >
                  +
                </button>
              </div>
            </div>

            {/* Total Price */}
            <div className="p-3.5 rounded-xl bg-[#160D1B] border border-[#3B2844] flex justify-between items-center text-xs">
              <span className="text-[#9E8CAA]">Total Amount</span>
              <span className="font-black text-lg text-[#39D6A0] font-mono">
                {formatPrice(event.ticketPrice)}
              </span>
            </div>

            {/* Action In Progress */}
            {isProcessing && (
              <div className="p-3.5 rounded-xl bg-[#D51BDD]/15 border border-[#D51BDD]/40 text-xs text-[#FF38EA] flex items-center space-x-2">
                <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24" fill="none">
                  <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
                  <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
                </svg>
                <span>{actionStatusText || 'Confirming on blockchain...'}</span>
              </div>
            )}

            {/* Purchase / Waitlist Buttons */}
            {!isSoldOut && !isCancelled ? (
              <Button
                variant="primary"
                size="lg"
                fullWidth
                disabled={isProcessing}
                onClick={() => onBuyTicket(event)}
              >
                Book Ticket
              </Button>
            ) : isSoldOut ? (
              <div className="space-y-2">
                <Button
                  variant="secondary"
                  size="lg"
                  fullWidth
                  disabled={isProcessing}
                  onClick={() => onJoinWaitlist(event)}
                >
                  {waitlistStatus ? `Waitlist Position #${waitlistStatus.position}` : 'Join FIFO Waitlist'}
                </Button>
                <p className="text-[11px] text-center text-[#D9823B]">
                  ⚠️ Event is sold out. Join the queue to receive next available ticket!
                </p>
              </div>
            ) : (
              <div className="p-3 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-xs text-center text-[#FF557A]">
                Event has been cancelled
              </div>
            )}

            {/* Trust Checklist (Screen 3) */}
            <div className="pt-4 border-t border-[#3B2844] space-y-2 text-xs text-[#9E8CAA]">
              <div className="flex items-center space-x-2">
                <span className="text-[#39D6A0]">✓</span>
                <span>NFT Ticket (ERC-721)</span>
              </div>
              <div className="flex items-center space-x-2">
                <span className="text-[#39D6A0]">✓</span>
                <span>Verified On-Chain Ownership</span>
              </div>
              <div className="flex items-center space-x-2">
                <span className="text-[#39D6A0]">✓</span>
                <span>Official Resale Price-Capped</span>
              </div>
              <div className="flex items-center space-x-2">
                <span className="text-[#39D6A0]">✓</span>
                <span>Secure Dynamic 30s QR Entry</span>
              </div>
            </div>

            {/* Organizer Controls */}
            {isOrganizer && (
              <div className="pt-4 border-t border-[#3B2844] space-y-2">
                <span className="text-[11px] uppercase font-bold text-[#A76CE8] tracking-wider block">
                  Organizer Administration
                </span>
                {!event.blockchainEventId && (
                  <Button
                    variant="outline"
                    size="sm"
                    fullWidth
                    onClick={() => onRegisterOnChain(event)}
                  >
                    Register On-Chain
                  </Button>
                )}
                {!isCancelled && (
                  <Button
                    variant="danger"
                    size="sm"
                    fullWidth
                    onClick={() => onCancelEvent(event.id)}
                  >
                    Cancel Event
                  </Button>
                )}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

