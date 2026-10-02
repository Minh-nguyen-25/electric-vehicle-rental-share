import React from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { XMarkIcon, PencilSquareIcon, ClockIcon, MapIcon } from '@heroicons/react/24/outline';

export default function OwnerVehicleActionsModal({ isOpen, onClose, vehicle, onEdit, onHistory }) {
  if (!vehicle) return null;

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
            className="relative w-full max-w-md bg-white rounded-3xl shadow-2xl overflow-hidden flex flex-col"
          >
            {/* Header */}
            <div className="p-6 border-b border-slate-100 bg-slate-50/50 flex justify-between items-start">
              <div>
                <h2 className="text-xl font-bold text-slate-900">{vehicle.brand} {vehicle.model}</h2>
                <p className="text-sm text-slate-500 mt-1">BKS: {vehicle.plateNumber}</p>
              </div>
              <button 
                onClick={onClose}
                className="p-2 hover:bg-slate-200 rounded-full transition-colors"
              >
                <XMarkIcon className="w-6 h-6 text-slate-500" />
              </button>
            </div>

            {/* Action Buttons */}
            <div className="p-6 flex flex-col gap-4">
              <button
                onClick={() => { onClose(); onEdit(vehicle); }}
                className="w-full flex items-center gap-4 p-4 rounded-2xl border border-slate-200 hover:border-[#00C6DD] hover:bg-[#00C6DD]/5 transition-all text-left group"
              >
                <div className="w-12 h-12 rounded-full bg-slate-100 group-hover:bg-white flex items-center justify-center shrink-0">
                  <PencilSquareIcon className="w-6 h-6 text-slate-600 group-hover:text-[#00C6DD]" />
                </div>
                <div>
                  <h3 className="font-bold text-slate-900">Chỉnh sửa thông tin</h3>
                  <p className="text-xs text-slate-500">Cập nhật hình ảnh, giá thuê và mô tả</p>
                </div>
              </button>

              <button
                onClick={() => { onClose(); onHistory(vehicle); }}
                className="w-full flex items-center gap-4 p-4 rounded-2xl border border-slate-200 hover:border-purple-500 hover:bg-purple-50 transition-all text-left group"
              >
                <div className="w-12 h-12 rounded-full bg-slate-100 group-hover:bg-white flex items-center justify-center shrink-0">
                  <ClockIcon className="w-6 h-6 text-slate-600 group-hover:text-purple-600" />
                </div>
                <div>
                  <h3 className="font-bold text-slate-900">Lịch sử thuê xe</h3>
                  <p className="text-xs text-slate-500">Xem danh sách khách hàng đã thuê</p>
                </div>
              </button>

              <button
                onClick={() => {
                  window.dispatchEvent(new CustomEvent('OPEN_TRACKING', { detail: { vehicleId: vehicle.id } }));
                  onClose();
                }}
                className="w-full flex items-center gap-4 p-4 rounded-2xl border border-slate-200 hover:border-green-500 hover:bg-green-50 transition-all text-left group"
              >
                <div className="w-12 h-12 rounded-full bg-slate-100 group-hover:bg-white flex items-center justify-center shrink-0">
                  <MapIcon className="w-6 h-6 text-slate-600 group-hover:text-green-600" />
                </div>
                <div>
                  <h3 className="font-bold text-slate-900">Theo dõi lộ trình</h3>
                  <p className="text-xs text-slate-500">Định vị và xem hành trình di chuyển</p>
                </div>
              </button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
