import React from 'react';
import AegisLogo from '../common/AegisLogo';
import { useAuth } from '../../context/AuthContext';
import { useWallet } from '../../context/WalletContext';

export default function Sidebar({
  activeTab,
  onSelectTab,
  isOpen = false,
  onClose,
  className = '',
}) {
  const { user } = useAuth();
  const { account, isSepolia, networkName } = useWallet();
  const isOrganizer = user && (user.role === 'ROLE_ORGANIZER' || user.role === 'ROLE_ADMIN');

  const navItems = [
    {
      id: 'explore',
      label: 'Explore',
      icon: (
        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M4 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2V6zM14 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2V6zM4 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2v-2zM14 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2v-2z" />
        </svg>
      ),
    },
    {
      id: 'tickets',
      label: 'My Tickets',
      icon: (
        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M15 5v2m0 4v2m0 4v2M5 5a2 2 0 00-2 2v3a2 2 0 110 4v3a2 2 0 002 2h14a2 2 0 002-2v-3a2 2 0 110-4V7a2 2 0 00-2-2H5z" />
        </svg>
      ),
    },
    {
      id: 'resale',
      label: 'Resale',
      icon: (
        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15" />
        </svg>
      ),
    },
    {
      id: 'waitlist',
      label: 'Waitlist',
      icon: (
        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z" />
        </svg>
      ),
    },
    ...(isOrganizer
      ? [
          {
            id: 'organizer',
            label: 'Organizer',
            icon: (
              <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z" />
              </svg>
            ),
          },
          {
            id: 'scanner',
            label: 'Gate Scanner',
            icon: (
              <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 4v1m6 11h2m-6 0h-2v4m0-11v3m0 0h.01M12 12h4.01M16 20h4M4 12h4m12 0h.01M5 8h2a1 1 0 001-1V5a1 1 0 00-1-1H5a1 1 0 00-1 1v2a1 1 0 001 1zm12 0h2a1 1 0 001-1V5a1 1 0 00-1-1h-2a1 1 0 00-1 1v2a1 1 0 001 1zM5 20h2a1 1 0 001-1v-2a1 1 0 00-1-1H5a1 1 0 00-1 1v2a1 1 0 001 1z" />
              </svg>
            ),
          },
        ]
      : []),
    {
      id: 'wallet',
      label: 'Identity & Wallet',
      icon: (
        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z" />
        </svg>
      ),
    },
  ];

  const handleItemClick = (id) => {
    onSelectTab(id);
    if (onClose) onClose();
  };

  return (
    <>
      {/* Mobile Backdrop */}
      {isOpen && (
        <div
          onClick={onClose}
          className="fixed inset-0 z-40 bg-[#160D1B]/80 backdrop-blur-sm lg:hidden"
        />
      )}

      {/* Sidebar Container */}
      <aside
        className={`fixed lg:sticky top-0 left-0 z-50 h-screen w-64 bg-[#160D1B] border-r border-[#3B2844] flex flex-col justify-between py-6 px-4 transition-transform duration-200 ease-in-out ${
          isOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'
        } ${className}`}
      >
        <div>
          {/* Brand Header */}
          <div className="flex items-center justify-between px-3 mb-8">
            <AegisLogo size="md" />
            {onClose && (
              <button
                onClick={onClose}
                className="lg:hidden p-1.5 rounded-lg text-[#9E8CAA] hover:text-white hover:bg-[#25182B]"
              >
                ✕
              </button>
            )}
          </div>

          {/* Navigation Links */}
          <nav className="space-y-1.5">
            {navItems.map((item) => {
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => handleItemClick(item.id)}
                  className={`w-full flex items-center space-x-3.5 px-3.5 py-3 rounded-xl text-sm font-semibold transition-all duration-150 select-none ${
                    isActive
                      ? 'bg-[#D51BDD] text-white shadow-lg shadow-[#D51BDD]/25 font-bold'
                      : 'text-[#9E8CAA] hover:text-[#F4EDF7] hover:bg-[#25182B]'
                  }`}
                >
                  <span className={isActive ? 'text-white' : 'text-[#A76CE8]'}>{item.icon}</span>
                  <span>{item.label}</span>
                </button>
              );
            })}
          </nav>
        </div>

        {/* Protocol Trust Badge at bottom of sidebar */}
        <div className="p-3.5 rounded-xl bg-[#25182B]/60 border border-[#3B2844] space-y-1">
          <div className="flex items-center space-x-1.5 text-xs font-semibold">
            <span
              className={`w-1.5 h-1.5 rounded-full ${
                account ? (isSepolia ? 'bg-[#39D6A0]' : 'bg-[#FF557A] animate-pulse') : 'bg-[#A76CE8]'
              }`}
            ></span>
            <span className={account ? (isSepolia ? 'text-[#39D6A0]' : 'text-[#FF557A]') : 'text-[#A76CE8]'}>
              {account ? (isSepolia ? 'Sepolia (0xaa36a7) ✓' : 'Wrong Network') : 'Sepolia Ethereum'}
            </span>
          </div>
          <p className="text-[11px] text-[#9E8CAA] leading-tight">
            {account && !isSepolia
              ? `Connected to ${networkName}. Please switch to Sepolia.`
              : 'Anti-scalping verified smart contract ticketing.'}
          </p>
        </div>
      </aside>
    </>
  );
}

