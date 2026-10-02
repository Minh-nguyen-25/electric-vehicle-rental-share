import React, { useState, useEffect, useMemo } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { 
  XMarkIcon, 
  CalendarDaysIcon, 
  UserIcon, 
  CheckCircleIcon,
  TruckIcon
} from '@heroicons/react/24/outline';
import { getOwnerRentalsApi, updateRentalStatusApi, returnRentalApi } from '../services/api';

export default function DailyTasksModal({ isOpen, onClose }) {
  const [rentals, setRentals] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  
  // Filter status: 'ALL', 'APPROVED' (Chưa nhận), 'ACTIVE' (Chưa trả), 'COMPLETED' (Đã xong)
  const [filterStatus, setFilterStatus] = useState('ALL');
  const [updatingId, setUpdatingId] = useState(null);

  useEffect(() => {
    if (isOpen) {
      setFilterStatus('ALL');
      fetchTasks();
    }
  }, [isOpen]);

  const fetchTasks = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await getOwnerRentalsApi();
      if (res?.success && Array.isArray(res.data)) {
        const todayStr = new Date().toDateString();
        // Only get APPROVED, ACTIVE, and COMPLETED (today only)
        const activeTasks = res.data.filter(r => {
          if (r.status === 'APPROVED') {
            const now = new Date();
            const endDate = new Date(r.endTime);
            // Nếu đã quá giờ trả xe mà vẫn chưa nhận -> Khách bỏ cọc
            if (now > endDate) return false;
            return true;
          }
          if (r.status === 'ACTIVE') return true;
          if (r.status === 'COMPLETED') {
            const updatedDate = new Date(r.updatedAt).toDateString();
            const endDate = new Date(r.endTime).toDateString();
            return updatedDate === todayStr || endDate === todayStr;
          }
          return false;
        });
        // Sort by start time ascending
        activeTasks.sort((a, b) => new Date(a.startTime) - new Date(b.startTime));
        setRentals(activeTasks);
      } else {
        setError('Định dạng dữ liệu không hợp lệ');
      }
    } catch (err) {
      setError(err.message || 'Có lỗi xảy ra khi tải danh sách công việc');
    } finally {
      setLoading(false);
    }
  };

  const handlePickUp = async (id) => {
    if (!window.confirm("Xác nhận khách hàng đã nhận xe?")) return;
    setUpdatingId(id);
    try {
      await updateRentalStatusApi(id, 'ACTIVE');
      fetchTasks();
    } catch (err) {
      alert("Lỗi: " + err.message);
    } finally {
      setUpdatingId(null);
    }
  };

  const handleReturn = async (id) => {
    if (!window.confirm("Xác nhận khách hàng đã trả xe và hoàn thành chuyến đi?")) return;
    setUpdatingId(id);
    try {
      await updateRentalStatusApi(id, 'COMPLETED');
      fetchTasks();
    } catch (err) {
      alert("Lỗi: " + err.message);
    } finally {
      setUpdatingId(null);
    }
  };

  const filteredTasks = useMemo(() => {
    let result = rentals;
    if (filterStatus !== 'ALL') {
      result = rentals.filter(r => r.status === filterStatus);
    }
    
    // Đẩy COMPLETED xuống cuối
    return [...result].sort((a, b) => {
      if (a.status === 'COMPLETED' && b.status !== 'COMPLETED') return 1;
      if (a.status !== 'COMPLETED' && b.status === 'COMPLETED') return -1;
      // Nếu cùng là COMPLETED hoặc cùng không phải COMPLETED thì giữ nguyên thứ tự
      return 0;
    });
  }, [rentals, filterStatus]);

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
            className="relative w-full max-w-4xl bg-white rounded-3xl shadow-2xl overflow-hidden flex flex-col max-h-[90vh]"
          >
            {/* Header */}
            <div className="flex justify-between items-center p-6 border-b border-slate-100 bg-slate-50/50">
              <div>
                <h2 className="text-2xl font-bold text-slate-900">Quản Lý Công Việc Trong Ngày</h2>
                <p className="text-sm text-slate-500 mt-1">Theo dõi và cập nhật trạng thái giao/nhận xe</p>
              </div>
              <button 
                onClick={onClose}
                className="p-2 hover:bg-slate-200 rounded-full transition-colors"
              >
                <XMarkIcon className="w-6 h-6 text-slate-500" />
              </button>
            </div>

            {/* Tabs */}
            <div className="p-4 border-b border-slate-100 bg-white flex gap-2">
              <button
                onClick={() => setFilterStatus('ALL')}
                className={`px-5 py-2 rounded-full text-sm font-bold transition-all ${
                  filterStatus === 'ALL' ? 'bg-slate-900 text-white shadow-md' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                Tất cả ({rentals.length})
              </button>
              <button
                onClick={() => setFilterStatus('APPROVED')}
                className={`px-5 py-2 rounded-full text-sm font-bold transition-all ${
                  filterStatus === 'APPROVED' ? 'bg-[#00C6DD] text-white shadow-md' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                Chưa nhận xe ({rentals.filter(r => r.status === 'APPROVED').length})
              </button>
              <button
                onClick={() => setFilterStatus('ACTIVE')}
                className={`px-5 py-2 rounded-full text-sm font-bold transition-all ${
                  filterStatus === 'ACTIVE' ? 'bg-green-500 text-white shadow-md' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                Chưa trả xe ({rentals.filter(r => r.status === 'ACTIVE').length})
              </button>
              <button
                onClick={() => setFilterStatus('COMPLETED')}
                className={`px-5 py-2 rounded-full text-sm font-bold transition-all ${
                  filterStatus === 'COMPLETED' ? 'bg-slate-800 text-white shadow-md' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                Đã hoàn thành ({rentals.filter(r => r.status === 'COMPLETED').length})
              </button>
            </div>

            {/* Content */}
            <div className="p-6 overflow-y-auto flex-1 bg-slate-50/30">
              {loading ? (
                <div className="flex justify-center items-center py-12">
                  <div className="w-8 h-8 border-4 border-[#00C6DD]/30 border-t-[#00C6DD] rounded-full animate-spin"></div>
                </div>
              ) : error ? (
                <div className="text-center py-12 text-red-500 bg-red-50 rounded-2xl border border-red-100 font-medium">
                  {error}
                </div>
              ) : filteredTasks.length === 0 ? (
                <div className="text-center py-16 text-slate-500 flex flex-col items-center">
                  <CheckCircleIcon className="w-16 h-16 text-green-400 mb-4 opacity-50" />
                  <p className="font-medium text-lg">Tuyệt vời! Bạn không có công việc nào tồn đọng.</p>
                  <p className="text-sm mt-1">Tất cả các xe đã được xử lý xong.</p>
                </div>
              ) : (
                <div className="space-y-4">
                  {filteredTasks.map(task => (
                    <div key={task.id} className={`bg-white border rounded-2xl p-5 shadow-sm hover:shadow-md transition-all relative overflow-hidden ${
                      task.status === 'APPROVED' ? 'border-cyan-100' : task.status === 'ACTIVE' ? 'border-green-100' : 'border-slate-200 opacity-70'
                    }`}>
                      
                      {/* Sidebar color indicator */}
                      <div className={`absolute top-0 left-0 w-1.5 h-full ${
                        task.status === 'APPROVED' ? 'bg-[#00C6DD]' : task.status === 'ACTIVE' ? 'bg-green-500' : 'bg-slate-400'
                      }`} />

                      <div className="flex flex-col md:flex-row justify-between gap-6 pl-2">
                        {/* Task Info */}
                        <div className="flex-1">
                          <div className="flex items-center gap-3 mb-3">
                            <h3 className="text-lg font-bold text-slate-900">
                              {task.vehicle?.brand} {task.vehicle?.model}
                            </h3>
                            <span className="px-2 py-0.5 bg-slate-100 rounded text-slate-600 text-xs font-medium">
                              BKS: {task.vehicle?.plateNumber || task.vehicle?.licensePlate || 'N/A'}
                            </span>
                            <span className={`px-3 py-1 rounded-full text-xs font-bold ${
                              task.status === 'APPROVED' ? 'text-cyan-700 bg-cyan-100' : task.status === 'ACTIVE' ? 'text-green-700 bg-green-100' : 'text-slate-700 bg-slate-200'
                            }`}>
                              {task.status === 'APPROVED' ? 'Khách chưa nhận' : task.status === 'ACTIVE' ? 'Khách chưa trả' : 'Đã hoàn thành'}
                            </span>
                          </div>

                          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                            <div className="flex items-start gap-2 text-sm text-slate-600">
                              <CalendarDaysIcon className="w-5 h-5 text-slate-400 shrink-0" />
                              <div>
                                <p className="font-medium text-slate-900">Thời gian thuê</p>
                                <p>{new Date(task.startTime).toLocaleString('vi-VN')} <br/> ➔ {new Date(task.endTime).toLocaleString('vi-VN')}</p>
                              </div>
                            </div>
                            <div className="flex items-start gap-2 text-sm text-slate-600">
                              <UserIcon className="w-5 h-5 text-slate-400 shrink-0" />
                              <div>
                                <p className="font-medium text-slate-900">Khách hàng: {task.renter?.fullName || 'N/A'}</p>
                                <p>SĐT: {task.renter?.phone ? task.renter.phone.slice(0, -3).replace(/./g, '*') + task.renter.phone.slice(-3) : 'N/A'}</p>
                              </div>
                            </div>
                          </div>
                        </div>

                        {/* Action Buttons */}
                        {task.status !== 'COMPLETED' && (
                          <div className="flex items-center md:border-l border-slate-100 md:pl-6">
                            {task.status === 'APPROVED' ? (
                              <button
                                onClick={() => handlePickUp(task.id)}
                                disabled={updatingId === task.id}
                                className="w-full md:w-auto px-6 py-4 bg-[#00C6DD] hover:bg-[#00B0C4] text-white font-bold rounded-xl shadow-lg transition-transform hover:scale-105 active:scale-95 disabled:opacity-50 disabled:scale-100 flex items-center justify-center gap-2"
                              >
                                {updatingId === task.id ? 'Đang xử lý...' : (
                                  <>
                                    <TruckIcon className="w-5 h-5" />
                                    Đã nhận xe
                                  </>
                                )}
                              </button>
                            ) : (
                              <button
                                onClick={() => handleReturn(task.id)}
                                disabled={updatingId === task.id}
                                className="w-full md:w-auto px-6 py-4 bg-green-500 hover:bg-green-600 text-white font-bold rounded-xl shadow-lg transition-transform hover:scale-105 active:scale-95 disabled:opacity-50 disabled:scale-100 flex items-center justify-center gap-2"
                              >
                                {updatingId === task.id ? 'Đang xử lý...' : (
                                  <>
                                    <CheckCircleIcon className="w-5 h-5" />
                                    Đã trả xe
                                  </>
                                )}
                              </button>
                            )}
                          </div>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
