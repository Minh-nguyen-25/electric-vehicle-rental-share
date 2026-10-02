import React from 'react';

export default function ShareHero() {
  return (
    <div className="relative min-h-[80vh] flex items-center justify-center pt-20">
      {/* Background Image */}
      <div 
        className="absolute inset-0 bg-cover bg-center saturate-[0.35] contrast-[1.3] brightness-[0.45]"
        style={{ backgroundImage: 'url(/ev-share-tesla.png)' }}
      ></div>
      
      {/* Overlay */}
      <div className="absolute inset-0 bg-gradient-to-b from-[#0a1a16]/80 via-[#0a1a16]/40 to-[#020806]"></div>

      {/* Hero Content */}
      <div className="relative z-10 w-full max-w-5xl mx-auto px-6 text-center mt-10">
        <h1 className="text-4xl md:text-6xl font-bold text-white mb-6 tracking-wide drop-shadow-xl">
          CHIA SẺ HÀNH TRÌNH <br /> <span className="text-[#79d6b1]">TỐI ƯU CHI PHÍ</span>
        </h1>
        <p className="text-gray-300 text-lg md:text-xl mb-12 max-w-2xl mx-auto font-light tracking-wide">
          Tìm kiếm các chuyến đi chung tiện lợi, an toàn và tiết kiệm cùng cộng đồng chia sẻ hành trình lớn nhất Việt Nam.
        </p>

        {/* Search Box */}
        <div className="bg-[#050d0b]/80 backdrop-blur-md p-6 rounded-3xl border border-[#79d6b1]/20 shadow-[0_10px_40px_rgba(0,0,0,0.5)]">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            
            {/* Điểm đón */}
            <div className="flex flex-col text-left">
              <label className="text-xs font-semibold text-[#79d6b1] uppercase tracking-wider mb-2 ml-2">ĐIỂM ĐÓN</label>
              <input 
                type="text" 
                placeholder="Bạn đi từ đâu?" 
                className="w-full bg-[#10241e] border border-[#79d6b1]/30 rounded-xl px-4 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-[#79d6b1] transition-colors"
              />
            </div>

            {/* Điểm đến */}
            <div className="flex flex-col text-left">
              <label className="text-xs font-semibold text-[#79d6b1] uppercase tracking-wider mb-2 ml-2">ĐIỂM ĐẾN</label>
              <input 
                type="text" 
                placeholder="Bạn muốn đi đâu?" 
                className="w-full bg-[#10241e] border border-[#79d6b1]/30 rounded-xl px-4 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-[#79d6b1] transition-colors"
              />
            </div>

            {/* Ngày đi */}
            <div className="flex flex-col text-left">
              <label className="text-xs font-semibold text-[#79d6b1] uppercase tracking-wider mb-2 ml-2">NGÀY ĐI</label>
              <input 
                type="text" 
                placeholder="Hôm nay"
                onFocus={(e) => (e.target.type = 'date')}
                onBlur={(e) => {
                  if (!e.target.value) e.target.type = 'text';
                }}
                className="w-full bg-[#10241e] border border-[#79d6b1]/30 rounded-xl px-4 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-[#79d6b1] transition-colors"
              />
            </div>

            {/* Nút Tìm Kiếm */}
            <div className="flex flex-col justify-end">
              <button className="w-full bg-[#79d6b1] text-[#050d0b] font-bold tracking-wider py-3 rounded-xl hover:bg-[#8ee8c3] transition-colors shadow-[0_0_20px_rgba(121,214,177,0.3)] h-[50px]">
                TÌM CHUYẾN ĐI
              </button>
            </div>
            
          </div>
        </div>
      </div>
    </div>
  );
}
