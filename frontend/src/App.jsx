import React, { useState } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { WalletProvider } from './context/WalletContext';

import Sidebar from './components/layout/Sidebar';
import Navbar from './components/layout/Navbar';
import EventDashboard from './components/events/EventDashboard';
import OrganizerDashboard from './components/events/OrganizerDashboard';
import MyTickets from './components/tickets/MyTickets';
import ResaleMarketplace from './components/resale/ResaleMarketplace';
import WaitlistView from './components/resale/WaitlistView';
import GateScanner from './components/entry/GateScanner';
import WalletCard from './components/wallet/WalletCard';
import AuthModal from './components/auth/AuthModal';

function MainLayout() {
  const { user } = useAuth();
  const [isAuthOpen, setIsAuthOpen] = useState(() => new URLSearchParams(window.location.search).get('modal') === 'auth');
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [activeTab, setActiveTab] = useState(() => new URLSearchParams(window.location.search).get('tab') || 'explore');

  return (
    <div className="min-h-screen bg-[#160D1B] text-[#F4EDF7] flex font-sans selection:bg-[#D51BDD] selection:text-white">
      {/* Sidebar Navigation */}
      <Sidebar
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        isOpen={isSidebarOpen}
        onClose={() => setIsSidebarOpen(false)}
      />

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0 bg-[#160D1B] overflow-x-hidden">
        {/* Top Navbar */}
        <Navbar
          onOpenAuth={() => setIsAuthOpen(true)}
          onToggleSidebar={() => setIsSidebarOpen(true)}
          activeTab={activeTab}
          onSelectTab={setActiveTab}
        />

        {/* Dynamic Tab Views */}
        <main className="flex-1 w-full max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-8">
          {activeTab === 'explore' && (
            <EventDashboard
              onOpenAuth={() => setIsAuthOpen(true)}
              onNavigateToTickets={() => setActiveTab('tickets')}
              onSelectTab={setActiveTab}
            />
          )}

          {activeTab === 'tickets' && (
            <MyTickets
              onBrowseEvents={() => setActiveTab('explore')}
              onOpenAuth={() => setIsAuthOpen(true)}
            />
          )}

          {activeTab === 'resale' && (
            <ResaleMarketplace
              onOpenAuth={() => setIsAuthOpen(true)}
            />
          )}

          {activeTab === 'waitlist' && (
            <WaitlistView
              onBrowseEvents={() => setActiveTab('explore')}
              onOpenAuth={() => setIsAuthOpen(true)}
              onSelectTab={setActiveTab}
            />
          )}

          {activeTab === 'organizer' && (
            <OrganizerDashboard
              onSelectTab={setActiveTab}
            />
          )}

          {activeTab === 'scanner' && (
            <GateScanner
              onOpenAuth={() => setIsAuthOpen(true)}
            />
          )}

          {activeTab === 'wallet' && (
            <WalletCard
              onOpenAuth={() => setIsAuthOpen(true)}
            />
          )}
        </main>

        {/* Footer */}
        <footer className="border-t border-[#3B2844] bg-[#160D1B] py-6 px-4 sm:px-8 text-center text-xs text-[#9E8CAA]">
          <div className="max-w-7xl mx-auto flex flex-col sm:flex-row items-center justify-between gap-4">
            <div className="flex items-center space-x-2">
              <span className="w-2 h-2 rounded-full bg-[#39D6A0]"></span>
              <span>AEGIS Anti-Scalping Protocol • Ethereum Sepolia Network</span>
            </div>
            <p>© {new Date().getFullYear()} AEGIS. Verified Ownership • Fair Resale • Scam-Proof Entry.</p>
          </div>
        </footer>
      </div>

      {/* Global Auth Modal */}
      <AuthModal isOpen={isAuthOpen} onClose={() => setIsAuthOpen(false)} />
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <WalletProvider>
        <MainLayout />
      </WalletProvider>
    </AuthProvider>
  );
}
