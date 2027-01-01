import React from 'react';

export default function AegisLogo({ size = 'md', showText = true, className = '' }) {
  const iconSizes = {
    sm: 'w-6 h-6',
    md: 'w-8 h-8',
    lg: 'w-10 h-10',
    xl: 'w-12 h-12',
  };

  const textSizes = {
    sm: 'text-base',
    md: 'text-lg',
    lg: 'text-xl',
    xl: 'text-2xl',
  };

  return (
    <div className={`flex items-center space-x-2.5 ${className}`}>
      {/* AEGIS Geometric Shield / Chevron Icon */}
      <div className={`relative ${iconSizes[size]} flex items-center justify-center flex-shrink-0`}>
        <svg viewBox="0 0 100 100" fill="none" xmlns="http://www.w3.org/2000/svg" className="w-full h-full drop-shadow-[0_0_12px_rgba(213,27,221,0.5)]">
          {/* Outer Neon Magenta Chevron */}
          <polygon
            points="50,8 92,88 68,88 50,48 32,88 8,88"
            fill="url(#aegis-magenta-grad)"
          />
          {/* Inner Lavender Shield Apex */}
          <polygon
            points="50,26 74,76 60,76 50,56 40,76 26,76"
            fill="url(#aegis-lavender-grad)"
          />
          <defs>
            <linearGradient id="aegis-magenta-grad" x1="8" y1="8" x2="92" y2="88" gradientUnits="userSpaceOnUse">
              <stop stopColor="#FF38EA" />
              <stop offset="0.7" stopColor="#D51BDD" />
              <stop offset="1" stopColor="#A76CE8" />
            </linearGradient>
            <linearGradient id="aegis-lavender-grad" x1="26" y1="26" x2="74" y2="76" gradientUnits="userSpaceOnUse">
              <stop stopColor="#A76CE8" />
              <stop offset="1" stopColor="#5E3D85" />
            </linearGradient>
          </defs>
        </svg>
      </div>

      {showText && (
        <div className="flex flex-col">
          <span className={`font-black tracking-wider text-[#F4EDF7] font-sans ${textSizes[size]}`}>
            AEGIS
          </span>
        </div>
      )}
    </div>
  );
}

