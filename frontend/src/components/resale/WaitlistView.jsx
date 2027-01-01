import React, { useState, useEffect, useCallback } from 'react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';
import { useAuth } from '../../context/AuthContext';
import { eventApi, waitlistApi } from '../../services/api';

export default function WaitlistView({ onBrowseEvents, onOpenAuth, onSelectTab }) {
  const { user, isAuthenticated } = useAuth();
  const [soldOutEvents, setSoldOutEvents] = useState([]);
  const [waitlistStatuses, setWaitlistStatuses] = useState({});
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [joiningEventId, setJoiningEventId] = useState(null);

  const fetchSoldOutEventsAndStatuses = useCallback(async () => {
    try {
      setIsLoading(true);
      setError(null);
      const data = await eventApi.listEvents(0, 50);
      const allEvents = data.content || [];
      const soldOut = allEvents.filter(
        (e) => e.status === 'SOLD_OUT' || (e.ticketsSold >= e.maxTickets && e.maxTickets > 0)
      );
      setSoldOutEvents(soldOut);

      // If user is authenticated, query waitlist status for these events
      if (isAuthenticated) {
        const statuses = {};
        for (const evt of soldOut) {
          try {
            const status = await waitlistApi.getStatus(evt.id);
            if (status && status.status !== 'NOT_IN_QUEUE') {
              statuses[evt.id] = status;
            }
          } catch {
            // Not in queue or not eligible
          }
        }
        setWaitlistStatuses(statuses);
      }
    } catch (err) {
      setError(err.message || 'Failed to fetch waitlist information.');
    } finally {
      setIsLoading(false);
    }
  }, [isAuthenticated]);

  useEffect(() => {
    fetchSoldOutEventsAndStatuses();
  }, [fetchSoldOutEventsAndStatuses]);

  const handleJoin = async (eventId) => {
    if (!isAuthenticated) {
      onOpenAuth?.();
      return;
    }
    try {
      setJoiningEventId(eventId);
      const res = await waitlistApi.joinWaitlist(eventId);
      setWaitlistStatuses((prev) => ({ ...prev, [eventId]: res }));
    } catch (err) {
      setError(err.message || 'Failed to join waitlist.');
    } finally {
      setJoiningEventId(null);
    }
  };

  const handleLeave = async (eventId) => {
    try {
      await waitlistApi.leaveWaitlist(eventId);
      setWaitlistStatuses((prev) => {
        const updated = { ...prev };
        delete updated[eventId];
        return updated;
      });
    } catch (err) {
      setError(err.message || 'Failed to leave waitlist.');
    }
  };

  return (
    <div className="w-full max-w-5xl mx-auto space-y-8">
      {/* Header */}
      <div>
        <div className="flex items-center space-x-2">
          <span className="text-2xl">⏳</span>
          <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">Event Waitlist</h2>
        </div>
        <p className="text-sm text-[#9E8CAA] mt-1">
          Join the fair FIFO (First-In, First-Out) queue for sold-out events. Guaranteed 24-hour exclusive purchase reservations when tickets become available.
        </p>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex justify-between items-center">
          <span>⚠️ {error}</span>
          <button onClick={() => setError(null)} className="text-white font-mono">✕</button>
        </div>
      )}

      {/* Active User Waitlist Progress (Screen 8 in Reference) */}
      {Object.keys(waitlistStatuses).length > 0 ? (
        <div className="space-y-6">
          <h3 className="text-xs uppercase font-bold text-[#A76CE8] tracking-wider">
            Your Active Waitlist Positions
          </h3>

          {Object.entries(waitlistStatuses).map(([evtId, status]) => {
            const evt = soldOutEvents.find((e) => e.id.toString() === evtId.toString()) || {
              id: evtId,
              title: `Event #${evtId}`,
              venue: 'Main Venue',
            };

            const isOffered = status.status === 'OFFERED';

            return (
              <Card key={evtId} className="p-6 sm:p-8 space-y-6 border-[#3B2844] shadow-2xl">
                {/* Event Banner */}
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-[#3B2844] pb-5">
                  <div className="space-y-1">
                    <div className="flex items-center space-x-2">
                      <span className="text-xl font-bold text-[#F4EDF7]">{evt.title}</span>
                      <Badge status="SOLD OUT" size="xs" />
                    </div>
                    <p className="text-xs text-[#9E8CAA]">📍 {evt.venue}</p>
                  </div>

                  <div className="flex items-center space-x-3">
                    <Badge status={status.status} size="md" />
                    <button
                      onClick={() => handleLeave(evt.id)}
                      className="text-xs text-[#FF557A] hover:underline"
                    >
                      Leave Queue
                    </button>
                  </div>
                </div>

                {/* Queue Stats Row */}
                <div className="grid grid-cols-3 gap-4 text-center">
                  <div className="p-4 rounded-xl bg-[#160D1B] border border-[#3B2844]">
                    <span className="text-xs text-[#9E8CAA] block">Your Position</span>
                    <span className="text-2xl sm:text-3xl font-black text-[#F4EDF7] font-mono mt-1 block">
                      #{status.position}
                    </span>
                  </div>

                  <div className="p-4 rounded-xl bg-[#160D1B] border border-[#3B2844]">
                    <span className="text-xs text-[#9E8CAA] block">People Ahead</span>
                    <span className="text-2xl sm:text-3xl font-black text-[#D9823B] font-mono mt-1 block">
                      {status.queueAhead ?? Math.max(0, status.position - 1)}
                    </span>
                  </div>

                  <div className="p-4 rounded-xl bg-[#160D1B] border border-[#3B2844]">
                    <span className="text-xs text-[#9E8CAA] block">Status</span>
                    <span className={`text-base sm:text-lg font-black font-mono mt-2 block ${isOffered ? 'text-[#39D6A0]' : 'text-[#A76CE8]'}`}>
                      {status.status}
                    </span>
                  </div>
                </div>

                {/* Horizontal Progress Timeline (Screen 8) */}
                <div className="pt-4">
                  <div className="relative flex items-center justify-between text-xs font-semibold">
                    {/* Connecting line */}
                    <div className="absolute top-1/2 left-0 right-0 h-1 bg-[#3B2844] -translate-y-1/2 z-0" />
                    <div
                      className="absolute top-1/2 left-0 h-1 bg-gradient-to-r from-[#39D6A0] via-[#D51BDD] to-[#D9823B] -translate-y-1/2 z-0 transition-all duration-500"
                      style={{ width: isOffered ? '66%' : '33%' }}
                    />

                    {/* Step 1: Joined */}
                    <div className="relative z-10 flex flex-col items-center">
                      <div className="w-8 h-8 rounded-full bg-[#39D6A0] text-[#160D1B] flex items-center justify-center font-bold text-xs shadow-lg shadow-[#39D6A0]/30">
                        ✓
                      </div>
                      <span className="mt-2 text-[#F4EDF7]">Joined</span>
                      <span className="text-[10px] text-[#9E8CAA] font-mono">In Queue</span>
                    </div>

                    {/* Step 2: Offered */}
                    <div className="relative z-10 flex flex-col items-center">
                      <div
                        className={`w-8 h-8 rounded-full flex items-center justify-center font-bold text-xs shadow-lg transition ${
                          isOffered
                            ? 'bg-[#D51BDD] text-white shadow-[#D51BDD]/40 ring-4 ring-[#D51BDD]/20 animate-pulse'
                            : 'bg-[#25182B] text-[#9E8CAA] border-2 border-[#3B2844]'
                        }`}
                      >
                        2
                      </div>
                      <span className={`mt-2 ${isOffered ? 'text-[#D51BDD] font-bold' : 'text-[#9E8CAA]'}`}>
                        Offered
                      </span>
                      <span className="text-[10px] text-[#9E8CAA] font-mono">
                        {isOffered ? 'Active Window' : 'Pending Resale'}
                      </span>
                    </div>

                    {/* Step 3: Purchase (24h window) */}
                    <div className="relative z-10 flex flex-col items-center">
                      <div className="w-8 h-8 rounded-full bg-[#25182B] text-[#9E8CAA] border-2 border-[#3B2844] flex items-center justify-center font-bold text-xs">
                        3
                      </div>
                      <span className="mt-2 text-[#9E8CAA]">Purchase</span>
                      <span className="text-[10px] text-[#9E8CAA] font-mono">24h Exclusivity</span>
                    </div>

                    {/* Step 4: Completed */}
                    <div className="relative z-10 flex flex-col items-center">
                      <div className="w-8 h-8 rounded-full bg-[#25182B] text-[#9E8CAA] border-2 border-[#3B2844] flex items-center justify-center font-bold text-xs">
                        4
                      </div>
                      <span className="mt-2 text-[#9E8CAA]">Completed</span>
                      <span className="text-[10px] text-[#9E8CAA] font-mono">NFT Minted</span>
                    </div>
                  </div>
                </div>

                {/* If Offered: Prompt user to buy on official resale */}
                {isOffered && (
                  <div className="p-4 rounded-xl bg-[#D51BDD]/15 border border-[#D51BDD]/40 flex flex-col sm:flex-row items-center justify-between gap-3">
                    <div className="space-y-0.5 text-center sm:text-left">
                      <p className="text-xs font-bold text-[#FF38EA]">🎉 Ticket Allocation Active!</p>
                      <p className="text-[11px] text-[#F4EDF7]">
                        A ticket has been reserved for your wallet. Complete your purchase on the Official Resale marketplace before the 24-hour exclusivity expires.
                      </p>
                    </div>
                    <Button variant="primary" size="sm" onClick={() => onSelectTab?.('resale')}>
                      Go to Resale →
                    </Button>
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      ) : (
        <Card className="p-8 text-center space-y-3 border-[#3B2844]">
          <span className="text-4xl block">⏳</span>
          <h3 className="text-base font-bold text-[#F4EDF7]">You are not in any waitlists</h3>
          <p className="text-xs text-[#9E8CAA] max-w-md mx-auto">
            When high-demand events sell out, join the FIFO queue below to receive automated, guaranteed purchase priority as tickets are listed for resale.
          </p>
        </Card>
      )}

      {/* Sold Out Events List to Join */}
      <div className="space-y-4 pt-4">
        <h3 className="text-xs uppercase font-bold text-[#9E8CAA] tracking-wider">
          Sold-Out Events Open for Waitlist
        </h3>

        {soldOutEvents.length === 0 ? (
          <div className="text-center py-8 text-xs text-[#9E8CAA]">
            No events are currently sold out. All active events have tickets available in the marketplace!
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {soldOutEvents.map((evt) => {
              const inQueue = Boolean(waitlistStatuses[evt.id]);

              return (
                <Card key={evt.id} className="p-5 flex flex-col justify-between space-y-4 hover:border-[#A76CE8]/40 transition">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <h4 className="font-bold text-[#F4EDF7] text-base">{evt.title}</h4>
                      <p className="text-xs text-[#9E8CAA] mt-1">📍 {evt.venue}</p>
                    </div>
                    <Badge status="SOLD OUT" size="xs" />
                  </div>

                  <div className="flex items-center justify-between pt-3 border-t border-[#3B2844] text-xs">
                    <span className="text-[#9E8CAA]">Capacity: {evt.maxTickets} tickets</span>
                    {inQueue ? (
                      <span className="text-xs font-bold text-[#39D6A0]">✓ In Waitlist</span>
                    ) : (
                      <Button
                        variant="primary"
                        size="sm"
                        isLoading={joiningEventId === evt.id}
                        onClick={() => handleJoin(evt.id)}
                      >
                        Join Waitlist
                      </Button>
                    )}
                  </div>
                </Card>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}

