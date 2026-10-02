import React, { useState, useEffect } from 'react';
import { MapPinIcon, CalendarDaysIcon, FunnelIcon, ChevronLeftIcon, ChevronRightIcon } from '@heroicons/react/24/outline';
import { searchTripPostsApi } from '../../services/api';
import TripDetailsModal from './TripDetailsModal';

const PAGE_SIZE = 12;

export default function ShareRecentTrips() {
  const [currentPage, setCurrentPage] = useState(1);
  const [filterType, setFilterType] = useState('ALL');
  const [filterTime, setFilterTime] = useState('ALL');
  const [trips, setTrips] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selectedTripId, setSelectedTripId] = useState(null);

  const fetchTrips = async () => {
    try {
      setLoading(true);
      const res = await searchTripPostsApi({});
      if (Array.isArray(res)) {
        const mapped = res.map(t => {
          const dateObj = new Date(t.departureTime);
          const isCar = !t.vehicleType.includes('MAY');
          return {
            id: t.id,
            driver: t.authorName || 'Tài xế',
            from: t.originAddress || t.originName,
            to: t.destinationAddress || t.destinationName,
            time: `${dateObj.getHours().toString().padStart(2, '0')}:${dateObj.getMinutes().toString().padStart(2, '0')} - ${dateObj.getDate().toString().padStart(2, '0')}/${(dateObj.getMonth() + 1).toString().padStart(2, '0')}/${dateObj.getFullYear()}`,
            hour: dateObj.getHours(),
            price: t.estimatedCost ? t.estimatedCost.toLocaleString() + 'đ' : 'Thỏa thuận',
            seats: t.availableSeats,
            car: t.vehicleDescription || (isCar ? 'Ô tô' : 'Xe máy'),
            type: isCar ? 'CAR' : 'MOTORBIKE',
            createdAt: new Date(t.createdAt || 0).getTime(),
          };
        });
        // Sắp xếp mới nhất lên đầu
        mapped.sort((a, b) => b.createdAt - a.createdAt);
        setTrips(mapped);
        setCurrentPage(1);
      }
    } catch (e) {
      console.error(e);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchTrips();
    const handleTripPosted = () => fetchTrips();
    window.addEventListener('trip-posted', handleTripPosted);
    return () => window.removeEventListener('trip-posted', handleTripPosted);
  }, []);

  const filteredTrips = trips.filter(trip => {
    let matchType = true;
    if (filterType !== 'ALL') matchType = trip.type === filterType;

    let matchTime = true;
    if (filterTime === 'MORNING') matchTime = trip.hour >= 5 && trip.hour < 12;
    if (filterTime === 'AFTERNOON') matchTime = trip.hour >= 12 && trip.hour < 18;
    if (filterTime === 'EVENING') matchTime = trip.hour >= 18;

    return matchType && matchTime;
  });

  const totalPages = Math.max(1, Math.ceil(filteredTrips.length / PAGE_SIZE));
  const pagedTrips = filteredTrips.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);

  const handlePageChange = (page) => {
    setCurrentPage(page);
    window.scrollTo({ top: document.getElementById('trips-section')?.offsetTop - 100 || 0, behavior: 'smooth' });
  };

  return (
    <div id="trips-section" className="bg-[#020806] py-20 px-6 min-h-screen">
      <div className="max-w-7xl mx-auto">
        <h2 className="text-3xl font-bold text-white mb-10 tracking-wide">DANH SÁCH <span className="text-[#79d6b1]">CHUYẾN ĐI</span></h2>

        <div className="flex flex-col lg:flex-row gap-8">
          
          {/* SIDEBAR FILTER */}
          <div className="w-full lg:w-1/4">
            <div className="bg-[#0a1a16] border border-[#79d6b1]/10 rounded-2xl p-6 sticky top-28 shadow-lg">
              <div className="flex items-center space-x-2 mb-6 border-b border-gray-800 pb-4">
                <FunnelIcon className="w-5 h-5 text-[#79d6b1]" />
                <h3 className="text-white font-bold tracking-wide">BỘ LỌC TÌM KIẾM</h3>
              </div>

              {/* Loại Xe */}
              <div className="mb-8">
                <label className="text-xs font-semibold text-gray-400 uppercase tracking-wider mb-4 block">Loại Phương Tiện</label>
                <div className="flex flex-col space-y-3">
                  {['ALL', 'CAR', 'MOTORBIKE'].map(type => {
                    const labels = { ALL: 'Tất cả', CAR: 'Ô tô', MOTORBIKE: 'Xe máy' };
                    return (
                      <label key={type} className="flex items-center space-x-3 cursor-pointer group" onClick={() => { setFilterType(type); setCurrentPage(1); }}>
                        <div className={`w-5 h-5 rounded-full border flex items-center justify-center transition-colors ${filterType === type ? 'border-[#79d6b1]' : 'border-gray-600 group-hover:border-gray-400'}`}>
                          {filterType === type && <div className="w-3 h-3 rounded-full bg-[#79d6b1]"></div>}
                        </div>
                        <span className={`text-sm ${filterType === type ? 'text-[#79d6b1] font-medium' : 'text-gray-300 group-hover:text-white'}`}>
                          {labels[type]}
                        </span>
                      </label>
                    );
                  })}
                </div>
              </div>

              {/* Thời Gian */}
              <div>
                <label className="text-xs font-semibold text-gray-400 uppercase tracking-wider mb-4 block">Thời gian khởi hành</label>
                <div className="flex flex-col space-y-3">
                  {[
                    { val: 'ALL', label: 'Bất kỳ lúc nào' },
                    { val: 'MORNING', label: 'Sáng (05:00 - 12:00)' },
                    { val: 'AFTERNOON', label: 'Chiều (12:00 - 18:00)' },
                    { val: 'EVENING', label: 'Tối (18:00 - 24:00)' }
                  ].map(time => (
                    <label key={time.val} className="flex items-center space-x-3 cursor-pointer group" onClick={() => { setFilterTime(time.val); setCurrentPage(1); }}>
                      <div className={`w-5 h-5 rounded flex items-center justify-center transition-colors ${filterTime === time.val ? 'bg-[#79d6b1] border-[#79d6b1]' : 'border border-gray-600 group-hover:border-gray-400'}`}>
                        {filterTime === time.val && <svg className="w-3 h-3 text-[#0a1a16]" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={3} d="M5 13l4 4L19 7" /></svg>}
                      </div>
                      <span className={`text-sm ${filterTime === time.val ? 'text-[#79d6b1] font-medium' : 'text-gray-300 group-hover:text-white'}`}>
                        {time.label}
                      </span>
                    </label>
                  ))}
                </div>
              </div>
            </div>
          </div>

          {/* TRIP GRID */}
          <div className="w-full lg:w-3/4">
            {loading ? (
              <div className="bg-[#0a1a16] border border-[#79d6b1]/10 rounded-2xl p-10 flex flex-col items-center justify-center">
                <div className="w-8 h-8 border-4 border-[#79d6b1] border-t-transparent rounded-full animate-spin mb-4" />
                <p className="text-[#79d6b1] text-lg font-medium">Đang tải danh sách chuyến đi...</p>
              </div>
            ) : filteredTrips.length === 0 ? (
              <div className="bg-[#0a1a16] border border-gray-800 rounded-2xl p-10 text-center">
                <p className="text-gray-400 text-lg">Không tìm thấy chuyến đi nào phù hợp với bộ lọc.</p>
              </div>
            ) : (
              <>
                <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-6">
                  {pagedTrips.map(trip => (
                    <div key={trip.id} className="bg-[#0a1a16] border border-[#79d6b1]/10 rounded-2xl p-6 hover:border-[#79d6b1]/40 transition-colors shadow-lg hover:shadow-[0_0_20px_rgba(121,214,177,0.1)] flex flex-col h-full">
                      <div className="flex justify-between items-start mb-4 border-b border-gray-800 pb-4">
                        <div>
                          <h3 className="text-[#79d6b1] font-medium text-lg">{trip.driver}</h3>
                          <p className="text-xs text-gray-500 mt-1">{trip.car}</p>
                        </div>
                        <div className={`px-3 py-1 rounded-full text-xs font-semibold ${trip.type === 'CAR' ? 'bg-[#10241e] text-[#79d6b1]' : 'bg-orange-900/30 text-orange-400'}`}>
                          {trip.type === 'CAR' ? `Còn ${trip.seats} chỗ` : '1 chỗ'}
                        </div>
                      </div>

                      <div className="space-y-4 mb-6 flex-1">
                        <div className="flex items-start space-x-3">
                          <MapPinIcon className="w-5 h-5 text-gray-400 mt-0.5" />
                          <div>
                            <p className="text-xs text-gray-500 uppercase tracking-wider">Từ</p>
                            <p className="text-white text-sm line-clamp-2" title={trip.from}>{trip.from}</p>
                          </div>
                        </div>
                        
                        <div className="flex items-start space-x-3">
                          <MapPinIcon className="w-5 h-5 text-[#79d6b1] mt-0.5" />
                          <div>
                            <p className="text-xs text-gray-500 uppercase tracking-wider">Đến</p>
                            <p className="text-white text-sm line-clamp-2" title={trip.to}>{trip.to}</p>
                          </div>
                        </div>

                        <div className="flex items-center justify-between pt-2">
                          <div className="flex items-center space-x-2 text-gray-300">
                            <CalendarDaysIcon className="w-4 h-4" />
                            <span className="text-sm font-light">{trip.time}</span>
                          </div>
                          <div className="flex items-center space-x-1 text-[#79d6b1] font-bold">
                            <span className="text-lg">{trip.price}</span>
                          </div>
                        </div>
                      </div>

                      <button 
                        onClick={() => setSelectedTripId(trip.id)}
                        className="w-full mt-auto py-2.5 rounded-lg border border-[#79d6b1] text-[#79d6b1] hover:bg-[#79d6b1] hover:text-[#050d0b] transition-all font-semibold tracking-wide"
                      >
                        CHI TIẾT CHUYẾN ĐI
                      </button>
                    </div>
                  ))}
                </div>

                {/* PAGINATION */}
                {totalPages > 1 && (
                  <div className="mt-12 flex justify-center items-center gap-2">
                    <button
                      onClick={() => handlePageChange(currentPage - 1)}
                      disabled={currentPage === 1}
                      className="p-2 rounded-full border border-gray-600 text-gray-400 hover:border-[#79d6b1] hover:text-[#79d6b1] transition-all disabled:opacity-30 disabled:cursor-not-allowed"
                    >
                      <ChevronLeftIcon className="w-5 h-5" />
                    </button>

                    {Array.from({ length: totalPages }, (_, i) => i + 1).map(page => {
                      // Hiện tối đa 7 nút, rút gọn ở giữa nếu nhiều
                      if (totalPages <= 7 || page === 1 || page === totalPages || Math.abs(page - currentPage) <= 1) {
                        return (
                          <button
                            key={page}
                            onClick={() => handlePageChange(page)}
                            className={`w-9 h-9 rounded-full text-sm font-semibold transition-all ${
                              currentPage === page
                                ? 'bg-[#79d6b1] text-[#050d0b] shadow-[0_0_10px_rgba(121,214,177,0.4)]'
                                : 'border border-gray-600 text-gray-400 hover:border-[#79d6b1] hover:text-[#79d6b1]'
                            }`}
                          >
                            {page}
                          </button>
                        );
                      }
                      if (page === currentPage - 2 || page === currentPage + 2) {
                        return <span key={page} className="text-gray-600 px-1">···</span>;
                      }
                      return null;
                    })}

                    <button
                      onClick={() => handlePageChange(currentPage + 1)}
                      disabled={currentPage === totalPages}
                      className="p-2 rounded-full border border-gray-600 text-gray-400 hover:border-[#79d6b1] hover:text-[#79d6b1] transition-all disabled:opacity-30 disabled:cursor-not-allowed"
                    >
                      <ChevronRightIcon className="w-5 h-5" />
                    </button>
                  </div>
                )}
              </>
            )}
          </div>
        </div>
      </div>
      
      {/* Modal */}
      <TripDetailsModal 
        tripId={selectedTripId} 
        onClose={() => setSelectedTripId(null)} 
      />
    </div>
  );
}

