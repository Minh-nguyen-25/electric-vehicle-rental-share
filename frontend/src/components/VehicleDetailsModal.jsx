import React, { useState, useEffect, useMemo } from 'react';
import { XMarkIcon, CalendarDaysIcon, MapPinIcon, CurrencyDollarIcon, BanknotesIcon, ShieldCheckIcon, ChevronLeftIcon, ChevronRightIcon, BuildingStorefrontIcon, CheckCircleIcon } from '@heroicons/react/24/outline';
import { getVehicleByIdApi, createRentalApi, paymentDoneApi, updateRentalApi, cancelRentalApi, returnRentalApi } from '../services/api';
import 'leaflet/dist/leaflet.css';
import L from 'leaflet';
import { MapContainer, TileLayer, Marker } from 'react-leaflet';
import { useAuth } from '../context/AuthContext';
import OwnerProfileModal from './OwnerProfileModal';
import CustomDateTimePicker from './CustomDateTimePicker';
import heroCarImg from '../assets/hero_car.jpg';
import NavigationModal from './NavigationModal';

// Fix Leaflet marker icon issue in React
delete L.Icon.Default.prototype._getIconUrl;
L.Icon.Default.mergeOptions({
  iconRetinaUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png',
  iconUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png',
  shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',
});

// Bank names map to support VietQR bin codes
const BANK_BINS = {
  "Vietcombank": "970436",
  "VietinBank": "970415",
  "BIDV": "970418",
  "Agribank": "970405",
  "Techcombank": "970407",
  "MB": "970422",
  "VPBank": "970432",
  "ACB": "970416",
  "Sacombank": "970403",
  "TPBank": "970423"
};

export default function VehicleDetailsModal({ isOpen, onClose, vehicleId, onBookingComplete, pendingRental }) {
  const { user, openAuthModal } = useAuth();
  
  const [vehicle, setVehicle] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // Image gallery state
  const [currentImageIndex, setCurrentImageIndex] = useState(0);
  
  // Owner modal state
  const [isOwnerModalOpen, setIsOwnerModalOpen] = useState(false);
  const [isNavOpen, setIsNavOpen] = useState(false);

  // Booking states - default to now and now + 1 hour
  const [startTime, setStartTime] = useState('');
  const [endTime, setEndTime] = useState('');
  
  // Payment states
  const [bookingLoading, setBookingLoading] = useState(false);
  const [rentalResult, setRentalResult] = useState(null); // { id, totalAmount, ... }
  const [editMode, setEditMode] = useState(null); // 'start' | 'end' | null
  const [minDateTime, setMinDateTime] = useState('');

  const [bookedSlots, setBookedSlots] = useState([]);

  useEffect(() => {
    if (isOpen && vehicleId) {
      fetchVehicleDetails();
      
      if (pendingRental) {
        setStartTime(pendingRental.startTime.slice(0, 16));
        setEndTime(pendingRental.endTime.slice(0, 16));
      } else {
        const now = new Date();
        const later = new Date(now.getTime() + 24 * 60 * 60 * 1000);
        
        const formatLocal = (d) => {
          const pad = (n) => n.toString().padStart(2, '0');
          return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
        };
        
        setStartTime(formatLocal(now));
        setEndTime(formatLocal(later));
        setMinDateTime(formatLocal(now));
      }

      setRentalResult(null);
      setError(null);
      setCurrentImageIndex(0);
      setIsOwnerModalOpen(false);
    }
  }, [isOpen, vehicleId]);

  const fetchVehicleDetails = async () => {
    setLoading(true);
    try {
      const [res, slotsRes] = await Promise.all([
        getVehicleByIdApi(vehicleId),
        import('../services/api').then(m => m.getBookedSlotsApi(vehicleId)).catch(() => ({ data: [] }))
      ]);
      if (res?.data) {
        setVehicle(res.data);
      }
      if (slotsRes?.data) {
        setBookedSlots(slotsRes.data);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải thông tin xe');
    } finally {
      setLoading(false);
    }
  };

  const handleClose = () => {
    if (rentalResult) {
      alert("Đã đặt xe và chờ xác nhận từ phía hộ kinh doanh");
      if (onBookingComplete) onBookingComplete();
    }
    setRentalResult(null);
    onClose();
  };

  const priceBreakdown = useMemo(() => {
    if (!startTime || !endTime || !vehicle) return { total: 0, text: '' };
    
    const start = new Date(startTime);
    const end = new Date(endTime);
    if (end <= start) return { total: 0, text: '' };
    
    const diffMs = end - start;
    const totalMinutes = Math.floor(diffMs / (1000 * 60));
    
    const days = Math.floor(totalMinutes / (24 * 60));
    const remainingMinutes = totalMinutes % (24 * 60);
    const hours = Math.floor(remainingMinutes / 60);

    const total = (days * vehicle.dailyRate) + (hours * vehicle.hourlyRate);

    const textParts = [];
    if (days > 0) textParts.push(`${days} ngày`);
    if (hours > 0 || days === 0) textParts.push(`${hours} giờ`);
    
    return { total, text: textParts.join(', ') };
  }, [startTime, endTime, vehicle]);

  const handleUpdateRental = async () => {
    setBookingLoading(true);
    setError(null);
    try {
      const payload = {
        startTime: startTime.length === 16 ? startTime + ':00' : startTime,
        endTime: endTime.length === 16 ? endTime + ':00' : endTime
      };
      await updateRentalApi(pendingRental.id, payload);
      alert('Đã cập nhật thông tin thuê xe!');
      if (onBookingComplete) onBookingComplete();
      onClose();
    } catch (err) {
      setError(err.message || 'Lỗi khi cập nhật đơn thuê');
    } finally {
      setBookingLoading(false);
    }
  };

  const handleReturnRental = async () => {
    // Tinh toan phi tra muon du kien de show confirm
    const now = new Date();
    const end = new Date(pendingRental.endTime);
    let lateFee = 0;
    if (now > end) {
      const lateMinutes = (now - end) / (1000 * 60);
      const lateHours = Math.ceil(lateMinutes / 60);
      lateFee = lateHours * (vehicle.hourlyRate * 1.5);
    }

    let confirmMsg = "Bạn có chắc chắn muốn kết thúc thuê và trả xe?";
    if (lateFee > 0) {
      confirmMsg = `Bạn đang trả xe muộn. Phí phạt dự kiến là ${lateFee.toLocaleString('vi-VN')} đ. Bạn có chắc chắn muốn kết thúc thuê và trả xe ngay lúc này?`;
    }

    if (!window.confirm(confirmMsg)) return;

    setBookingLoading(true);
    setError(null);
    try {
      await returnRentalApi(pendingRental.id);
      alert('Đã trả xe thành công!');
      if (onBookingComplete) onBookingComplete();
      onClose();
    } catch (err) {
      setError(err.message || 'Lỗi khi trả xe');
    } finally {
      setBookingLoading(false);
    }
  };

  const handleCancelRental = async () => {
    if (!window.confirm('Bạn có chắc chắn muốn huỷ đơn thuê này không?')) return;
    setBookingLoading(true);
    setError(null);
    try {
      await cancelRentalApi(pendingRental.id, 'Người dùng huỷ');
      alert('Đã huỷ đơn thuê thành công!');
      if (onBookingComplete) onBookingComplete();
      onClose();
    } catch (err) {
      setError(err.message || 'Lỗi khi huỷ đơn thuê');
    } finally {
      setBookingLoading(false);
    }
  };

  const handleBookVehicle = async () => {
    if (!user) {
      openAuthModal();
      onClose(); // Optional: close the details modal
      return;
    }
    if (user.role === 'OWNER' && vehicle.ownerId === user.id) {
      setError("Bạn không thể tự thuê xe của mình.");
      return;
    }
    if (priceBreakdown.total === 0) {
      setError("Vui lòng chọn thời gian hợp lệ.");
      return;
    }

    setBookingLoading(true);
    setError(null);

    try {
      const payload = {
        vehicleId: vehicle.id,
        // Giữ nguyên múi giờ Local của người dùng khi gửi
        startTime: startTime.length === 16 ? startTime + ':00' : startTime,
        endTime: endTime.length === 16 ? endTime + ':00' : endTime,
        pickupLocation: vehicle.pickupAddress || 'Tại cửa hàng',
        returnLocation: vehicle.pickupAddress || 'Tại cửa hàng'
      };

      const res = await createRentalApi(payload);
      if (res?.data?.rental) {
        setRentalResult(res.data.rental);
      } else if (res?.data) {
        // In case the response structure is different
        setRentalResult(res.data);
      }
    } catch (err) {
      setError(err.message || 'Đặt xe thất bại');
    } finally {
      setBookingLoading(false);
    }
  };

  const handlePaymentDone = async () => {
    try {
      if (rentalResult?.id) {
        await paymentDoneApi(rentalResult.id);
        alert("Đã gửi thông báo xác nhận thanh toán đến chủ xe. Vui lòng chờ xác nhận.");
        handleClose();
      }
    } catch (err) {
      alert("Lỗi: " + (err.message || "Không thể gửi thông báo"));
    }
  };

  const nextImage = () => {
    if (vehicle && vehicle.images) {
      setCurrentImageIndex((prev) => (prev + 1) % vehicle.images.length);
    }
  };

  const prevImage = () => {
    if (vehicle && vehicle.images) {
      setCurrentImageIndex((prev) => (prev === 0 ? vehicle.images.length - 1 : prev - 1));
    }
  };

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex justify-center bg-slate-900/60 backdrop-blur-md p-4 pt-28 pb-10 overflow-y-auto">
      <div className="m-auto bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.15)] w-full max-w-5xl overflow-hidden relative animate-fade-in-up transition-all duration-300">
        
        <button 
          onClick={handleClose}
          className="absolute top-4 right-4 w-10 h-10 flex items-center justify-center rounded-full bg-slate-100 hover:bg-slate-200 transition-colors z-20 text-slate-500 hover:text-slate-900 shadow-sm"
        >
          <XMarkIcon className="w-6 h-6" />
        </button>

        {loading ? (
          <div className="p-20 text-center text-slate-500 flex flex-col items-center">
            <div className="w-12 h-12 border-4 border-[#00C6DD] border-t-transparent rounded-full animate-spin mb-4"></div>
            <p>Đang tải thông tin xe...</p>
          </div>
        ) : error && !vehicle ? (
          <div className="p-20 text-center text-red-500 font-medium">
            <p>{error}</p>
          </div>
        ) : vehicle ? (
          <div className="flex flex-col h-full max-h-[85vh] overflow-y-auto custom-scrollbar bg-slate-50/50">
            
            {/* TOP FULL-WIDTH SECTION: Image Gallery */}
            <div className="w-full bg-slate-900 relative flex-shrink-0 flex items-center justify-center h-[500px]">
              {vehicle.images && vehicle.images.length > 0 ? (
                <>
                  <img 
                    src={vehicle.images[currentImageIndex]} 
                    alt={`${vehicle.brand} ${vehicle.model} - ${currentImageIndex + 1}`}
                    className="w-full h-full object-contain"
                  />
                  
                  {vehicle.images.length > 1 && (
                    <>
                      <button 
                        onClick={prevImage}
                        className="absolute left-6 w-12 h-12 flex items-center justify-center bg-white/20 hover:bg-white/40 backdrop-blur-md rounded-full text-white transition-all z-20"
                      >
                        <ChevronLeftIcon className="w-6 h-6" />
                      </button>
                      <button 
                        onClick={nextImage}
                        className="absolute right-6 w-12 h-12 flex items-center justify-center bg-white/20 hover:bg-white/40 backdrop-blur-md rounded-full text-white transition-all z-20"
                      >
                        <ChevronRightIcon className="w-6 h-6" />
                      </button>
                    </>
                  )}
                </>
              ) : (
                <img 
                  src={heroCarImg} 
                  alt="VinFast Electric SUV"
                  className="w-full h-full object-contain p-8"
                />
              )}
              
              <div className="absolute top-6 left-6 bg-white/90 backdrop-blur px-4 py-2 rounded-full text-sm font-bold text-slate-700 shadow-lg z-10 flex items-center gap-3">
                <span className={`w-3 h-3 rounded-full ${vehicle.status === 'AVAILABLE' ? 'bg-green-500' : vehicle.status === 'RENTED' ? 'bg-[#00C6DD]' : 'bg-yellow-400'}`}></span>
                {vehicle.status === 'AVAILABLE' ? 'Sẵn sàng' : vehicle.status === 'RENTED' ? 'Đang được thuê' : 'Đang bảo trì'}
              </div>
              
              {vehicle.images && vehicle.images.length > 1 && (
                <div className="absolute bottom-6 bg-black/60 backdrop-blur px-4 py-2 rounded-full text-sm font-bold text-white shadow-lg z-10">
                  {currentImageIndex + 1} / {vehicle.images.length}
                </div>
              )}
            </div>

            {/* BOTTOM SPLIT SECTION */}
            <div className="flex flex-col md:flex-row w-full flex-1">
              
              {/* LEFT COLUMN: Vehicle Info */}
              <div className="w-full md:w-[55%] border-r border-slate-200 p-8">
                <div className="flex justify-between items-start mb-3">
                  <h2 className="text-4xl font-bold text-slate-900">{vehicle.brand} {vehicle.model}</h2>
                  {vehicle.owner && (
                    <button 
                      onClick={() => setIsOwnerModalOpen(true)}
                      className="bg-slate-100 hover:bg-slate-200 text-slate-700 px-4 py-2 rounded-full text-sm font-bold shadow-sm transition-colors flex items-center gap-2 flex-shrink-0"
                    >
                      <BuildingStorefrontIcon className="w-4 h-4 text-[#00C6DD]" />
                      {vehicle.owner.companyName || vehicle.owner.fullName}
                    </button>
                  )}
                </div>
                
                <div className="flex gap-4 mb-8">
                  <span className="bg-[#00C6DD]/10 text-[#008ba3] px-3 py-1 rounded-lg text-sm font-semibold">{vehicle.year}</span>
                  <span className="bg-slate-100 text-slate-700 px-3 py-1 rounded-lg text-sm font-semibold">{vehicle.seats} Chỗ ngồi</span>
                  <span className="bg-slate-100 text-slate-700 px-3 py-1 rounded-lg text-sm font-semibold">{vehicle.vehicleType}</span>
                </div>

                <div className="grid grid-cols-2 gap-4 mb-8">
                  <div className="bg-white p-4 rounded-2xl border border-slate-100 shadow-sm">
                    <p className="text-xs text-slate-500 font-semibold mb-1">Giá thuê 1 Giờ</p>
                    <p className="text-lg font-bold text-slate-900">{vehicle.hourlyRate?.toLocaleString('vi-VN')} đ</p>
                  </div>
                  <div className="bg-white p-4 rounded-2xl border border-slate-100 shadow-sm">
                    <p className="text-xs text-slate-500 font-semibold mb-1">Giá thuê 1 Ngày</p>
                    <p className="text-lg font-bold text-[#00C6DD]">{vehicle.dailyRate?.toLocaleString('vi-VN')} đ</p>
                  </div>
                </div>
                
                <h3 className="text-lg font-bold text-slate-900 mb-3">Tình trạng xe</h3>
                <div className="bg-orange-50 text-orange-800 p-4 rounded-2xl text-sm leading-relaxed mb-8 border border-orange-100">
                  {vehicle.conditionNotes}
                </div>

                <h3 className="text-lg font-bold text-slate-900 mb-3 flex items-center gap-2">
                  <MapPinIcon className="w-5 h-5 text-red-500" /> Vị trí nhận xe
                </h3>
                <p className="text-slate-600 font-medium mb-3">{vehicle.pickupAddress}</p>
                {vehicle.currentLat && vehicle.currentLng && (
                  <div className="flex flex-col gap-3">
                    <div className="h-[300px] w-full rounded-2xl overflow-hidden border border-slate-200 z-0 shadow-inner">
                      <MapContainer center={[vehicle.currentLat, vehicle.currentLng]} zoom={15} style={{ height: '100%', width: '100%' }}>
                        <TileLayer
                          attribution='&copy; OpenStreetMap'
                          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                        />
                        <Marker position={[vehicle.currentLat, vehicle.currentLng]} />
                      </MapContainer>
                    </div>
                    {pendingRental && (pendingRental.status === 'APPROVED' || pendingRental.status === 'ACTIVE') && (
                      <button 
                        onClick={() => setIsNavOpen(true)}
                        className="w-full flex items-center justify-center gap-2 bg-gradient-to-r from-blue-500 to-indigo-600 hover:from-blue-600 hover:to-indigo-700 text-white py-3 rounded-xl font-bold shadow-md hover:shadow-lg transition-all"
                      >
                        <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M9 20l-5.447-2.724A1 1 0 013 16.382V5.618a1 1 0 011.447-.894L9 7m0 13l6-3m-6 3V7m6 10l4.553 2.276A1 1 0 0021 18.382V7.618a1 1 0 00-.553-.894L15 4m0 13V4m0 0L9 7" />
                        </svg>
                        Chỉ đường đến nơi nhận xe
                      </button>
                    )}
                  </div>
                )}
              </div>

              {/* RIGHT COLUMN: Booking & Payment */}
              <div className="w-full md:w-[45%] p-8 bg-white flex flex-col relative h-max min-h-full">
                
                {!rentalResult ? (
                /* --- BOOKING FORM --- */
                <>
                  <h3 className="text-2xl font-bold text-slate-900 mb-8">Lên lịch đặt xe</h3>
                  
                  {error && (
                    <div className="mb-6 p-4 rounded-xl bg-red-50 border border-red-100 text-red-600 text-sm font-medium">
                      {error}
                    </div>
                  )}

                  {bookedSlots.length > 0 && (
                    <div className="mb-6 bg-slate-50 border border-slate-200 rounded-xl p-4">
                      <h4 className="text-sm font-bold text-slate-700 mb-3 flex items-center gap-2">
                        <CalendarDaysIcon className="w-5 h-5 text-orange-500" />
                        Các khoảng thời gian đã được đặt (bao gồm thời gian chuẩn bị)
                      </h4>
                      <ul className="space-y-2">
                        {bookedSlots.map((slot, idx) => {
                          // Helper to parse local datetime reliably across all browsers
                          const parseLocalTime = (isoString) => {
                            if (!isoString) return new Date();
                            if (Array.isArray(isoString)) {
                              return new Date(isoString[0], isoString[1]-1, isoString[2], isoString[3], isoString[4]);
                            }
                            const [datePart, timePart] = isoString.split('T');
                            if (!timePart) return new Date(isoString);
                            const [y, m, d] = datePart.split('-');
                            const [h, min, s] = timePart.split(':');
                            return new Date(y, m-1, d, h, min, s || 0);
                          };
                          
                          const st = parseLocalTime(slot.start).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
                          const en = parseLocalTime(slot.end).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });

                          return (
                            <li key={idx} className="text-sm text-slate-600 bg-white px-3 py-2 rounded-lg border border-slate-100 flex items-center gap-2">
                              <span className="w-2 h-2 rounded-full bg-orange-400"></span>
                              {st} {' - '} {en}
                            </li>
                          );
                        })}
                      </ul>
                    </div>
                  )}

                  <div className="flex flex-col gap-6 flex-1">

                    <div className="flex flex-col gap-2">
                      {(pendingRental && (pendingRental.status === 'APPROVED' || pendingRental.status === 'ACTIVE')) ? (
                        <>
                          <label className="text-sm font-semibold text-slate-700 flex items-center gap-2 mb-2">
                            <CalendarDaysIcon className="w-4 h-4 text-slate-400" /> Thời gian Nhận Xe
                          </label>
                          <div className="w-full rounded-2xl px-5 py-4 transition-all glass-input-exact border cursor-not-allowed bg-slate-100 border-slate-200 flex justify-between items-center opacity-70">
                            <span className="text-slate-500 font-bold">
                              {new Date(pendingRental.startTime).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' })}
                            </span>
                            <CalendarDaysIcon className="w-5 h-5 text-slate-400" />
                          </div>
                        </>
                      ) : (
                        <CustomDateTimePicker 
                          label="Thời gian Nhận Xe"
                          placeholder="Bấm để chọn thời gian nhận xe"
                          value={startTime}
                          min={minDateTime}
                          onChange={(val) => setStartTime(val)}
                        />
                      )}
                    </div>
                    
                    <div className="flex flex-col gap-2">
                      <CustomDateTimePicker 
                        label="Thời gian Trả Xe"
                        placeholder="Bấm để chọn thời gian trả xe"
                        value={endTime}
                        min={startTime || minDateTime}
                        onChange={(val) => setEndTime(val)}
                      />
                    </div>

                    <div className="mt-6 bg-slate-50 p-6 rounded-2xl border border-slate-100">
                      <h4 className="text-sm font-bold text-slate-500 uppercase tracking-wider mb-4">Chi tiết thanh toán</h4>
                      <div className="flex justify-between items-center mb-3">
                        <span className="text-slate-600">Phí thuê xe <span className="font-bold text-[#00C6DD]">({priceBreakdown.text})</span></span>
                        <span className="font-semibold text-slate-900">{priceBreakdown.total.toLocaleString('vi-VN')} đ</span>
                      </div>
                      <div className="flex justify-between items-center mb-3">
                        <span className="text-slate-600 flex items-center gap-1"><ShieldCheckIcon className="w-4 h-4 text-green-500"/> Bảo hiểm</span>
                        <span className="font-semibold text-green-600">Miễn phí</span>
                      </div>
                      <div className="h-px bg-slate-200 my-4"></div>
                      <div className="flex justify-between items-center">
                        <span className="text-lg font-bold text-slate-900">Tổng cộng</span>
                        <span className="text-2xl font-bold text-[#00C6DD]">{priceBreakdown.total.toLocaleString('vi-VN')} đ</span>
                      </div>
                    </div>
                    
                    <div className="mt-4 p-4 rounded-xl bg-orange-50 border border-orange-100 text-orange-800 text-xs font-medium">
                      <strong>Lưu ý:</strong> Phí trả xe muộn là <strong>150%</strong> giá thuê theo giờ ({(vehicle.hourlyRate * 1.5).toLocaleString('vi-VN')} đ/giờ). Nếu có thay đổi lịch trình, vui lòng báo trước ít nhất 4 tiếng để tránh ảnh hưởng khách hàng sau.
                    </div>
                  </div>

                  <div className="mt-8 pt-4 border-t border-slate-100 bg-white sticky bottom-0 z-10">
                    {pendingRental ? (
                      <div className="flex gap-4">
                        {(pendingRental.status === 'PENDING_APPROVAL' || pendingRental.status === 'AWAITING_PAYMENT') && (
                          <button 
                            onClick={handleCancelRental}
                            disabled={bookingLoading}
                            className={`flex-1 rounded-2xl px-4 py-4 font-bold text-white text-base tracking-wide shadow-md transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 ${bookingLoading ? 'bg-slate-400 cursor-not-allowed' : 'bg-rose-500 hover:bg-rose-600 hover:scale-[1.02]'}`}
                          >
                            Hủy Đặt Xe
                          </button>
                        )}
                        {pendingRental.status === 'AWAITING_PAYMENT' && (
                          <button 
                            onClick={() => setRentalResult(pendingRental)}
                            disabled={bookingLoading}
                            className={`flex-1 rounded-2xl px-4 py-4 font-bold text-white text-base tracking-wide shadow-md transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 ${bookingLoading ? 'bg-slate-400 cursor-not-allowed' : 'bg-[#9B00DD] hover:bg-[#8000b3] hover:scale-[1.02]'}`}
                          >
                            Thanh Toán Cọc
                          </button>
                        )}
                        <button 
                          onClick={handleUpdateRental}
                          disabled={bookingLoading || priceBreakdown.total === 0}
                          className={`flex-1 rounded-2xl px-4 py-4 font-bold text-white text-base tracking-wide shadow-md transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 flex items-center justify-center gap-2 ${bookingLoading || priceBreakdown.total === 0 ? 'bg-slate-400 cursor-not-allowed' : 'bg-[#00C6DD] hover:bg-[#007EA7] hover:scale-[1.02]'}`}
                        >
                          {(pendingRental.status === 'APPROVED' || pendingRental.status === 'ACTIVE') ? 'Cập Nhật Giờ Trả Xe' : 'Cập Nhật'}
                        </button>
                      </div>
                    ) : (
                      <button 
                        onClick={handleBookVehicle}
                        disabled={bookingLoading || priceBreakdown.total === 0 || vehicle.status === 'MAINTENANCE'}
                        className={`w-full rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 flex items-center justify-center gap-2 ${bookingLoading || priceBreakdown.total === 0 || vehicle.status === 'MAINTENANCE' ? 'bg-slate-400 opacity-70 cursor-not-allowed' : 'bg-gradient-to-r from-[#00C6DD] to-[#007EA7] hover:scale-[1.02]'}`}
                      >
                        {bookingLoading ? (
                          <>Đang xử lý...</>
                        ) : vehicle.status === 'MAINTENANCE' ? (
                          <>Xe Đang Bảo Trì</>
                        ) : (
                          <>
                            <BanknotesIcon className="w-6 h-6" />
                            Xác Nhận Đặt Xe
                          </>
                        )}
                      </button>
                    )}
                    <p className="text-center text-xs text-slate-500 mt-4">Bằng việc đặt xe, bạn đồng ý với Điều khoản dịch vụ của EV RENT.</p>
                  </div>
                </>
              ) : (
                /* --- VIETQR PAYMENT VIEW --- */
                <div className="flex flex-col items-center justify-center h-full animate-fade-in-up text-center">
                  <div className="mb-4 mt-2">
                    <p className="text-sm text-slate-700 text-center bg-blue-50/80 p-4 rounded-xl border border-blue-100/50 leading-relaxed">
                      * Sau khi chuyển khoản thành công, khách hàng vui lòng bấm <strong className="text-slate-900">"Đã thanh toán"</strong> để chờ bên hộ kinh doanh xác nhận.
                    </p>
                  </div>
                  <p className="text-slate-500 mb-6">Mã đơn hàng: <span className="font-bold text-slate-900">{(rentalResult.id || '').split('-')[0].toUpperCase()}</span></p>

                  <div className="bg-slate-50 border border-slate-200 rounded-3xl p-6 w-full max-w-sm flex flex-col items-center shadow-sm relative overflow-hidden">
                    <div className="absolute top-0 left-0 right-0 h-1 bg-gradient-to-r from-[#00C6DD] to-[#9B00DD]"></div>
                    
                    <h4 className="font-bold text-slate-900 mb-4 flex items-center gap-2">
                      <CurrencyDollarIcon className="w-5 h-5 text-blue-600" /> Thanh toán qua VietQR
                    </h4>

                    {vehicle.owner?.bankName && vehicle.owner?.bankAccountNumber ? (
                      <>
                        <div className="bg-white p-2 rounded-2xl shadow-sm border border-slate-100 mb-4">
                          <img 
                            src={`https://img.vietqr.io/image/${BANK_BINS[vehicle.owner.bankName] || vehicle.owner.bankName}-${vehicle.owner.bankAccountNumber}-compact2.png?amount=${rentalResult.depositAmount}&addInfo=EVRENT%20${(rentalResult.id || '').split('-')[0].toUpperCase()}&accountName=${encodeURIComponent(vehicle.owner.bankAccountOwner || '')}`}
                            alt="VietQR"
                            className="w-48 h-48 object-contain"
                          />
                        </div>
                        <p className="text-sm text-slate-600 mb-1">Mở app Ngân hàng để thanh toán <strong className="text-slate-900">tiền cọc (20%)</strong></p>
                        <p className="text-xs text-slate-400 italic">Số tiền còn thiếu sẽ thanh toán khi nhận xe.</p>
                        
                        <div className="w-full mt-6 text-left bg-white p-4 rounded-xl border border-slate-100">
                          <p className="text-xs text-slate-500 mb-1">Ngân hàng: <span className="font-bold text-slate-800">{vehicle.owner.bankName}</span></p>
                          <p className="text-xs text-slate-500 mb-1">Chủ tài khoản: <span className="font-bold text-slate-800 uppercase">{vehicle.owner.bankAccountOwner}</span></p>
                          <p className="text-xs text-slate-500 mb-2">Tổng tiền cọc: <span className="font-bold text-[#00C6DD] text-lg">{rentalResult.depositAmount?.toLocaleString('vi-VN')} đ</span></p>
                          <p className="text-xs text-orange-600 font-medium pt-2 border-t border-slate-100">Cần thanh toán thêm {(rentalResult.totalAmount - rentalResult.depositAmount)?.toLocaleString('vi-VN')} đ khi gặp mặt.</p>
                        </div>
                      </>
                    ) : (
                      <div className="p-4 bg-orange-50 border border-orange-100 rounded-xl text-orange-700 text-sm">
                        Chủ xe chưa cập nhật thông tin Ngân hàng. Vui lòng thanh toán tiền mặt khi nhận xe hoặc liên hệ trực tiếp chủ xe.
                      </div>
                    )}
                  </div>

                  <button 
                    onClick={handlePaymentDone}
                    className="mt-8 btn-book-now text-slate-900 font-bold px-10 py-3.5 rounded-full hover:scale-105 transition-transform duration-300 shadow-md focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40"
                  >
                    Đã thanh toán
                  </button>
                </div>
              )}

            </div>
          </div>
        </div>
        ) : null}
      </div>

      <OwnerProfileModal 
        isOpen={isOwnerModalOpen} 
        onClose={() => setIsOwnerModalOpen(false)} 
        owner={vehicle?.owner} 
      />

      <NavigationModal 
        isOpen={isNavOpen} 
        onClose={() => setIsNavOpen(false)} 
        vehicle={vehicle} 
      />
    </div>
  );
}
