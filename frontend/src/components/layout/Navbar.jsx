import React, { useState } from 'react';
import AegisLogo from '../common/AegisLogo';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';

export default function Navbar({ onOpenAuth, onToggleSidebar, activeTab, onSelectTab }) {
  const { user, isAuthenticated, logout } = useAuth();
  const { account, isConnecting, connectWallet, isSepolia, switchNetworkToSepolia, isSwitchingNetwork } = useWallet();
  const [showProfileMenu, setShowProfileMenu] = useState(false);

  const truncateAddress = (addr) => {
    if (!addr) return '';
    return `${addr.slice(0, 6)}...${addr.slice(-4)}`;
  };

  const isStaff = user && (user.role === 'ROLE_ORGANIZER' || user.role === 'ROLE_ADMIN');

  return (
    <header className="sticky top-0 z-30 w-full h-16 bg-[#160D1B]/95 backdrop-blur border-b border-[#3B2844] px-4 sm:px-6 lg:px-8 flex items-center justify-between">
      {/* Left: Mobile hamburger & Brand */}
      <div className="flex items-center space-x-3">
        {onToggleSidebar && (
          <button
            onClick={onToggleSidebar}
            className="lg:hidden p-2 rounded-xl bg-[#25182B] border border-[#3B2844] text-[#F4EDF7] hover:border-[#A76CE8]/50"
            aria-label="Toggle Navigation"
          >
            <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M4 6h16M4 12h16M4 18h16" />
            </svg>
          </button>
        )}

        <div className="lg:hidden">
          <AegisLogo size="sm" />
        </div>
      </div>

      {/* Top Navigation Links (for wide desktop headers or quick navigation) */}
      <div className="hidden md:flex items-center space-x-6 text-xs font-semibold text-[#9E8CAA]">
        <button
          onClick={() => onSelectTab?.('explore')}
          className={`transition ${activeTab === 'explore' ? 'text-[#D51BDD]' : 'hover:text-[#F4EDF7]'}`}
        >
          Explore
        </button>
        <button
          onClick={() => onSelectTab?.('tickets')}
          className={`transition ${activeTab === 'tickets' ? 'text-[#D51BDD]' : 'hover:text-[#F4EDF7]'}`}
        >
          My Tickets
        </button>
        <button
          onClick={() => onSelectTab?.('resale')}
          className={`transition ${activeTab === 'resale' ? 'text-[#D51BDD]' : 'hover:text-[#F4EDF7]'}`}
        >
          Resale
        </button>
        <button
          onClick={() => onSelectTab?.('waitlist')}
          className={`transition ${activeTab === 'waitlist' ? 'text-[#D51BDD]' : 'hover:text-[#F4EDF7]'}`}
        >
          Waitlist
        </button>
        {isStaff && (
          <button
            onClick={() => onSelectTab?.('organizer')}
            className={`transition ${activeTab === 'organizer' ? 'text-[#D51BDD]' : 'hover:text-[#F4EDF7]'}`}
          >
            Organizer
          </button>
        )}
      </div>

      {/* Right Actions: Wallet & Profile */}
      <div className="flex items-center space-x-3">
        {/* Wallet Connection */}
        {account ? (
          <div className="flex items-center space-x-2">
            {!isSepolia && (
              <button
                onClick={() => switchNetworkToSepolia().catch(() => {})}
                disabled={isSwitchingNetwork}
                className="px-2.5 py-1 rounded-full bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] hover:bg-[#FF557A]/25 text-[11px] font-bold transition flex items-center space-x-1"
                title="Wrong Network: Click to switch to Ethereum Sepolia"
              >
                <span>⚠️</span>
                <span>Switch to Sepolia</span>
              </button>
            )}
            <div className="flex items-center space-x-2 px-3 py-1.5 rounded-full bg-[#25182B] border border-[#3B2844] text-xs">
              <span
                className={`w-2 h-2 rounded-full ${
                  isSepolia ? 'bg-[#39D6A0] animate-pulse' : 'bg-[#FF557A]'
                }`}
              ></span>
              <span className="font-mono text-[#F4EDF7] font-semibold">{truncateAddress(account)}</span>
            </div>
          </div>
        ) : (
          <button
            onClick={() => connectWallet().catch(() => {})}
            disabled={isConnecting}
            className="px-3.5 py-1.5 rounded-xl bg-[#25182B] hover:bg-[#32203A] text-[#F4EDF7] hover:border-[#D51BDD]/60 border border-[#3B2844] text-xs font-semibold transition flex items-center space-x-1.5 shadow-sm disabled:opacity-50"
          >
            <span>🦊</span>
            <span>{isConnecting ? 'Connecting...' : 'Connect Wallet'}</span>
          </button>
        )}

        {/* User Account / Profile */}
        {isAuthenticated ? (
          <div className="relative">
            <button
              onClick={() => setShowProfileMenu(!showProfileMenu)}
              className="flex items-center space-x-2 px-3 py-1.5 rounded-full bg-[#25182B] border border-[#3B2844] hover:border-[#A76CE8]/60 transition text-xs text-[#F4EDF7]"
            >
              <div className="w-6 h-6 rounded-full bg-gradient-to-tr from-[#D51BDD] to-[#A76CE8] flex items-center justify-center font-bold text-[10px] text-white">
                {user.fullName ? user.fullName.charAt(0).toUpperCase() : 'U'}
              </div>
              <span className="hidden sm:inline font-medium max-w-[100px] truncate">{user.fullName}</span>
              <svg className="w-3.5 h-3.5 text-[#9E8CAA]" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M19 9l-7 7-7-7" />
              </svg>
            </button>

            {/* Dropdown Menu */}
            {showProfileMenu && (
              <div className="absolute right-0 mt-2 w-56 rounded-2xl bg-[#25182B] border border-[#3B2844] shadow-2xl py-2 z-50 text-xs">
                <div className="px-4 py-2 border-b border-[#3B2844]">
                  <p className="font-bold text-[#F4EDF7] truncate">{user.fullName}</p>
                  <p className="text-[11px] text-[#9E8CAA] truncate">{user.email}</p>
                  <span className="inline-block mt-1 px-2 py-0.5 rounded text-[10px] font-mono font-bold bg-[#160D1B] text-[#A76CE8] border border-[#3B2844]">
                    {user.role}
                  </span>
                </div>

                <button
                  onClick={() => {
                    setShowProfileMenu(false);
                    onSelectTab?.('wallet');
                  }}
                  className="w-full text-left px-4 py-2 text-[#F4EDF7] hover:bg-[#32203A] flex items-center space-x-2"
                >
                  <span>🔐</span>
                  <span>Identity & Wallet</span>
                </button>

                <div className="border-t border-[#3B2844] my-1"></div>

                <button
                  onClick={() => {
                    setShowProfileMenu(false);
                    logout();
                  }}
                  className="w-full text-left px-4 py-2 text-[#FF557A] hover:bg-[#32203A] flex items-center space-x-2 font-medium"
                >
                  <span>🚪</span>
                  <span>Sign Out</span>
                </button>
              </div>
            )}
          </div>
        ) : (
          <button
            onClick={onOpenAuth}
            className="px-4 py-2 rounded-xl bg-[#D51BDD] hover:bg-[#BF15C7] text-white font-bold text-xs shadow-lg shadow-[#D51BDD]/25 transition"
          >
            Sign In
          </button>
        )}
      </div>
    </header>
  );
}
