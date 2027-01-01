import React from 'react';

export default function Button({
  children,
  variant = 'primary',
  size = 'md',
  isLoading = false,
  disabled = false,
  onClick,
  type = 'button',
  icon = null,
  className = '',
  fullWidth = false,
  ...props
}) {
  const baseClasses =
    'relative inline-flex items-center justify-center font-semibold rounded-xl transition-all duration-200 focus:outline-none focus:ring-2 focus:ring-[#D51BDD]/50 disabled:opacity-50 disabled:cursor-not-allowed select-none active:scale-[0.98] font-sans';

  const variants = {
    primary:
      'bg-[#D51BDD] hover:bg-[#BF15C7] text-white shadow-lg shadow-[#D51BDD]/25 hover:shadow-[#D51BDD]/40 border border-transparent',
    secondary:
      'bg-[#25182B] hover:bg-[#32203A] text-[#F4EDF7] border border-[#3B2844] hover:border-[#A76CE8]/50 shadow-sm',
    outline:
      'bg-transparent hover:bg-[#A76CE8]/10 text-[#A76CE8] hover:text-[#F4EDF7] border border-[#A76CE8]/60 hover:border-[#A76CE8]',
    ghost:
      'bg-transparent hover:bg-[#25182B] text-[#9E8CAA] hover:text-[#F4EDF7] border border-transparent',
    danger:
      'bg-[#FF557A]/15 hover:bg-[#FF557A]/25 text-[#FF557A] border border-[#FF557A]/40 shadow-sm',
    success:
      'bg-[#39D6A0] hover:bg-[#31BC8C] text-[#160D1B] font-bold shadow-lg shadow-[#39D6A0]/20 border border-transparent',
  };

  const sizes = {
    sm: 'text-xs px-3 py-1.5 gap-1.5',
    md: 'text-xs sm:text-sm px-4 py-2.5 gap-2',
    lg: 'text-sm sm:text-base px-6 py-3.5 gap-2.5 font-bold',
  };

  return (
    <button
      type={type}
      disabled={disabled || isLoading}
      onClick={onClick}
      className={`${baseClasses} ${variants[variant] || variants.primary} ${sizes[size] || sizes.md} ${
        fullWidth ? 'w-full' : ''
      } ${className}`}
      {...props}
    >
      {isLoading ? (
        <span className="flex items-center space-x-2">
          <svg className="animate-spin h-4 w-4 text-current" viewBox="0 0 24 24" fill="none">
            <circle
              className="opacity-25"
              cx="12"
              cy="12"
              r="10"
              stroke="currentColor"
              strokeWidth="4"
            ></circle>
            <path
              className="opacity-75"
              fill="currentColor"
              d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"
            ></path>
          </svg>
          <span>Processing...</span>
        </span>
      ) : (
        <>
          {icon && <span className="flex-shrink-0">{icon}</span>}
          <span>{children}</span>
        </>
      )}
    </button>
  );
}

