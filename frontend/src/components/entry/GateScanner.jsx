import React, { useState, useEffect, useRef, useCallback } from 'react';
import { Html5Qrcode } from 'html5-qrcode';
import { useAuth } from '../../context/AuthContext';
import { entryApi, eventApi } from '../../services/api';

import Badge from '../common/Badge';
import Button from '../common/Button';
import Card from '../common/Card';

export default function GateScanner({ onOpenAuth }) {
  const { user, isAuthenticated } = useAuth();

  const [events, setEvents] = useState([]);
  const [selectedEventId, setSelectedEventId] = useState('');
  const [isCameraActive, setIsCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState(null);
  const [isVerifying, setIsVerifying] = useState(false);
  const [lastResult, setLastResult] = useState(null);
  const [manualPayload, setManualPayload] = useState('');
  const [scanHistory, setScanHistory] = useState([]);

  const html5QrCodeRef = useRef(null);
  const isVerifyingRef = useRef(false);

  const isAuthorized =
    isAuthenticated &&
    user &&
    (user.role === 'ROLE_ORGANIZER' || user.role === 'ROLE_ADMIN');

  useEffect(() => {
    if (!isAuthenticated) return;
    async function loadEvents() {
      try {
        const data = await eventApi.listEvents(0, 50);
        const list = data.content || [];
        setEvents(list);
        if (list.length > 0) {
          setSelectedEventId(list[0].id.toString());
        }
      } catch (err) {
        console.error('Failed to load events for scanner:', err);
      }
    }
    loadEvents();
  }, [isAuthenticated]);

  const handleVerifyPayload = useCallback(
    async (rawPayload) => {
      if (isVerifyingRef.current) return;
      isVerifyingRef.current = true;
      setIsVerifying(true);

      const scannerEventIdNum = selectedEventId ? parseInt(selectedEventId, 10) : null;

      try {
        const response = await entryApi.verifyEntry(rawPayload, scannerEventIdNum);
        setLastResult(response);

        // Add to session scan history
        setScanHistory((prev) => [
          {
            id: Date.now(),
            time: new Date().toLocaleTimeString(),
            status: response.status,
            success: response.success,
            ticketId: response.ticketId,
            tokenId: response.tokenId,
            eventTitle: response.eventTitle,
            message: response.message,
            txHash: response.transactionHash,
          },
          ...prev.slice(0, 19),
        ]);
      } catch (err) {
        console.error('Entry verification request error:', err);
        const failResponse = {
          status: 'ERROR',
          success: false,
          message: err.message || 'Verification request failed',
          verifiedAt: new Date().toISOString(),
        };
        setLastResult(failResponse);
      } finally {
        setIsVerifying(false);
        isVerifyingRef.current = false;
      }
    },
    [selectedEventId]
  );

  const stopCamera = useCallback(async () => {
    if (html5QrCodeRef.current && html5QrCodeRef.current.isScanning) {
      try {
        await html5QrCodeRef.current.stop();
        html5QrCodeRef.current.clear();
      } catch (err) {
        console.error('Error stopping QR scanner:', err);
      }
    }
    setIsCameraActive(false);
  }, []);

  const startCamera = useCallback(async () => {
    setCameraError(null);
    try {
      if (!html5QrCodeRef.current) {
        html5QrCodeRef.current = new Html5Qrcode('qr-camera-feed');
      }

      await html5QrCodeRef.current.start(
        { facingMode: 'environment' },
        {
          fps: 10,
          qrbox: { width: 240, height: 240 },
        },
        (decodedText) => {
          handleVerifyPayload(decodedText);
        },
        () => {}
      );
      setIsCameraActive(true);
    } catch (err) {
      console.error('Camera startup error:', err);
      setCameraError(err.message || 'Unable to access video camera feed');
      setIsCameraActive(false);
    }
  }, [handleVerifyPayload]);

  useEffect(() => {
    return () => {
      if (html5QrCodeRef.current && html5QrCodeRef.current.isScanning) {
        html5QrCodeRef.current.stop().catch(() => {});
      }
    };
  }, []);

  const handleManualSubmit = (e) => {
    e.preventDefault();
    if (!manualPayload.trim()) return;
    handleVerifyPayload(manualPayload.trim());
    setManualPayload('');
  };

  const resumeScanning = () => {
    setLastResult(null);
  };

  if (!isAuthenticated) {
    return (
      <Card className="py-16 text-center p-8 max-w-xl mx-auto space-y-4 border-[#3B2844]">
        <span className="text-4xl block">🔐</span>
        <h3 className="text-lg font-bold text-[#F4EDF7]">Authentication Required</h3>
        <p className="text-xs text-[#9E8CAA]">
          Sign in with an organizer or administrator account to access the AEGIS Gate Admission Scanner.
        </p>
        <Button variant="primary" size="md" onClick={onOpenAuth}>
          Sign In →
        </Button>
      </Card>
    );
  }

  if (!isAuthorized) {
    return (
      <Card className="py-16 text-center p-8 max-w-xl mx-auto space-y-4 border-[#FF557A]/40 bg-[#FF557A]/10">
        <span className="text-4xl block">🚫</span>
        <h3 className="text-lg font-bold text-[#FF557A]">Unauthorized Access (403 Forbidden)</h3>
        <p className="text-xs text-[#F4EDF7]">
          The Gate Scanner is strictly restricted to authorized event organizers and platform staff.
        </p>
        <span className="text-xs font-mono text-[#9E8CAA] block">Current role: {user?.role || 'ROLE_USER'}</span>
      </Card>
    );
  }

  return (
    <div className="w-full max-w-5xl mx-auto space-y-8">
      {/* Top Header (Screen 6 in Reference) */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2">
            <span className="text-2xl">📷</span>
            <h2 className="text-2xl sm:text-3xl font-black text-[#F4EDF7] tracking-tight">Gate Scanner</h2>
          </div>
          <p className="text-sm text-[#9E8CAA] mt-1">
            Scan attendee dynamic QR passes and record on-chain entry.
          </p>
        </div>

        {/* Gate Event Selector Dropdown (Screen 6) */}
        <div className="flex items-center space-x-2 bg-[#25182B] border border-[#3B2844] rounded-xl px-3.5 py-2">
          <span className="w-2 h-2 rounded-full bg-[#39D6A0] animate-ping" />
          <select
            value={selectedEventId}
            onChange={(e) => setSelectedEventId(e.target.value)}
            className="bg-transparent text-[#F4EDF7] text-xs font-semibold focus:outline-none cursor-pointer"
          >
            <option value="" className="bg-[#25182B] text-[#9E8CAA]">
              -- All / Auto-detect Gate --
            </option>
            {events.map((evt) => (
              <option key={evt.id} value={evt.id} className="bg-[#25182B] text-white">
                #{evt.id}: {evt.title} • Live
              </option>
            ))}
          </select>
        </div>
      </div>

      {/* Main 2-Column Section (Screen 6 in Reference) */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-8 items-start">
        {/* Left Column: Camera Viewfinder */}
        <Card className="p-6 flex flex-col items-center justify-between space-y-6 shadow-2xl relative border-[#3B2844]">
          <div className="w-full flex items-center justify-between">
            <span className="text-xs font-bold text-[#A76CE8] uppercase tracking-wider">
              Optical Viewfinder
            </span>
            <span className="text-[11px] text-[#9E8CAA] flex items-center space-x-1.5">
              <span className={`w-2 h-2 rounded-full ${isCameraActive ? 'bg-[#39D6A0]' : 'bg-[#9E8CAA]'}`} />
              <span>{isCameraActive ? 'Camera Active' : 'Standby'}</span>
            </span>
          </div>

          {/* Video Viewport Container with Viewfinder Brackets */}
          <div className="w-full max-w-[320px] aspect-square rounded-2xl bg-[#160D1B] border-2 border-dashed border-[#3B2844] relative overflow-hidden flex flex-col items-center justify-center">
            {/* Corner viewfinder brackets */}
            <div className="viewfinder-bracket viewfinder-tl" />
            <div className="viewfinder-bracket viewfinder-tr" />
            <div className="viewfinder-bracket viewfinder-bl" />
            <div className="viewfinder-bracket viewfinder-br" />

            {/* Html5Qrcode video destination */}
            <div id="qr-camera-feed" className="w-full h-full" />

            {!isCameraActive && (
              <div className="absolute inset-0 flex flex-col items-center justify-center p-6 text-center space-y-3 bg-[#160D1B]/95">
                <span className="text-4xl">📹</span>
                <p className="text-xs text-[#9E8CAA]">
                  Camera is paused. Activate to start scanning attendee dynamic passes.
                </p>
                <Button variant="primary" size="sm" onClick={startCamera}>
                  Start Camera Feed
                </Button>
              </div>
            )}

            {isVerifying && (
              <div className="absolute inset-0 bg-[#160D1B]/90 backdrop-blur-sm flex flex-col items-center justify-center space-y-3 z-20">
                <div className="w-10 h-10 border-4 border-[#D51BDD] border-t-transparent rounded-full animate-spin" />
                <p className="text-xs font-bold text-[#FF38EA]">Verifying Cryptography & Smart Contract...</p>
              </div>
            )}
          </div>

          {cameraError && (
            <div className="w-full p-3 rounded-xl bg-[#D9823B]/15 border border-[#D9823B]/40 text-[#D9823B] text-xs text-center">
              ⚠️ Camera note: {cameraError} (use manual input fallback below)
            </div>
          )}

          {/* Camera Controls */}
          <div className="flex items-center space-x-3">
            {isCameraActive ? (
              <Button variant="secondary" size="sm" onClick={stopCamera}>
                Pause Camera
              </Button>
            ) : (
              <Button variant="primary" size="sm" onClick={startCamera}>
                Resume Camera
              </Button>
            )}
          </div>
        </Card>

        {/* Right Column: Verification Result Card (Screen 6) */}
        <div className="space-y-6">
          <Card className="p-6 border-[#3B2844] shadow-2xl space-y-5">
            <div className="flex items-center justify-between border-b border-[#3B2844] pb-4">
              <span className="text-xs font-bold text-[#A76CE8] uppercase tracking-wider">
                Admission Result
              </span>
              {lastResult && (
                <button
                  onClick={resumeScanning}
                  className="text-xs text-[#D51BDD] hover:underline font-semibold"
                >
                  Clear / Scan Next →
                </button>
              )}
            </div>

            {lastResult ? (
              <div
                className={`p-6 rounded-2xl border flex flex-col items-center text-center space-y-4 ${
                  lastResult.success
                    ? 'bg-[#39D6A0]/10 border-[#39D6A0]/50 text-[#39D6A0]'
                    : 'bg-[#FF557A]/10 border-[#FF557A]/50 text-[#FF557A]'
                }`}
              >
                {/* Result Icon */}
                <div
                  className={`w-16 h-16 rounded-full flex items-center justify-center text-3xl shadow-xl ${
                    lastResult.success ? 'bg-[#39D6A0] text-[#160D1B] font-bold' : 'bg-[#FF557A] text-white'
                  }`}
                >
                  {lastResult.success ? '✓' : '✕'}
                </div>

                <div>
                  <h3 className="text-2xl font-black tracking-tight">
                    {lastResult.success ? 'Entry Verified' : `Entry Denied: ${lastResult.status}`}
                  </h3>
                  <p className="text-xs mt-1 font-medium text-[#F4EDF7]">{lastResult.message}</p>
                </div>

                {/* Ticket Details Panel (Screen 6) */}
                {lastResult.success && (
                  <div className="w-full p-4 rounded-xl bg-[#160D1B] border border-[#3B2844] text-left space-y-2 text-xs font-mono text-[#9E8CAA]">
                    <div className="flex justify-between">
                      <span>Event:</span>
                      <span className="text-white font-bold">{lastResult.eventTitle || 'Event'}</span>
                    </div>
                    <div className="flex justify-between">
                      <span>Ticket ID:</span>
                      <span className="text-white font-bold">#{lastResult.ticketId}</span>
                    </div>
                    <div className="flex justify-between">
                      <span>Token ID:</span>
                      <span className="text-[#D51BDD] font-bold">#{lastResult.tokenId}</span>
                    </div>
                    <div className="flex justify-between">
                      <span>Owner Wallet:</span>
                      <span className="text-white truncate max-w-[180px]">{lastResult.ownerWallet}</span>
                    </div>
                    {lastResult.transactionHash && (
                      <div className="flex justify-between pt-1 border-t border-[#3B2844]">
                        <span>Relayer Tx:</span>
                        <span className="text-[#A76CE8] truncate max-w-[180px]">{lastResult.transactionHash}</span>
                      </div>
                    )}
                  </div>
                )}

                <Button
                  variant={lastResult.success ? 'success' : 'danger'}
                  size="md"
                  fullWidth
                  onClick={resumeScanning}
                >
                  Scan Next Attendee
                </Button>
              </div>
            ) : (
              <div className="py-14 text-center text-[#9E8CAA] space-y-2">
                <span className="text-4xl block">🎟️</span>
                <p className="text-sm font-bold text-[#F4EDF7]">Ready for Scanning</p>
                <p className="text-xs max-w-xs mx-auto">
                  Align attendee dynamic QR code within the optical viewfinder to verify admission.
                </p>
              </div>
            )}

            {/* Manual QR Fallback */}
            <div className="pt-4 border-t border-[#3B2844] space-y-2">
              <span className="text-[11px] font-bold text-[#9E8CAA] uppercase tracking-wider block">
                Manual QR Payload Fallback
              </span>
              <form onSubmit={handleManualSubmit} className="flex gap-2">
                <input
                  type="text"
                  placeholder='Paste {"ticketId":..., "signature":...}'
                  value={manualPayload}
                  onChange={(e) => setManualPayload(e.target.value)}
                  className="flex-1 px-3 py-2 rounded-xl bg-[#160D1B] border border-[#3B2844] text-[#F4EDF7] text-xs font-mono focus:border-[#D51BDD] focus:outline-none"
                />
                <Button
                  variant="secondary"
                  size="sm"
                  type="submit"
                  disabled={isVerifying || !manualPayload.trim()}
                >
                  Verify
                </Button>
              </form>
            </div>
          </Card>
        </div>
      </div>

      {/* Session Scan History Table */}
      {scanHistory.length > 0 && (
        <Card className="p-6 border-[#3B2844] space-y-4 shadow-xl">
          <div className="flex items-center justify-between border-b border-[#3B2844] pb-3">
            <h3 className="text-xs font-bold text-[#F4EDF7] uppercase tracking-wider">
              Gate Audit History ({scanHistory.length})
            </h3>
            <span className="text-[11px] text-[#9E8CAA]">Live Session</span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[11px] uppercase tracking-wider text-[#9E8CAA] border-b border-[#3B2844]">
                <tr>
                  <th className="py-2.5 px-3">Time</th>
                  <th className="py-2.5 px-3">Ticket #</th>
                  <th className="py-2.5 px-3">Token #</th>
                  <th className="py-2.5 px-3">Status</th>
                  <th className="py-2.5 px-3">Outcome / Message</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#3B2844]/60 font-mono">
                {scanHistory.map((scan) => (
                  <tr key={scan.id} className="hover:bg-[#32203A]/40 transition">
                    <td className="py-2.5 px-3 text-[#9E8CAA]">{scan.time}</td>
                    <td className="py-2.5 px-3 text-[#F4EDF7]">#{scan.ticketId || '-'}</td>
                    <td className="py-2.5 px-3 text-[#D51BDD]">#{scan.tokenId || '-'}</td>
                    <td className="py-2.5 px-3">
                      <Badge status={scan.status} size="xs" />
                    </td>
                    <td className="py-2.5 px-3 text-[#9E8CAA] font-sans truncate max-w-xs">
                      {scan.message}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  );
}
