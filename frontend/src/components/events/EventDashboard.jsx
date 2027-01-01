import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';
import { eventApi, ticketApi, waitlistApi } from '../../services/api';
import { formatEther, parseEther, BrowserProvider, Contract } from 'ethers';
import { AEGIS_TICKET_ABI, CONTRACT_ADDRESS } from '../../utils/contractAbi';

import HeroSection from './HeroSection';
import EventDetailsView from './EventDetailsView';
import EventPoster from '../common/EventPoster';
import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';

export default function EventDashboard({ onOpenAuth, onNavigateToTickets, onSelectTab }) {
  const { user, isAuthenticated } = useAuth();
  const { account, isMetaMaskInstalled, connectWallet } = useWallet();

  const [events, setEvents] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [waitlistStatuses, setWaitlistStatuses] = useState({});

  // View state: selected event for detailed view
  const [selectedEvent, setSelectedEvent] = useState(null);

  // Search & category filter states
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('All');

  // Purchasing & Registering action states
  const [processingAction, setProcessingAction] = useState(null);
  const [actionStatusText, setActionStatusText] = useState('');

  // Form states for creating event
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [venue, setVenue] = useState('');
  const [eventDate, setEventDate] = useState('');
  const [ticketPriceEth, setTicketPriceEth] = useState('0.05');
  const [maxTickets, setMaxTickets] = useState('500');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const isOrganizer = user && (user.role === 'ROLE_ORGANIZER' || user.role === 'ROLE_ADMIN');

  const fetchEvents = useCallback(async () => {
    try {
      setIsLoading(true);
      setError(null);
      const data = await eventApi.listEvents(0, 50);
      setEvents(data.content || []);
    } catch (err) {
      setError(err.message || 'Failed to load events.');
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchEvents();
  }, [fetchEvents]);

  const clearFeedback = () => {
    setError(null);
    setSuccessMsg(null);
  };

  const handleCreateEvent = async (e) => {
    e.preventDefault();
    try {
      setIsSubmitting(true);
      clearFeedback();

      // Validate positive ticket price
      if (!ticketPriceEth || isNaN(Number(ticketPriceEth)) || Number(ticketPriceEth) <= 0) {
        throw new Error('Ticket price must be a valid positive ETH amount.');
      }
      const weiBigInt = parseEther(ticketPriceEth.trim());
      if (weiBigInt <= 0n) {
        throw new Error('Ticket price must be greater than zero.');
      }
      const priceInWei = weiBigInt.toString();

      // Validate future event date
      if (!eventDate) {
        throw new Error('Event date and time is required.');
      }
      const selectedDate = new Date(eventDate);
      if (isNaN(selectedDate.getTime()) || selectedDate <= new Date()) {
        throw new Error('Event date must be in the future.');
      }
      const isoDate = selectedDate.toISOString();

      await eventApi.createEvent({
        title: title.trim(),
        description: description.trim(),
        venue: venue.trim(),
        eventDate: isoDate,
        ticketPrice: priceInWei,
        maxTickets: parseInt(maxTickets, 10),
      });

      setShowCreateModal(false);
      setTitle('');
      setDescription('');
      setVenue('');
      setEventDate('');
      setTicketPriceEth('0.05');
      setMaxTickets('500');

      setSuccessMsg('Event created successfully!');
      await fetchEvents();
    } catch (err) {
      setError(err.message || 'Failed to create event.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleBuyTicket = async (eventToBuy) => {
    clearFeedback();

    if (!isAuthenticated) {
      onOpenAuth();
      return;
    }

    if (!user.walletAddress) {
      setError('You must link a verified Ethereum wallet to your account before purchasing tickets. Please switch to the Identity & Wallet tab.');
      return;
    }

    if (!isMetaMaskInstalled || !window.ethereum) {
      setError('MetaMask extension is required to sign ticket mint transactions. Please install MetaMask.');
      return;
    }

    let activeAccount = account;
    if (!activeAccount) {
      try {
        activeAccount = await connectWallet();
      } catch (err) {
        return;
      }
    }

    if (activeAccount.toLowerCase() !== user.walletAddress.toLowerCase()) {
      setError(`MetaMask is currently connected as ${activeAccount}, but your AEGIS account is bound to ${user.walletAddress}. Please switch accounts in MetaMask.`);
      return;
    }

    try {
      setProcessingAction(`buying_${eventToBuy.id}`);
      setActionStatusText('Requesting MetaMask transaction approval...');

      const provider = new BrowserProvider(window.ethereum);
      const network = await provider.getNetwork();
      if (network.chainId !== 11155111n) {
        throw new Error(`Wrong Network! MetaMask is connected to chain ID ${network.chainId}. AEGIS requires Ethereum Sepolia (Chain ID: 11155111 / 0xaa36a7). Please switch networks in MetaMask.`);
      }
      const signer = await provider.getSigner();

      if (!CONTRACT_ADDRESS || CONTRACT_ADDRESS === '0x0000000000000000000000000000000000000000') {
        throw new Error('AegisTicket smart contract address is not configured. Set VITE_CONTRACT_ADDRESS in environment.');
      }

      const contract = new Contract(CONTRACT_ADDRESS, AEGIS_TICKET_ABI, signer);

      setActionStatusText('Please confirm payment in MetaMask...');
      const tx = await contract.mintTicket(eventToBuy.id, {
        value: eventToBuy.ticketPrice.toString(),
      });

      setActionStatusText(`Transaction broadcast (${tx.hash.slice(0, 10)}...). Waiting for block confirmation...`);
      await tx.wait();

      setActionStatusText('Verifying on-chain mint with AEGIS backend...');
      const ticket = await ticketApi.purchaseTicket(eventToBuy.id, tx.hash);

      setSuccessMsg(`Ticket #${ticket.id} (NFT Token #${ticket.tokenId}) successfully minted and confirmed!`);
      await fetchEvents();
    } catch (err) {
      let friendly = err.message || 'Ticket purchase failed.';
      if (err.code === 4001 || err.code === 'ACTION_REJECTED' || err.message?.includes('User rejected')) {
        friendly = 'Transaction was cancelled or rejected in MetaMask.';
      } else if (err.code === 'INSUFFICIENT_FUNDS') {
        friendly = 'Insufficient funds in your Ethereum wallet to cover ticket price + gas.';
      }
      setError(friendly);
    } finally {
      setProcessingAction(null);
      setActionStatusText('');
    }
  };

  const handleRegisterOnChain = async (eventToReg) => {
    clearFeedback();

    if (!isMetaMaskInstalled || !window.ethereum) {
      setError('MetaMask is required to register events on-chain.');
      return;
    }

    try {
      setProcessingAction(`registering_${eventToReg.id}`);
      setActionStatusText('Requesting MetaMask approval for registerEvent...');

      const provider = new BrowserProvider(window.ethereum);
      const network = await provider.getNetwork();
      if (network.chainId !== 11155111n) {
        throw new Error(`Wrong Network! MetaMask is connected to chain ID ${network.chainId}. AEGIS requires Ethereum Sepolia (Chain ID: 11155111 / 0xaa36a7). Please switch networks in MetaMask.`);
      }
      const signer = await provider.getSigner();

      if (!CONTRACT_ADDRESS || CONTRACT_ADDRESS === '0x0000000000000000000000000000000000000000') {
        throw new Error('AegisTicket smart contract address is not configured.');
      }

      const contract = new Contract(CONTRACT_ADDRESS, AEGIS_TICKET_ABI, signer);

      setActionStatusText('Please confirm transaction in MetaMask...');
      const tx = await contract.registerEvent(eventToReg.id, eventToReg.maxTickets, eventToReg.ticketPrice.toString());

      setActionStatusText(`Broadcast ${tx.hash.slice(0, 10)}... Waiting for block confirmation...`);
      await tx.wait();

      setActionStatusText('Confirming on-chain registration with backend...');
      await eventApi.registerOnChain(eventToReg.id, tx.hash);

      setSuccessMsg(`Event ID #${eventToReg.id} registered on-chain successfully!`);
      await fetchEvents();
    } catch (err) {
      let friendly = err.message || 'On-chain registration failed.';
      if (err.code === 4001 || err.message?.includes('User rejected')) {
        friendly = 'Transaction was rejected in MetaMask.';
      }
      setError(friendly);
    } finally {
      setProcessingAction(null);
      setActionStatusText('');
    }
  };

  const handleCancelEvent = async (eventId) => {
    if (!window.confirm('Are you sure you want to cancel this event? This action cannot be undone.')) {
      return;
    }
    try {
      clearFeedback();
      await eventApi.cancelEvent(eventId);
      setSuccessMsg('Event cancelled.');
      await fetchEvents();
    } catch (err) {
      setError(err.message || 'Failed to cancel event.');
    }
  };

  const handleJoinWaitlist = async (eventToJoin) => {
    clearFeedback();

    if (!isAuthenticated) {
      onOpenAuth();
      return;
    }

    if (!user.walletAddress) {
      setError('You must link a verified Ethereum wallet to your account before joining the waitlist. Please switch to the Identity & Wallet tab.');
      return;
    }

    try {
      setProcessingAction(`waitlist_${eventToJoin.id}`);
      setActionStatusText('Joining event waitlist queue...');
      const response = await waitlistApi.joinWaitlist(eventToJoin.id);
      setWaitlistStatuses((prev) => ({ ...prev, [eventToJoin.id]: response }));
      setSuccessMsg(`Joined FIFO waitlist for "${eventToJoin.title}" at queue position #${response.position}!`);
    } catch (err) {
      setError(err.message || 'Failed to join waitlist.');
    } finally {
      setProcessingAction(null);
      setActionStatusText('');
    }
  };

  const formatPrice = (weiBigInt) => {
    if (!weiBigInt) return '0 ETH';
    try {
      return `${formatEther(weiBigInt.toString())} ETH`;
    } catch {
      return `${weiBigInt} wei`;
    }
  };

  // Filter events based on search query and category
  const categories = ['All', 'Sports', 'Music', 'Comedy', 'Tech', 'College'];

  const filteredEvents = events.filter((evt) => {
    const textToSearch = `${evt.title || ''} ${evt.venue || ''} ${evt.description || ''}`.toLowerCase();
    const matchesSearch = !searchQuery || textToSearch.includes(searchQuery.toLowerCase());

    if (!matchesSearch) return false;

    if (selectedCategory === 'All') return true;
    if (selectedCategory === 'Sports') {
      return (
        textToSearch.includes('sports') ||
        textToSearch.includes('cricket') ||
        textToSearch.includes('ipl') ||
        textToSearch.includes('football') ||
        textToSearch.includes('badminton')
      );
    }
    if (selectedCategory === 'Music') {
      return (
        textToSearch.includes('music') ||
        textToSearch.includes('concert') ||
        textToSearch.includes('sunburn') ||
        textToSearch.includes('edm') ||
        textToSearch.includes('symphony') ||
        textToSearch.includes('indie') ||
        textToSearch.includes('bollywood')
      );
    }
    if (selectedCategory === 'Comedy') {
      return (
        textToSearch.includes('comedy') ||
        textToSearch.includes('stand-up') ||
        textToSearch.includes('laughter') ||
        textToSearch.includes('comedian')
      );
    }
    if (selectedCategory === 'Tech') {
      return (
        textToSearch.includes('tech') ||
        textToSearch.includes('web3') ||
        textToSearch.includes('ethindia') ||
        textToSearch.includes('ai') ||
        textToSearch.includes('hackathon') ||
        textToSearch.includes('agents')
      );
    }
    if (selectedCategory === 'College') {
      return (
        textToSearch.includes('college') ||
        textToSearch.includes('cultural') ||
        textToSearch.includes('mood indigo') ||
        textToSearch.includes('esports') ||
        textToSearch.includes('gaming')
      );
    }
    return true;
  });

  // If user selected an event, render the dedicated EventDetailsView (Screen 3 in Reference)
  if (selectedEvent) {
    return (
      <EventDetailsView
        event={selectedEvent}
        onBack={() => setSelectedEvent(null)}
        onBuyTicket={handleBuyTicket}
        onJoinWaitlist={handleJoinWaitlist}
        waitlistStatus={waitlistStatuses[selectedEvent.id]}
        isProcessing={processingAction === `buying_${selectedEvent.id}` || processingAction === `waitlist_${selectedEvent.id}`}
        actionStatusText={actionStatusText}
        isOrganizer={isOrganizer}
        onRegisterOnChain={handleRegisterOnChain}
        onCancelEvent={handleCancelEvent}
      />
    );
  }

  return (
    <div className="w-full max-w-7xl mx-auto space-y-8">
      {/* Hero Section (Screen 1 in Reference) */}
      <HeroSection
        onExploreClick={() => {
          const el = document.getElementById('explore-events-section');
          if (el) el.scrollIntoView({ behavior: 'smooth' });
        }}
        onHowItWorksClick={() => {
          alert('AEGIS Anti-Scalping Protocol: Tickets are minted directly to your verified Ethereum wallet as non-transferable ERC-721 NFTs. Resale is strictly enforced via smart contracts capped at original face value, with FIFO queue reservations and 30-second rotating dynamic QR entry.');
        }}
      />

      {/* Global Alerts */}
      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex items-start justify-between">
          <div className="flex items-start space-x-2">
            <span>⚠️</span>
            <span>{error}</span>
          </div>
          <button onClick={() => setError(null)} className="text-white hover:opacity-75 font-mono ml-4">
            ✕
          </button>
        </div>
      )}

      {successMsg && (
        <div className="p-4 rounded-xl bg-[#39D6A0]/15 border border-[#39D6A0]/40 text-[#39D6A0] text-xs flex items-start justify-between">
          <div className="flex items-start space-x-2">
            <span>🎉</span>
            <span>{successMsg}</span>
          </div>
          <div className="flex items-center space-x-3">
            {onNavigateToTickets && (
              <button
                onClick={onNavigateToTickets}
                className="underline font-bold text-white hover:text-[#39D6A0]"
              >
                View in My Tickets →
              </button>
            )}
            <button onClick={() => setSuccessMsg(null)} className="text-white font-mono ml-2">
              ✕
            </button>
          </div>
        </div>
      )}

      {/* Action In Progress Banner */}
      {processingAction && (
        <div className="p-4 rounded-xl bg-[#D51BDD]/15 border border-[#D51BDD]/40 text-xs text-[#FF38EA] flex items-center space-x-2">
          <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24" fill="none">
            <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
            <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
          </svg>
          <span>{actionStatusText || 'Transaction in progress...'}</span>
        </div>
      )}

      {/* Explore Events Section (Screen 2 in Reference) */}
      <div id="explore-events-section" className="space-y-6">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">Explore Events</h2>
            <p className="text-xs sm:text-sm text-[#9E8CAA] mt-1">
              Discover upcoming concerts, sports, campus and tech events with verified on-chain ticketing.
            </p>
          </div>

          {/* Search bar */}
          <div className="relative w-full md:w-80">
            <input
              type="text"
              placeholder="Search events, artists, venues..."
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
        </div>

        {/* Category Pills (Screen 2) */}
        <div className="flex items-center space-x-2 overflow-x-auto pb-2 scrollbar-none">
          {categories.map((cat) => (
            <button
              key={cat}
              onClick={() => setSelectedCategory(cat)}
              className={`px-4 py-1.5 rounded-full text-xs font-semibold whitespace-nowrap transition-all duration-150 select-none ${
                selectedCategory === cat
                  ? 'bg-[#D51BDD] text-white shadow-md shadow-[#D51BDD]/30'
                  : 'bg-[#25182B] text-[#9E8CAA] border border-[#3B2844] hover:text-[#F4EDF7] hover:border-[#A76CE8]/50'
              }`}
            >
              {cat}
            </button>
          ))}
        </div>

        {/* Event Cards Grid */}
        {isLoading ? (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-72 rounded-2xl bg-[#25182B] animate-pulse border border-[#3B2844]" />
            ))}
          </div>
        ) : filteredEvents.length === 0 ? (
          <Card className="py-16 text-center text-[#9E8CAA] space-y-2">
            <span className="text-4xl block">🎟️</span>
            <p className="text-base font-bold text-[#F4EDF7]">No events found</p>
            <p className="text-xs">Try adjusting your search query or category filter.</p>
          </Card>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {filteredEvents.map((evt) => {
              const remaining = Math.max(0, (evt.maxTickets || 0) - (evt.ticketsSold || 0));
              const isSoldOut = evt.status === 'SOLD_OUT' || remaining <= 0;
              const formattedDate = evt.eventDate
                ? new Date(evt.eventDate).toLocaleDateString(undefined, {
                    month: 'short',
                    day: 'numeric',
                    year: 'numeric',
                  })
                : 'TBD';

              return (
                <Card
                  key={evt.id}
                  hoverEffect
                  onClick={() => setSelectedEvent(evt)}
                  className="overflow-hidden flex flex-col justify-between group"
                >
                  <div>
                    {/* Event Artwork Poster */}
                    <EventPoster title={evt.title} className="w-full h-44" />

                    {/* Card Content */}
                    <div className="p-5 space-y-3">
                      <div className="flex items-center justify-between">
                        <span className="text-[11px] font-mono text-[#A76CE8] font-bold">
                          {formattedDate}
                        </span>
                        <Badge status={isSoldOut ? 'SOLD OUT' : evt.status} size="xs" />
                      </div>

                      <h3 className="text-base font-bold text-[#F4EDF7] group-hover:text-[#FF38EA] transition truncate">
                        {evt.title}
                      </h3>

                      <p className="text-xs text-[#9E8CAA] flex items-center space-x-1.5 truncate">
                        <span>📍</span>
                        <span>{evt.venue}</span>
                      </p>
                    </div>
                  </div>

                  {/* Card Footer: Price & Availability */}
                  <div className="px-5 py-3.5 bg-[#1C1123]/80 border-t border-[#3B2844] flex items-center justify-between text-xs">
                    <div>
                      <span className="text-[10px] text-[#9E8CAA] block">Price</span>
                      <span className="font-mono font-bold text-[#F4EDF7]">
                        {formatPrice(evt.ticketPrice)}
                      </span>
                    </div>

                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-mono font-bold border ${
                        isSoldOut
                          ? 'bg-[#FF557A]/15 text-[#FF557A] border-[#FF557A]/40'
                          : 'bg-[#D9823B]/15 text-[#D9823B] border-[#D9823B]/40'
                      }`}
                    >
                      {isSoldOut ? 'Sold Out' : `${remaining} left`}
                    </span>
                  </div>
                </Card>
              );
            })}
          </div>
        )}
      </div>

      {/* Create Event Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#160D1B]/80 backdrop-blur-sm">
          <div className="bg-[#25182B] border border-[#3B2844] rounded-2xl w-full max-w-lg p-6 sm:p-8 space-y-5 shadow-2xl relative">
            <button
              onClick={() => setShowCreateModal(false)}
              className="absolute top-4 right-4 text-[#9E8CAA] hover:text-white font-mono text-lg"
            >
              ✕
            </button>

            <div>
              <h3 className="text-xl font-bold text-[#F4EDF7]">Create New Event</h3>
              <p className="text-xs text-[#9E8CAA] mt-0.5">
                Publish a verified event. Tickets will be minted as ERC-721 smart contract tokens.
              </p>
            </div>

            <form onSubmit={handleCreateEvent} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Event Title</label>
                <input
                  type="text"
                  required
                  placeholder="e.g. Sunburn Bangalore 2026"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] text-xs focus:border-[#D51BDD] focus:outline-none"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Description</label>
                <textarea
                  rows="3"
                  placeholder="Event schedule, artist lineup, and venue entry rules..."
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] text-xs focus:border-[#D51BDD] focus:outline-none"
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Venue</label>
                  <input
                    type="text"
                    required
                    placeholder="e.g. BIEC Arena"
                    value={venue}
                    onChange={(e) => setVenue(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] text-xs focus:border-[#D51BDD] focus:outline-none"
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Date & Time</label>
                  <input
                    type="datetime-local"
                    required
                    min={new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16)}
                    value={eventDate}
                    onChange={(e) => setEventDate(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] text-xs focus:border-[#D51BDD] focus:outline-none"
                  />
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Ticket Price (ETH)</label>
                  <input
                    type="number"
                    step="any"
                    min="0.0001"
                    required
                    value={ticketPriceEth}
                    onChange={(e) => setTicketPriceEth(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] font-mono text-xs focus:border-[#D51BDD] focus:outline-none"
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Total Capacity</label>
                  <input
                    type="number"
                    min="1"
                    required
                    value={maxTickets}
                    onChange={(e) => setMaxTickets(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] font-mono text-xs focus:border-[#D51BDD] focus:outline-none"
                  />
                </div>
              </div>

              <div className="flex items-center justify-end space-x-3 pt-3 border-t border-[#3B2844]">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="px-4 py-2 text-xs font-semibold text-[#9E8CAA] hover:text-white"
                >
                  Cancel
                </button>
                <Button variant="primary" size="md" type="submit" isLoading={isSubmitting}>
                  Create Event
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
