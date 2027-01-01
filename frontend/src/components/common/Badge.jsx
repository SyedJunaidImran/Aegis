import React from 'react';

export default function Badge({ status, variant, children, size = 'sm', className = '' }) {
  const normalized = (status || children || '').toString().toUpperCase();

  // Match the reference design's pill colors
  let styles = 'bg-[#25182B] text-[#9E8CAA] border-[#3B2844]'; // Default fallback

  if (
    normalized === 'CONFIRMED' ||
    normalized === 'ACTIVE' ||
    normalized === 'LIVE' ||
    normalized === 'VALID' ||
    normalized === 'VERIFIED' ||
    normalized === 'COMPLETED' ||
    normalized === 'PURCHASED' ||
    variant === 'success'
  ) {
    styles = 'bg-[#39D6A0]/15 text-[#39D6A0] border-[#39D6A0]/40';
  } else if (
    normalized === 'OFFERED' ||
    normalized === 'RESERVED' ||
    normalized === 'PENDING' ||
    normalized === 'WAITING' ||
    variant === 'warning'
  ) {
    styles = 'bg-[#D9823B]/15 text-[#D9823B] border-[#D9823B]/40';
  } else if (
    normalized === 'SOLD OUT' ||
    normalized === 'SOLD_OUT' ||
    normalized === 'EXPIRED' ||
    normalized === 'CANCELLED' ||
    normalized === 'FAILED' ||
    normalized === 'DENIED' ||
    variant === 'error'
  ) {
    styles = 'bg-[#FF557A]/15 text-[#FF557A] border-[#FF557A]/40';
  } else if (
    normalized === 'RESALE' ||
    normalized === 'ON RESALE' ||
    normalized === 'UPCOMING' ||
    variant === 'lavender'
  ) {
    styles = 'bg-[#A76CE8]/15 text-[#A76CE8] border-[#A76CE8]/40';
  } else if (normalized === 'USED' || normalized === 'USED FOR ENTRY') {
    styles = 'bg-[#32203A] text-[#9E8CAA] border-[#3B2844]';
  } else if (variant === 'magenta') {
    styles = 'bg-[#D51BDD]/20 text-[#FF38EA] border-[#D51BDD]/50';
  }

  const sizeClasses = {
    xs: 'text-[10px] px-2 py-0.5',
    sm: 'text-xs px-2.5 py-0.5',
    md: 'text-xs px-3 py-1 font-semibold',
  };

  const displayText = children || status;

  return (
    <span
      className={`inline-flex items-center space-x-1.5 font-medium rounded-full border tracking-wide uppercase font-sans ${sizeClasses[size]} ${styles} ${className}`}
    >
      <span>{displayText}</span>
    </span>
  );
}

