import React, { useState, useEffect, useMemo } from 'react';
import heroCarImg from '../assets/hero_car.jpg';
import { useAuth } from '../context/AuthContext';
import { getVehiclesApi, getMyRentalsApi, getOwnerRentalsApi, getNearbyVehicles } from '../services/api';
import AddVehicleModal from './AddVehicleModal';
import VehicleDetailsModal from './VehicleDetailsModal';
import RentalHistoryModal from './RentalHistoryModal';
import OwnerVehicleActionsModal from './OwnerVehicleActionsModal';
import DailyTasksModal from './DailyTasksModal';
import RevenueDetailsModal from './RevenueDetailsModal';
import ReviewModal from './ReviewModal';
import { motion } from 'framer-motion';
import { 
  SparklesIcon, 
  BoltIcon, 
  CheckCircleIcon, 
  PhoneIcon, 
  KeyIcon, 
  ChevronDownIcon,
  UserGroupIcon,
  MagnifyingGlassIcon,
  ChevronLeftIcon,
  ChevronRightIcon,
  BanknotesIcon,
  PencilSquareIcon,
  DevicePhoneMobileIcon,
  MapPinIcon,
  GlobeAltIcon,
  ClockIcon
} from '@heroicons/react/24/outline';

const fadeUpVariant = {
  hidden: { opacity: 0, y: 50 },
  visible: { opacity: 1, y: 0, transition: { duration: 0.8, ease: "easeOut" } }
};

const staggerContainer = {
  hidden: { opacity: 0 },
  visible: {
    opacity: 1,
    transition: {
      staggerChildren: 0.2
    }
  }
};

const itemVariant = {
  hidden: { opacity: 0, y: 30 },
  visible: { opacity: 1, y: 0, transition: { duration: 0.6, ease: "easeOut" } }
};

export default function Hero() {
  const { user } = useAuth();
  const [isAddVehicleOpen, setIsAddVehicleOpen] = useState(false);
  const [isRentalHistoryOpen, setIsRentalHistoryOpen] = useState(false);
  const [isDailyTasksOpen, setIsDailyTasksOpen] = useState(false);
  const [isRevenueDetailsOpen, setIsRevenueDetailsOpen] = useState(false);
  const [monthlyRevenue, setMonthlyRevenue] = useState(0);
  const [historyVehicleId, setHistoryVehicleId] = useState('');
  const [selectedVehicleForAction, setSelectedVehicleForAction] = useState(null);
  const [editingVehicle, setEditingVehicle] = useState(null);
  const [vehicles, setVehicles] = useState([]);
  const [loadingVehicles, setLoadingVehicles] = useState(true);
  const [selectedVehicleId, setSelectedVehicleId] = useState(null);
  const [myRentals, setMyRentals] = useState([]);

  // Filters
  const [filterBrand, setFilterBrand] = useState('');
  const [filterSeats, setFilterSeats] = useState('');
  const [searchKeyword, setSearchKeyword] = useState('');
  useEffect(() => {
    const handleOpenHistory = () => {
      setIsRentalHistoryOpen(true);
    };
    window.addEventListener('OPEN_RENTAL_HISTORY', handleOpenHistory);
    return () => window.removeEventListener('OPEN_RENTAL_HISTORY', handleOpenHistory);
  }, []);

  const [filterStatus, setFilterStatus] = useState('');
  const [filterStartTime, setFilterStartTime] = useState('');
  const [filterEndTime, setFilterEndTime] = useState('');
  const [isSearchExpanded, setIsSearchExpanded] = useState(false);
  const [triggerRefetch, setTriggerRefetch] = useState(false);
  const [isNearbyMode, setIsNearbyMode] = useState(false);
  const [nearbyLoading, setNearbyLoading] = useState(false);

  const uniqueBrands = useMemo(() => {
    if (!vehicles || !Array.isArray(vehicles)) return [];
    const brands = new Set(vehicles.map(v => v.brand).filter(Boolean));
    return Array.from(brands).sort();
  }, [vehicles]);

  const uniqueSeats = useMemo(() => {
    if (!vehicles || !Array.isArray(vehicles)) return [];
    const seats = new Set(vehicles.map(v => v.seats).filter(Boolean));
    return Array.from(seats).sort((a, b) => a - b);
  }, [vehicles]);

  const filteredVehicles = useMemo(() => {
    if (!vehicles || !Array.isArray(vehicles)) return [];
    return vehicles.filter(v => {
      if (filterBrand && v.brand !== filterBrand) return false;
      if (filterSeats && v.seats !== parseInt(filterSeats, 10)) return false;
      // Chỉ áp dụng filterStatus nếu người dùng đang xem trang Quản Lý Xe (OWNER)
      if (user?.role === 'OWNER' && filterStatus && v.status !== filterStatus) return false;
      if (searchKeyword) {
        const query = searchKeyword.toLowerCase();
        const text = `${v.brand || ''} ${v.model || ''}`.toLowerCase();
        if (!text.includes(query)) return false;
      }
      return true;
    });
  }, [vehicles, filterBrand, filterSeats, filterStatus, searchKeyword, user?.role]);

  useEffect(() => {
    const fetchVehicles = async () => {
      setLoadingVehicles(true);
      try {
        const isOwner = user && user.role === 'OWNER';
        const ownerId = isOwner ? user.id : '';
        const startTimeStr = user?.role !== 'OWNER' && filterStartTime ? (filterStartTime.length === 16 ? filterStartTime + ':00' : filterStartTime) : '';
        const endTimeStr = user?.role !== 'OWNER' && filterEndTime ? (filterEndTime.length === 16 ? filterEndTime + ':00' : filterEndTime) : '';
        
        if (isNearbyMode && navigator.geolocation) {
          navigator.geolocation.getCurrentPosition(
            async (pos) => {
              try {
                // Fetch all vehicles with existing filters
                const res = await getVehiclesApi('ALL', ownerId, startTimeStr, endTimeStr);
                let allVehicles = [];
                if (res?.data && Array.isArray(res.data)) {
                  allVehicles = res.data;
                } else if (Array.isArray(res)) {
                  allVehicles = res;
                }

                const userLat = pos.coords.latitude;
                const userLng = pos.coords.longitude;

                // Haversine distance helper (km)
                const haversineDist = (lat1, lon1, lat2, lon2) => {
                  const R = 6371;
                  const dLat = (lat2 - lat1) * Math.PI / 180;
                  const dLon = (lon2 - lon1) * Math.PI / 180;
                  const a = Math.sin(dLat/2) * Math.sin(dLat/2) + Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) * Math.sin(dLon/2) * Math.sin(dLon/2);
                  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1-a));
                };

                // Pre-filter straight-line <= 10km to reduce OSRM load
                let candidates = allVehicles.filter(v => v.currentLat && v.currentLng && haversineDist(userLat, userLng, v.currentLat, v.currentLng) <= 10);

                if (candidates.length === 0) {
                  setVehicles([]);
                  return;
                }

                // Batch to max 99 candidates for OSRM table
                candidates = candidates.slice(0, 99);
                const coordsStr = candidates.map(v => `${v.currentLng},${v.currentLat}`).join(';');
                const tableUrl = `https://router.project-osrm.org/table/v1/driving/${userLng},${userLat};${coordsStr}?sources=0`;

                try {
                  const osrmRes = await fetch(tableUrl);
                  const osrmData = await osrmRes.json();
                  if (osrmData.code === 'Ok' && osrmData.distances && osrmData.distances.length > 0) {
                    const distances = osrmData.distances[0];
                    candidates.forEach((v, index) => {
                      v.drivingDistance = distances[index + 1];
                    });

                    // Filter <= 5km driving distance and sort
                    const finalVehicles = candidates
                      .filter(v => v.drivingDistance !== null && v.drivingDistance <= 5000)
                      .sort((a, b) => a.drivingDistance - b.drivingDistance)
                      .map(v => {
                        v.distanceText = (v.drivingDistance / 1000).toFixed(1) + ' km';
                        return v;
                      });
                    setVehicles(finalVehicles);
                    return;
                  }
                } catch (e) {
                  console.error("OSRM Table error", e);
                }

                // Fallback: Haversine <= 5km
                const finalVehicles = candidates
                  .filter(v => haversineDist(userLat, userLng, v.currentLat, v.currentLng) <= 5)
                  .sort((a, b) => haversineDist(userLat, userLng, a.currentLat, a.currentLng) - haversineDist(userLat, userLng, b.currentLat, b.currentLng))
                  .map(v => {
                    v.distanceText = haversineDist(userLat, userLng, v.currentLat, v.currentLng).toFixed(1) + ' km (đường chim bay)';
                    return v;
                  });
                setVehicles(finalVehicles);

              } catch (err) {
                console.error("Failed to fetch nearby vehicles:", err);
                setVehicles([]);
              } finally {
                setLoadingVehicles(false);
                setNearbyLoading(false);
              }
            },
            (err) => {
              console.warn("Location permission denied", err);
              setIsNearbyMode(false);
              setNearbyLoading(false);
              setLoadingVehicles(false);
              alert("Vui lòng cấp quyền vị trí để tìm xe gần bạn.");
            }
          );
          return; // Wait for async geolocation
        }

        const res = await getVehiclesApi('ALL', ownerId, startTimeStr, endTimeStr);
        if (res?.data && Array.isArray(res.data)) {
          const mapped = res.data.map(v => ({ ...v, status: v.status }));
          setVehicles(mapped);
        } else if (Array.isArray(res)) {
          const mapped = res.map(v => ({ ...v, status: v.status }));
          setVehicles(mapped);
        } else {
          setVehicles([]);
        }
      } catch (err) {
        console.error("Failed to fetch vehicles:", err);
      } finally {
        if (!isNearbyMode) setLoadingVehicles(false);
      }
    };

    const fetchMyRentals = async () => {
      if (!user || user.role === 'OWNER') return;
      try {
        const res = await getMyRentalsApi();
        if (res?.data && Array.isArray(res.data)) {
          setMyRentals(res.data);
        } else if (Array.isArray(res)) {
          setMyRentals(res);
        }
      } catch (err) {
        console.error("Failed to fetch user rentals:", err);
      }
    };

    fetchVehicles();
    fetchMyRentals();
  }, [isAddVehicleOpen, triggerRefetch, user?.id, user?.role, selectedVehicleId, filterStartTime, filterEndTime, isDailyTasksOpen, isRentalHistoryOpen, isNearbyMode]);

  useEffect(() => {
    if (user?.role === 'OWNER') {
      const fetchRevenue = async () => {
        try {
          const res = await getOwnerRentalsApi();
          if (res?.success && Array.isArray(res.data)) {
            const now = new Date();
            const currentMonth = now.getMonth();
            const currentYear = now.getFullYear();

            let revenue = 0;
            res.data.forEach(r => {
              const start = new Date(r.startTime);
              if (start.getMonth() === currentMonth && start.getFullYear() === currentYear) {
                if (r.status === 'COMPLETED') {
                  revenue += r.totalAmount || 0;
                } else if (r.status === 'APPROVED') {
                  const end = new Date(r.endTime);
                  if (now > end) {
                    revenue += r.depositAmount || 0;
                  }
                }
              }
            });
            setMonthlyRevenue(revenue);
          }
        } catch (error) {
          console.error("Failed to fetch revenue", error);
        }
      };
      fetchRevenue();
    }
  }, [user, isDailyTasksOpen, isRentalHistoryOpen]);

  const handleCtaClick = (e) => {
    e.preventDefault();
    if (user?.role === 'OWNER') {
      setEditingVehicle(null);
      setIsAddVehicleOpen(true);
    } else {
      console.log('Book car clicked');
    }
  };

  const renderBookingForm = (extraClassName) => (
    <motion.div 
      initial={{ opacity: 0, y: 50 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.8, ease: "easeOut", delay: 0.4 }}
      className={`relative z-30 w-full max-w-5xl mx-auto px-4 ${extraClassName}`}
    >
      <form aria-label="Book your EV" className="flex flex-col" onSubmit={(e) => e.preventDefault()}>
        <div className="glass-form-tab w-64 px-8 py-4 rounded-tr-[32px] rounded-tl-[48px] relative z-20 shadow-[0_-10px_20px_rgba(0,0,0,0.05)] ml-auto text-center backdrop-blur-xl bg-white/60">
          <div className="absolute bottom-0 left-[-30px] w-[30px] h-[30px] bg-transparent rounded-br-[20px] shadow-[15px_15px_0_0_rgba(255,255,255,1)] pointer-events-none" aria-hidden="true"></div>
          <h2 className="text-xl font-semibold text-slate-900">{user?.role === 'OWNER' ? 'Quản Lý Xe' : 'Đặt Xe Điện'}</h2>
        </div>
        
        <div className="glass-form-body rounded-b-[32px] rounded-tl-[32px] p-6 relative z-10 -mt-[1px] backdrop-blur-xl bg-white/70 border border-white shadow-[0_30px_60px_rgba(0,0,0,0.05)]">
          <div className="flex flex-col md:flex-row gap-4 items-center w-full">
            
            {user?.role === 'OWNER' ? (
              <>
                <button 
                  type="button"
                  onClick={() => setIsDailyTasksOpen(true)}
                  className="flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center bg-white/50 border border-slate-100 hover:bg-white transition-colors focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40 text-left cursor-pointer"
                >
                  <div className="flex items-center gap-3 w-full">
                    <KeyIcon className="text-[#00C6DD] w-5 h-5 shrink-0" aria-hidden="true" />
                    <div className="flex flex-col text-left overflow-hidden">
                      <span className="text-[10px] text-slate-500 font-normal uppercase tracking-wider">Bảng điều khiển</span>
                      <span className="text-sm font-normal text-slate-700 truncate">Quản lý công việc</span>
                    </div>
                  </div>
                </button>

                <div 
                  onClick={() => window.dispatchEvent(new CustomEvent('OPEN_OWNER_REVIEWS'))}
                  className="relative flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center justify-between cursor-pointer bg-white/50 border border-slate-100 hover:bg-white transition-colors focus-within:ring-2 focus-within:ring-[#00E5FF]/40"
                >
                  <div className="flex items-center gap-3 w-full pointer-events-none">
                    <span className="text-xl shrink-0">⭐</span>
                    <div className="flex flex-col text-left overflow-hidden">
                      <span className="text-[10px] text-slate-500 font-normal uppercase tracking-wider">Thống kê</span>
                      <span className="text-sm font-bold text-slate-700 truncate">Đánh giá</span>
                    </div>
                  </div>
                </div>

                <div 
                  onClick={() => setIsRevenueDetailsOpen(true)}
                  className="flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center bg-white/50 border border-slate-100 cursor-pointer hover:bg-white transition-colors"
                >
                  <div className="flex items-center gap-3 w-full">
                    <BanknotesIcon className="text-[#00C6DD] w-5 h-5 shrink-0" aria-hidden="true" />
                    <div className="flex flex-col text-left overflow-hidden">
                      <span className="text-[10px] text-slate-500 font-normal uppercase tracking-wider">Doanh thu tháng này</span>
                      <span className="text-sm font-bold text-[#00C6DD] truncate">
                        {new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(monthlyRevenue)}
                      </span>
                    </div>
                  </div>
                </div>
              </>
            ) : (
              <>
                <button 
                  type="button" 
                  onClick={() => {
                    if (!isNearbyMode) setNearbyLoading(true);
                    setIsNearbyMode(!isNearbyMode);
                  }}
                  className={`relative flex-1 w-full rounded-full px-5 py-4 flex items-center justify-center gap-3 font-semibold text-white transition-all duration-300 shadow-md hover:shadow-lg focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40 ${isNearbyMode ? 'bg-[#9B00DD]' : 'bg-[#00C6DD] hover:bg-[#00B4D8]'}`}
                >
                  {nearbyLoading ? (
                    <div className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin shrink-0" />
                  ) : (
                    <MapPinIcon className="w-5 h-5 shrink-0" />
                  )}
                  <span className="text-sm truncate">
                    {isNearbyMode ? 'Bỏ Tìm Gần Đây' : 'Xe Gần Tôi'}
                  </span>
                </button>

                <div className="relative flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center justify-between cursor-pointer bg-white/50 border border-slate-100 hover:bg-white transition-colors focus-within:ring-2 focus-within:ring-[#00E5FF]/40">
                  <div className="flex items-center gap-3 w-full pointer-events-none">
                    <UserGroupIcon className="text-[#00C6DD] w-5 h-5 shrink-0" aria-hidden="true" />
                    <span className="text-sm text-slate-900 truncate">
                      {filterSeats ? `${filterSeats} Chỗ` : 'Tất cả số chỗ'}
                    </span>
                  </div>
                  <ChevronDownIcon className="w-4 h-4 text-slate-400 pointer-events-none shrink-0" aria-hidden="true" />
                  <label htmlFor="filter-seats" className="sr-only">Số chỗ</label>
                  <select 
                    id="filter-seats" 
                    className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
                    value={filterSeats}
                    onChange={(e) => setFilterSeats(e.target.value)}
                  >
                    <option value="">Tất cả số chỗ</option>
                    {uniqueSeats.map(seat => (
                      <option key={seat} value={seat}>{seat} Chỗ</option>
                    ))}
                  </select>
                </div>

                <div className="relative flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center justify-between cursor-pointer bg-white/50 border border-slate-100 hover:bg-white transition-colors focus-within:ring-2 focus-within:ring-[#00E5FF]/40">
                  <div className="flex items-center gap-3 w-full pointer-events-none">
                    <ClockIcon className="text-[#00C6DD] w-5 h-5 shrink-0" aria-hidden="true" />
                    <span className="text-sm text-slate-900 truncate">
                      {filterStartTime ? new Date(filterStartTime).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' }) : 'Thời gian nhận xe'}
                    </span>
                  </div>
                  <ChevronDownIcon className="w-4 h-4 text-slate-400 pointer-events-none shrink-0" aria-hidden="true" />
                  <input 
                    type="datetime-local" 
                    className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
                    value={filterStartTime}
                    min={(() => {
                      const now = new Date();
                      const pad = (n) => n.toString().padStart(2, '0');
                      return `${now.getFullYear()}-${pad(now.getMonth()+1)}-${pad(now.getDate())}T${pad(now.getHours())}:${pad(now.getMinutes())}`;
                    })()}
                    onChange={(e) => setFilterStartTime(e.target.value)}
                    title="Thời gian nhận xe"
                  />
                </div>

                <div className="relative flex-1 w-full glass-input-exact rounded-full px-5 py-4 flex items-center justify-between cursor-pointer bg-white/50 border border-slate-100 hover:bg-white transition-colors focus-within:ring-2 focus-within:ring-[#00E5FF]/40">
                  <div className="flex items-center gap-3 w-full pointer-events-none">
                    <ClockIcon className="text-[#00C6DD] w-5 h-5 shrink-0" aria-hidden="true" />
                    <span className="text-sm text-slate-900 truncate">
                      {filterEndTime ? new Date(filterEndTime).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' }) : 'Thời gian trả xe'}
                    </span>
                  </div>
                  <ChevronDownIcon className="w-4 h-4 text-slate-400 pointer-events-none shrink-0" aria-hidden="true" />
                  <input 
                    type="datetime-local" 
                    className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
                    value={filterEndTime}
                    min={filterStartTime || (() => {
                      const now = new Date();
                      const pad = (n) => n.toString().padStart(2, '0');
                      return `${now.getFullYear()}-${pad(now.getMonth()+1)}-${pad(now.getDate())}T${pad(now.getHours())}:${pad(now.getMinutes())}`;
                    })()}
                    onChange={(e) => setFilterEndTime(e.target.value)}
                    title="Thời gian trả xe"
                  />
                </div>
              </>
            )}

            {user?.role === 'OWNER' ? (
              <button 
                type="button" 
                onClick={handleCtaClick}
                className="w-full md:w-auto btn-start-journey rounded-full px-8 py-4 font-semibold text-white whitespace-nowrap shadow-lg hover:scale-105 transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40 focus:ring-offset-2 focus:ring-offset-white shrink-0"
              >
                Thêm Xe Mới
              </button>
            ) : isSearchExpanded ? (
              <div className="w-full md:w-auto btn-start-journey rounded-full px-5 py-4 flex items-center gap-3 shadow-lg focus-within:ring-2 focus-within:ring-[#00E5FF]/40 text-white md:min-w-[200px] shrink-0 mt-4 md:mt-0">
                <MagnifyingGlassIcon className="text-white w-5 h-5 shrink-0" aria-hidden="true" />
                <label htmlFor="search-keyword" className="sr-only">Tìm kiếm xe</label>
                <input 
                  type="text" 
                  id="search-keyword"
                  autoFocus
                  placeholder="Nhập tên xe..." 
                  className="bg-transparent border-none outline-none w-full text-sm text-white placeholder-white/80 font-semibold" 
                  value={searchKeyword}
                  onChange={(e) => setSearchKeyword(e.target.value)}
                  onBlur={() => { if (!searchKeyword) setIsSearchExpanded(false); }}
                />
              </div>
            ) : (
              <button 
                type="button" 
                onClick={() => setIsSearchExpanded(true)}
                className="w-full md:w-auto btn-start-journey rounded-full px-8 py-4 font-semibold text-white whitespace-nowrap shadow-lg hover:scale-105 transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40 focus:ring-offset-2 focus:ring-offset-white shrink-0 mt-4 md:mt-0"
              >
                Tìm Xe Ngay
              </button>
            )}
          </div>
        </div>
      </form>
    </motion.div>
  );

  return (
    <section aria-labelledby="hero-heading" className="relative w-full min-h-screen pt-28 pb-20 overflow-hidden flex flex-col items-center bg-white relative">
      
      {/* --- BACKGROUND DETAILS & AURORAS --- */}
      <motion.div 
        animate={{ scale: [1, 1.2, 1], opacity: [0.4, 0.6, 0.4], rotate: [0, 45, 0] }}
        transition={{ duration: 15, repeat: Infinity, ease: "linear" }}
        className="absolute z-0 top-[10%] left-[-10%] w-[60vw] h-[30vw] bg-[#00C6DD] blur-[100px] pointer-events-none mix-blend-multiply" aria-hidden="true"
      ></motion.div>
      <motion.div 
        animate={{ scale: [1, 1.3, 1], opacity: [0.3, 0.5, 0.3], rotate: [0, -30, 0] }}
        transition={{ duration: 18, repeat: Infinity, ease: "linear" }}
        className="absolute z-0 top-[20%] right-[-10%] w-[50vw] h-[20vw] bg-[#9B00DD] blur-[100px] pointer-events-none mix-blend-multiply" aria-hidden="true"
      ></motion.div>
      
      <motion.div 
        animate={{ y: [0, -30, 0], rotate: [0, 180, 360] }}
        transition={{ duration: 20, repeat: Infinity, ease: "linear" }}
        className="absolute z-0 top-[15%] left-[5%] w-32 h-32 rounded-full border border-[#00C6DD]/30 border-dashed pointer-events-none" aria-hidden="true"
      ></motion.div>
      
      <motion.div 
        animate={{ y: [0, 40, 0], rotate: [360, 180, 0] }}
        transition={{ duration: 25, repeat: Infinity, ease: "linear" }}
        className="absolute z-0 top-[40%] right-[5%] w-24 h-24 rounded-lg border-2 border-[#9B00DD]/20 pointer-events-none" style={{ transform: 'rotate(45deg)' }} aria-hidden="true"
      ></motion.div>

      <div className="absolute inset-0 z-0 opacity-10 pointer-events-none" 
           style={{ backgroundImage: 'radial-gradient(#94A3B8 2px, transparent 2px)', backgroundSize: '30px 30px' }} 
           aria-hidden="true"></div>
      
      <motion.div 
        animate={{ y: [0, 60, 0], x: [0, 40, 0] }}
        transition={{ duration: 12, repeat: Infinity, ease: "easeInOut" }}
        className="absolute z-0 top-[60%] left-[10%] w-[30vw] h-[30vw] bg-gradient-to-r from-[#00C6DD] to-[#9B00DD] opacity-[0.15] blur-[100px] rounded-full pointer-events-none mix-blend-multiply" aria-hidden="true"
      ></motion.div>


      {/* --- CONTENT --- */}
      <header className="relative z-30 px-6 mt-8 md:mt-16 w-full">
        <div className="max-w-5xl mx-auto w-full">
          <motion.div 
            className="flex items-center gap-4 mb-6"
            variants={fadeUpVariant}
            initial="hidden"
            animate="visible"
          >
            <div className="w-12 h-[2px] bg-slate-900"></div>
            <span className="text-xs md:text-sm font-bold tracking-[0.2em] text-slate-900 uppercase font-sans">24/7 ELECTRIC | TỰ PHỤC VỤ</span>
          </motion.div>

          <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6 mb-4 w-full">
            <motion.h1 
              id="hero-heading" 
              className="text-4xl md:text-5xl lg:text-[64px] font-extrabold tracking-tight text-slate-900 leading-tight font-sans"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.8, ease: "easeOut", delay: 0.1 }}
            >
              <span className="text-[#00C6DD]">Chuyển Động</span> Xanh <br />
              Hành Trình Bứt Phá
            </motion.h1>
            
            {user?.role !== 'OWNER' && (
              <motion.div
                initial={{ opacity: 0, scale: 0.8 }}
                animate={{ opacity: 1, scale: 1 }}
                transition={{ duration: 0.8, ease: "easeOut", delay: 0.5 }}
                className="lg:mt-0 mt-4 relative z-50"
              >
                <button 
                  onClick={() => document.getElementById('fleet-section')?.scrollIntoView({ behavior: 'smooth' })}
                  className="bg-slate-900 text-white font-bold py-4 px-10 rounded-full hover:bg-slate-800 transition-colors font-sans shadow-2xl whitespace-nowrap"
                >
                  Đặt Xe Ngay
                </button>
              </motion.div>
            )}
          </div>

          <motion.p 
            className="text-slate-800 text-base md:text-lg font-semibold w-full max-w-none font-sans mt-4 mb-8 leading-relaxed"
            variants={fadeUpVariant}
            initial="hidden"
            animate="visible"
          >
            Đặt xe, đến nơi & lái đi chỉ trong vài phút bằng điện thoại thông minh của bạn. Hãy trải nghiệm dàn xe hoàn toàn<br className="hidden lg:block" />
            bằng điện của chúng tôi từ Vinfast, BYD, Link&Co và nhiều thương hiệu khác.
          </motion.p>
        </div>
      </header>

      <motion.figure 
        initial={{ opacity: 0, x: -100 }}
        animate={{ opacity: 1, x: 0 }}
        transition={{ duration: 1, ease: "easeOut", delay: 0.2 }}
        className="relative z-10 w-full max-w-5xl mx-auto -mt-12 lg:-mt-[80px] px-4 m-0 lg:-translate-x-[35%] md:-translate-x-1/4"
      >
        <img 
          src={heroCarImg} 
          alt="VinFast VF9 Electric SUV góc chéo" 
          width="896"
          height="504"
          className="w-full h-auto object-contain mix-blend-multiply"
          style={{
            maskImage: 'linear-gradient(to right, transparent 0%, black 15%, black 85%, transparent 100%), linear-gradient(to bottom, transparent 0%, black 15%, black 85%, transparent 100%)', 
            maskComposite: 'intersect',
            WebkitMaskImage: 'linear-gradient(to right, transparent 0%, black 15%, black 85%, transparent 100%), linear-gradient(to bottom, transparent 0%, black 15%, black 85%, transparent 100%)',
            WebkitMaskComposite: 'source-in'
          }}
        />
      </motion.figure>

      {/* Features Section */}
      {user?.role !== 'OWNER' && (
        <motion.div 
          initial={{ opacity: 0, y: 50 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.8, ease: "easeOut", delay: 0.3 }}
          className="relative z-20 w-full max-w-5xl mx-auto px-4 mt-8 md:mt-16 mb-24"
        >
          <div className="flex items-center gap-3 mb-4">
            <div className="w-8 h-[2px] bg-[#00C6DD]"></div>
            <span className="text-xs font-bold tracking-widest text-slate-800 uppercase font-sans">HOÀN TOÀN ĐIỆN, HOÀN TOÀN SỐ HÓA</span>
          </div>
          <h2 className="text-3xl md:text-4xl font-extrabold text-slate-900 mb-12 max-w-2xl leading-tight font-sans">
            Chào mừng đến với trải nghiệm thuê xe của tương lai
          </h2>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-6 mb-12">
            {/* Card 1 */}
            <div className="bg-white border border-slate-100 p-8 rounded-2xl shadow-sm hover:shadow-md transition-shadow flex flex-col sm:flex-row gap-6">
            <div className="shrink-0 flex items-start">
              <svg width="64" height="64" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" className="w-16 h-16 -mt-2">
                <rect x="16" y="14" width="20" height="36" rx="3" fill="#1e293b"/>
                <rect x="22" y="10" width="8" height="4" rx="1" fill="#1e293b"/>
                <path d="M28 24L22 34H26L24 42L30 32H26L28 24Z" fill="white"/>
                <path d="M40 28V36C40 38.2091 37.7614 40 35 40V24C37.7614 24 40 25.7909 40 28Z" fill="#5eead4"/>
                <rect x="40" y="27" width="6" height="3" rx="1.5" fill="#5eead4"/>
                <rect x="40" y="34" width="6" height="3" rx="1.5" fill="#5eead4"/>
              </svg>
            </div>
              <div>
                <h3 className="text-xl font-bold text-slate-900 mb-3 font-sans">Hoàn toàn bằng điện. Đã bao gồm phí sạc.</h3>
                <p className="text-slate-600 leading-relaxed font-sans text-sm md:text-base">
                  Với hàng ngàn trạm sạc được tích hợp bao gồm cả trạm sạc VinFast, công nghệ độc quyền và đội ngũ hỗ trợ xuất sắc - bạn sẽ không bao giờ phải lo lắng về phạm vi di chuyển.
                </p>
              </div>
            </div>
            
            {/* Card 2 */}
            <div className="bg-white border border-slate-100 p-8 rounded-2xl shadow-sm hover:shadow-md transition-shadow flex flex-col sm:flex-row gap-6">
            <div className="shrink-0 flex items-start">
              <svg width="64" height="64" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" className="w-16 h-16 -mt-2">
                <path d="M14 36C14 33.7909 15.7909 32 18 32H40C42.2091 32 44 33.7909 44 36V40C44 42.2091 42.2091 44 40 44H18C15.7909 44 14 42.2091 14 40V36Z" fill="#1e293b"/>
                <circle cx="22" cy="44" r="4" fill="#1e293b"/>
                <circle cx="36" cy="44" r="4" fill="#1e293b"/>
                <path d="M20 32V27C20 24.7909 21.7909 23 24 23H34C36.2091 23 38 24.7909 38 27V32H20Z" fill="#5eead4"/>
                <path d="M38 25C42 25 45 22 45 18V16" stroke="#1e293b" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"/>
                <rect x="41" y="10" width="8" height="6" rx="1.5" fill="#1e293b"/>
                <rect x="43" y="6" width="1.5" height="4" fill="#1e293b"/>
                <rect x="45.5" y="6" width="1.5" height="4" fill="#1e293b"/>
              </svg>
            </div>
              <div>
                <h3 className="text-xl font-bold text-slate-900 mb-3 font-sans">Đặt xe, Đến nơi & Lái đi trong 2 Phút</h3>
                <p className="text-slate-600 leading-relaxed font-sans text-sm md:text-base">
                  Bỏ qua những hàng chờ và rắc rối thông thường chỉ với điện thoại thông minh của bạn. Thuê theo ngày, tuần, tháng hoặc đăng ký dài hạn hơn.
                </p>
              </div>
            </div>

            {/* Card 3 */}
            <div className="bg-white border border-slate-100 p-8 rounded-2xl shadow-sm hover:shadow-md transition-shadow flex flex-col sm:flex-row gap-6">
            <div className="shrink-0 flex items-start">
              <svg width="64" height="64" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" className="w-16 h-16 -mt-2">
                <polygon points="21,18 30,23.2 30,33.6 21,38.8 12,33.6 12,23.2" fill="#1e293b"/>
                <polygon points="41,18 50,23.2 50,33.6 41,38.8 32,33.6 32,23.2" fill="#1e293b"/>
                <polygon points="31,35 40,40.2 40,50.6 31,55.8 22,50.6 22,40.2" fill="#5eead4"/>
              </svg>
            </div>
              <div>
                <h3 className="text-xl font-bold text-slate-900 mb-3 font-sans">Bạn tự lấy xe hoặc chúng tôi giao tận nơi</h3>
                <p className="text-slate-600 leading-relaxed font-sans text-sm md:text-base">
                  Nhận và trả xe 24/7. Trải nghiệm tự phục vụ đồng nghĩa với việc không xếp hàng, không hề bất tiện.
                </p>
              </div>
            </div>

            {/* Card 4 */}
            <div className="bg-white border border-slate-100 p-8 rounded-2xl shadow-sm hover:shadow-md transition-shadow flex flex-col sm:flex-row gap-6">
            <div className="shrink-0 flex items-start">
              <svg width="64" height="64" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" className="w-16 h-16 -mt-2">
                <circle cx="28" cy="28" r="14" stroke="#1e293b" strokeWidth="3"/>
                <path d="M28 14C22 14 18 20 18 28C18 36 22 42 28 42C34 42 38 36 38 28C38 20 34 14 28 14Z" stroke="#1e293b" strokeWidth="3"/>
                <path d="M14 28H42" stroke="#1e293b" strokeWidth="3"/>
                <path d="M38 43C38 37 42 33 46 33C46 33 48 39 44 43C40 47 38 43 38 43Z" fill="#5eead4"/>
                <path d="M46 33C50 33 54 35 54 40C54 45 49 49 49 49C49 49 45 45 46 33Z" fill="#5eead4"/>
                <path d="M45.5 41.5L40 46" stroke="white" strokeWidth="2" strokeLinecap="round"/>
              </svg>
            </div>
              <div>
                <h3 className="text-xl font-bold text-slate-900 mb-3 font-sans">Đẳng cấp Việt Nam, Đánh giá cao nhất</h3>
                <p className="text-slate-600 leading-relaxed font-sans text-sm md:text-base">
                  Chúng tôi đã khắc phục mọi khuyết điểm của dịch vụ thuê xe truyền thống. Điểm số của chúng tôi trên Google là minh chứng rõ ràng nhất.
                </p>
              </div>
            </div>
          </div>
        </motion.div>
      )}

      {user?.role === 'OWNER' && renderBookingForm('-mt-32 mb-8')}

      <motion.section 
        id="fleet-section"
        initial={{ opacity: 0, y: 50 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.8, ease: "easeOut" }}
        aria-labelledby="fleet-heading" 
        className="relative z-20 w-full max-w-5xl mx-auto px-4 mb-20"
      >
        {/* Animated Background Blobs */}
        <div className="absolute top-0 left-1/4 w-96 h-96 bg-[#00C6DD]/15 rounded-full mix-blend-multiply filter blur-3xl opacity-50 animate-blob pointer-events-none"></div>
        <div className="absolute top-0 right-1/4 w-96 h-96 bg-[#9B00DD]/15 rounded-full mix-blend-multiply filter blur-3xl opacity-50 animate-blob animation-delay-2000 pointer-events-none"></div>
        <div className="absolute -bottom-32 left-1/3 w-96 h-96 bg-[#00E5FF]/10 rounded-full mix-blend-multiply filter blur-3xl opacity-50 animate-blob animation-delay-4000 pointer-events-none"></div>

        {user?.role !== 'OWNER' ? (
          <div className="relative">
            <header className="text-center mb-12 mt-16 w-full max-w-full mx-auto flex flex-col items-center px-4" style={{ fontFamily: "'Montserrat', sans-serif" }}>
              <div className="text-[13px] font-[900] tracking-[0.25em] uppercase mb-6 bg-clip-text text-transparent bg-gradient-to-r from-[#00C6DD] via-[#9B00DD] to-[#00C6DD] bg-[length:200%_auto] animate-gradient-x">
                ĐẶT XE NGAY
              </div>
              <h2 id="fleet-heading" className="text-3xl md:text-4xl lg:text-[44px] font-[800] text-[#2D3748] mb-5 tracking-tight w-full">
                Giá trọn gói chỉ từ 700.000đ trên ngày
              </h2>
              <p className="text-slate-500 text-base md:text-[17px] font-[500] leading-relaxed max-w-5xl mx-auto">
                Công nghệ xe điện mang đến sự kết hợp hoàn hảo giữa thiết kế và kỹ thuật để tạo ra một trải nghiệm lái xe tuyệt vời vượt ngoài mong đợi.
              </p>
            </header>
            {renderBookingForm('mb-16')}
          </div>
        ) : (
          <header className="flex items-center justify-between mb-8">
            <h2 id="fleet-heading" className="text-3xl font-semibold text-slate-900 tracking-tight">
              Danh Sách Xe Của Bạn
            </h2>
            <nav aria-label="Fleet pagination" className="flex gap-3">
              <button type="button" aria-label="Xe trước đó" className="w-10 h-10 rounded-full bg-white border border-slate-200 shadow-sm flex items-center justify-center hover:bg-slate-50 transition-colors focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40">
                <ChevronLeftIcon className="w-5 h-5 text-slate-400" aria-hidden="true" />
              </button>
              <button type="button" aria-label="Xe tiếp theo" className="w-10 h-10 rounded-full bg-[#0F172A] border border-[#0F172A] shadow-md flex items-center justify-center hover:bg-slate-800 transition-colors focus:outline-none focus:ring-2 focus:ring-[#00E5FF]/40">
                <ChevronRightIcon className="w-5 h-5 text-white" aria-hidden="true" />
              </button>
            </nav>
          </header>
        )}

        <motion.div 
          className={`grid grid-cols-1 md:grid-cols-3 gap-6 relative transition-opacity duration-300 ${loadingVehicles && vehicles.length > 0 ? 'opacity-50 pointer-events-none' : ''}`}
          initial="hidden"
          animate="visible"
          variants={{
            hidden: { opacity: 0 },
            visible: { opacity: 1, transition: { staggerChildren: 0.15 } }
          }}
        >
          {loadingVehicles && vehicles.length === 0 ? (
            <div className="w-full col-span-1 md:col-span-2 lg:col-span-3 text-center py-20">Đang tải danh sách xe...</div>
          ) : filteredVehicles.length > 0 ? (
            filteredVehicles.map((vehicle, idx) => (
              <motion.article 
                key={vehicle.id} 
                variants={{
                  hidden: { opacity: 0, y: 30 },
                  visible: { opacity: 1, y: 0, transition: { duration: 0.6, ease: "easeOut" } }
                }}
                onClick={() => {
                  if (user?.role === 'OWNER') {
                    setSelectedVehicleForAction(vehicle);
                  } else {
                    setSelectedVehicleId(vehicle.id);
                  }
                }}
                className={`fleet-card flex flex-col relative overflow-hidden group transition-all duration-500 bg-white/95 backdrop-blur-md rounded-2xl border border-slate-200 cursor-pointer hover:shadow-[0_20px_40px_rgba(0,198,221,0.12)] hover:-translate-y-2`} 
                tabIndex="0"
              >
                {/* Status Badge */}
                <div className="absolute top-4 left-4 bg-white/90 backdrop-blur px-3 py-1.5 rounded-full text-xs font-bold text-slate-700 shadow-sm z-10 border border-slate-100 flex items-center gap-1.5">
                  <span className={`w-2.5 h-2.5 rounded-full ${vehicle.status === 'AVAILABLE' ? 'bg-green-500' : vehicle.status === 'RENTED' ? 'bg-blue-500' : 'bg-yellow-400'}`}></span>
                  {vehicle.status === 'AVAILABLE' ? 'Đang rảnh' : vehicle.status === 'RENTED' ? 'Đang được thuê' : 'Đang bảo trì'}
                </div>

                {/* Image Section */}
                <div className="p-8 pb-4">
                  <img 
                    src={vehicle.images && vehicle.images.length > 0 ? vehicle.images[0] : heroCarImg} 
                    alt={`${vehicle.brand} ${vehicle.model}`} 
                    className="w-full h-40 object-contain mix-blend-multiply group-hover:scale-105 transition-all duration-500" 
                  />
                </div>
                
                <hr className="w-full border-slate-100 m-0" />
                
                {/* Content Section */}
                <div className="p-8 pt-6 flex flex-col flex-grow">
                  <h3 className="text-xl font-bold mb-2 text-center text-slate-900">{vehicle.brand} {vehicle.model}</h3>
                  {vehicle.distanceText && (
                    <div className="text-sm font-bold text-center text-[#00C6DD] mb-3 px-3 bg-[#00C6DD]/10 w-fit mx-auto rounded-full py-1">
                      Cách bạn: {vehicle.distanceText}
                    </div>
                  )}
                  <p className="text-sm text-slate-500 text-center mb-6 px-2 line-clamp-2" title={vehicle.description}>
                    {vehicle.description || 'Trải nghiệm di chuyển êm ái, tiện nghi và không gian rộng rãi'}
                  </p>
                  
                  {/* Features List */}
                  <ul className="list-disc ml-5 text-sm text-slate-500 space-y-3 mb-8 flex-grow">
                    <li>Giá thuê: <strong>{vehicle.hourlyRate?.toLocaleString('vi-VN')}đ/giờ</strong> hoặc <strong>{vehicle.dailyRate?.toLocaleString('vi-VN')}đ/ngày</strong></li>
                    <li>Thiết kế {vehicle.seats} chỗ ngồi rộng rãi</li>
                    <li>Sản xuất năm {vehicle.year}</li>
                  </ul>

                  <div className="mt-auto">
                    {user?.role !== 'OWNER' && (() => {
                      const pendingR = myRentals.find(r => r.vehicleId === vehicle.id && (r.status === 'PENDING_APPROVAL' || r.status === 'AWAITING_PAYMENT'));
                      const activeR = myRentals.find(r => r.vehicleId === vehicle.id && (r.status === 'APPROVED' || r.status === 'ACTIVE'));
                      
                      return (
                        <motion.button 
                          whileHover={{ scale: 1.03 }}
                          whileTap={{ scale: 0.97 }}
                          className={`relative overflow-hidden w-full font-bold py-3.5 px-4 rounded-full transition-all duration-300 text-sm shadow-md group-hover:shadow-lg ${
                            activeR
                              ? 'bg-gradient-to-r from-green-500 to-green-600 text-white'
                              : pendingR
                                ? 'bg-gradient-to-r from-orange-400 to-orange-500 text-white'
                                : 'bg-gradient-to-r from-[#2B3440] to-[#1E2530] text-white hover:from-[#1E2530] hover:to-black'
                          }`}
                        >
                          <span className="relative z-10">
                            {activeR
                              ? 'Bạn đang thuê xe này'
                              : pendingR
                                ? 'Đang chờ xác nhận'
                                : 'Thuê xe'}
                          </span>
                          {!activeR && !pendingR && (
                            <div className="absolute inset-0 h-full w-full bg-gradient-to-r from-transparent via-white/20 to-transparent -translate-x-full group-hover:animate-shimmer z-0"></div>
                          )}
                        </motion.button>
                      );
                    })()}
                  </div>
                </div>
              </motion.article>
            ))
          ) : (
            <div className="w-full col-span-1 md:col-span-2 lg:col-span-3 text-center py-20 bg-slate-50/50 backdrop-blur-sm rounded-3xl border border-slate-100">
              <p className="text-slate-500 font-medium">
                {user?.role === 'OWNER' 
                  ? (filterStatus ? 'Không có xe nào phù hợp với trạng thái lọc.' : 'Bạn chưa có chiếc xe nào. Hãy nhấn "Thêm Xe Mới" để bắt đầu!')
                  : 'Không tìm thấy chiếc xe nào phù hợp với bộ lọc của bạn.'}
              </p>
              {user?.role !== 'OWNER' && (
                <button 
                  onClick={() => {
                    setFilterBrand('');
                    setFilterSeats('');
                    setSearchKeyword('');
                    setFilterStatus('');
                  }}
                  className="mt-4 px-6 py-2 bg-white border border-slate-200 text-slate-600 rounded-full hover:bg-slate-50 transition-colors shadow-sm font-medium"
                >
                  Xóa bộ lọc
                </button>
              )}
            </div>
          )}
        </motion.div>
      </motion.section>

      {/* Modals */}
      <AddVehicleModal 
        isOpen={isAddVehicleOpen} 
        onClose={() => { setIsAddVehicleOpen(false); setEditingVehicle(null); }} 
        vehicleToEdit={editingVehicle}
      />
      
      <VehicleDetailsModal 
        isOpen={!!selectedVehicleId} 
        onClose={() => setSelectedVehicleId(null)} 
        vehicleId={selectedVehicleId} 
        onBookingComplete={() => setTriggerRefetch(prev => !prev)}
        pendingRental={myRentals.find(r => r.vehicleId === selectedVehicleId && (r.status === 'PENDING_APPROVAL' || r.status === 'AWAITING_PAYMENT' || r.status === 'APPROVED' || r.status === 'ACTIVE'))}
      />

      <ReviewModal />

      <RentalHistoryModal 
        isOpen={isRentalHistoryOpen}
        onClose={() => { setIsRentalHistoryOpen(false); setHistoryVehicleId(''); }}
        initialVehicleId={historyVehicleId}
      />

      <DailyTasksModal
        isOpen={isDailyTasksOpen}
        onClose={() => setIsDailyTasksOpen(false)}
      />

      <RevenueDetailsModal 
        isOpen={isRevenueDetailsOpen}
        onClose={() => setIsRevenueDetailsOpen(false)}
      />

      <OwnerVehicleActionsModal
        isOpen={!!selectedVehicleForAction}
        onClose={() => setSelectedVehicleForAction(null)}
        vehicle={selectedVehicleForAction}
        onEdit={(v) => {
          setEditingVehicle(v);
          setIsAddVehicleOpen(true);
        }}
        onHistory={(v) => {
          setHistoryVehicleId(v.id);
          setIsRentalHistoryOpen(true);
        }}
      />

    </section>
  );
}
