import React from 'react';
import Button from '../common/Button';

export default function HeroSection({ onExploreClick, onHowItWorksClick }) {
  return (
    <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-[#25182B] via-[#1C1123] to-[#160D1B] border border-[#3B2844] p-6 sm:p-10 lg:p-12 shadow-2xl mb-10">
      {/* Background ambient lighting */}
      <div className="absolute top-0 right-1/4 w-96 h-96 bg-[#D51BDD]/15 rounded-full filter blur-[90px] pointer-events-none" />
      <div className="absolute bottom-0 right-10 w-80 h-80 bg-[#A76CE8]/10 rounded-full filter blur-[80px] pointer-events-none" />

      <div className="relative z-10 grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
        {/* Left Column: Headline and Call-to-Actions */}
        <div className="lg:col-span-7 space-y-6">
          <div className="inline-flex items-center space-x-2 px-3 py-1 rounded-full bg-[#D51BDD]/15 border border-[#D51BDD]/40 text-[#FF38EA] text-xs font-semibold tracking-wide uppercase">
            <span className="w-2 h-2 rounded-full bg-[#D51BDD] animate-ping" />
            <span>Web3 Ticketing Protocol</span>
          </div>

          <h1 className="text-3xl sm:text-5xl lg:text-6xl font-black text-[#F4EDF7] tracking-tight leading-[1.1]">
            Your Ticket. <br />
            <span className="text-transparent bg-clip-text bg-gradient-to-r from-[#D51BDD] via-[#A76CE8] to-[#D9823B]">
              Your Ownership.
            </span> <br />
            No Scalpers.
          </h1>

          <p className="text-sm sm:text-base text-[#9E8CAA] max-w-xl leading-relaxed">
            A blockchain-powered ticketing platform with verified on-chain ownership,
            strictly price-capped fair resale, and scam-proof dynamic QR admission.
          </p>

          <div className="flex flex-wrap items-center gap-3 pt-2">
            <Button
              variant="primary"
              size="lg"
              onClick={onExploreClick}
              icon={
                <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                  <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.5" d="M14 5l7 7m0 0l-7 7m7-7H3" />
                </svg>
              }
            >
              Explore Events
            </Button>
            <Button variant="secondary" size="lg" onClick={onHowItWorksClick}>
              How It Works
            </Button>
          </div>
        </div>

        {/* Right Column: 3D Aesthetic Ticket Card */}
        <div className="lg:col-span-5 flex items-center justify-center">
          <div className="relative w-full max-w-xs sm:max-w-sm rotate-2 hover:rotate-0 transition-transform duration-300">
            {/* Glowing Backdrop */}
            <div className="absolute inset-0 bg-gradient-to-r from-[#D51BDD] to-[#A76CE8] rounded-3xl filter blur-xl opacity-40 animate-pulse" />

            {/* Ticket body */}
            <div className="relative rounded-2xl bg-gradient-to-br from-[#2D1B36] to-[#160D1B] border-2 border-[#D51BDD]/60 p-6 shadow-2xl text-center space-y-4">
              {/* Top notch */}
              <div className="flex items-center justify-between border-b border-[#3B2844] pb-4">
                <span className="text-[11px] font-mono uppercase text-[#A76CE8] font-bold tracking-widest">
                  ERC-721 Pass
                </span>
                <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-[#39D6A0]/15 text-[#39D6A0] border border-[#39D6A0]/40">
                  VERIFIED NFT
                </span>
              </div>

              {/* Graphic Center */}
              <div className="py-4 flex flex-col items-center justify-center">
                <div className="w-20 h-20 rounded-2xl bg-gradient-to-tr from-[#D51BDD] to-[#A76CE8] flex items-center justify-center shadow-lg shadow-[#D51BDD]/40">
                  <svg className="w-12 h-12 text-white" viewBox="0 0 100 100" fill="none">
                    <polygon points="50,10 90,90 70,90 50,45 30,90 10,90" fill="currentColor" />
                  </svg>
                </div>
                <span className="mt-3 text-xl font-black text-white tracking-wider">AEGIS TICKET</span>
                <span className="text-xs font-mono text-[#9E8CAA] mt-0.5">Token ID #0xAE48...29</span>
              </div>

              {/* Bottom security strip */}
              <div className="pt-3 border-t border-dashed border-[#3B2844] flex items-center justify-between text-[11px] font-mono text-[#9E8CAA]">
                <span>Anti-Scalping Enforced</span>
                <span className="text-[#39D6A0]">100% Authentic</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* 4 Bottom Value Feature Pills (Matching Screen 1) */}
      <div className="mt-10 pt-8 border-t border-[#3B2844]/80 grid grid-cols-2 md:grid-cols-4 gap-4">
        <div className="flex items-center space-x-3 p-3 rounded-xl bg-[#25182B]/60 border border-[#3B2844]">
          <span className="text-xl">🛡️</span>
          <div>
            <p className="text-xs font-bold text-[#F4EDF7]">100% Verified</p>
            <p className="text-[11px] text-[#9E8CAA]">ERC-721 Smart Contracts</p>
          </div>
        </div>

        <div className="flex items-center space-x-3 p-3 rounded-xl bg-[#25182B]/60 border border-[#3B2844]">
          <span className="text-xl">⚖️</span>
          <div>
            <p className="text-xs font-bold text-[#F4EDF7]">Fair Resale</p>
            <p className="text-[11px] text-[#9E8CAA]">Strict Price-Cap Cap</p>
          </div>
        </div>

        <div className="flex items-center space-x-3 p-3 rounded-xl bg-[#25182B]/60 border border-[#3B2844]">
          <span className="text-xl">⏱️</span>
          <div>
            <p className="text-xs font-bold text-[#F4EDF7]">FIFO Waitlist</p>
            <p className="text-[11px] text-[#9E8CAA]">First-Come Priority</p>
          </div>
        </div>

        <div className="flex items-center space-x-3 p-3 rounded-xl bg-[#25182B]/60 border border-[#3B2844]">
          <span className="text-xl">⚡</span>
          <div>
            <p className="text-xs font-bold text-[#F4EDF7]">Secure Entry</p>
            <p className="text-[11px] text-[#9E8CAA]">30s Dynamic QR Code</p>
          </div>
        </div>
      </div>
    </div>
  );
}

