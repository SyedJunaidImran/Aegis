import React from 'react';

export default function Card({
  children,
  className = '',
  hoverEffect = false,
  highlight = false,
  onClick,
  ...props
}) {
  return (
    <div
      onClick={onClick}
      className={`rounded-2xl bg-[#25182B] border ${
        highlight
          ? 'border-[#D51BDD]/60 shadow-[0_0_20px_-5px_rgba(213,27,221,0.25)]'
          : 'border-[#3B2844]'
      } ${
        hoverEffect
          ? 'hover:border-[#A76CE8]/50 hover:shadow-card transition-all duration-200 cursor-pointer'
          : ''
      } ${className}`}
      {...props}
    >
      {children}
    </div>
  );
}

