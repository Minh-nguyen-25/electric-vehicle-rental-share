import React, { useState, useEffect } from 'react';
import { XMarkIcon, CheckCircleIcon, ExclamationCircleIcon } from '@heroicons/react/24/outline';
import { confirmPaymentApi } from '../services/api';
import { motion, AnimatePresence } from 'framer-motion';

export default function RentalConfirmModal({ isOpen, onClose, notification }) {
  const [orderCode, setOrderCode] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(false);

  useEffect(() => {
    if (isOpen) {
      setOrderCode('');
      setError(null);
      setSuccess(false);
    }
  }, [isOpen]);

  if (!isOpen || !notification) return null;

  const handleConfirm = async () => {
    if (!orderCode.trim()) {
      setError('Vui lòng nhập mã đơn hàng');
      return;
    }

    setLoading(true);
    setError(null);
    try {
      await confirmPaymentApi(notification.referenceId, orderCode.trim().toUpperCase());
      setSuccess(true);
      setTimeout(() => {
        onClose();
      }, 2000);
    } catch (err) {
      setError(err.message || 'Xác nhận thất bại. Vui lòng kiểm tra lại mã.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <AnimatePresence>
      <div className="fixed inset-0 z-[100] flex items-center justify-center p-4 sm:p-0">
        <motion.div 
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={onClose} 
          className="absolute inset-0 bg-slate-900/60 backdrop-blur-sm transition-opacity"
        />
        
        <motion.div
          initial={{ opacity: 0, scale: 0.95, y: 20 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.95, y: 20 }}
          transition={{ duration: 0.3, ease: "easeOut" }}
          className="bg-white rounded-3xl shadow-2xl w-full max-w-md relative z-10 overflow-hidden border border-slate-100"
        >
          {/* Header */}
          <div className="px-6 py-4 border-b border-slate-100 flex justify-between items-center bg-slate-50">
            <h2 className="text-xl font-bold text-slate-800">Xác nhận thanh toán</h2>
            <button 
              onClick={onClose}
              className="p-2 text-slate-400 hover:text-slate-600 hover:bg-slate-200/50 rounded-full transition-colors"
            >
              <XMarkIcon className="w-6 h-6" />
            </button>
          </div>

          {/* Body */}
          <div className="p-6">
            {!success ? (
              <>
                <div className="mb-6">
                  <h3 className="font-semibold text-slate-700 mb-2">{notification.title}</h3>
                  <p className="text-sm text-slate-500 bg-blue-50 p-3 rounded-lg border border-blue-100">
                    {notification.message}
                  </p>
                </div>
                
                <div className="space-y-4">
                  <label className="block text-sm font-medium text-slate-700">
                    Nhập mã đơn hàng từ nội dung chuyển khoản:
                  </label>
                  <input 
                    type="text" 
                    value={orderCode}
                    onChange={(e) => setOrderCode(e.target.value.toUpperCase())}
                    placeholder="VD: 414A0E5C"
                    className="w-full px-4 py-3 border border-slate-200 rounded-xl focus:ring-2 focus:ring-[#00C6DD] focus:border-[#00C6DD] transition-all uppercase font-mono text-center text-lg tracking-widest bg-slate-50"
                  />
                  {error && (
                    <div className="flex items-center gap-2 text-red-500 text-sm mt-2">
                      <ExclamationCircleIcon className="w-5 h-5 shrink-0" />
                      <span>{error}</span>
                    </div>
                  )}
                  
                  <button 
                    onClick={handleConfirm}
                    disabled={loading}
                    className={`w-full py-3.5 rounded-xl text-white font-bold transition-all shadow-md mt-6 ${loading ? 'bg-slate-400 cursor-not-allowed' : 'bg-[#00C6DD] hover:bg-[#00B4D8] hover:shadow-lg'}`}
                  >
                    {loading ? 'Đang xác minh...' : 'Xác nhận đơn hàng'}
                  </button>
                </div>
              </>
            ) : (
              <div className="text-center py-8">
                <CheckCircleIcon className="w-20 h-20 text-green-500 mx-auto mb-4" />
                <h3 className="text-2xl font-bold text-slate-800 mb-2">Xác nhận thành công!</h3>
                <p className="text-slate-500">Đơn thuê xe đã được duyệt.</p>
              </div>
            )}
          </div>
        </motion.div>
      </div>
    </AnimatePresence>
  );
}
