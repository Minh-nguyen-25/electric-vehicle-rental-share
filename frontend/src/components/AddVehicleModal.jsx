import React, { useState, useCallback, useRef, useEffect } from 'react';
import { XMarkIcon, CheckCircleIcon, PhotoIcon, MapPinIcon } from '@heroicons/react/24/outline';
import { createVehicleApi, updateVehicleApi } from '../services/api';
import { MapContainer, TileLayer, Marker, useMapEvents, useMap } from 'react-leaflet';
import 'leaflet/dist/leaflet.css';
import L from 'leaflet';

// Fix Leaflet marker icon issue in React
delete L.Icon.Default.prototype._getIconUrl;
L.Icon.Default.mergeOptions({
  iconRetinaUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png',
  iconUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png',
  shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',
});

// Map Click Handler Component
function LocationMarker({ position, setPosition, onLocationSelected }) {
  useMapEvents({
    click(e) {
      setPosition(e.latlng);
      if (onLocationSelected) {
        onLocationSelected(e.latlng);
      }
    },
  });

  return position === null ? null : (
    <Marker position={position}></Marker>
  );
}

function MapUpdater({ position }) {
  const map = useMap();
  useEffect(() => {
    if (position) {
      map.flyTo(position, 15);
    }
  }, [position, map]);
  return null;
}

export default function AddVehicleModal({ isOpen, onClose, vehicleToEdit }) {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);

  const [formData, setFormData] = useState({
    brand: '',
    model: '',
    year: new Date().getFullYear(),
    seats: 4,
    plateNumber: '',
    dailyRate: '',
    hourlyRate: '',
    conditionNotes: '',
    description: '',
    pickupAddress: '',
    status: 'AVAILABLE'
  });

  const [imagesBase64, setImagesBase64] = useState([]);
  const [mapPosition, setMapPosition] = useState({ lat: 21.0285, lng: 105.8542 }); // Hanoi center default

  const [addressSuggestions, setAddressSuggestions] = useState([]);
  const [showSuggestions, setShowSuggestions] = useState(false);
  const searchTimeoutRef = useRef(null);

  React.useEffect(() => {
    if (isOpen) {
      if (vehicleToEdit) {
        setFormData({
          brand: vehicleToEdit.brand || '',
          model: vehicleToEdit.model || '',
          year: vehicleToEdit.year || new Date().getFullYear(),
          seats: vehicleToEdit.seats || 4,
          plateNumber: vehicleToEdit.plateNumber || '',
          dailyRate: vehicleToEdit.dailyRate || '',
          hourlyRate: vehicleToEdit.hourlyRate || '',
          conditionNotes: vehicleToEdit.conditionNotes || '',
          description: vehicleToEdit.description || '',
          pickupAddress: vehicleToEdit.pickupAddress || '',
          status: (vehicleToEdit.status === 'RENTED' ? 'AVAILABLE' : vehicleToEdit.status) || 'AVAILABLE',
        });
        setImagesBase64(vehicleToEdit.images || []);
        if (vehicleToEdit.currentLat && vehicleToEdit.currentLng) {
          setMapPosition({ lat: vehicleToEdit.currentLat, lng: vehicleToEdit.currentLng });
        }
      } else {
        setFormData({
          brand: '',
          model: '',
          year: new Date().getFullYear(),
          seats: 4,
          plateNumber: '',
          dailyRate: '',
          hourlyRate: '',
          conditionNotes: '',
          description: '',
          pickupAddress: '',
          status: 'AVAILABLE'
        });
        setImagesBase64([]);
        setMapPosition({ lat: 21.0285, lng: 105.8542 });
      }
      setSuccessMsg(null);
      setError(null);
    }
  }, [isOpen, vehicleToEdit]);

  if (!isOpen) return null;

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData({ ...formData, [name]: value });
    setError(null);

    if (name === 'pickupAddress') {
      if (value.length > 3) {
        if (searchTimeoutRef.current) clearTimeout(searchTimeoutRef.current);
        searchTimeoutRef.current = setTimeout(async () => {
          try {
            const res = await fetch(`https://nominatim.openstreetmap.org/search?format=json&q=${encodeURIComponent(value)}&limit=5&countrycodes=vn`);
            const data = await res.json();
            setAddressSuggestions(data);
            setShowSuggestions(true);
          } catch (err) {
            console.error("Lỗi tìm địa chỉ:", err);
          }
        }, 500);
      } else {
        setAddressSuggestions([]);
        setShowSuggestions(false);
      }
    }
  };

  const handleSelectAddress = (item) => {
    setFormData({ ...formData, pickupAddress: item.display_name });
    setMapPosition({ lat: parseFloat(item.lat), lng: parseFloat(item.lon) });
    setAddressSuggestions([]);
    setShowSuggestions(false);
  };

  const handleMapClick = async (latlng) => {
    try {
      const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=json&lat=${latlng.lat}&lon=${latlng.lng}&zoom=18&addressdetails=1`);
      const data = await res.json();
      if (data && data.display_name) {
        setFormData(prev => ({ ...prev, location: data.display_name }));
      }
    } catch (err) {
      console.error("Lỗi khi lấy địa chỉ từ tọa độ:", err);
    }
  };

  const handleImageUpload = (e) => {
    const files = Array.from(e.target.files);
    
    // Read files as base64
    const promises = files.map(file => {
      return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.readAsDataURL(file);
        reader.onload = () => resolve(reader.result);
        reader.onerror = error => reject(error);
      });
    });

    Promise.all(promises).then(base64Images => {
      setImagesBase64(prev => [...prev, ...base64Images]);
    }).catch(err => {
      setError("Lỗi khi tải ảnh lên. Vui lòng thử lại.");
    });
  };

  const removeImage = (indexToRemove) => {
    setImagesBase64(imagesBase64.filter((_, idx) => idx !== indexToRemove));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    
    // Yêu cầu xác nhận vị trí
    const isLocationConfirmed = window.confirm(`Bạn có chắc chắn vị trí ghim trên bản đồ là vị trí chính xác của xe không?\n\nĐịa chỉ hiện tại: ${formData.location}\n(Khách hàng sẽ sử dụng vị trí này để nhận xe)`);
    if (!isLocationConfirmed) {
      return;
    }

    setLoading(true);
    setError(null);
    setSuccessMsg(null);

    // Prepare payload
    const payload = {
      ...formData,
      year: parseInt(formData.year),
      seats: parseInt(formData.seats),
      dailyRate: parseInt(formData.dailyRate),
      hourlyRate: parseInt(formData.hourlyRate),
      currentLat: mapPosition.lat,
      currentLng: mapPosition.lng,
      images: imagesBase64,
      frameNumber: "N/A",  // Bỏ qua theo yêu cầu nhưng backend cần
      engineNumber: "N/A"  // Bỏ qua theo yêu cầu nhưng backend cần
    };

    const submitForm = async (currentPayload) => {
      try {
        if (vehicleToEdit) {
          await updateVehicleApi(vehicleToEdit.id, currentPayload);
          setSuccessMsg("Cập nhật xe thành công!");
        } else {
          await createVehicleApi(currentPayload);
          setSuccessMsg("Thêm xe mới thành công!");
        }
        
        // Auto close after 2s
        setTimeout(() => {
          setLoading(false);
          handleClose();
        }, 2000);

      } catch (err) {
        if (err.message && err.message.includes("ACTIVE_RENTAL_WARNING")) {
          if (window.confirm("Xe đang trong thời gian cho thuê. Đổi trạng thái lúc này có thể ảnh hưởng đến người dùng hiện tại. Bạn có chắc chắn muốn tiếp tục không?")) {
            submitForm({ ...currentPayload, forceStatusChange: true });
          } else {
            setLoading(false);
          }
        } else {
          setError(err.message || "Đã xảy ra lỗi. Vui lòng kiểm tra lại thông tin.");
          setLoading(false);
        }
      }
    };

    submitForm(payload);
  };
  const handleClose = () => {
    onClose();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 backdrop-blur-sm p-4 overflow-y-auto pt-24 pb-24">
      <div className="bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.1)] w-full max-w-4xl overflow-hidden relative animate-fade-in-up my-auto transition-all duration-300">
        
        <button 
          onClick={handleClose}
          className="absolute top-4 right-4 w-10 h-10 flex items-center justify-center rounded-full bg-slate-100 hover:bg-slate-200 transition-colors z-10 text-slate-500 hover:text-slate-900"
        >
          <XMarkIcon className="w-6 h-6" />
        </button>

        <div className="p-8 pt-10 h-[80vh] overflow-y-auto custom-scrollbar">
          <h2 className="text-3xl font-bold text-slate-900 mb-8">{vehicleToEdit ? 'Sửa Thông Tin Xe' : 'Thêm Xe Điện Mới'}</h2>

          {error && (
            <div className="mb-6 p-4 rounded-xl bg-red-50 border border-red-100 text-red-600 text-sm font-medium animate-fade-in-up">
              {error}
            </div>
          )}
          
          {successMsg && (
            <div className="mb-6 p-4 rounded-xl bg-green-50 border border-green-100 text-green-700 text-sm font-medium flex items-center gap-2 animate-fade-in-up">
              <CheckCircleIcon className="w-5 h-5 flex-shrink-0" />
              {successMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="flex flex-col gap-8">
            
            {/* Section 1: Images */}
            <div>
              <h3 className="text-lg font-bold text-slate-800 mb-4 flex items-center gap-2">
                <PhotoIcon className="w-5 h-5 text-[#00C6DD]" /> Hình ảnh Xe
              </h3>
              
              <div className="flex flex-wrap gap-4">
                {imagesBase64.map((src, idx) => (
                  <div key={idx} className="relative w-32 h-32 rounded-xl overflow-hidden border border-slate-200 group">
                    <img src={src} alt="Upload preview" className="w-full h-full object-cover" />
                    <button 
                      type="button"
                      onClick={() => removeImage(idx)}
                      className="absolute top-1 right-1 bg-red-500/80 hover:bg-red-600 text-white p-1 rounded-full opacity-0 group-hover:opacity-100 transition-opacity"
                    >
                      <XMarkIcon className="w-4 h-4" />
                    </button>
                  </div>
                ))}

                <label className="w-32 h-32 rounded-xl border-2 border-dashed border-slate-300 flex flex-col items-center justify-center cursor-pointer hover:bg-slate-50 hover:border-[#00C6DD] transition-colors group">
                  <PhotoIcon className="w-8 h-8 text-slate-400 group-hover:text-[#00C6DD]" />
                  <span className="text-xs text-slate-500 mt-2 font-medium">Tải ảnh lên</span>
                  <input type="file" multiple accept="image/*" className="hidden" onChange={handleImageUpload} />
                </label>
              </div>
            </div>

            {/* Section 2: Basic Info */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Hãng xe (Brand)</label>
                <input 
                  type="text" name="brand" value={formData.brand} onChange={handleChange} required placeholder="VD: VinFast"
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Dòng xe (Model)</label>
                <input 
                  type="text" name="model" value={formData.model} onChange={handleChange} required placeholder="VD: VF 8"
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Năm sản xuất</label>
                <input 
                  type="number" name="year" value={formData.year} onChange={handleChange} required
                  onWheel={(e) => e.target.blur()}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Số chỗ ngồi</label>
                <input 
                  type="number" name="seats" value={formData.seats} onChange={handleChange} required
                  onWheel={(e) => e.target.blur()}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Biển số xe</label>
                <input 
                  type="text" name="plateNumber" value={formData.plateNumber} onChange={handleChange} required
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Trạng thái</label>
                <select 
                  name="status" value={formData.status} onChange={handleChange} required
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                >
                  <option value="AVAILABLE">Sẵn sàng</option>
                  <option value="MAINTENANCE">Đang bảo trì</option>
                </select>
              </div>

            </div>

            {/* Section 3: Pricing */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Giá thuê theo giờ (VNĐ)</label>
                <input 
                  type="number" name="hourlyRate" value={formData.hourlyRate} onChange={handleChange} required
                  onWheel={(e) => e.target.blur()}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Giá thuê theo ngày (VNĐ)</label>
                <input 
                  type="number" name="dailyRate" value={formData.dailyRate} onChange={handleChange} required
                  onWheel={(e) => e.target.blur()}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>
            </div>

            {/* Section 4: Details & Location */}
            <div className="flex flex-col gap-6">
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Mô tả tổng quan</label>
                <textarea 
                  name="description" value={formData.description} onChange={handleChange} required rows={3}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                ></textarea>
              </div>

              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Tình trạng thực tế (Có vết xước, nội thất, v.v)</label>
                <textarea 
                  name="conditionNotes" value={formData.conditionNotes} onChange={handleChange} required rows={2}
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                ></textarea>
              </div>

              <div className="flex flex-col gap-1.5 relative">
                <label className="text-sm font-semibold text-slate-700 ml-1">Địa chỉ nhận xe</label>
                <input 
                  type="text" name="pickupAddress" value={formData.pickupAddress} onChange={handleChange} required
                  autoComplete="off"
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
                {showSuggestions && addressSuggestions.length > 0 && (
                  <div className="absolute top-[100%] left-0 right-0 mt-1 bg-white border border-slate-200 rounded-xl shadow-[0_10px_30px_rgba(0,0,0,0.1)] z-50 max-h-60 overflow-y-auto overflow-x-hidden">
                    {addressSuggestions.map((item, idx) => (
                      <div 
                        key={item.place_id || idx} 
                        onClick={() => handleSelectAddress(item)}
                        className="p-3 hover:bg-slate-50 cursor-pointer border-b border-slate-100 last:border-0 text-sm text-slate-700 font-medium transition-colors"
                      >
                        <MapPinIcon className="w-4 h-4 inline-block mr-2 text-[#00C6DD] flex-shrink-0" />
                        {item.display_name}
                      </div>
                    ))}
                  </div>
                )}
              </div>
              
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1 flex items-center gap-2">
                  <MapPinIcon className="w-5 h-5 text-red-500" /> Chọn vị trí chính xác trên Bản Đồ
                </label>
                <div className="h-[300px] w-full rounded-2xl overflow-hidden border border-slate-200 relative z-0">
                  <MapContainer center={[mapPosition.lat, mapPosition.lng]} zoom={13} style={{ height: '100%', width: '100%' }}>
                    <TileLayer
                      attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
                      url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                    />
                    <LocationMarker position={mapPosition} setPosition={setMapPosition} onLocationSelected={handleMapClick} />
                    <MapUpdater position={mapPosition} />
                  </MapContainer>
                </div>
                <p className="text-xs text-slate-500 italic mt-1">Bấm lên bản đồ để thay đổi vị trí ghim (Lat: {mapPosition.lat.toFixed(4)}, Lng: {mapPosition.lng.toFixed(4)})</p>
              </div>
            </div>

            {/* Actions */}
            <div className="flex items-center gap-4 mt-4 sticky bottom-0 bg-white/80 backdrop-blur-md p-4 rounded-2xl -mx-4">
              <button 
                type="button" 
                onClick={handleClose}
                className="flex-1 bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold py-4 rounded-2xl transition-colors focus:outline-none"
              >
                Hủy
              </button>
              <button 
                type="submit" 
                disabled={loading || successMsg}
                className={`flex-1 rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 bg-gradient-to-r from-[#00C6DD] to-[#007EA7] flex items-center justify-center gap-3 ${(loading || successMsg) ? 'opacity-70 cursor-not-allowed' : 'hover:scale-[1.02]'}`}
              >
                {loading && !successMsg && (
                  <svg className="animate-spin h-5 w-5 text-white" xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24">
                    <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
                    <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
                  </svg>
                )}
                {successMsg ? 'Đã lưu thành công!' : loading ? 'Đang xử lý...' : (vehicleToEdit ? 'Lưu Thay Đổi' : 'Tạo Xe Mới')}
              </button>
            </div>

          </form>

        </div>
      </div>
    </div>
  );
}
