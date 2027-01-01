import React, { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import Button from '../common/Button';
import AegisLogo from '../common/AegisLogo';

export default function AuthModal({ isOpen, onClose }) {
  const { login, register } = useAuth();
  const [isRegister, setIsRegister] = useState(false);
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError(null);
    setIsSubmitting(true);

    try {
      if (isRegister) {
        if (!fullName.trim()) {
          throw new Error('Full name is required.');
        }
        await register(fullName.trim(), email.trim(), password);
      } else {
        await login(email.trim(), password);
      }
      onClose();
    } catch (err) {
      setError(err.message || 'Authentication failed.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const toggleMode = () => {
    setIsRegister(!isRegister);
    setError(null);
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#160D1B]/85 backdrop-blur-sm">
      <div className="relative w-full max-w-md rounded-3xl bg-[#25182B] border border-[#3B2844] shadow-2xl p-6 sm:p-8 space-y-6">
        {/* Close Button */}
        <button
          onClick={onClose}
          className="absolute top-5 right-5 text-[#9E8CAA] hover:text-white text-lg font-mono p-1"
        >
          ✕
        </button>

        {/* Header with Logo */}
        <div className="space-y-2">
          <AegisLogo size="sm" />
          <h2 className="text-2xl font-black text-[#F4EDF7] tracking-tight">
            {isRegister ? 'Create an AEGIS Account' : 'Welcome Back'}
          </h2>
          <p className="text-xs text-[#9E8CAA]">
            {isRegister
              ? 'Join the fair resale revolution. Connect your identity to prevent ticket scalping.'
              : 'Sign in to access your tickets, verified NFT passes, and linked Ethereum wallet.'}
          </p>
        </div>

        {/* Error Alert */}
        {error && (
          <div className="p-3 rounded-xl bg-[#FF557A]/15 border border-[#FF557A]/40 text-[#FF557A] text-xs flex items-start space-x-2">
            <span>⚠️</span>
            <span>{error}</span>
          </div>
        )}

        {/* Form */}
        <form onSubmit={handleSubmit} className="space-y-4">
          {isRegister && (
            <div>
              <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Full Name</label>
              <input
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Jane Doe"
                className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-xs text-[#F4EDF7] placeholder-[#9E8CAA] focus:outline-none focus:border-[#D51BDD] transition"
              />
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Email Address</label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@domain.com"
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-xs text-[#F4EDF7] placeholder-[#9E8CAA] focus:outline-none focus:border-[#D51BDD] transition"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#9E8CAA] mb-1">Password</label>
            <input
              type="password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••••••"
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#160D1B] border border-[#3B2844] text-xs text-[#F4EDF7] placeholder-[#9E8CAA] focus:outline-none focus:border-[#D51BDD] transition"
            />
            {isRegister && (
              <p className="text-[11px] text-[#9E8CAA] mt-1">Must be at least 8 characters.</p>
            )}
          </div>

          <Button
            type="submit"
            variant="primary"
            size="md"
            fullWidth
            isLoading={isSubmitting}
            className="mt-2"
          >
            {isRegister ? 'Create Account' : 'Sign In'}
          </Button>
        </form>

        {/* Footer Toggle */}
        <div className="pt-4 border-t border-[#3B2844] text-center">
          <p className="text-xs text-[#9E8CAA]">
            {isRegister ? 'Already have an AEGIS account?' : "Don't have an account yet?"}{' '}
            <button
              onClick={toggleMode}
              className="text-[#D51BDD] hover:underline font-bold ml-1 transition"
            >
              {isRegister ? 'Sign In' : 'Register'}
            </button>
          </p>
        </div>
      </div>
    </div>
  );
}
