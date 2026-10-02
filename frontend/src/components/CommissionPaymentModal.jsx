import React, { useState, useEffect } from 'react';
import { XMarkIcon, QrCodeIcon, BanknotesIcon, CheckCircleIcon, DocumentTextIcon } from '@heroicons/react/24/outline';
import { getCommissionDetailsApi } from '../services/api';

export default function CommissionPaymentModal({ isOpen, onClose, invoiceId }) {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [invoiceData, setInvoiceData] = useState(null);
  const [showSuccessOverlay, setShowSuccessOverlay] = useState(false);

  useEffect(() => {
    if (isOpen && invoiceId) {
      setLoading(true);
      getCommissionDetailsApi(invoiceId)
        .then(res => {
          if (res.success) {
            setInvoiceData(res.data);
            if (res.data.invoice.status === 'PAID') {
              // If it's already paid when we open
              setShowSuccessOverlay(true);
              setTimeout(() => {
                setShowSuccessOverlay(false);
                onClose();
                window.location.reload();
              }, 3000);
            }
          } else {
            setError(res.message);
          }
        })
        .catch(err => setError(err.message))
        .finally(() => setLoading(false));
    }
  }, [isOpen, invoiceId, onClose]);

  // Polling for status update
  useEffect(() => {
    let interval;
    if (isOpen && invoiceData && invoiceData.invoice.status !== 'PAID') {
      interval = setInterval(() => {
        getCommissionDetailsApi(invoiceId).then(res => {
          if (res.success && res.data.invoice.status === 'PAID') {
            setInvoiceData(res.data);
            setShowSuccessOverlay(true);
            setTimeout(() => {
              setShowSuccessOverlay(false);
              onClose();
              window.location.reload();
            }, 3000);
          }
        });
      }, 3000);
    }
    return () => clearInterval(interval);
  }, [isOpen, invoiceData, invoiceId, onClose]);

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 backdrop-blur-sm px-4">
      <div 
        className="bg-white rounded-3xl w-full max-w-md shadow-2xl relative overflow-hidden flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-6 py-4 border-b border-slate-100 flex items-center justify-between bg-slate-50">
          <h2 className="text-xl font-bold text-slate-800 flex items-center gap-2">
            <BanknotesIcon className="w-6 h-6 text-[#00C6DD]" />
            Thanh Toán Hoa Hồng
          </h2>
          <button 
            onClick={onClose}
            className="p-2 bg-white text-slate-400 hover:text-slate-600 hover:bg-slate-100 rounded-full transition-colors"
          >
            <XMarkIcon className="w-5 h-5" />
          </button>
        </div>

        {/* Content */}
        <div className="p-6">
          {loading ? (
            <div className="flex flex-col items-center justify-center py-10 space-y-4">
              <div className="w-8 h-8 border-4 border-[#00C6DD] border-t-transparent rounded-full animate-spin"></div>
              <p className="text-sm text-slate-500 font-medium animate-pulse">Đang tải thông tin...</p>
            </div>
          ) : error ? (
            <div className="p-4 bg-red-50 text-red-600 rounded-2xl text-center text-sm">
              {error}
            </div>
          ) : invoiceData ? (
            <div className="space-y-6">
              
              {/* Invoice Info */}
              <div className="bg-slate-50 p-4 rounded-2xl border border-slate-100 space-y-3">
                <div className="flex justify-between items-center text-sm">
                  <span className="text-slate-500">Doanh thu (Tháng {invoiceData.invoice.month}/{invoiceData.invoice.year})</span>
                  <span className="font-semibold text-slate-700">{new Intl.NumberFormat('vi-VN').format(invoiceData.invoice.totalRevenue)}đ</span>
                </div>
                <div className="flex justify-between items-center text-sm">
                  <span className="text-slate-500">Tỷ lệ phí duy trì</span>
                  <span className="font-semibold text-slate-700">15%</span>
                </div>
                <div className="pt-3 border-t border-slate-200 flex justify-between items-center">
                  <span className="font-bold text-slate-700">Số tiền cần thanh toán</span>
                  <span className="text-xl font-black text-[#00C6DD]">{new Intl.NumberFormat('vi-VN').format(invoiceData.invoice.commissionAmount)}đ</span>
                </div>
                
                {invoiceData.invoice.status === 'PAID' && (
                  <div className="mt-3 flex items-center justify-center gap-2 text-green-600 bg-green-50 p-2 rounded-xl text-sm font-semibold border border-green-100">
                    <CheckCircleIcon className="w-5 h-5" />
                    Đã thanh toán
                  </div>
                )}
              </div>

              {/* QR Code section */}
              {invoiceData.invoice.status !== 'PAID' && invoiceData.payOS ? (
                <div className="flex flex-col items-center">
                  <p className="text-sm text-slate-500 mb-3 text-center">Quét mã QR qua PayOS để thanh toán tự động</p>
                  <div className="bg-white p-3 rounded-2xl shadow-sm border border-slate-200 inline-block mb-4">
                    <img 
                      src={`https://api.qrserver.com/v1/create-qr-code/?size=400x400&data=${encodeURIComponent(invoiceData.payOS.qrCode)}`}
                      alt="PayOS QR"
                      className="w-48 h-48 object-contain"
                    />
                  </div>
                  
                  <div className="w-full text-sm text-slate-600 space-y-2 bg-blue-50/50 p-4 rounded-xl border border-blue-100/50">
                    <div className="flex justify-between items-center">
                      <span className="text-slate-500">Mã đơn hàng</span>
                      <span className="font-bold text-slate-800 bg-white px-2 py-1 rounded border border-slate-200">{invoiceData.payOS.orderCode}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-slate-500">Ngân hàng thụ hưởng</span>
                      <span className="font-medium text-slate-800">{invoiceData.payOS.bin}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-slate-500">Số tài khoản</span>
                      <span className="font-bold text-[#00C6DD]">{invoiceData.payOS.accountNumber}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-slate-500">Chủ tài khoản</span>
                      <span className="font-medium text-slate-800 uppercase">{invoiceData.payOS.accountName}</span>
                    </div>
                  </div>
                  
                  <a href={invoiceData.payOS.checkoutUrl} target="_blank" rel="noreferrer" className="mt-4 w-full bg-slate-900 text-white font-semibold py-3 rounded-xl hover:bg-slate-800 transition-colors flex items-center justify-center gap-2">
                    <QrCodeIcon className="w-5 h-5" />
                    Đến trang thanh toán PayOS
                  </a>
                </div>
              ) : invoiceData.invoice.status !== 'PAID' ? (
                <div className="p-4 bg-yellow-50 text-yellow-700 rounded-2xl text-center text-sm border border-yellow-100">
                  {invoiceData.payOSError || "Admin chưa thiết lập phương thức thanh toán."}
                </div>
              ) : null}
            </div>
          ) : null}
        </div>
      </div>

      {/* Success Overlay */}
      {showSuccessOverlay && (
        <div className="fixed inset-0 z-[200] flex items-center justify-center bg-black/80 backdrop-blur-md animate-in fade-in duration-300">
          <div className="bg-white rounded-3xl p-8 max-w-sm w-full mx-4 shadow-2xl flex flex-col items-center text-center transform scale-100 animate-in zoom-in-95 duration-500">
            <div className="w-24 h-24 bg-green-100 rounded-full flex items-center justify-center mb-6">
              <CheckCircleIcon className="w-16 h-16 text-green-500 animate-bounce" />
            </div>
            <h2 className="text-3xl font-black text-slate-800 mb-2">Thanh toán thành công</h2>
            <p className="text-slate-600 mb-2 text-lg">Hệ thống đã nhận được phí duy trì.</p>
            <p className="text-sm text-slate-400">Đang quay lại màn hình chính...</p>
          </div>
        </div>
      )}
    </div>
  );
}
