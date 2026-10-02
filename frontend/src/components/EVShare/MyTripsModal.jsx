import React, { useState, useEffect } from 'react';
import { XMarkIcon, MapPinIcon, CalendarDaysIcon, UserIcon, CurrencyDollarIcon, ClockIcon, StarIcon } from '@heroicons/react/24/outline';
import { getMyTripPostsApi, getMyTripBookingsApi } from '../../services/api';
import TripReviewModal from './TripReviewModal';

export default function MyTripsModal({ isOpen, onClose }) {
  const [activeTab, setActiveTab] = useState('posted'); // 'posted' | 'booked'
  const [posts, setPosts] = useState([]);
  const [bookings, setBookings] = useState([]);
  const [loading, setLoading] = useState(false);
  const [reviewBooking, setReviewBooking] = useState(null);

  useEffect(() => {
    if (isOpen) {
      fetchData();
    }
  }, [isOpen, activeTab]);

  const fetchData = async () => {
    setLoading(true);
    try {
      if (activeTab === 'posted') {
        const res = await getMyTripPostsApi();
        setPosts(Array.isArray(res) ? res : res.data || []);
      } else {
        const res = await getMyTripBookingsApi();
        setBookings(Array.isArray(res) ? res : res.data || []);
      }
    } catch (e) {
      console.error('Lỗi tải dữ liệu:', e);
    } finally {
      setLoading(false);
    }
  };

  const getStatusBadge = (status) => {
    const s = status || 'OPEN';
    switch (s) {
      case 'OPEN': return <span className="bg-[#79d6b1]/20 text-[#79d6b1] px-2 py-0.5 rounded text-xs font-semibold">ĐANG MỞ</span>;
      case 'FULL': return <span className="bg-orange-500/20 text-orange-400 px-2 py-0.5 rounded text-xs font-semibold">ĐÃ ĐẦY</span>;
      case 'CANCELLED': return <span className="bg-red-500/20 text-red-400 px-2 py-0.5 rounded text-xs font-semibold">ĐÃ HỦY</span>;
      case 'COMPLETED': return <span className="bg-gray-500/20 text-gray-400 px-2 py-0.5 rounded text-xs font-semibold">HOÀN THÀNH</span>;
      case 'EXPIRED': return <span className="bg-gray-600/30 text-gray-400 px-2 py-0.5 rounded text-xs font-semibold line-through">HẾT HẠN</span>;
      case 'IN_PROGRESS': return <span className="bg-blue-500/20 text-blue-400 px-2 py-0.5 rounded text-xs font-semibold">ĐANG CHẠY</span>;
      
      // Cho booking
      case 'REQUESTED': return <span className="bg-yellow-500/20 text-yellow-400 px-2 py-0.5 rounded text-xs font-semibold">CHỜ DUYỆT</span>;
      case 'ACCEPTED': return <span className="bg-[#79d6b1]/20 text-[#79d6b1] px-2 py-0.5 rounded text-xs font-semibold">ĐÃ CHẤP NHẬN</span>;
      case 'REJECTED': return <span className="bg-red-500/20 text-red-400 px-2 py-0.5 rounded text-xs font-semibold">BỊ TỪ CHỐI</span>;
      
      default: return <span className="bg-gray-500/20 text-gray-400 px-2 py-0.5 rounded text-xs font-semibold">{s}</span>;
    }
  };

  const formatDateTime = (isoString) => {
    if (!isoString) return '';
    const d = new Date(isoString);
    return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
  };

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center p-4">
      <div className="absolute inset-0 bg-black/80 backdrop-blur-sm" onClick={onClose} />

      <div className="relative bg-[#050d0b] border border-[#79d6b1]/20 rounded-2xl w-full max-w-4xl flex flex-col shadow-2xl h-[85vh] overflow-hidden animate-in fade-in zoom-in-95">
        {/* Header */}
        <div className="px-6 py-4 border-b border-white/10 flex justify-between items-center bg-[#0a1a16] shrink-0">
          <h2 className="text-xl font-bold text-white tracking-wide">Quản lý chuyến đi</h2>
          <button onClick={onClose} className="p-2 rounded-full hover:bg-white/10 transition-colors text-gray-400 hover:text-white">
            <XMarkIcon className="w-6 h-6" />
          </button>
        </div>

        {/* Tabs */}
        <div className="flex border-b border-white/10 shrink-0">
          <button 
            onClick={() => setActiveTab('posted')}
            className={`flex-1 py-4 text-sm font-semibold tracking-wide transition-colors ${activeTab === 'posted' ? 'text-[#79d6b1] border-b-2 border-[#79d6b1] bg-[#79d6b1]/5' : 'text-gray-400 hover:text-gray-200 hover:bg-white/5'}`}
          >
            CHUYẾN TÔI ĐĂNG (CHỦ XE)
          </button>
          <button 
            onClick={() => setActiveTab('booked')}
            className={`flex-1 py-4 text-sm font-semibold tracking-wide transition-colors ${activeTab === 'booked' ? 'text-[#79d6b1] border-b-2 border-[#79d6b1] bg-[#79d6b1]/5' : 'text-gray-400 hover:text-gray-200 hover:bg-white/5'}`}
          >
            CHUYẾN TÔI ĐI (HÀNH KHÁCH)
          </button>
        </div>

        {/* Content */}
        <div className="flex-1 overflow-y-auto p-4 md:p-6 custom-scrollbar bg-[#050d0b]">
          {loading ? (
            <div className="flex justify-center items-center h-full text-gray-400">
              <div className="w-8 h-8 border-4 border-[#79d6b1] border-t-transparent rounded-full animate-spin"></div>
            </div>
          ) : (
            <div className="space-y-4">
              {activeTab === 'posted' && (
                posts.length === 0 ? (
                  <div className="text-center text-gray-500 py-10">Bạn chưa đăng chuyến đi nào.</div>
                ) : (
                  posts.map(post => (
                    <div key={post.id} className="bg-[#0a1a16] border border-white/10 rounded-xl p-5 hover:border-[#79d6b1]/30 transition-colors">
                      <div className="flex justify-between items-start mb-3">
                        <div className="flex items-center gap-3">
                          {getStatusBadge(post.status)}
                          <span className="text-gray-400 text-xs flex items-center gap-1"><ClockIcon className="w-4 h-4" /> Đăng lúc: {formatDateTime(post.createdAt)}</span>
                        </div>
                      </div>
                      
                      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                        <div>
                          <div className="flex items-start gap-2 mb-2">
                            <MapPinIcon className="w-5 h-5 text-green-400 shrink-0 mt-0.5" />
                            <div>
                              <p className="text-xs text-gray-500">Điểm đi</p>
                              <p className="font-medium text-gray-200 line-clamp-2">{post.originName}</p>
                            </div>
                          </div>
                          <div className="flex items-start gap-2">
                            <MapPinIcon className="w-5 h-5 text-red-400 shrink-0 mt-0.5" />
                            <div>
                              <p className="text-xs text-gray-500">Điểm đến</p>
                              <p className="font-medium text-gray-200 line-clamp-2">{post.destinationName}</p>
                            </div>
                          </div>
                        </div>
                        <div className="flex flex-col justify-center space-y-2">
                          <div className="flex items-center gap-2">
                            <CalendarDaysIcon className="w-5 h-5 text-gray-400" />
                            <span className="text-sm font-semibold text-[#79d6b1]">{formatDateTime(post.departureTime)}</span>
                          </div>
                          <div className="flex items-center gap-2">
                            <UserIcon className="w-5 h-5 text-gray-400" />
                            <span className="text-sm text-gray-300">Còn {post.availableSeats}/{post.totalSeats} chỗ</span>
                          </div>
                          <div className="flex items-center gap-2">
                            <CurrencyDollarIcon className="w-5 h-5 text-gray-400" />
                            <span className="text-sm text-gray-300">{(post.estimatedCost || 0).toLocaleString()}đ / chỗ</span>
                          </div>
                        </div>
                      </div>
                    </div>
                  ))
                )
              )}

              {activeTab === 'booked' && (
                bookings.length === 0 ? (
                  <div className="text-center text-gray-500 py-10">Bạn chưa đặt chuyến đi nào.</div>
                ) : (
                  bookings.map(booking => (
                    <div key={booking.id} className="bg-[#0a1a16] border border-white/10 rounded-xl p-5 hover:border-[#79d6b1]/30 transition-colors">
                      <div className="flex justify-between items-start mb-3">
                        <div className="flex items-center gap-3">
                          {getStatusBadge(booking.status)}
                          <span className="text-gray-400 text-xs flex items-center gap-1"><ClockIcon className="w-4 h-4" /> Yêu cầu lúc: {formatDateTime(booking.createdAt)}</span>
                        </div>
                      </div>
                      
                      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                        <div>
                          <p className="text-sm text-gray-400 mb-1">Chuyến đi của: <span className="text-white font-medium">{booking.postAuthorName || 'Tài xế'}</span></p>
                          <div className="flex items-start gap-2 mb-2">
                            <MapPinIcon className="w-4 h-4 text-green-400 shrink-0 mt-0.5" />
                            <p className="text-sm text-gray-300 line-clamp-1">{booking.postOriginName}</p>
                          </div>
                          <div className="flex items-start gap-2">
                            <MapPinIcon className="w-4 h-4 text-red-400 shrink-0 mt-0.5" />
                            <p className="text-sm text-gray-300 line-clamp-1">{booking.postDestinationName}</p>
                          </div>
                        </div>
                        <div className="flex flex-col justify-center space-y-2 bg-white/5 p-3 rounded-lg">
                          <p className="text-xs text-gray-400">Chi tiết đặt chỗ của bạn:</p>
                          <div className="flex justify-between">
                            <span className="text-sm text-gray-300">Giờ khởi hành:</span>
                            <span className="text-sm font-semibold text-[#79d6b1]">{formatDateTime(booking.postDepartureTime)}</span>
                          </div>
                          <div className="flex justify-between">
                            <span className="text-sm text-gray-300">Số ghế đặt:</span>
                            <span className="text-sm font-medium text-white">{booking.seatsBooked}</span>
                          </div>
                          <div className="flex justify-between">
                            <span className="text-sm text-gray-300">Giá thỏa thuận:</span>
                            <span className="text-sm font-medium text-white">{(booking.agreedPrice || 0).toLocaleString()}đ</span>
                          </div>
                          {booking.note && (
                            <div className="mt-1">
                              <span className="text-xs text-gray-500">Ghi chú: </span>
                              <span className="text-xs text-gray-300 italic">{booking.note}</span>
                            </div>
                          )}
                        </div>
                      </div>

                      {/* Nút Đánh giá khi chuyến đi COMPLETED */}
                      {booking.status === 'COMPLETED' && (
                        <div className="mt-4 pt-3 border-t border-white/10 flex justify-end">
                          <button
                            onClick={() => setReviewBooking(booking)}
                            className="flex items-center gap-2 px-4 py-2 rounded-full text-sm font-semibold bg-[#79d6b1]/10 text-[#79d6b1] border border-[#79d6b1]/20 hover:bg-[#79d6b1]/20 transition-colors"
                          >
                            <StarIcon className="w-4 h-4" />
                            Đánh giá chuyến đi
                          </button>
                        </div>
                      )}
                    </div>
                  ))
                )
              )}
            </div>
          )}
        </div>
      </div>

      {/* Trip Review Modal */}
      <TripReviewModal
        isOpen={!!reviewBooking}
        onClose={() => setReviewBooking(null)}
        booking={reviewBooking}
        onSuccess={() => {
          alert('Đánh giá thành công! Cảm ơn bạn.');
          setReviewBooking(null);
          fetchData();
        }}
      />
    </div>
  );
}
