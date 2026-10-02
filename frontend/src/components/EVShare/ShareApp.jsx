import React from 'react';
import ShareNavbar from './ShareNavbar';
import ShareHero from './ShareHero';
import ShareRecentTrips from './ShareRecentTrips';

export default function ShareApp() {
  return (
    <div className="min-h-screen flex flex-col font-sans bg-[#0a1a16] text-white overflow-hidden">
      <ShareNavbar />
      
      <main className="flex-1 w-full z-10">
        <ShareHero />
        <ShareRecentTrips />
      </main>

      {/* Footer EV SHARE */}
      <footer className="relative z-10 border-t border-[#79d6b1]/10 py-8 bg-[#020806] mt-auto">
        <div className="max-w-7xl mx-auto px-6 flex flex-col sm:flex-row items-center justify-between text-xs text-gray-500">
          <div className="tracking-widest uppercase font-medium text-[#79d6b1]/70">
            EV SHARE VIETNAM © 2026
          </div>
          <div className="flex space-x-6 mt-4 sm:mt-0">
            <a href="#" className="hover:text-[#79d6b1] transition-colors">Điều khoản</a>
            <a href="#" className="hover:text-[#79d6b1] transition-colors">Bảo mật</a>
            <a href="#" className="hover:text-[#79d6b1] transition-colors">Cộng đồng</a>
          </div>
        </div>
      </footer>
    </div>
  );
}
