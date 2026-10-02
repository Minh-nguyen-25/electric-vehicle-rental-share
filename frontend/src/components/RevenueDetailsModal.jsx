import React, { useState, useEffect, useMemo } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { 
  XMarkIcon, 
  BanknotesIcon, 
  ShoppingBagIcon, 
  CalendarIcon,
  CalendarDaysIcon,
  TruckIcon,
  ChevronDownIcon,
  ChevronUpIcon
} from '@heroicons/react/24/outline';
import { getOwnerRentalsApi } from '../services/api';
import { useAuth } from '../context/AuthContext';

export default function RevenueDetailsModal({ isOpen, onClose }) {
  const { user } = useAuth();
  const [rentals, setRentals] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  
  const [viewMode, setViewMode] = useState('MONTH'); // 'MONTH' or 'DAY'
  const [expandedDay, setExpandedDay] = useState(null);

  useEffect(() => {
    if (isOpen && user?.role === 'OWNER') {
      const fetchRentals = async () => {
        try {
          setLoading(true);
          const res = await getOwnerRentalsApi();
          if (res?.success && Array.isArray(res.data)) {
            setRentals(res.data);
          }
        } catch (err) {
          setError(err.message);
        } finally {
          setLoading(false);
        }
      };
      fetchRentals();
    }
  }, [isOpen, user]);

  const { validRentals, totalRevenue, orderCount, dailyStats, currentMonth, currentYear } = useMemo(() => {
    const now = new Date();
    const currentMonth = now.getMonth();
    const currentYear = now.getFullYear();

    let filtered = [];
    
    const daysInMonth = new Date(currentYear, currentMonth + 1, 0).getDate();
    const statsByDay = {};
    for (let i = 1; i <= daysInMonth; i++) {
        statsByDay[i] = { day: i, revenue: 0, orders: 0, items: [] };
    }

    rentals.forEach(r => {
      const start = new Date(r.startTime);
      const isCompleted = r.status === 'COMPLETED';
      
      const end = new Date(r.endTime);
      const isAbandoned = r.status === 'APPROVED' && now > end;

      if (!isCompleted && !isAbandoned) return;

      if (start.getMonth() === currentMonth && start.getFullYear() === currentYear) {
          const revenue = isCompleted ? (r.totalAmount || 0) : (r.depositAmount || 0);
          const item = {
            ...r,
            revenueType: isCompleted ? 'Hoàn thành' : 'Khách bỏ cọc',
            calculatedRevenue: revenue
          };
          
          filtered.push(item);

          const d = start.getDate();
          statsByDay[d].revenue += revenue;
          statsByDay[d].orders += 1;
          statsByDay[d].items.push(item);
      }
    });

    filtered.sort((a, b) => new Date(b.startTime) - new Date(a.startTime));
    const totalRev = filtered.reduce((acc, curr) => acc + curr.calculatedRevenue, 0);

    const dailyStatsArr = Object.values(statsByDay).sort((a, b) => b.day - a.day);

    return {
      validRentals: filtered,
      totalRevenue: totalRev,
      orderCount: filtered.length,
      dailyStats: dailyStatsArr,
      currentMonth: currentMonth + 1,
      currentYear
    };
  }, [rentals]);

  const formatCurrency = (val) => {
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(val);
  };
  const formatDate = (dateString) => {
    const d = new Date(dateString);
    return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
  };

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center p-4 sm:p-6">
          <motion.div 
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="absolute inset-0 bg-slate-900/60 backdrop-blur-md"
            onClick={onClose}
          />
          <motion.div 
            initial={{ opacity: 0, scale: 0.95, y: 20 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 20 }}
            className="relative w-full max-w-5xl max-h-[90vh] bg-white rounded-3xl shadow-2xl flex flex-col overflow-hidden"
          >
            {/* Header */}
            <div className="flex items-center justify-between px-8 py-6 bg-gradient-to-r from-slate-900 to-slate-800 text-white shrink-0">
              <div>
                <h2 className="text-2xl font-bold bg-gradient-to-r from-white to-slate-300 bg-clip-text text-transparent">
                  Báo cáo Doanh thu - Tháng {currentMonth}/{currentYear}
                </h2>
                <p className="text-slate-400 text-sm mt-1">Thống kê minh bạch, chính xác từng đồng</p>
              </div>
              <button 
                onClick={onClose}
                className="p-2 rounded-full hover:bg-white/10 text-slate-300 hover:text-white transition-colors"
              >
                <XMarkIcon className="w-6 h-6" />
              </button>
            </div>

            <div className="flex flex-col md:flex-row h-full overflow-hidden">
              {/* Sidebar controls */}
              <div className="w-full md:w-64 bg-slate-50 border-b md:border-b-0 md:border-r border-slate-200 p-6 shrink-0 flex flex-col gap-6">
                <div>
                  <h3 className="text-xs font-bold text-slate-400 uppercase tracking-wider mb-3">Chế độ xem</h3>
                  <div className="flex flex-col gap-2">
                    <button
                      onClick={() => setViewMode('MONTH')}
                      className={`flex items-center gap-3 px-4 py-3 rounded-xl text-sm font-semibold transition-all ${
                        viewMode === 'MONTH' ? 'bg-[#00C6DD] text-white shadow-md' : 'bg-white text-slate-600 hover:bg-slate-100 border border-slate-200'
                      }`}
                    >
                      <CalendarDaysIcon className="w-5 h-5" />
                      Cả tháng này
                    </button>
                    <button
                      onClick={() => setViewMode('DAY')}
                      className={`flex items-center gap-3 px-4 py-3 rounded-xl text-sm font-semibold transition-all ${
                        viewMode === 'DAY' ? 'bg-[#00C6DD] text-white shadow-md' : 'bg-white text-slate-600 hover:bg-slate-100 border border-slate-200'
                      }`}
                    >
                      <CalendarIcon className="w-5 h-5" />
                      Theo từng ngày
                    </button>
                  </div>
                </div>
              </div>

              {/* Main Content */}
              <div className="flex-1 bg-white p-6 overflow-y-auto">
                {loading ? (
                  <div className="flex items-center justify-center h-full min-h-[300px]">
                    <div className="w-8 h-8 border-4 border-slate-200 border-t-[#00C6DD] rounded-full animate-spin"></div>
                  </div>
                ) : error ? (
                  <div className="text-center text-red-500 p-4 bg-red-50 rounded-xl">
                    Lỗi tải dữ liệu: {error}
                  </div>
                ) : (
                  <div className="space-y-8">
                    
                    {viewMode === 'MONTH' ? (
                      <>
                        {/* Summary Cards */}
                        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                          <div className="bg-gradient-to-br from-emerald-500 to-teal-600 p-6 rounded-3xl text-white shadow-lg shadow-emerald-500/20 relative overflow-hidden">
                            <div className="absolute -right-4 -top-4 w-24 h-24 bg-white/10 rounded-full blur-2xl"></div>
                            <div className="flex items-center gap-3 mb-2 opacity-90">
                              <BanknotesIcon className="w-6 h-6" />
                              <span className="font-semibold text-sm">Tổng Doanh Thu Tháng {currentMonth}</span>
                            </div>
                            <div className="text-3xl font-bold tracking-tight">
                              {formatCurrency(totalRevenue)}
                            </div>
                          </div>

                          <div className="bg-gradient-to-br from-indigo-500 to-blue-600 p-6 rounded-3xl text-white shadow-lg shadow-blue-500/20 relative overflow-hidden">
                            <div className="absolute -right-4 -top-4 w-24 h-24 bg-white/10 rounded-full blur-2xl"></div>
                            <div className="flex items-center gap-3 mb-2 opacity-90">
                              <ShoppingBagIcon className="w-6 h-6" />
                              <span className="font-semibold text-sm">Số lượng đơn hàng</span>
                            </div>
                            <div className="text-3xl font-bold tracking-tight">
                              {orderCount} <span className="text-lg font-normal opacity-80">đơn</span>
                            </div>
                          </div>
                        </div>

                        {/* Month Order List */}
                        <div>
                          <h3 className="text-lg font-bold text-slate-800 mb-4 flex items-center gap-2">
                            <TruckIcon className="w-5 h-5 text-[#00C6DD]" />
                            Tất cả đơn hàng trong tháng
                          </h3>
                          
                          {validRentals.length === 0 ? (
                            <div className="text-center py-12 bg-slate-50 border border-slate-100 rounded-2xl border-dashed">
                              <BanknotesIcon className="w-12 h-12 text-slate-300 mx-auto mb-3" />
                              <p className="text-slate-500 font-medium">Chưa có dữ liệu doanh thu cho tháng này.</p>
                            </div>
                          ) : (
                            <div className="space-y-3">
                              {validRentals.map(r => (
                                <div key={r.id} className="flex flex-col sm:flex-row justify-between items-start sm:items-center p-4 bg-white border border-slate-100 shadow-sm rounded-2xl gap-4">
                                  <div className="flex items-center gap-4">
                                    <div className={`w-12 h-12 rounded-full flex items-center justify-center shrink-0 ${
                                      r.revenueType === 'Hoàn thành' ? 'bg-emerald-100 text-emerald-600' : 'bg-amber-100 text-amber-600'
                                    }`}>
                                      <ShoppingBagIcon className="w-6 h-6" />
                                    </div>
                                    <div>
                                      <h4 className="font-bold text-slate-800">
                                        {r.vehicle?.brand} {r.vehicle?.model}
                                      </h4>
                                      <div className="flex items-center gap-2 mt-1 text-xs">
                                        <span className="text-slate-500">{formatDate(r.startTime)}</span>
                                        <span className="w-1 h-1 bg-slate-300 rounded-full"></span>
                                        <span className={`font-semibold px-2 py-0.5 rounded ${
                                          r.revenueType === 'Hoàn thành' ? 'text-emerald-700 bg-emerald-50' : 'text-amber-700 bg-amber-50'
                                        }`}>
                                          {r.revenueType}
                                        </span>
                                      </div>
                                    </div>
                                  </div>
                                  <div className="sm:text-right w-full sm:w-auto border-t sm:border-t-0 border-slate-100 pt-3 sm:pt-0">
                                    <div className={`text-lg font-bold ${r.revenueType === 'Hoàn thành' ? 'text-emerald-600' : 'text-amber-600'}`}>
                                      +{formatCurrency(r.calculatedRevenue)}
                                    </div>
                                  </div>
                                </div>
                              ))}
                            </div>
                          )}
                        </div>
                      </>
                    ) : (
                      <>
                        <h3 className="text-lg font-bold text-slate-800 mb-4 flex items-center gap-2">
                          <CalendarDaysIcon className="w-5 h-5 text-[#00C6DD]" />
                          Thống kê theo từng ngày
                        </h3>
                        
                        <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-4">
                          {dailyStats.map(stat => (
                            <div 
                              key={stat.day} 
                              onClick={() => {
                                if (stat.orders > 0) {
                                  setExpandedDay(expandedDay === stat.day ? null : stat.day);
                                }
                              }}
                              className={`p-4 rounded-2xl border transition-all ${
                                stat.orders > 0 
                                  ? 'bg-white border-[#00C6DD]/30 shadow-sm hover:shadow-md cursor-pointer' 
                                  : 'bg-slate-50 border-slate-100 opacity-60'
                              } flex flex-col gap-1 relative overflow-hidden`}
                            >
                              {stat.orders > 0 && expandedDay === stat.day && (
                                <div className="absolute inset-0 bg-[#00C6DD]/5 border-2 border-[#00C6DD] rounded-2xl pointer-events-none"></div>
                              )}
                              
                              <div className="flex justify-between items-start">
                                <div className="text-sm font-bold text-slate-500">
                                  Ngày {stat.day}/{currentMonth}
                                </div>
                                {stat.orders > 0 && (
                                  expandedDay === stat.day ? 
                                    <ChevronUpIcon className="w-4 h-4 text-[#00C6DD]" /> : 
                                    <ChevronDownIcon className="w-4 h-4 text-slate-400" />
                                )}
                              </div>
                              <div className={`text-xl font-bold mt-1 ${stat.orders > 0 ? 'text-[#00C6DD]' : 'text-slate-400'}`}>
                                {formatCurrency(stat.revenue)}
                              </div>
                              <div className="text-xs font-semibold text-slate-400 bg-slate-100 px-2 py-1 rounded-md self-start mt-1">
                                {stat.orders} đơn
                              </div>
                            </div>
                          ))}
                        </div>

                        {/* Expanded Daily Details */}
                        <AnimatePresence>
                          {expandedDay && (
                            <motion.div
                              initial={{ opacity: 0, height: 0 }}
                              animate={{ opacity: 1, height: 'auto' }}
                              exit={{ opacity: 0, height: 0 }}
                              className="overflow-hidden mt-6"
                            >
                              <div className="bg-slate-50 rounded-2xl border border-slate-200 p-5">
                                <h4 className="font-bold text-slate-800 mb-4">Chi tiết ngày {expandedDay}/{currentMonth}</h4>
                                <div className="space-y-3">
                                  {dailyStats.find(s => s.day === expandedDay)?.items.map(r => (
                                    <div key={r.id} className="flex justify-between items-center p-3 bg-white border border-slate-100 rounded-xl shadow-sm">
                                      <div>
                                        <div className="font-bold text-sm text-slate-700">{r.vehicle?.brand} {r.vehicle?.model}</div>
                                        <div className="text-xs text-slate-500 flex items-center gap-2 mt-0.5">
                                          {formatDate(r.startTime).split(' ')[0]} 
                                          <span className="w-1 h-1 bg-slate-300 rounded-full"></span>
                                          <span className={`${r.revenueType === 'Hoàn thành' ? 'text-emerald-600' : 'text-amber-600'}`}>
                                            {r.revenueType}
                                          </span>
                                        </div>
                                      </div>
                                      <div className={`font-bold ${r.revenueType === 'Hoàn thành' ? 'text-emerald-600' : 'text-amber-600'}`}>
                                        +{formatCurrency(r.calculatedRevenue)}
                                      </div>
                                    </div>
                                  ))}
                                </div>
                              </div>
                            </motion.div>
                          )}
                        </AnimatePresence>
                      </>
                    )}

                  </div>
                )}
              </div>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
