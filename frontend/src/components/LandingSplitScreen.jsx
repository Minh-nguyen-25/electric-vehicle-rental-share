import React, { useState } from 'react';

export default function LandingSplitScreen({ onSelectMode }) {
  const [hovered, setHovered] = useState(null); // 'RENT' or 'SHARE'

  return (
    <div className="flex flex-col md:flex-row h-screen w-full overflow-hidden text-white font-['Montserrat'] bg-[#050505]">
      {/* Left: EV RENT (Audi e-tron GT) */}
      <div 
        className={`relative overflow-hidden transition-all duration-[800ms] ease-[cubic-bezier(0.25,0.1,0.25,1)] cursor-pointer flex flex-col items-center justify-center
          ${hovered === 'RENT' ? 'md:w-[75%] w-full' : hovered === 'SHARE' ? 'md:w-[25%] w-full' : 'md:w-[50%] w-full'}
          h-1/2 md:h-full`}
        onMouseEnter={() => setHovered('RENT')}
        onMouseLeave={() => setHovered(null)}
        onClick={() => onSelectMode('RENT')}
      >
        <div 
          className={`absolute inset-0 bg-cover bg-center transition-transform duration-[2000ms] saturate-[0.35] contrast-[1.3] brightness-[0.45] 
            ${hovered === 'RENT' ? 'scale-100' : 'scale-[1.10]'}`}
          style={{ backgroundImage: 'url(/ev-rent-audi.png)' }}
        ></div>
        
        {/* Overlay - Deep dark grey/black fade */}
        <div className={`absolute inset-0 transition-colors duration-[800ms] bg-gradient-to-b from-[#050505]/90 via-black/30 to-[#050505]/90 ${hovered === 'RENT' ? 'bg-black/10' : 'bg-black/60'}`}></div>
        
        {/* Content */}
        <div className={`relative z-10 flex flex-col items-center p-8 text-center mt-20 transition-opacity duration-[800ms] ${hovered === 'SHARE' ? 'opacity-0 pointer-events-none' : 'opacity-100'}`}>
          <div className="mb-4 px-12 py-3 rounded-full transition-all duration-500 bg-[#8c9294]/40 backdrop-blur-md hover:bg-[#a6acae]/70 border border-white/10">
            <h2 className="text-2xl md:text-3xl font-medium tracking-[0.25em] uppercase text-white drop-shadow-lg">EV RENT</h2>
          </div>
          <p className="text-xs md:text-sm tracking-[0.1em] transition-opacity duration-500 font-light text-gray-300 mt-2 whitespace-nowrap">
            Nhấp để trải nghiệm dịch vụ <br className="hidden md:block"/> thuê xe điện tự lái cao cấp
          </p>
        </div>
      </div>

      {/* Right: EV SHARE (Tesla Model 3) */}
      <div 
        className={`relative overflow-hidden transition-all duration-[800ms] ease-[cubic-bezier(0.25,0.1,0.25,1)] cursor-pointer flex flex-col items-center justify-center
          ${hovered === 'SHARE' ? 'md:w-[75%] w-full' : hovered === 'RENT' ? 'md:w-[25%] w-full' : 'md:w-[50%] w-full'}
          h-1/2 md:h-full`}
        onMouseEnter={() => setHovered('SHARE')}
        onMouseLeave={() => setHovered(null)}
        onClick={() => onSelectMode('SHARE')}
      >
        <div 
          className={`absolute inset-0 bg-cover bg-center transition-transform duration-[2000ms] saturate-[0.35] contrast-[1.3] brightness-[0.45]
            ${hovered === 'SHARE' ? 'scale-100' : 'scale-[1.10]'}`}
          style={{ backgroundImage: 'url(/ev-share-tesla.png)' }}
        ></div>
        
        {/* Overlay - Tech Greenish/Cyan fade but very dark/moody */}
        <div className={`absolute inset-0 transition-colors duration-[800ms] bg-gradient-to-b from-[#020806]/90 via-[#0a1a16]/40 to-[#020806]/95 ${hovered === 'SHARE' ? 'bg-[#183a32]/20' : 'bg-[#0a1a16]/80'}`}></div>
        
        {/* Content */}
        <div className={`relative z-10 flex flex-col items-center p-8 text-center mt-20 transition-opacity duration-[800ms] ${hovered === 'RENT' ? 'opacity-0 pointer-events-none' : 'opacity-100'}`}>
          <div className="mb-4 px-12 py-3 rounded-full transition-all duration-500 bg-[#79d6b1]/80 backdrop-blur-md hover:bg-[#8ee8c3] shadow-[0_0_40px_rgba(121,214,177,0.15)] border border-[#79d6b1]/30">
            <h2 className="text-2xl md:text-3xl font-medium tracking-[0.25em] uppercase text-[#0a1a16] drop-shadow-md">EV SHARE</h2>
          </div>
          <p className="text-xs md:text-sm tracking-[0.1em] transition-opacity duration-500 font-light text-gray-300 mt-2 whitespace-nowrap">
            Nhấp để tham gia nền tảng <br className="hidden md:block"/> chia sẻ hành trình thông minh
          </p>
        </div>
      </div>
    </div>
  );
}
