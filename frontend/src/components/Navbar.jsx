import React, { useState, useEffect, useRef, Suspense, lazy } from 'react';
import { useAuth } from '../context/AuthContext';
import AuthModal from './AuthModal';
import ProfileModal from './ProfileModal';
import OwnerApplicationModal from './OwnerApplicationModal';
import RentalConfirmModal from './RentalConfirmModal';
import VehicleDetailsModal from './VehicleDetailsModal';
import { UserCircleIcon, ArrowRightOnRectangleIcon, BellIcon, CheckCircleIcon } from '@heroicons/react/24/outline';
import { getNotificationsApi, getUnreadNotificationsCountApi, markNotificationReadApi, markAllNotificationsReadApi, getRentalByIdApi } from '../services/api';
import ReviewsListModal from './ReviewsListModal';
import CommissionPaymentModal from './CommissionPaymentModal';

// Lazy load để Leaflet không chạy khi app khởi động (tránh crash toàn bộ trang)
const VehicleTrackingModal = lazy(() => import('./VehicleTrackingModal'));

export default function Navbar() {
  const { user, logout, isAuthModalOpen, openAuthModal, closeAuthModal } = useAuth();
  const [isProfileModalOpen, setIsProfileModalOpen] = useState(false);
  const [isOwnerApplyOpen, setIsOwnerApplyOpen] = useState(false);
  const [isTrackingOpen, setIsTrackingOpen] = useState(false);
  const [trackVehicleId, setTrackVehicleId] = useState(null);
  const [viewVehicleId, setViewVehicleId] = useState(null);
  const [viewPendingRental, setViewPendingRental] = useState(null);
  const [isOwnerReviewsOpen, setIsOwnerReviewsOpen] = useState(false);
  const [commissionInvoiceId, setCommissionInvoiceId] = useState(null);

  // Notifications State
  const [isNotifOpen, setIsNotifOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const notifRef = useRef(null);

  useEffect(() => {
    const handleOpenOwnerReviews = () => {
      setIsOwnerReviewsOpen(true);
    };
    window.addEventListener('OPEN_OWNER_REVIEWS', handleOpenOwnerReviews);
    return () => window.removeEventListener('OPEN_OWNER_REVIEWS', handleOpenOwnerReviews);
  }, []);

  useEffect(() => {
    if (user) {
      fetchNotifications();
    }
  }, [user]);

  useEffect(() => {
    const handleClickOutside = (event) => {
      if (notifRef.current && !notifRef.current.contains(event.target)) {
        setIsNotifOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // Listen for custom event to open tracking modal for a specific vehicle
  useEffect(() => {
    const handleOpenTracking = (e) => {
      const { vehicleId } = e.detail || {};
      setTrackVehicleId(vehicleId || null);
      setIsTrackingOpen(true);
    };
    window.addEventListener('OPEN_TRACKING', handleOpenTracking);
    return () => window.removeEventListener('OPEN_TRACKING', handleOpenTracking);
  }, []);

  const [selectedNotif, setSelectedNotif] = useState(null);
  const [isRentalConfirmOpen, setIsRentalConfirmOpen] = useState(false);

  const fetchNotifications = async () => {
    try {
      const [notifsRes, countRes] = await Promise.all([
        getNotificationsApi(),
        getUnreadNotificationsCountApi()
      ]);
      if (notifsRes?.success) setNotifications(notifsRes.data);
      if (countRes?.success) setUnreadCount(countRes.data);
    } catch (err) {
      console.error('Failed to fetch notifications', err);
    }
  };

  const handleRead = async (notif) => {
    try {
      if (!notif.read) {
        await markNotificationReadApi(notif.id);
        fetchNotifications();
      }
      if (notif.type === 'RENTAL_CONFIRMATION') {
        setSelectedNotif(notif);
        setIsRentalConfirmOpen(true);
        setIsNotifOpen(false); // Close dropdown
      }
    } catch (err) {
      console.error(err);
    }
  };

  const handleViewRentalDetails = async (e, notif) => {
    e.stopPropagation();
    try {
      if (!notif.read) {
        await markNotificationReadApi(notif.id);
        fetchNotifications();
      }
      
      if (notif.type === 'THEFT_ALERT') {
        setTrackVehicleId(notif.referenceId);
        setIsTrackingOpen(true);
        setIsNotifOpen(false);
        return;
      }

      const res = await getRentalByIdApi(notif.referenceId);
      if (res?.success && res.data) {
        setViewPendingRental(res.data);
        setViewVehicleId(res.data.vehicleId);
        setIsNotifOpen(false);
      }
    } catch (err) {
      console.error("Failed to fetch rental details", err);
    }
  };

  const handleReadAll = async () => {
    try {
      await markAllNotificationsReadApi();
      fetchNotifications();
    } catch (err) {
      console.error(err);
    }
  };

  return (
    <>
      <header className="fixed w-full z-40 top-0 py-6 px-6 bg-white/90 backdrop-blur-lg shadow-sm border-b border-slate-200/60 border-t-[4px] border-t-[#00C6DD] transition-all duration-300">
        <nav aria-label="Main Navigation" className="max-w-5xl mx-auto flex items-center justify-between">
          
          {/* Logo with Wave */}
          <a href="/" className="flex flex-col items-center justify-center relative group cursor-pointer focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40 rounded-md" aria-label="Home - EV RENT VIETNAM">
            <div className="text-6xl font-black tracking-tighter bg-gradient-to-r from-[#00E5FF] via-[#00B4D8] to-[#9B00DD] bg-clip-text text-transparent flex items-center">
              EV RENT
            </div>
            <div className="text-[20px] tracking-[0.3em] text-slate-500 mt-1" aria-hidden="true">VIETNAM</div>
            {/* Decorative swoosh under logo */}
            <div className="absolute -bottom-4 left-0 w-full h-[20px] border-b-4 border-[#00C6DD] rounded-[100%] opacity-40 pointer-events-none" style={{ clipPath: 'polygon(0 50%, 100% 50%, 100% 100%, 0 100%)' }} aria-hidden="true"></div>
            <div className="absolute -bottom-[18px] left-[10%] w-[80%] h-[20px] border-b-4 border-[#9B00DD] rounded-[100%] opacity-20 pointer-events-none" style={{ clipPath: 'polygon(0 50%, 100% 50%, 100% 100%, 0 100%)' }} aria-hidden="true"></div>
          </a>


          {/* User / CTA Button */}
          <div className="flex items-center relative">
            {user ? (
              <div className="flex items-center gap-3">
                {/* Notification Bell */}
                <div className="relative" ref={notifRef}>
                  <button 
                    type="button"
                    onClick={() => setIsNotifOpen(!isNotifOpen)}
                    className="relative flex items-center justify-center w-10 h-10 bg-white/60 backdrop-blur-md border border-slate-100 rounded-full shadow-[0_4px_20px_rgba(0,0,0,0.05)] hover:bg-slate-50 transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-[#00C6DD]/40"
                    title="Thông báo"
                  >
                    <BellIcon className="w-5 h-5 text-slate-700" />
                    {unreadCount > 0 && (
                      <span className="absolute top-0 right-0 w-4 h-4 bg-red-500 text-white text-[10px] font-bold flex items-center justify-center rounded-full border-2 border-white">
                        {unreadCount > 9 ? '9+' : unreadCount}
                      </span>
                    )}
                  </button>

                  {/* Notification Dropdown */}
                  {isNotifOpen && (
                    <div className="absolute right-0 mt-3 w-80 bg-white rounded-2xl shadow-[0_10px_40px_rgba(0,0,0,0.1)] border border-slate-100 overflow-hidden z-50">
                      <div className="p-4 border-b border-slate-100 flex justify-between items-center bg-slate-50/50">
                        <h3 className="font-bold text-slate-900">Thông báo</h3>
                        {unreadCount > 0 && (
                          <button onClick={handleReadAll} className="text-xs text-[#00C6DD] hover:text-[#00B4D8] font-medium transition-colors">
                            Đánh dấu đã đọc
                          </button>
                        )}
                      </div>
                      <div className="max-h-[400px] overflow-y-auto">
                        {notifications.length === 0 ? (
                          <div className="p-8 text-center text-slate-500 text-sm">
                            Bạn chưa có thông báo nào.
                          </div>
                        ) : (
                          notifications.map(notif => (
                            <div 
                              key={notif.id} 
                              onClick={() => handleRead(notif)}
                              className={`p-4 border-b border-slate-50 transition-colors cursor-pointer ${!notif.read ? 'bg-[#00C6DD]/5 hover:bg-[#00C6DD]/10' : 'hover:bg-slate-50'}`}
                            >
                              <div className="flex justify-between items-start mb-1">
                                <h4 className={`text-sm font-semibold ${!notif.read ? 'text-slate-900' : 'text-slate-700'}`}>
                                  {notif.title}
                                </h4>
                                {!notif.read && <span className="w-2 h-2 bg-[#00C6DD] rounded-full shrink-0 mt-1.5"></span>}
                              </div>
                              <p className={`text-xs ${!notif.read ? 'text-slate-700' : 'text-slate-500'} line-clamp-3 mb-2`}>
                                {notif.message}
                              </p>
                              <div className="flex items-center justify-between mt-2">
                                <p className="text-[10px] text-slate-400 font-medium">
                                  {new Date(notif.createdAt).toLocaleString('vi-VN')}
                                </p>
                                {notif.referenceId && (
                                  <button
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      handleRead(notif);
                                      if (notif.type === 'COMMISSION_INVOICE') {
                                        setCommissionInvoiceId(notif.referenceId);
                                      } else {
                                        handleViewRentalDetails(e, notif);
                                      }
                                      setIsNotifOpen(false);
                                    }}
                                    className="text-xs px-3 py-1 bg-[#00C6DD]/10 text-[#00C6DD] font-semibold rounded-full hover:bg-[#00C6DD]/20 transition-colors"
                                  >
                                    Xem chi tiết
                                  </button>
                                )}
                              </div>
                            </div>
                          ))
                        )}
                      </div>
                    </div>
                  )}
                </div>


                {user?.role === 'USER' && (
                  <button
                    onClick={() => setIsOwnerApplyOpen(true)}
                    className="hidden md:flex items-center gap-2 text-slate-900 text-sm font-bold bg-white/60 backdrop-blur-md border border-white px-5 py-2.5 rounded-full shadow-[0_4px_20px_rgba(0,0,0,0.05)] hover:bg-white transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-[#00C6DD]/40"
                    title="Đăng ký làm chủ xe"
                  >
                    Cho thuê xe
                  </button>
                )}

                {user?.role !== 'OWNER' && (
                  <button 
                    onClick={() => {
                      window.dispatchEvent(new CustomEvent('OPEN_RENTAL_HISTORY'));
                    }}
                    className="flex items-center gap-2 text-slate-900 text-sm font-bold bg-white/60 backdrop-blur-md border border-white px-5 py-2.5 rounded-full shadow-[0_4px_20px_rgba(0,0,0,0.05)] hover:bg-white transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-[#00C6DD]/40"
                    title="Lịch sử chuyến đi"
                  >
                    <CheckCircleIcon className="w-5 h-5 text-[#00C6DD]" />
                    <span className="hidden md:inline">Lịch sử</span>
                  </button>
                )}

                <button 
                  onClick={() => setIsProfileModalOpen(true)}
                  className="flex items-center gap-2 text-slate-900 text-sm font-bold bg-white/60 backdrop-blur-md border border-white px-5 py-2.5 rounded-full shadow-[0_4px_20px_rgba(0,0,0,0.05)] hover:bg-white transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-[#00C6DD]/40"
                  title="Quản lý hồ sơ"
                >
                  <UserCircleIcon className="w-5 h-5 text-[#00C6DD]" />
                  <span>{user.name || user.fullName}</span>
                  {user?.role === 'ADMIN' && (
                    <span className="px-2 py-0.5 rounded-full text-xs bg-blue-100 text-blue-700 font-medium ml-1">Admin</span>
                  )}

                </button>

                <button 
                  onClick={logout}
                  className="flex items-center justify-center w-10 h-10 bg-white/60 backdrop-blur-md border border-red-100 rounded-full shadow-[0_4px_20px_rgba(0,0,0,0.05)] hover:bg-red-50 text-red-500 hover:text-red-600 transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-red-500/40"
                  title="Đăng xuất"
                >
                  <ArrowRightOnRectangleIcon className="w-5 h-5" />
                </button>
              </div>
            ) : (
              <button 
                type="button" 
                onClick={() => openAuthModal()}
                className="btn-book-now text-slate-900 text-sm font-medium px-8 py-2.5 rounded-full hover:scale-105 transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40"
              >
                Đăng Nhập
              </button>
            )}
          </div>

        </nav>
      </header>

      {/* Auth Modal Component */}
      <AuthModal 
        isOpen={isAuthModalOpen} 
        onClose={() => closeAuthModal()} 
        onForceProfile={() => setIsProfileModalOpen(true)}
        onOwnerApply={() => setIsOwnerApplyOpen(true)}
      />

      {/* Profile Modal Component */}
      <ProfileModal isOpen={isProfileModalOpen} onClose={() => setIsProfileModalOpen(false)} />
      <OwnerApplicationModal isOpen={isOwnerApplyOpen} onClose={() => setIsOwnerApplyOpen(false)} />

      {/* Rental Confirm Modal */}
      <RentalConfirmModal 
        isOpen={isRentalConfirmOpen} 
        onClose={() => setIsRentalConfirmOpen(false)} 
        notification={selectedNotif}
      />

      {/* Vehicle Details Modal from Notification */}
      <VehicleDetailsModal
        isOpen={!!viewVehicleId}
        onClose={() => {
          setViewVehicleId(null);
          setViewPendingRental(null);
        }}
        vehicleId={viewVehicleId}
        pendingRental={viewPendingRental}
        onBookingComplete={() => window.location.reload()}
      />

      {/* Vehicle Tracking Realtime Modal - lazy loaded để không crash app */}
      <Suspense fallback={null}>
        <VehicleTrackingModal
          isOpen={isTrackingOpen}
          targetVehicleId={trackVehicleId}
          onClose={() => {
            setIsTrackingOpen(false);
            setTrackVehicleId(null);
          }}
        />
      </Suspense>

      {isOwnerReviewsOpen && (
        <ReviewsListModal isOpen={isOwnerReviewsOpen} onClose={() => setIsOwnerReviewsOpen(false)} ownerId={user?.id} />
      )}

      {commissionInvoiceId && (
        <CommissionPaymentModal 
          isOpen={true} 
          onClose={() => setCommissionInvoiceId(null)} 
          invoiceId={commissionInvoiceId} 
        />
      )}
    </>
  );
}
