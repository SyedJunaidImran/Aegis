import React, { useState, useEffect, useCallback } from 'react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';
import { eventApi } from '../../services/api';
import { useWallet } from '../../context/WalletContext';
import { formatEther, parseEther, BrowserProvider, Contract } from 'ethers';
import { AEGIS_TICKET_ABI, CONTRACT_ADDRESS } from '../../utils/contractAbi';

export default function OrganizerDashboard({ onSelectTab }) {
  const { isMetaMaskInstalled } = useWallet();

  const [events, setEvents] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);
  const [filter, setFilter] = useState('all');
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [isProcessing, setIsProcessing] = useState(false);
  const [actionStatusText, setActionStatusText] = useState('');

  // Form states for creating event
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [venue, setVenue] = useState('');
  const [eventDate, setEventDate] = useState('');
  const [ticketPriceEth, setTicketPriceEth] = useState('0.05');
  const [maxTickets, setMaxTickets] = useState('500');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const fetchEvents = useCallback(async () => {
    try {
      setIsLoading(true);
      setError(null);
      const data = await eventApi.listEvents(0, 50);
      setEvents(data.content || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch events.');
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchEvents();
  }, [fetchEvents]);

  const handleCreateEvent = async (e) => {
    e.preventDefault();
    try {
      setIsSubmitting(true);
      setError(null);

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

  const handleRegisterOnChain = async (eventToReg) => {
    if (!isMetaMaskInstalled || !window.ethereum) {
      setError('MetaMask is required to register events on-chain.');
      return;
    }

    try {
      setIsProcessing(true);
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
      setIsProcessing(false);
      setActionStatusText('');
    }
  };

  const handleCancelEvent = async (eventId) => {
    if (!window.confirm('Are you sure you want to cancel this event? This action cannot be undone.')) {
      return;
    }
    try {
      await eventApi.cancelEvent(eventId);
      setSuccessMsg('Event cancelled.');
      await fetchEvents();
    } catch (err) {
      setError(err.message || 'Failed to cancel event.');
    }
  };

  // Compute actual stats from backend events
  const totalEvents = events.length;
  const ticketsSold = events.reduce((sum, e) => sum + (e.ticketsSold || 0), 0);
  const activeEvents = events.filter((e) => e.status === 'ACTIVE').length;

  let totalRevenueWei = 0n;
  events.forEach((e) => {
    if (e.ticketPrice && e.ticketsSold) {
      try {
        totalRevenueWei += BigInt(e.ticketPrice.toString()) * BigInt(e.ticketsSold);
      } catch {
        // ignore conversion error
      }
    }
  });

  const revenueEth = formatEther(totalRevenueWei);
  const displayRevenue = parseFloat(revenueEth).toFixed(2);

  const filteredEvents = events.filter((e) => {
    if (filter === 'active') return e.status === 'ACTIVE';
    if (filter === 'soldout') return e.status === 'SOLD_OUT' || e.ticketsSold >= e.maxTickets;
    return true;
  });

  return (
    <div className="w-full max-w-7xl mx-auto space-y-8">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2">
            <span className="text-2xl">📊</span>
            <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">Organizer Dashboard</h2>
          </div>
          <p className="text-sm text-[#9E8CAA] mt-1">
            Manage your verified events, inspect ticket minting volume, and register on-chain contracts.
          </p>
        </div>

        <Button
          variant="primary"
          size="md"
          onClick={() => setShowCreateModal(true)}
          icon={
            <svg className="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.5" d="M12 4v16m8-8H4" />
            </svg>
          }
        >
          Create Event
        </Button>
      </div>

      {/* Global Alerts */}
      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex items-start justify-between">
          <div className="flex items-start space-x-2">
            <span>⚠️</span>
            <span>{error}</span>
          </div>
          <button onClick={() => setError(null)} className="text-white font-mono ml-4">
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
          <button onClick={() => setSuccessMsg(null)} className="text-white font-mono ml-4">
            ✕
          </button>
        </div>
      )}

      {isProcessing && (
        <div className="p-4 rounded-xl bg-[#D51BDD]/15 border border-[#D51BDD]/40 text-xs text-[#FF38EA] flex items-center space-x-2">
          <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24" fill="none">
            <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
            <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
          </svg>
          <span>{actionStatusText || 'Transaction in progress...'}</span>
        </div>
      )}

      {/* 4 Stat Cards Row (Screen 9 in Reference) */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <Card className="p-5 border-[#3B2844] space-y-2">
          <div className="flex items-center justify-between text-xs text-[#9E8CAA]">
            <span>Total Events</span>
            <span className="text-base">📅</span>
          </div>
          <p className="text-3xl font-black text-[#F4EDF7] font-mono">{totalEvents}</p>
          <span className="text-[11px] text-[#A76CE8] block">Platform Portfolio</span>
        </Card>

        <Card className="p-5 border-[#3B2844] space-y-2">
          <div className="flex items-center justify-between text-xs text-[#9E8CAA]">
            <span>Tickets Sold</span>
            <span className="text-base">🎟️</span>
          </div>
          <p className="text-3xl font-black text-[#D51BDD] font-mono">{ticketsSold.toLocaleString()}</p>
          <span className="text-[11px] text-[#39D6A0] block">ERC-721 Passes Minted</span>
        </Card>

        <Card className="p-5 border-[#3B2844] space-y-2">
          <div className="flex items-center justify-between text-xs text-[#9E8CAA]">
            <span>Revenue</span>
            <span className="text-base">💎</span>
          </div>
          <p className="text-3xl font-black text-[#39D6A0] font-mono">{displayRevenue} ETH</p>
          <span className="text-[11px] text-[#9E8CAA] block">Direct Primary Sales</span>
        </Card>

        <Card className="p-5 border-[#3B2844] space-y-2">
          <div className="flex items-center justify-between text-xs text-[#9E8CAA]">
            <span>Active Events</span>
            <span className="text-base">⚡</span>
          </div>
          <p className="text-3xl font-black text-[#D9823B] font-mono">{activeEvents}</p>
          <span className="text-[11px] text-[#39D6A0] block">Live in Marketplace</span>
        </Card>
      </div>

      {/* Sales Overview Vector Wave Chart */}
      <Card className="p-6 border-[#3B2844] space-y-4 shadow-xl">
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-sm font-bold text-[#F4EDF7]">Sales Overview & Trajectory</h3>
            <p className="text-xs text-[#9E8CAA]">Aggregated ticket mint volume across current calendar</p>
          </div>
          <span className="text-xs px-2.5 py-1 rounded-full bg-[#32203A] text-[#A76CE8] font-mono">
            Sepolia On-Chain
          </span>
        </div>

        {/* Stylized SVG Smooth Curve Graph */}
        <div className="w-full h-40 pt-2">
          <svg className="w-full h-full overflow-visible" viewBox="0 0 500 120" preserveAspectRatio="none">
            <defs>
              <linearGradient id="chart-glow-org" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="#D51BDD" stopOpacity="0.4" />
                <stop offset="100%" stopColor="#D51BDD" stopOpacity="0.0" />
              </linearGradient>
            </defs>
            <line x1="0" y1="30" x2="500" y2="30" stroke="#3B2844" strokeDasharray="3 3" />
            <line x1="0" y1="70" x2="500" y2="70" stroke="#3B2844" strokeDasharray="3 3" />
            <line x1="0" y1="110" x2="500" y2="110" stroke="#3B2844" />

            <path
              d="M 0,110 Q 70,100 140,80 T 280,60 T 400,25 T 500,10 L 500,110 L 0,110 Z"
              fill="url(#chart-glow-org)"
            />

            <path
              d="M 0,110 Q 70,100 140,80 T 280,60 T 400,25 T 500,10"
              fill="none"
              stroke="#D51BDD"
              strokeWidth="3.5"
              strokeLinecap="round"
            />

            <circle cx="500" cy="10" r="4.5" fill="#FFFFFF" stroke="#D51BDD" strokeWidth="2.5" />
          </svg>

          <div className="flex justify-between text-[10px] text-[#9E8CAA] font-mono pt-1">
            <span>Jan</span>
            <span>Feb</span>
            <span>Mar</span>
            <span>Apr</span>
            <span>May</span>
            <span>Jun</span>
            <span>Jul</span>
            <span>Aug</span>
            <span>Sep</span>
            <span>Oct</span>
            <span>Nov</span>
            <span>Dec</span>
          </div>
        </div>
      </Card>

      {/* Events Table / Management Panel */}
      <Card className="p-6 border-[#3B2844] space-y-6 shadow-2xl">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-[#3B2844] pb-4">
          <div className="flex items-center space-x-3">
            <h3 className="text-base font-bold text-[#F4EDF7]">Recent Events</h3>
            <span className="text-xs text-[#9E8CAA] font-mono">({filteredEvents.length} events)</span>
          </div>

          <div className="flex items-center space-x-2 text-xs">
            <button
              onClick={() => setFilter('all')}
              className={`px-3 py-1 rounded-lg transition ${
                filter === 'all' ? 'bg-[#D51BDD] text-white font-bold' : 'text-[#9E8CAA] hover:text-white'
              }`}
            >
              All
            </button>
            <button
              onClick={() => setFilter('active')}
              className={`px-3 py-1 rounded-lg transition ${
                filter === 'active' ? 'bg-[#D51BDD] text-white font-bold' : 'text-[#9E8CAA] hover:text-white'
              }`}
            >
              Active
            </button>
            <button
              onClick={() => setFilter('soldout')}
              className={`px-3 py-1 rounded-lg transition ${
                filter === 'soldout' ? 'bg-[#D51BDD] text-white font-bold' : 'text-[#9E8CAA] hover:text-white'
              }`}
            >
              Sold Out
            </button>
          </div>
        </div>

        {filteredEvents.length === 0 ? (
          <div className="text-center py-10 text-xs text-[#9E8CAA]">
            No events match the selected filter. Click "+ Create Event" above to publish your first pass.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[11px] uppercase tracking-wider text-[#9E8CAA] border-b border-[#3B2844]">
                <tr>
                  <th className="py-3 px-3">Event</th>
                  <th className="py-3 px-3">Date & Venue</th>
                  <th className="py-3 px-3">Price</th>
                  <th className="py-3 px-3">Sales Progress</th>
                  <th className="py-3 px-3">Status</th>
                  <th className="py-3 px-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#3B2844]/60">
                {filteredEvents.map((evt) => {
                  const max = evt.maxTickets || 1;
                  const sold = evt.ticketsSold || 0;
                  const percent = Math.min(100, Math.round((sold / max) * 100));
                  const isSoldOut = sold >= max;
                  const isOnChain = Boolean(evt.blockchainEventId);

                  return (
                    <tr key={evt.id} className="hover:bg-[#32203A]/40 transition">
                      <td className="py-3.5 px-3">
                        <p className="font-bold text-[#F4EDF7] text-sm">{evt.title}</p>
                        <span className="text-[11px] font-mono text-[#A76CE8]">ID #{evt.id}</span>
                      </td>

                      <td className="py-3.5 px-3 text-[#9E8CAA]">
                        <p className="text-[#F4EDF7]">
                          {evt.eventDate ? new Date(evt.eventDate).toLocaleDateString() : 'TBD'}
                        </p>
                        <p className="text-[11px]">{evt.venue}</p>
                      </td>

                      <td className="py-3.5 px-3 font-mono font-bold text-[#39D6A0]">
                        {evt.ticketPrice ? formatEther(evt.ticketPrice.toString()) : '0'} ETH
                      </td>

                      <td className="py-3.5 px-3 min-w-[140px]">
                        <div className="flex justify-between text-[11px] font-mono mb-1">
                          <span className="text-white font-semibold">
                            {sold} / {max}
                          </span>
                          <span className="text-[#9E8CAA]">{percent}%</span>
                        </div>
                        <div className="w-full h-1.5 bg-[#160D1B] rounded-full overflow-hidden">
                          <div
                            className={`h-full transition-all duration-500 ${
                              isSoldOut ? 'bg-[#FF557A]' : 'bg-[#D51BDD]'
                            }`}
                            style={{ width: `${percent}%` }}
                          />
                        </div>
                      </td>

                      <td className="py-3.5 px-3">
                        <Badge status={isSoldOut ? 'SOLD OUT' : evt.status} size="xs" />
                      </td>

                      <td className="py-3.5 px-3 text-right space-x-2 whitespace-nowrap">
                        {!isOnChain && (
                          <Button
                            variant="secondary"
                            size="sm"
                            disabled={isProcessing}
                            onClick={() => handleRegisterOnChain(evt)}
                          >
                            Register On-Chain
                          </Button>
                        )}
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => onSelectTab?.('scanner')}
                        >
                          Gate Scanner
                        </Button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>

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
