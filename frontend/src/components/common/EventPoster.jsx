import React, { useState } from 'react';

export default function EventPoster({
  title = '',
  category = 'concert',
  className = 'w-full h-44',
  src = null,
}) {
  const [imageError, setImageError] = useState(false);

  // Map known events to their locally stored high-quality artwork
  const resolvePosterPath = () => {
    if (src) return src;
    const lower = title.toLowerCase();
    if (lower.includes('rcb') || lower.includes('csk')) return '/images/events/ipl-rcb-csk.svg';
    if (lower.includes('mi') || lower.includes('kkr')) return '/images/events/ipl-mi-kkr.svg';
    if (lower.includes('isl') || lower.includes('mohun bagan') || lower.includes('football')) return '/images/events/football-isl-final.svg';
    if (lower.includes('badminton') || lower.includes('india open')) return '/images/events/badminton-india-open.svg';
    if (lower.includes('sunburn')) return '/images/events/sunburn-goa-edm.svg';
    if (lower.includes('arijit')) return '/images/events/arijit-singh-symphony.svg';
    if (lower.includes('bollywood') || lower.includes('rewind')) return '/images/events/bollywood-nostalgia.svg';
    if (lower.includes('indie') || lower.includes('kuhad')) return '/images/events/indie-wave-fest.svg';
    if (lower.includes('laughter') || lower.includes('all-star comedy') || lower.includes('showcase')) return '/images/events/allstar-comedy-showcase.svg';
    if (lower.includes('habitat') || lower.includes('late night comedy') || lower.includes('comedy club')) return '/images/events/late-night-comedy-club.svg';
    if (lower.includes('ethindia') || lower.includes('web3')) return '/images/events/ethindia-web3-summit.svg';
    if (lower.includes('ai horizons') || lower.includes('autonomous agents') || lower.includes('genai')) return '/images/events/ai-horizons-expo.svg';
    if (lower.includes('mood indigo') || lower.includes('iit')) return '/images/events/mood-indigo-iitb.svg';
    if (lower.includes('apex') || lower.includes('esports') || lower.includes('gaming')) return '/images/events/apex-esports-championship.svg';
    return null;
  };

  const posterPath = resolvePosterPath();

  if (posterPath && !imageError) {
    return (
      <div className={`relative overflow-hidden rounded-xl bg-[#160D1B] ${className}`}>
        <img
          src={posterPath}
          alt={title}
          className="w-full h-full object-cover transition-transform duration-300 hover:scale-105"
          onError={() => setImageError(true)}
          loading="lazy"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#25182B]/90 via-transparent to-transparent pointer-events-none" />
      </div>
    );
  }

  // Fallback procedural artwork if image is not present or fails to load
  const lower = title.toLowerCase();
  const isConcert = lower.includes('sunburn') || lower.includes('music') || lower.includes('fest') || category === 'music';
  const isSports = lower.includes('ipl') || lower.includes('cricket') || lower.includes('cup') || lower.includes('sports') || category === 'sports';
  const isTech = lower.includes('tech') || lower.includes('con') || lower.includes('hack') || lower.includes('dev') || category === 'tech';
  const isComedy = lower.includes('comedy') || lower.includes('laughter') || category === 'comedy';

  return (
    <div className={`relative overflow-hidden rounded-xl bg-gradient-to-br from-[#1C1123] to-[#25182B] flex items-center justify-center ${className}`}>
      {isConcert && (
        <div className="absolute inset-0 bg-gradient-to-t from-[#160D1B] via-[#D51BDD]/20 to-[#A76CE8]/30 flex items-center justify-center">
          <div className="relative z-10 text-center px-4">
            <span className="text-xs uppercase tracking-widest text-[#FF38EA] font-mono font-bold block mb-1">Live Concert</span>
            <span className="text-lg font-black text-white tracking-tight drop-shadow-md">{title}</span>
          </div>
        </div>
      )}

      {isSports && (
        <div className="absolute inset-0 bg-gradient-to-t from-[#160D1B] via-[#D9823B]/20 to-[#39D6A0]/20 flex items-center justify-center">
          <div className="relative z-10 flex flex-col items-center justify-center px-4">
            <span className="text-4xl mb-1">🏆</span>
            <span className="text-xs uppercase tracking-widest text-[#D9823B] font-mono font-bold">Championship</span>
            <span className="text-base font-black text-white tracking-tight text-center mt-0.5">{title}</span>
          </div>
        </div>
      )}

      {isComedy && (
        <div className="absolute inset-0 bg-gradient-to-t from-[#160D1B] via-[#D9823B]/20 to-[#D51BDD]/20 flex items-center justify-center">
          <div className="relative z-10 flex flex-col items-center justify-center px-4">
            <span className="text-4xl mb-1">🎙️</span>
            <span className="text-xs uppercase tracking-widest text-[#D9823B] font-mono font-bold">Stand-Up Comedy</span>
            <span className="text-base font-black text-white tracking-tight text-center mt-0.5">{title}</span>
          </div>
        </div>
      )}

      {isTech && (
        <div className="absolute inset-0 bg-gradient-to-t from-[#160D1B] via-[#A76CE8]/25 to-[#D51BDD]/15 flex items-center justify-center">
          <div className="relative z-10 flex flex-col items-center justify-center px-4">
            <span className="px-3 py-1 rounded-full bg-[#160D1B]/80 border border-[#A76CE8]/50 text-xs font-mono font-bold text-[#A76CE8] tracking-widest uppercase mb-1">
              TECH SUMMIT
            </span>
            <span className="text-base font-black text-white tracking-tight text-center mt-1">{title}</span>
          </div>
        </div>
      )}

      {!isConcert && !isSports && !isTech && !isComedy && (
        <div className="absolute inset-0 bg-gradient-to-t from-[#160D1B] via-[#D51BDD]/15 to-[#3B2844] flex items-center justify-center">
          <div className="relative z-10 text-center px-4">
            <span className="text-3xl mb-1 block">🎟️</span>
            <span className="text-sm font-bold text-white tracking-tight">{title}</span>
          </div>
        </div>
      )}

      <div className="absolute inset-0 bg-gradient-to-t from-[#25182B] via-transparent to-transparent opacity-80" />
    </div>
  );
}
