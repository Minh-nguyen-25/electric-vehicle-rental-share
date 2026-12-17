import React, { useState, useEffect, useRef, useCallback } from 'react';
import { MapContainer, TileLayer, Marker, Polyline, useMap, useMapEvents } from 'react-leaflet';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { XMarkIcon, PlusIcon, TrashIcon, CheckCircleIcon } from '@heroicons/react/24/outline';
import { createTripPostApi } from '../../services/api';

// ─── Leaflet setup ────────────────────────────────────────────────────────────
delete L.Icon.Default.prototype._getIconUrl;
L.Icon.Default.mergeOptions({
  iconRetinaUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png',
  iconUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png',
  shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',
});
const makeIcon = (color) => new L.Icon({
  iconUrl: `https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-${color}.png`,
  shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',
  iconSize: [25, 41], iconAnchor: [12, 41], popupAnchor: [1, -34],
});
const greenIcon  = makeIcon('green');
const redIcon    = makeIcon('red');
const yellowIcon = makeIcon('yellow');

function MapBoundsFitter({ points, activePos }) {
  const map = useMap();
  useEffect(() => {
    // Nếu có điểm đang active (vừa search xong hoặc click), bay tới đó
    if (activePos) {
      map.flyTo([activePos.lat, activePos.lng], 15, { duration: 1.5 });
    }
    // Nếu không, fit bounds tất cả các điểm
    else if (points?.length >= 2) {
      const bounds = L.latLngBounds(points.map(p => [p.lat, p.lng]));
      map.fitBounds(bounds, { padding: [55, 55], maxZoom: 14 });
    } else if (points?.length === 1) {
      map.flyTo([points[0].lat, points[0].lng], 15, { duration: 1.5 });
    }
  }, [points, activePos, map]);

  useEffect(() => {
    // Sửa lỗi map hiển thị xám khi component vừa mount trong modal
    const timer = setTimeout(() => {
      map.invalidateSize();
    }, 400);
    return () => clearTimeout(timer);
  }, [map]);

  return null;
}

function MapClickHandler({ onClick }) {
  useMapEvents({ click: (e) => onClick(e.latlng) });
  return null;
}

// ─── Geocoding utilities ──────────────────────────────────────────────────────
const formatVietnameseAddress = (p) => {
  const addPfx = (val, pfx) => val && !/^(quận|huyện|phường|xã|thị trấn|thị xã|tỉnh|thành phố|tp)/i.test(val) ? `${pfx} ${val}` : val;
  const state = addPfx(p.state, 'Tỉnh');
  const isMajorCity = ['hà nội', 'hồ chí minh', 'đà nẵng', 'hải phòng', 'cần thơ'].includes(p.city?.toLowerCase());
  const city = addPfx(p.city, isMajorCity ? 'Thành phố' : (p.state ? 'Huyện/Thành phố' : 'Tỉnh/TP'));
  const county = addPfx(p.county, 'Huyện');
  const district = addPfx(p.district, (isMajorCity || p.county) ? 'Phường' : 'Huyện');
  const locality = addPfx(p.locality, 'Xã');
  
  const parts = [
    p.name, 
    p.housenumber ? `Số ${p.housenumber}` : null, 
    p.street, 
    locality, district, county, city, state
  ].filter(Boolean);
  
  return parts.filter((v, i, a) => a.indexOf(v) === i).join(', ');
};

async function reverseGeocode(lat, lng) {
  try {
    const res = await fetch(`https://photon.komoot.io/reverse?lon=${lng}&lat=${lat}&lang=default`);
    const data = await res.json();
    if (!data.features || data.features.length === 0) return null;
    const p = data.features[0].properties;
    return {
      name: p.name || p.street || 'Vị trí của bạn',
      address: formatVietnameseAddress(p), 
      lat, lng,
    };
  } catch { return null; }
}

async function searchGeocode(query) {
  try {
    const searchQuery = query.toLowerCase().includes('việt nam') || query.toLowerCase().includes('vietnam') 
      ? query 
      : `${query}, Việt Nam`;
    const res = await fetch(`https://photon.komoot.io/api/?q=${encodeURIComponent(searchQuery)}&limit=8&lang=default`);
    const data = await res.json();
    return data.features.map(f => {
      const p = f.properties;
      return {
        name: p.name || p.street || 'Địa điểm',
        address: formatVietnameseAddress(p),
        lat: f.geometry.coordinates[1],
        lng: f.geometry.coordinates[0],
      };
    });
  } catch {
    return [];
  }
}

async function fetchRoutes(origin, destination, waypoints = []) {
  const allPts = [origin, ...waypoints.filter(Boolean), destination];
  const coordStr = allPts.map(p => `${p.lng},${p.lat}`).join(';');
  const res = await fetch(`https://router.project-osrm.org/route/v1/driving/${coordStr}?overview=full&geometries=geojson&alternatives=true`);
  const d = await res.json();
  if (!d.routes?.length) return [];
  return d.routes.slice(0, 3).map((r, i) => ({
    index: i, coords: r.geometry.coordinates.map(([lng, lat]) => [lat, lng]),
    distance: (r.distance / 1000).toFixed(1),
    duration: Math.round(r.duration / 60),
  }));
}

function formatDuration(mins) {
  if (mins < 60) return `${mins} phút`;
  const h = Math.floor(mins / 60); const m = mins % 60;
  return m > 0 ? `${h} giờ ${m} phút` : `${h} giờ`;
}

// ─── LocationInput ────────────────────────────────────────────────────────────
function LocationInput({ label, colorClass, dot, value, onSelect, placeholder, isActive, onFocus, autoFocus }) {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [open, setOpen] = useState(false);
  const [searching, setSearching] = useState(false);
  const [locating, setLocating] = useState(false);
  const [dropPos, setDropPos] = useState({});
  const inputRef = useRef(null);
  const debounce = useRef(null);

  useEffect(() => { setQuery(value?.name || ''); }, [value]);
  useEffect(() => { if (autoFocus && inputRef.current) setTimeout(() => inputRef.current?.focus(), 150); }, [autoFocus]);

  const handleChange = (e) => {
    const q = e.target.value; setQuery(q);
    if (!q) { onSelect(null); setResults([]); setOpen(false); return; }
    if (inputRef.current) {
      const r = inputRef.current.getBoundingClientRect();
      setDropPos({ top: r.bottom + 4, left: r.left, width: r.width });
    }
    setOpen(true);
    clearTimeout(debounce.current);
    debounce.current = setTimeout(async () => {
      setSearching(true);
      const r = await searchGeocode(q).catch(() => []);
      setResults(r); setSearching(false);
    }, 450);
  };

  const handleSelect = (r) => { onSelect(r); setQuery(r.name); setResults([]); setOpen(false); };

  const handleCurrentLocation = async (e) => {
    e.preventDefault();
    if (!navigator.geolocation) { alert('Trình duyệt của bạn không hỗ trợ định vị.'); return; }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        let place = await reverseGeocode(pos.coords.latitude, pos.coords.longitude);
        if (!place) {
          place = {
             name: 'Vị trí hiện tại',
             address: `Kinh vĩ độ: ${pos.coords.latitude.toFixed(5)}, ${pos.coords.longitude.toFixed(5)}`,
             lat: pos.coords.latitude,
             lng: pos.coords.longitude
          };
        }
        handleSelect(place);
        onFocus(); // Ensure this field becomes/stays active for the map flyTo
        setLocating(false);
      },
      (err) => {
        alert('Không thể lấy vị trí. Vui lòng cấp quyền truy cập vị trí cho trình duyệt (Lỗi: ' + err.message + ').');
        setLocating(false);
      },
      { enableHighAccuracy: false, timeout: 15000, maximumAge: 10000 }
    );
  };

  useEffect(() => {
    const h = (e) => { if (!e.target.closest(`[data-lid="${label}"]`)) setOpen(false); };
    document.addEventListener('mousedown', h);
    return () => document.removeEventListener('mousedown', h);
  }, [label]);

  return (
    <div data-lid={label} className="relative">
      <div className="flex items-center justify-between mb-1.5">
        <label className={`text-[11px] font-bold uppercase tracking-wider block ${colorClass}`}>
          {label}
          {isActive && <span className="ml-2 text-[10px] font-normal text-[#79d6b1] animate-pulse">(Đang chọn...)</span>}
        </label>
        <button 
          type="button" 
          onClick={handleCurrentLocation}
          disabled={locating}
          className="flex items-center gap-1.5 text-[10px] text-[#79d6b1] hover:text-white transition-colors disabled:opacity-50"
        >
          {locating ? (
             <div className="w-3 h-3 border-2 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />
          ) : (
            <svg className="w-3.5 h-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M17.657 16.657L13.414 20.9a1.998 1.998 0 01-2.827 0l-4.244-4.243a8 8 0 1111.314 0z" /><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M15 11a3 3 0 11-6 0 3 3 0 016 0z" /></svg>
          )}
          <span>{locating ? 'Đang định vị...' : 'Vị trí của tôi'}</span>
        </button>
      </div>
      <div className="relative">
        <div className={`absolute left-3 top-1/2 -translate-y-1/2 w-2 h-2 rounded-full flex-shrink-0 ${dot}`} />
        <input ref={inputRef}
          onFocus={() => { onFocus(); if (query) setOpen(true); }}
          className={`w-full bg-[#0c1c17] rounded-xl pl-7 pr-3 py-2.5 text-white placeholder-gray-700 focus:outline-none text-sm transition-all border ${
            isActive ? 'border-[#79d6b1] ring-1 ring-[#79d6b1]/30 bg-[#0a2018]' : 'border-white/8 focus:border-white/20'
          }`}
          placeholder={placeholder} value={query} onChange={handleChange} autoComplete="off"
        />
      </div>
      {value && <p className="text-[10px] text-gray-500 mt-1 truncate">{value.address}</p>}

      {open && (searching || results.length > 0) && (
        <div style={{ position: 'fixed', top: dropPos.top, left: dropPos.left, width: dropPos.width, zIndex: 99999 }}
          className="bg-[#0c1c17] border border-[#79d6b1]/30 rounded-xl shadow-[0_10px_40px_rgba(0,0,0,0.5)] overflow-hidden">
          {searching && <div className="px-4 py-3 text-xs text-[#79d6b1]">Đang tìm kiếm...</div>}
          {results.map((r, i) => (
            <button key={i} className="w-full text-left px-4 py-3 hover:bg-[#79d6b1]/15 border-b border-white/5 last:border-0 transition-colors"
              onMouseDown={e => { e.preventDefault(); handleSelect(r); }}>
              <p className="text-white text-sm font-medium truncate">{r.name}</p>
              <p className="text-gray-500 text-[11px] truncate mt-0.5">{r.address}</p>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

// ─── Route selection card ─────────────────────────────────────────────────────
const ROUTE_COLORS  = ['#79d6b1', '#fbbf24', '#f87171'];
const ROUTE_LABELS  = ['Nhanh nhất', 'Đường khác', 'Đường khác'];

function RouteCard({ route, selected, onSelect }) {
  const color = ROUTE_COLORS[route.index];
  return (
    <button onClick={onSelect}
      className={`w-full flex items-center gap-3 px-3 py-3 rounded-xl border text-left transition-all ${
        selected ? 'border-[#79d6b1]/50 bg-[#79d6b1]/8' : 'border-white/8 hover:border-white/15'
      }`}>
      <div className="flex-shrink-0 w-1 h-10 rounded-full" style={{ backgroundColor: color }} />
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <span className="text-white text-sm font-semibold">{route.distance} km</span>
          {selected && <CheckCircleIcon className="w-3.5 h-3.5 text-[#79d6b1]" />}
        </div>
        <p className="text-gray-500 text-xs">{formatDuration(route.duration)} · {ROUTE_LABELS[route.index]}</p>
      </div>
      <div className={`flex-shrink-0 w-5 h-5 rounded-full border-2 flex items-center justify-center ${selected ? 'border-[#79d6b1]' : 'border-gray-700'}`}>
        {selected && <div className="w-2.5 h-2.5 rounded-full bg-[#79d6b1]" />}
      </div>
    </button>
  );
}

// ─── Constants ────────────────────────────────────────────────────────────────
const VEHICLE_TYPES = [
  { value: 'XE_OTO_KHAC', label: 'Ô tô' },
  { value: 'XE_MAY_XANG', label: 'Xe máy' },
];
const GENDER_PREFS = [{ value: 'ALL', label: 'Tất cả giới tính' }, { value: 'MALE_ONLY', label: 'Chỉ Nam' }, { value: 'FEMALE_ONLY', label: 'Chỉ Nữ' }];
const LUGGAGE_OPTIONS = [{ value: 'NONE', label: 'Không có' }, { value: 'SMALL', label: 'Nhỏ (balo, túi)' }, { value: 'MEDIUM', label: 'Trung bình (vali nhỏ)' }, { value: 'LARGE', label: 'Lớn (vali to)' }];
const RIDE_RULES = ['Không hút thuốc', 'Không mang thú cưng', 'Không mang thức ăn có mùi', 'Đúng giờ, không chờ trễ', 'Không nói chuyện lớn', 'Trẻ em cần ghế riêng'];
const STEPS = ['Tuyến đường & Bản đồ', 'Phương tiện & Chi phí', 'Tùy chọn'];

// ─── Main ─────────────────────────────────────────────────────────────────────
export default function PostTripModal({ isOpen, onClose, onSuccess }) {
  const [step, setStep] = useState(1);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const [origin, setOriginState] = useState(null);
  const [destination, setDestinationState] = useState(null);
  const [waypoints, setWaypoints] = useState([]);
  const [depDate, setDepDate] = useState('');
  const [depTime, setDepTime] = useState('');

  // activeField tracks which input is currently focused ('origin', 'destination', or index for waypoints)
  const [activeField, setActiveField] = useState('origin');
  const [lastSelectedPos, setLastSelectedPos] = useState(null); // Used to flyTo map
  const [geocoding, setGeocoding] = useState(false);
  const [autoFocusDest, setAutoFocusDest] = useState(false);

  const [availableRoutes, setAvailableRoutes] = useState([]);
  const [selectedRoute, setSelectedRoute] = useState(0);
  const [routesLoading, setRoutesLoading] = useState(false);

  const [vehicleType, setVehicleType] = useState('XE_OTO_KHAC');
  const [vehicleDesc, setVehicleDesc] = useState('');
  const [totalSeats, setTotalSeats] = useState(4);
  const [availableSeats, setAvailableSeats] = useState(3);
  const [estimatedCost, setEstimatedCost] = useState('');
  const [costNote, setCostNote] = useState('');

  const [luggage, setLuggage] = useState('SMALL');
  const [genderPref, setGenderPref] = useState('ALL');
  const [driverGender, setDriverGender] = useState('MALE');
  const [rules, setRules] = useState([]);
  const [description, setDescription] = useState('');

  const isMotorbike = vehicleType === 'XE_MAY_DIEN' || vehicleType === 'XE_MAY_XANG';
  const allPoints = [origin, ...waypoints.filter(Boolean), destination].filter(Boolean);

  const computeRoutes = useCallback(async (o, d, wps = []) => {
    if (!o || !d) return;
    setRoutesLoading(true); setAvailableRoutes([]);
    try {
      const routes = await fetchRoutes(o, d, wps);
      setAvailableRoutes(routes); setSelectedRoute(0);
    } catch { /* route suggestions are optional; keep the form usable */ }
    finally { setRoutesLoading(false); }
  }, []);

  const handleOriginSelect = useCallback((place) => {
    setOriginState(place);
    if (place) {
      setLastSelectedPos({ lat: place.lat, lng: place.lng });
      setActiveField('destination');
      setAutoFocusDest(true);
      setTimeout(() => setAutoFocusDest(false), 500);
      if (destination) computeRoutes(place, destination, waypoints);
    }
  }, [destination, waypoints, computeRoutes]);

  const handleDestinationSelect = useCallback((place) => {
    setDestinationState(place);
    if (place) {
      setLastSelectedPos({ lat: place.lat, lng: place.lng });
      if (origin) computeRoutes(origin, place, waypoints);
    }
  }, [origin, waypoints, computeRoutes]);

  useEffect(() => {
    if (origin && destination) computeRoutes(origin, destination, waypoints);
  }, [JSON.stringify(waypoints)]);

  // Seamless Map Click: updates the currently active field
  const handleMapClick = useCallback(async (latlng) => {
    if (geocoding) return;
    setGeocoding(true);
    const place = await reverseGeocode(latlng.lat, latlng.lng);
    if (place) {
      if (activeField === 'origin') {
        handleOriginSelect(place);
      } else if (activeField === 'destination') {
        handleDestinationSelect(place);
      } else if (typeof activeField === 'number') {
        setWaypoints(prev => { const w = [...prev]; w[activeField] = place; return w; });
        setLastSelectedPos({ lat: place.lat, lng: place.lng });
        if (origin && destination) computeRoutes(origin, destination, [...waypoints.slice(0, activeField), place, ...waypoints.slice(activeField + 1)]);
      }
    }
    setGeocoding(false);
  }, [activeField, geocoding, handleOriginSelect, handleDestinationSelect]);

  const addWaypoint = () => {
    const newIdx = waypoints.length;
    setWaypoints(p => [...p, null]);
    setActiveField(newIdx); // Focus the new waypoint immediately
  };
  
  const removeWaypoint = i => setWaypoints(p => p.filter((_, j) => j !== i));
  const setWaypoint = (i, val) => {
    setWaypoints(p => { const c = [...p]; c[i] = val; return c; });
    if (val) setLastSelectedPos({ lat: val.lat, lng: val.lng });
  };
  const toggleRule = r => setRules(p => p.includes(r) ? p.filter(x => x !== r) : [...p, r]);

  const reset = () => {
    setStep(1); setError(''); setActiveField('origin'); setLastSelectedPos(null);
    setOriginState(null); setDestinationState(null); setWaypoints([]);
    setDepDate(''); setDepTime(''); setAvailableRoutes([]); setSelectedRoute(0); setAutoFocusDest(false);
  };
  const handleClose = () => { reset(); onClose(); };

  const handleSubmit = async () => {
    if (!origin || !destination) { setError('Vui lòng chọn điểm xuất phát và điểm đến.'); return; }
    if (!depDate || !depTime) { setError('Vui lòng chọn ngày và giờ khởi hành.'); return; }
    setSubmitting(true); setError('');
    try {
      await createTripPostApi({
        postType: 'DRIVER_OFFER',
        originName: origin.name, originAddress: origin.address, originLat: origin.lat, originLng: origin.lng,
        destinationName: destination.name, destinationAddress: destination.address, destinationLat: destination.lat, destinationLng: destination.lng,
        waypoints: waypoints.filter(Boolean).map(w => ({ name: w.name, address: w.address, lat: w.lat, lng: w.lng })),
        departureTime: `${depDate}T${depTime}:00`,
        vehicleType, vehicleDescription: vehicleDesc, 
        totalSeats: isMotorbike ? 1 : parseInt(totalSeats, 10),
        availableSeats: isMotorbike ? 1 : parseInt(availableSeats, 10),
        estimatedCost: estimatedCost ? parseInt(estimatedCost, 10) : null, costNote, luggageAllowance: luggage, genderPreference: genderPref, driverGender, rideRules: rules, description,
      });
      alert('Đăng chuyến đi thành công!');
      window.dispatchEvent(new Event('trip-posted'));
      onSuccess?.(); handleClose();
    } catch (e) { setError(e.message || 'Đã xảy ra lỗi, vui lòng thử lại.'); }
    finally { setSubmitting(false); }
  };

  if (!isOpen) return null;

  const mapCenter = allPoints.length > 0 ? [allPoints[0].lat, allPoints[0].lng] : [21.0285, 105.8542];
  
  let mapInstruction = '';
  if (geocoding) mapInstruction = '⏳ Đang lấy địa chỉ...';
  else if (activeField === 'origin') mapInstruction = '📍 Bấm lên bản đồ để chọn ĐIỂM XUẤT PHÁT';
  else if (activeField === 'destination') mapInstruction = '🏁 Bấm lên bản đồ để chọn ĐIỂM ĐẾN';
  else if (typeof activeField === 'number') mapInstruction = `🔀 Bấm lên bản đồ để chọn ĐIỂM DỪNG #${activeField + 1}`;

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center p-3 md:p-5">
      <div className="absolute inset-0 bg-black/80 backdrop-blur-sm" onClick={handleClose} />
      <div className="relative z-10 w-full bg-[#07100e] border border-white/10 rounded-2xl shadow-2xl flex flex-col overflow-hidden" style={{ maxWidth: '1100px', maxHeight: '94vh', height: '94vh' }} onClick={e => e.stopPropagation()}>
        
        {/* Header */}
        <div className="flex-shrink-0 flex items-center justify-between px-6 py-4 border-b border-white/8">
          <div>
            <h2 className="text-base font-bold text-white tracking-widest uppercase">Đăng chuyến đi mới</h2>
            <p className="text-[11px] text-gray-600 mt-0.5">Tài xế đề xuất chuyến · Tìm bạn đồng hành</p>
          </div>
          <div className="hidden md:flex items-center gap-1">
            {STEPS.map((label, idx) => (
              <React.Fragment key={idx}>
                <div className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs transition-all ${step === idx + 1 ? 'bg-[#79d6b1]/15 text-[#79d6b1] font-semibold border border-[#79d6b1]/30' : step > idx + 1 ? 'text-gray-600' : 'text-gray-700'}`}>
                  <span className={`w-4 h-4 rounded-full flex items-center justify-center text-[10px] font-bold flex-shrink-0 ${step === idx + 1 ? 'bg-[#79d6b1] text-[#07100e]' : step > idx + 1 ? 'bg-[#79d6b1]/20 text-[#79d6b1]' : 'bg-white/8 text-gray-600'}`}>{idx + 1}</span>
                  {label}
                </div>
                {idx < STEPS.length - 1 && <div className="w-5 h-px bg-white/8" />}
              </React.Fragment>
            ))}
          </div>
          <button onClick={handleClose} className="w-8 h-8 rounded-full bg-white/5 hover:bg-white/10 flex items-center justify-center text-gray-500 hover:text-white transition-colors"><XMarkIcon className="w-4 h-4" /></button>
        </div>

        {/* ── STEP 1 ────────────────────────────────────────────────────── */}
        {step === 1 && (
          <div className="flex-1 min-h-0 flex flex-col md:flex-row">
            {/* LEFT PANEL */}
            <div className="w-full md:w-[340px] flex-shrink-0 overflow-y-auto px-5 py-4 space-y-4 border-r border-white/8">
              
              <LocationInput
                label="📍 Điểm xuất phát *" colorClass="text-emerald-400" dot="bg-emerald-400"
                value={origin} onSelect={handleOriginSelect} placeholder="Gõ tên hoặc click bản đồ..."
                isActive={activeField === 'origin'} onFocus={() => setActiveField('origin')}
              />

              {waypoints.map((wp, i) => (
                <div key={i} className="flex items-start gap-2">
                  <div className="flex-1">
                    <LocationInput
                      label={`🔀 Điểm dừng #${i + 1}`} colorClass="text-amber-400" dot="bg-amber-400"
                      value={wp} onSelect={v => setWaypoint(i, v)} placeholder="Gõ tên hoặc click bản đồ..."
                      isActive={activeField === i} onFocus={() => setActiveField(i)}
                    />
                  </div>
                  <button onClick={() => removeWaypoint(i)} className="mt-6 w-[42px] h-[42px] rounded-xl bg-red-500/10 border border-red-500/20 flex items-center justify-center text-red-400 hover:bg-red-500/20 transition-colors flex-shrink-0">
                    <TrashIcon className="w-4 h-4" />
                  </button>
                </div>
              ))}

              <button onClick={addWaypoint} className="flex items-center gap-1.5 text-xs text-gray-500 hover:text-amber-400 transition-colors">
                <PlusIcon className="w-3.5 h-3.5" /> Thêm điểm dừng giữa chặng
              </button>

              <LocationInput
                label="🏁 Điểm đến *" colorClass="text-red-400" dot="bg-red-400"
                value={destination} onSelect={handleDestinationSelect} placeholder="Gõ tên hoặc click bản đồ..."
                isActive={activeField === 'destination'} onFocus={() => setActiveField('destination')}
                autoFocus={autoFocusDest}
              />

              {/* Routes loading */}
              {routesLoading && (
                <div className="flex items-center gap-3 px-4 py-3 bg-[#0a2018] rounded-xl border border-[#79d6b1]/20">
                  <div className="w-4 h-4 border-2 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />
                  <span className="text-sm text-[#79d6b1] font-medium">Đang tính 3 tuyến đường...</span>
                </div>
              )}

              {/* Route selector */}
              {availableRoutes.length > 0 && !routesLoading && (
                <div className="space-y-2 mt-2">
                  <p className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-2">Chọn tuyến đường tối ưu</p>
                  {availableRoutes.map(route => (
                    <RouteCard key={route.index} route={route} selected={selectedRoute === route.index} onSelect={() => setSelectedRoute(route.index)} />
                  ))}
                </div>
              )}

              {/* Thời gian — chỉ show khi đã chọn xong route */}
              {(availableRoutes.length > 0 || (origin && destination)) && (
                <div className="pt-2">
                  <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-2 block">⏰ Thời gian khởi hành *</label>
                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <p className="text-[10px] text-gray-700 mb-1">Ngày</p>
                      <div className="relative">
                        <input type="date" min={new Date().toISOString().split('T')[0]} onClick={e => e.target.showPicker?.()} className="absolute inset-0 w-full h-full opacity-0 cursor-pointer z-10" value={depDate} onChange={e => setDepDate(e.target.value)} />
                        <div className="w-full bg-[#0c1c17] border border-white/8 rounded-xl px-3 py-2 text-sm flex justify-between items-center pointer-events-none">
                          <span className={depDate ? "text-white" : "text-gray-500"}>{depDate ? depDate.split('-').reverse().join('/') : "Chọn ngày"}</span>
                          <svg className="w-4 h-4 text-white" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z" /></svg>
                        </div>
                      </div>
                    </div>
                    <div>
                      <p className="text-[10px] text-gray-700 mb-1">Giờ</p>
                      <div className="relative">
                        <input type="time" onClick={e => e.target.showPicker?.()} className="absolute inset-0 w-full h-full opacity-0 cursor-pointer z-10" value={depTime} onChange={e => setDepTime(e.target.value)} />
                        <div className="w-full bg-[#0c1c17] border border-white/8 rounded-xl px-3 py-2 text-sm flex justify-between items-center pointer-events-none">
                          <span className={depTime ? "text-white" : "text-gray-500"}>{depTime || "Chọn giờ"}</span>
                          <svg className="w-4 h-4 text-white" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z" /></svg>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              )}
            </div>

            {/* RIGHT PANEL — Full map */}
            <div className="flex-1 flex flex-col min-h-0 relative">
              
              {/* Map instruction */}
              <div className="absolute top-4 left-1/2 -translate-x-1/2 z-[999] bg-[#0a1a15]/90 backdrop-blur-md border border-[#79d6b1]/40 rounded-full px-5 py-2.5 text-sm text-[#79d6b1] font-medium shadow-[0_4px_20px_rgba(121,214,177,0.15)] flex items-center gap-2 pointer-events-none">
                {mapInstruction}
              </div>

              {/* Map legend */}
              <div className="absolute bottom-4 left-3 z-[998] bg-[#07100e]/80 backdrop-blur rounded-xl px-3 py-2.5 text-[10px] space-y-1.5 pointer-events-none">
                <div className="flex items-center gap-1.5 text-gray-400"><div className="w-2 h-2 rounded-full bg-emerald-400" />Xuất phát</div>
                <div className="flex items-center gap-1.5 text-gray-400"><div className="w-2 h-2 rounded-full bg-red-400" />Điểm đến</div>
                <div className="flex items-center gap-1.5 text-gray-400"><div className="w-2 h-2 rounded-full bg-amber-400" />Điểm dừng</div>
              </div>

              <div className="flex-1 min-h-[400px] bg-[#07100e] w-full h-full relative">
                {/* Fallback overlay in case tiles take time to load */}
                <div className="absolute inset-0 bg-[#07100e] -z-10" />
                <MapContainer center={mapCenter} zoom={allPoints.length > 0 ? 10 : 12} style={{ height: '100%', width: '100%', minHeight: '400px', cursor: geocoding ? 'wait' : 'crosshair' }} zoomControl>
                  <TileLayer 
                    url="https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}" 
                    attribution="© Google Maps" 
                    maxZoom={20}
                  />
                  <MapBoundsFitter points={allPoints} activePos={lastSelectedPos} />
                  <MapClickHandler onClick={handleMapClick} />

                  {/* Draw routes */}
                  {availableRoutes.map(route => (
                    <Polyline key={route.index}
                      positions={route.coords}
                      pathOptions={{
                        color: ROUTE_COLORS[route.index],
                        weight: selectedRoute === route.index ? 6 : 3,
                        opacity: selectedRoute === route.index ? 0.95 : 0.3,
                        dashArray: selectedRoute === route.index ? undefined : '8, 6',
                      }}
                      eventHandlers={{ click: () => setSelectedRoute(route.index) }}
                    />
                  ))}

                  {origin && <Marker position={[origin.lat, origin.lng]} icon={greenIcon} />}
                  {waypoints.filter(Boolean).map((wp, i) => <Marker key={i} position={[wp.lat, wp.lng]} icon={yellowIcon} />)}
                  {destination && <Marker position={[destination.lat, destination.lng]} icon={redIcon} />}
                </MapContainer>
              </div>
            </div>
          </div>
        )}

        {/* ── STEP 2 ── */}
        {step === 2 && (
          <div className="flex-1 overflow-y-auto px-6 py-5 space-y-5">
            <div>
              <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-3 block">Loại phương tiện *</label>
              <div className="grid grid-cols-2 lg:grid-cols-3 gap-2">
                {VEHICLE_TYPES.map(vt => (
                  <label key={vt.value} className={`flex items-center gap-3 px-4 py-3 rounded-xl border cursor-pointer transition-all ${vehicleType === vt.value ? 'border-[#79d6b1]/40 bg-[#79d6b1]/5' : 'border-white/8 hover:border-white/15'}`}>
                    <div className={`w-4 h-4 rounded-full border-2 flex-shrink-0 flex items-center justify-center ${vehicleType === vt.value ? 'border-[#79d6b1]' : 'border-gray-700'}`}>
                      {vehicleType === vt.value && <div className="w-2 h-2 rounded-full bg-[#79d6b1]" />}
                    </div>
                    <span className={`text-sm ${vehicleType === vt.value ? 'text-white font-medium' : 'text-gray-500'}`}>{vt.label}</span>
                    <input type="radio" className="sr-only" value={vt.value} checked={vehicleType === vt.value} onChange={() => { setVehicleType(vt.value); if (vt.value.includes('MAY')) setTotalSeats(1); }} />
                  </label>
                ))}
              </div>
            </div>
            <div className="flex flex-col gap-1.5">
              <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Mô tả xe (hãng, màu, biển số)</label>
              <input className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white placeholder-gray-700 focus:outline-none focus:border-[#79d6b1]/40 text-sm" placeholder="VD: VinFast VF8 — Đen — 51G-123.45" value={vehicleDesc} onChange={e => setVehicleDesc(e.target.value)} />
            </div>
            {!isMotorbike && (
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-3 block">Số chỗ ngồi (cả xe) *</label>
                  <div className="flex items-center gap-4">
                    <button onClick={() => { const newTotal = Math.max(2, totalSeats - 1); setTotalSeats(newTotal); setAvailableSeats(a => Math.min(a, Math.max(1, newTotal - 1))); }} className="w-10 h-10 rounded-full border border-white/10 text-white text-xl hover:border-[#79d6b1]/40 transition-colors flex items-center justify-center">−</button>
                    <span className="text-3xl font-bold text-[#79d6b1] w-8 text-center">{totalSeats}</span>
                    <button onClick={() => setTotalSeats(s => Math.min(9, s + 1))} className="w-10 h-10 rounded-full border border-white/10 text-white text-xl hover:border-[#79d6b1]/40 transition-colors flex items-center justify-center">+</button>
                  </div>
                </div>
                <div>
                  <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-3 block">Số chỗ trống (chia sẻ) *</label>
                  <div className="flex items-center gap-4">
                    <button onClick={() => setAvailableSeats(s => Math.max(1, s - 1))} className="w-10 h-10 rounded-full border border-white/10 text-white text-xl hover:border-[#79d6b1]/40 transition-colors flex items-center justify-center">−</button>
                    <span className="text-3xl font-bold text-[#79d6b1] w-8 text-center">{availableSeats}</span>
                    <button onClick={() => setAvailableSeats(s => Math.min(totalSeats - 1, s + 1))} className="w-10 h-10 rounded-full border border-white/10 text-white text-xl hover:border-[#79d6b1]/40 transition-colors flex items-center justify-center">+</button>
                  </div>
                </div>
              </div>
            )}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="flex flex-col gap-1.5">
                <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Giới tính chủ xe *</label>
                <select className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white text-sm focus:outline-none focus:border-[#79d6b1]/40" value={driverGender} onChange={e => setDriverGender(e.target.value)}>
                  <option value="MALE">Nam</option>
                  <option value="FEMALE">Nữ</option>
                </select>
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Chi phí / người (VNĐ) *</label>
                <input type="number" min={0} placeholder="150000" className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white placeholder-gray-700 focus:outline-none focus:border-[#79d6b1]/40 text-sm" value={estimatedCost} onChange={e => setEstimatedCost(e.target.value)} />
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Ghi chú chi phí</label>
                <input placeholder="VD: Chia tiền xăng + phí cao tốc" className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white placeholder-gray-700 focus:outline-none focus:border-[#79d6b1]/40 text-sm" value={costNote} onChange={e => setCostNote(e.target.value)} />
              </div>
            </div>
          </div>
        )}

        {/* ── STEP 3 ── */}
        {step === 3 && (
          <div className="flex-1 overflow-y-auto px-6 py-5 space-y-5">
            <div className="grid grid-cols-2 gap-4">
              <div className="flex flex-col gap-1.5">
                <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Hành lý cho phép</label>
                <select className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white text-sm focus:outline-none focus:border-[#79d6b1]/40" value={luggage} onChange={e => setLuggage(e.target.value)}>
                  {LUGGAGE_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
                </select>
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Ưu tiên giới tính</label>
                <select className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white text-sm focus:outline-none focus:border-[#79d6b1]/40" value={genderPref} onChange={e => setGenderPref(e.target.value)}>
                  {GENDER_PREFS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
                </select>
              </div>
            </div>
            <div>
              <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500 mb-3 block">Quy định chuyến đi</label>
              <div className="grid grid-cols-2 lg:grid-cols-3 gap-2">
                {RIDE_RULES.map(rule => (
                  <button key={rule} onClick={() => toggleRule(rule)} className={`flex items-center gap-2.5 px-3 py-2.5 rounded-xl border text-left transition-all ${rules.includes(rule) ? 'border-[#79d6b1]/40 bg-[#79d6b1]/5' : 'border-white/8 hover:border-white/15'}`}>
                    <div className={`w-4 h-4 rounded flex-shrink-0 flex items-center justify-center ${rules.includes(rule) ? 'bg-[#79d6b1]' : 'border border-gray-700'}`}>
                      {rules.includes(rule) && <svg className="w-2.5 h-2.5 text-[#07100e]" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={3} d="M5 13l4 4L19 7" /></svg>}
                    </div>
                    <span className={`text-xs ${rules.includes(rule) ? 'text-[#79d6b1]' : 'text-gray-500'}`}>{rule}</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="flex flex-col gap-1.5">
              <label className="text-[11px] font-bold uppercase tracking-wider text-gray-500">Mô tả thêm</label>
              <textarea rows={4} placeholder="Yêu cầu đặc biệt, lưu ý cho hành khách..." className="bg-[#0c1c17] border border-white/8 rounded-xl px-4 py-3 text-white placeholder-gray-700 focus:outline-none focus:border-[#79d6b1]/40 text-sm resize-none" value={description} onChange={e => setDescription(e.target.value)} />
            </div>
            {error && <div className="bg-red-900/15 border border-red-500/20 rounded-xl px-4 py-3 text-red-400 text-sm">{error}</div>}
          </div>
        )}

        {/* Footer */}
        <div className="flex-shrink-0 flex items-center justify-between px-6 py-4 border-t border-white/8">
          <button onClick={() => setStep(s => Math.max(1, s - 1))} disabled={step === 1} className="px-4 py-2 rounded-xl border border-white/10 text-gray-500 hover:text-white hover:border-white/20 text-sm transition-colors disabled:opacity-20 disabled:cursor-not-allowed">← Quay lại</button>
          <div className="flex items-center gap-3">
            <div className="flex gap-1">{STEPS.map((_, i) => <div key={i} className={`w-2 h-2 rounded-full transition-all ${step === i + 1 ? 'bg-[#79d6b1]' : step > i + 1 ? 'bg-[#79d6b1]/30' : 'bg-white/10'}`} />)}</div>
            {step < 3 ? (
              <button onClick={() => setStep(s => s + 1)} className="px-5 py-2 rounded-xl bg-[#79d6b1] text-[#07100e] font-semibold text-sm hover:bg-[#8ee8c3] transition-colors shadow-[0_0_15px_rgba(121,214,177,0.3)]">Tiếp theo →</button>
            ) : (
              <button onClick={handleSubmit} disabled={submitting} className="px-5 py-2 rounded-xl bg-[#79d6b1] text-[#07100e] font-semibold text-sm hover:bg-[#8ee8c3] transition-colors shadow-[0_0_20px_rgba(121,214,177,0.4)] disabled:opacity-50 disabled:cursor-not-allowed">{submitting ? '...' : '🚗 Đăng chuyến'}</button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
