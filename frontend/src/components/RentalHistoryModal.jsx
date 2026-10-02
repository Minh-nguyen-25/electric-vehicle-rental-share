import React, { useState, useEffect, useMemo } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { XMarkIcon, CalendarDaysIcon, ClockIcon, UserIcon, MapPinIcon } from '@heroicons/react/24/outline';
import { getOwnerRentalsApi, getMyRentalsApi } from '../services/api';
import { useAuth } from '../context/AuthContext';

export default function RentalHistoryModal({ isOpen, onClose, initialVehicleId = '' }) {
  const { user } = useAuth();
  const [rentals, setRentals] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // Bộ lọc
  const [filterVehicleId, setFilterVehicleId] = useState(initialVehicleId);
  const [filterDate, setFilterDate] = useState('');

  // Khi modal mở hoặc thay đổi initialVehicleId, reset lại filter
  useEffect(() => {
    if (isOpen) {
      setFilterVehicleId(initialVehicleId);
      setFilterDate('');
      fetchRentals();
    }
  }, [isOpen, initialVehicleId]);

  useEffect(() => {
    const handleReviewSuccess = () => {
      fetchRentals();
    };
    window.addEventListener('REVIEW_SUCCESS', handleReviewSuccess);
    return () => window.removeEventListener('REVIEW_SUCCESS', handleReviewSuccess);
  }, [user]);

  const fetchRentals = async () => {
    setLoading(true);
    try {
      const isOwner = user?.role === 'OWNER';
      const res = isOwner ? await getOwnerRentalsApi() : await getMyRentalsApi();
      
      if (res?.success && Array.isArray(res.data)) {
        setRentals(res.data);
      } else if (Array.isArray(res)) {
        setRentals(res);
      } else if (res?.data && Array.isArray(res.data)) {
         setRentals(res.data);
      }
    } catch (error) {
      console.error('Lỗi khi lấy lịch sử thuê xe:', error);
    } finally {
      setLoading(false);
    }
  };

  // Danh sách xe duy nhất từ các đơn thuê để làm bộ lọc
  const uniqueVehicles = useMemo(() => {
    const map = new Map();
    rentals.forEach(r => {
      if (r.vehicle && !map.has(r.vehicle.id)) {
        map.set(r.vehicle.id, r.vehicle);
      }
    });
    return Array.from(map.values());
  }, [rentals]);

  // Lọc dữ liệu
  const filteredRentals = useMemo(() => {
    return rentals.filter(r => {
      // Chỉ hiển thị những đơn đã xác nhận và thanh toán (bỏ qua CANCELLED, REJECTED, PENDING...)
      const validStatuses = ['APPROVED', 'ACTIVE', 'COMPLETED'];
      if (!validStatuses.includes(r.status)) return false;

      // Lọc theo xe
      if (filterVehicleId && r.vehicle?.id !== filterVehicleId) return false;
      
      // Lọc theo ngày (so sánh ngày bắt đầu thuê với ngày được chọn)
      if (filterDate) {
        const rentalDate = new Date(r.startTime).toISOString().split('T')[0];
        if (rentalDate !== filterDate) return false;
      }
      return true;
    }).sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)); // Sắp xếp mới nhất lên đầu
  }, [rentals, filterVehicleId, filterDate]);

  // Hàm tính tổng thời gian thuê
  const calculateDuration = (start, end) => {
    if (!start || !end) return 'N/A';
    const diff = new Date(end) - new Date(start);
    if (diff <= 0) return '0 giờ';
    
    const hours = Math.floor(diff / (1000 * 60 * 60));
    const days = Math.floor(hours / 24);
    const remainHours = hours % 24;
    
    if (days > 0) {
      return `${days} ngày ${remainHours > 0 ? `${remainHours} giờ` : ''}`;
    }
    return `${hours} giờ`;
  };

  const getStatusText = (status) => {
    switch(status) {
      case 'PENDING_APPROVAL': return { text: 'Chờ duyệt', color: 'text-orange-500 bg-orange-100' };
      case 'AWAITING_PAYMENT': return { text: 'Chờ thanh toán', color: 'text-yellow-600 bg-yellow-100' };
      case 'APPROVED': return { text: 'Đã duyệt (Chưa nhận xe)', color: 'text-blue-600 bg-blue-100' };
      case 'ACTIVE': return { text: 'Đang thuê', color: 'text-green-600 bg-green-100' };
      case 'COMPLETED': return { text: 'Hoàn thành', color: 'text-slate-600 bg-slate-100' };
      case 'CANCELLED': return { text: 'Đã huỷ', color: 'text-red-600 bg-red-100' };
      case 'REJECTED': return { text: 'Từ chối', color: 'text-red-600 bg-red-100' };
      default: return { text: status, color: 'text-slate-600 bg-slate-100' };
    }
  };

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center p-4">
          <motion.div 
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="absolute inset-0 bg-slate-900/40 backdrop-blur-sm"
            onClick={onClose}
          />
          <motion.div 
            initial={{ opacity: 0, scale: 0.95, y: 20 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 20 }}
            className="relative w-full max-w-5xl bg-white rounded-3xl shadow-2xl overflow-hidden flex flex-col max-h-[90vh]"
          >
            {/* Header */}
            <div className="flex justify-between items-center p-6 border-b border-slate-100 bg-slate-50/50">
              <h2 className="text-2xl font-bold text-slate-900">Lịch Sử Thuê Xe</h2>
              <button 
                onClick={onClose}
                className="p-2 hover:bg-slate-200 rounded-full transition-colors"
              >
                <XMarkIcon className="w-6 h-6 text-slate-500" />
              </button>
            </div>

            {/* Filters */}
            <div className="p-6 border-b border-slate-100 flex flex-col md:flex-row items-center gap-4 bg-white">
              {!initialVehicleId && (
                <div className="flex-1 w-full">
                  <select 
                    className="w-full px-4 py-2.5 rounded-xl border border-slate-200 focus:ring-2 focus:ring-[#00C6DD]/50 outline-none transition-all text-slate-600"
                    value={filterVehicleId}
                    onChange={(e) => setFilterVehicleId(e.target.value)}
                  >
                    <option value="">Tất cả các xe</option>
                    {uniqueVehicles.map(v => (
                      <option key={v.id} value={v.id}>{v.brand} {v.model} ({v.plateNumber || v.licensePlate})</option>
                    ))}
                  </select>
                </div>
              )}
              <div className="flex-1 w-full">
                <input 
                  type={filterDate ? "date" : "text"} 
                  placeholder="Vui lòng chọn ngày..."
                  onFocus={(e) => e.target.type = 'date'}
                  onBlur={(e) => {
                    if (!e.target.value) e.target.type = 'text';
                  }}
                  className="w-full px-4 py-2.5 rounded-xl border border-slate-200 focus:ring-2 focus:ring-[#00C6DD]/50 outline-none transition-all text-slate-600"
                  value={filterDate}
                  onChange={(e) => setFilterDate(e.target.value)}
                />
              </div>
              <div className="w-full md:w-auto">
                <button 
                  onClick={() => { setFilterVehicleId(initialVehicleId || ''); setFilterDate(''); }}
                  className="w-full md:w-auto px-6 py-2.5 rounded-xl text-slate-600 bg-slate-100 hover:bg-slate-200 font-medium transition-colors h-[46px]"
                >
                  Xoá lọc
                </button>
              </div>
            </div>

            {/* Content List */}
            <div className="p-6 overflow-y-auto flex-1 bg-slate-50/30">
              {loading ? (
                <div className="flex justify-center items-center py-12">
                  <div className="w-8 h-8 border-4 border-[#00C6DD]/30 border-t-[#00C6DD] rounded-full animate-spin"></div>
                </div>
              ) : filteredRentals.length === 0 ? (
                <div className="text-center py-12 text-slate-500 font-medium">
                  Xe chưa có lịch sử hoạt động.
                </div>
              ) : (
                <div className="space-y-4">
                  {filteredRentals.map(rental => {
                    const statusInfo = getStatusText(rental.status);
                    return (
                      <div key={rental.id} className="bg-white border border-slate-100 rounded-2xl p-5 shadow-sm hover:shadow-md transition-shadow">
                        <div className="flex flex-col md:flex-row justify-between gap-4">
                          {/* Info Xe & Trạng thái */}
                          <div className="flex-1">
                            <div className="flex items-center gap-3 mb-2">
                              <h3 className="text-lg font-bold text-slate-900">
                                {rental.vehicle?.brand} {rental.vehicle?.model}
                              </h3>
                              <span className={`px-3 py-1 rounded-full text-xs font-bold ${statusInfo.color}`}>
                                {statusInfo.text}
                              </span>
                            </div>
                            <p className="text-sm text-slate-500 font-medium flex items-center gap-2">
                              <span className="px-2 py-0.5 bg-slate-100 rounded text-slate-600 text-xs">
                                BKS: {rental.vehicle?.plateNumber || rental.vehicle?.licensePlate || 'N/A'}
                              </span>
                              <span>Mã đơn: #{rental.id.substring(0,8).toUpperCase()}</span>
                            </p>
                          </div>

                          {/* Info Khách hàng */}
                          {/* Info User/Owner */}
                          <div className="flex-1 bg-slate-50 p-3 rounded-xl border border-slate-100">
                            <p className="text-xs text-slate-500 font-semibold mb-1 flex items-center gap-1">
                              <UserIcon className="w-3.5 h-3.5" /> {user?.role === 'OWNER' ? 'Thông tin khách thuê' : 'Thông tin chủ xe'}
                            </p>
                            <p className="text-sm font-bold text-slate-900">
                              {user?.role === 'OWNER' ? (rental.user?.fullName || 'Khách hàng') : (rental.owner?.companyName || rental.owner?.fullName || 'Hộ kinh doanh')}
                            </p>
                            {user?.role === 'OWNER' && <p className="text-xs text-slate-600">{rental.user?.phone || 'Chưa cập nhật SĐT'}</p>}
                          </div>
                        </div>

                        <hr className="my-4 border-slate-100" />

                        {/* Thời gian */}
                        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                          <div>
                            <p className="text-xs text-slate-500 font-semibold mb-1 flex items-center gap-1">
                              <CalendarDaysIcon className="w-3.5 h-3.5" /> Nhận xe
                            </p>
                            <p className="text-sm font-medium text-slate-900">
                              {new Date(rental.startTime).toLocaleString('vi-VN')}
                            </p>
                          </div>
                          <div>
                            <p className="text-xs text-slate-500 font-semibold mb-1 flex items-center gap-1">
                              <CalendarDaysIcon className="w-3.5 h-3.5" /> Trả xe (dự kiến)
                            </p>
                            <p className="text-sm font-medium text-slate-900">
                              {new Date(rental.endTime).toLocaleString('vi-VN')}
                            </p>
                          </div>
                          <div className="bg-[#00C6DD]/5 p-3 rounded-xl border border-[#00C6DD]/20 sm:-mt-2">
                            <p className="text-xs text-[#009FB1] font-semibold mb-1 flex items-center gap-1">
                              <ClockIcon className="w-3.5 h-3.5" /> Tổng thời gian thuê
                            </p>
                            <p className="text-lg font-bold text-[#00C6DD]">
                              {calculateDuration(rental.startTime, rental.endTime)}
                            </p>
                            <p className="text-xs text-slate-500 mt-1">
                              Tổng tiền: <strong className="text-slate-700">{(rental.totalPrice || rental.totalAmount || 0).toLocaleString('vi-VN')} đ</strong>
                            </p>
                          </div>
                        </div>

                        {user?.role !== 'OWNER' && rental.status === 'COMPLETED' && !rental.reviewId && (
                          <div className="mt-4 flex justify-end">
                            <button
                              onClick={() => {
                                // Trigger custom event to open ReviewModal
                                window.dispatchEvent(new CustomEvent('OPEN_REVIEW_MODAL', { detail: { rental } }));
                              }}
                              className="px-4 py-2 bg-yellow-400 hover:bg-yellow-500 text-slate-900 text-sm font-bold rounded-full transition-colors flex items-center gap-2"
                            >
                              <span className="text-lg">⭐</span> Đánh giá Hộ kinh doanh
                            </button>
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
