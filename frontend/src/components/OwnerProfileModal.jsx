import React, { useState, useEffect } from 'react';
import { XMarkIcon, PhoneIcon, BuildingStorefrontIcon } from '@heroicons/react/24/outline';
import { getVehiclesApi, getOwnerReviewStatsApi } from '../services/api';
import { StarIcon as StarIconSolid } from '@heroicons/react/24/solid';
import ReviewsListModal from './ReviewsListModal';

export default function OwnerProfileModal({ isOpen, onClose, owner }) {
  const [vehicles, setVehicles] = useState([]);
  const [loading, setLoading] = useState(true);
  const [stats, setStats] = useState({ averageRating: 0, totalReviews: 0 });
  const [isReviewsOpen, setIsReviewsOpen] = useState(false);

  useEffect(() => {
    if (isOpen && owner?.id) {
      fetchOwnerVehicles();
      fetchStats();
    }
  }, [isOpen, owner]);

  const fetchStats = async () => {
    try {
      const res = await getOwnerReviewStatsApi(owner.id);
      if (res?.success) {
        setStats(res.data);
      }
    } catch (err) {
      console.error(err);
    }
  };

  const fetchOwnerVehicles = async () => {
    setLoading(true);
    try {
      const res = await getVehiclesApi('', owner.id);
      if (res?.data && Array.isArray(res.data)) {
        const mapped = res.data.map(v => ({
          ...v,
          status: v.status === 'RENTED' ? 'AVAILABLE' : v.status
        }));
        setVehicles(mapped);
      }
    } catch (err) {
      console.error('Lỗi khi tải xe của chủ xe:', err);
    } finally {
      setLoading(false);
    }
  };

  if (!isOpen || !owner) return null;

  return (
    <>
    <div className="fixed inset-0 z-[60] flex items-center justify-center bg-slate-900/60 backdrop-blur-md p-4 overflow-y-auto">
      <div className="bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.15)] w-full max-w-4xl overflow-hidden relative animate-fade-in-up my-auto transition-all duration-300 flex flex-col max-h-[90vh]">
        
        {/* Header */}
        <div className="flex justify-between items-center p-6 border-b border-slate-100 bg-slate-50/50 sticky top-0 z-10">
          <div className="flex items-center gap-4">
            <div className="w-14 h-14 bg-gradient-to-tr from-[#00C6DD] to-[#9B00DD] rounded-full flex items-center justify-center text-white text-xl font-bold shadow-md">
              {(owner.companyName || owner.fullName || 'O')[0].toUpperCase()}
            </div>
            <div>
              <h2 className="text-2xl font-bold text-slate-900 flex items-center gap-2">
                <BuildingStorefrontIcon className="w-6 h-6 text-[#00C6DD]" />
                {owner.companyName || owner.fullName}
              </h2>
              <div className="flex items-center gap-4 mt-1">
                <p className="text-slate-500 font-medium flex items-center gap-1.5 text-sm">
                  <PhoneIcon className="w-4 h-4" /> {owner.phone || 'Số điện thoại hiển thị sau khi đặt xe'}
                </p>
                <div className="flex items-center gap-1.5 text-sm">
                  <StarIconSolid className="w-4 h-4 text-yellow-400" />
                  <span className="font-bold text-slate-700">{stats.averageRating > 0 ? stats.averageRating : 'Chưa có'}</span>
                  <span className="text-slate-400">({stats.totalReviews} đánh giá)</span>
                  <button onClick={() => setIsReviewsOpen(true)} className="ml-1 text-[#00C6DD] hover:underline font-medium">
                    Tất cả đánh giá
                  </button>
                </div>
              </div>
            </div>
          </div>
          <button 
            onClick={onClose}
            className="w-10 h-10 flex items-center justify-center rounded-full bg-slate-100 hover:bg-slate-200 transition-colors text-slate-500 hover:text-slate-900"
          >
            <XMarkIcon className="w-6 h-6" />
          </button>
        </div>

        {/* Body: Vehicle List */}
        <div className="p-8 overflow-y-auto custom-scrollbar bg-slate-50/30 flex-1">
          <h3 className="text-xl font-bold text-slate-800 mb-6">Tất cả xe của hộ kinh doanh này ({vehicles.length})</h3>
          
          {loading ? (
            <div className="py-12 flex flex-col items-center text-slate-500">
              <div className="w-10 h-10 border-4 border-[#00C6DD] border-t-transparent rounded-full animate-spin mb-4"></div>
              <p>Đang tải danh sách xe...</p>
            </div>
          ) : vehicles.length > 0 ? (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              {vehicles.map((v) => (
                <div key={v.id} className="bg-white border border-slate-100 rounded-2xl overflow-hidden shadow-sm hover:shadow-md transition-shadow flex flex-col">
                  <div className="h-40 w-full bg-slate-100 relative">
                    <img 
                      src={v.images && v.images.length > 0 ? v.images[0] : '/placeholder-car.jpg'} 
                      alt={v.model} 
                      className="w-full h-full object-cover"
                    />
                    <div className="absolute top-2 left-2 bg-white/90 backdrop-blur px-2 py-1 rounded-full text-xs font-bold text-slate-700 flex items-center gap-1.5 shadow-sm">
                      <span className={`w-2 h-2 rounded-full ${v.status === 'AVAILABLE' ? 'bg-green-500' : 'bg-yellow-400'}`}></span>
                      {v.status === 'AVAILABLE' ? 'Sẵn sàng' : 'Đang bảo trì'}
                    </div>
                  </div>
                  <div className="p-5 flex flex-col h-full">
                    <h4 className="font-bold text-xl text-slate-900 mb-4">{v.brand} {v.model}</h4>
                    
                    <div className="flex flex-col gap-3 mb-5 mt-auto">
                      <div className="flex justify-between items-center bg-slate-50/50 p-3 rounded-xl border border-slate-100">
                        <div className="text-center flex-1">
                          <span className="text-[#00C6DD] font-bold text-base">{v.hourlyRate?.toLocaleString('vi-VN')}đ</span>
                          <span className="text-xs font-normal text-slate-500 ml-1">/giờ</span>
                        </div>
                        <div className="text-center flex-1">
                          <span className="text-[#9B00DD] font-bold text-base">{v.dailyRate?.toLocaleString('vi-VN')}đ</span>
                          <span className="text-xs font-normal text-slate-500 ml-1">/ngày</span>
                        </div>
                      </div>

                      <div className="flex gap-2 text-xs text-slate-600 font-medium">
                        <span className="bg-slate-100/80 px-3 py-1.5 rounded-lg flex-1 text-center">{v.seats} chỗ</span>
                        <span className="bg-slate-100/80 px-3 py-1.5 rounded-lg flex-1 text-center">Năm sản xuất {v.year}</span>
                      </div>
                    </div>
                    
                    <div className="pt-4 border-t border-slate-100">
                      <button className="w-full bg-slate-900 hover:bg-slate-800 text-white font-semibold py-3 rounded-xl transition-colors text-sm">
                        {v.status === 'AVAILABLE' ? 'Thuê xe' : 'Đặt trước xe'}
                      </button>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <div className="py-12 text-center text-slate-500 bg-white rounded-2xl border border-slate-100">
              <p>Hộ kinh doanh này chưa đăng chiếc xe nào.</p>
            </div>
          )}
        </div>
      </div>
    </div>
    
    <ReviewsListModal 
      isOpen={isReviewsOpen} 
      onClose={() => setIsReviewsOpen(false)} 
      ownerId={owner.id} 
    />
    </>
  );
}
