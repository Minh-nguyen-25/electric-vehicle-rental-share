import React, { useEffect, useMemo, useRef, useState } from 'react';
import { MapContainer, TileLayer, Marker, Popup, useMap } from 'react-leaflet';
import L from 'leaflet';
import { useVehicleTracking } from '../hooks/useVehicleTracking';
import { getOwnerRentalsApi } from '../services/api';

// Trung tâm mặc định: TP.HCM
const DEFAULT_CENTER = [10.7769, 106.7009];

// Auto fit bounds
function AutoFit({ positions }) {
  const map = useMap();
  useEffect(() => {
    if (positions.length === 0) return;
    try {
      const bounds = L.latLngBounds(positions);
      if (bounds.isValid()) map.fitBounds(bounds, { padding: [60, 60], maxZoom: 15 });
    } catch (_) { /* fitting bounds is cosmetic */ }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [positions.length]);
  return null;
}

// Icon xe - tạo mới mỗi lần để tránh lỗi shared instance
function makeIcon() {
  return L.divIcon({
    className: '',
    html: `<div style="
      width:36px;height:36px;background:#16a34a;
      border:3px solid #fff;border-radius:50%;
      box-shadow:0 2px 10px rgba(0,0,0,0.35);
      display:flex;align-items:center;justify-content:center;
      font-size:18px;
    ">🚗</div>`,
    iconSize: [36, 36],
    iconAnchor: [18, 18],
    popupAnchor: [0, -22],
  });
}

function SmoothMarker({ position, icon, children }) {
  const markerRef = useRef(null);
  const startPos = useRef(position);
  
  useEffect(() => {
    const marker = markerRef.current;
    if (marker && position) {
      const currentLatLng = marker.getLatLng();
      const targetLat = position[0];
      const targetLng = position[1];
      
      if (currentLatLng.lat === targetLat && currentLatLng.lng === targetLng) return;
      
      const duration = 3000; // 3 giây để trượt tới điểm mới
      const startTime = performance.now();
      const startLat = currentLatLng.lat;
      const startLng = currentLatLng.lng;
      
      const animate = (time) => {
        const elapsed = time - startTime;
        const progress = Math.min(elapsed / duration, 1);
        const lat = startLat + (targetLat - startLat) * progress;
        const lng = startLng + (targetLng - startLng) * progress;
        
        marker.setLatLng([lat, lng]);
        
        if (progress < 1) {
          // Lưu ID vào useRef nếu cần cancelAnimationFrame, nhưng Leaflet tự xử lý đè setLatLng ổn.
          marker._animId = requestAnimationFrame(animate);
        }
      };
      
      if (marker._animId) cancelAnimationFrame(marker._animId);
      marker._animId = requestAnimationFrame(animate);
    }
  }, [position[0], position[1]]);

  return (
    <Marker ref={markerRef} position={startPos.current} icon={icon}>
      {children}
    </Marker>
  );
}

export default function VehicleTrackingModal({ isOpen, onClose, targetVehicleId }) {
  const { vehicles, isConnected } = useVehicleTracking(isOpen ? targetVehicleId : null);
  const [activeRentalInfo, setActiveRentalInfo] = useState(null);

  useEffect(() => {
    if (isOpen && targetVehicleId) {
      getOwnerRentalsApi('ACTIVE').then(res => {
        if (res?.success) {
          const rental = res.data.find(r => r.vehicleId === targetVehicleId);
          if (rental) {
            setActiveRentalInfo(rental);
          }
        }
      }).catch(err => console.error(err));
    } else {
      setActiveRentalInfo(null);
    }
  }, [isOpen, targetVehicleId]);

  const vehicleList = useMemo(() => {
    let list = Array.from(vehicles.entries());
    if (targetVehicleId) {
      list = list.filter(([id]) => id === targetVehicleId);
    }
    return list;
  }, [vehicles, targetVehicleId]);

  const validPositions = useMemo(
    () => vehicleList.filter(([, v]) => v.lat && v.lng).map(([, v]) => [v.lat, v.lng]),
    [vehicleList]
  );

  if (!isOpen) return null;

  return (
    <div
      onClick={(e) => e.target === e.currentTarget && onClose()}
      style={{
        position: 'fixed', inset: 0, zIndex: 9999,
        display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '16px',
        background: 'rgba(0,0,0,0.6)', backdropFilter: 'blur(4px)',
      }}
    >
      <div style={{
        position: 'relative', width: '100%', maxWidth: '1040px',
        height: '88vh', display: 'flex', flexDirection: 'column',
        background: '#fff', borderRadius: '20px',
        boxShadow: '0 25px 60px rgba(0,0,0,0.3)', overflow: 'hidden',
      }}>

        {/* Header */}
        <div style={{
          display: 'flex', alignItems: 'center', justifyContent: 'space-between',
          padding: '14px 22px', borderBottom: '1px solid #f1f5f9', flexShrink: 0,
          background: '#fff',
        }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <span style={{ fontSize: '22px' }}>🗺️</span>
            <div>
              <div style={{ fontWeight: 700, fontSize: '15px', color: '#0f172a' }}>
                Theo dõi vị trí xe thời gian thực
              </div>
              <div style={{ fontSize: '12px', color: '#64748b', marginTop: '2px' }}>
                {vehicleList.length} xe •{' '}
                <span style={{ color: isConnected ? '#16a34a' : '#ef4444', fontWeight: 600 }}>
                  {isConnected ? '● Đã kết nối' : '○ Đang kết nối...'}
                </span>
                {activeRentalInfo && activeRentalInfo.renter && (
                  <span style={{ marginLeft: '12px', paddingLeft: '12px', borderLeft: '1px solid #cbd5e1', color: '#dc2626', fontWeight: 700 }}>
                    🚨 NGƯỜI THUÊ: {activeRentalInfo.renter.fullName || activeRentalInfo.renter.name} - 📞 {activeRentalInfo.renter.phone}
                  </span>
                )}
              </div>
            </div>
          </div>
          <button
            onClick={onClose}
            style={{
              width: '34px', height: '34px', borderRadius: '50%', border: 'none',
              background: '#f1f5f9', cursor: 'pointer', fontSize: '20px', lineHeight: '1',
              display: 'flex', alignItems: 'center', justifyContent: 'center', color: '#475569',
            }}
          >×</button>
        </div>

        {/* Map container - flex:1 + minHeight:0 là key fix cho Leaflet bên trong flex */}
        <div style={{ flex: 1, minHeight: 0, position: 'relative' }}>
          <MapContainer
            center={DEFAULT_CENTER}
            zoom={12}
            style={{ width: '100%', height: '100%' }}
            zoomControl
          >
            <TileLayer
              attribution='© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
              url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
            />

            {validPositions.length > 0 && <AutoFit positions={validPositions} />}

            {vehicleList.map(([id, v]) => {
              if (!v.lat || !v.lng) return null;
              return (
                <SmoothMarker key={id} position={[v.lat, v.lng]} icon={makeIcon()}>
                  <Popup>
                    <div style={{ minWidth: 165, fontSize: '13px', lineHeight: '1.6' }}>
                      <div style={{ fontWeight: 700, color: '#16a34a', marginBottom: '4px' }}>
                        🚗 Xe #{id.slice(0, 8)}...
                      </div>
                      <div>📍 {v.lat.toFixed(5)}, {v.lng.toFixed(5)}</div>
                      {v.speedKmh != null && <div>⚡ {Number(v.speedKmh).toFixed(1)} km/h</div>}
                      {v.batteryPercent != null && <div>🔋 Pin: {v.batteryPercent}%</div>}
                      {v.timestamp && (
                        <div style={{ color: '#94a3b8', fontSize: '11px', marginTop: '4px' }}>
                          {new Date(v.timestamp).toLocaleTimeString('vi-VN')}
                        </div>
                      )}
                    </div>
                  </Popup>
                </SmoothMarker>
              );
            })}
          </MapContainer>

          {/* Placeholder khi chưa có xe */}
          {vehicleList.length === 0 && (
            <div style={{
              position: 'absolute', inset: 0, zIndex: 1000, pointerEvents: 'none',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <div style={{
                background: 'rgba(255,255,255,0.93)', borderRadius: '16px',
                padding: '28px 44px', textAlign: 'center',
                boxShadow: '0 4px 24px rgba(0,0,0,0.1)',
              }}>
                <div style={{ fontSize: '42px', marginBottom: '10px' }}>📡</div>
                <div style={{ fontWeight: 700, color: '#0f172a', fontSize: '15px' }}>
                  Đang chờ tín hiệu GPS...
                </div>
                <div style={{ color: '#64748b', fontSize: '13px', marginTop: '6px' }}>
                  {isConnected
                    ? 'Kết nối OK · Chạy simulator với file GeoJSON để xem xe di chuyển'
                    : 'Đang kết nối WebSocket tới server...'}
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Footer xe list */}
        {vehicleList.length > 0 && (
          <div style={{
            borderTop: '1px solid #f1f5f9', padding: '8px 18px',
            background: '#f8fafc', flexShrink: 0,
          }}>
            <div style={{ display: 'flex', gap: '8px', overflowX: 'auto', paddingBottom: '2px' }}>
              {vehicleList.map(([id, v]) => (
                <div key={id} style={{
                  flexShrink: 0, display: 'flex', alignItems: 'center', gap: '6px',
                  background: '#fff', border: '1px solid #e2e8f0',
                  borderRadius: '8px', padding: '4px 10px', fontSize: '12px',
                }}>
                  <span style={{ color: '#16a34a' }}>🚗</span>
                  <span style={{ fontWeight: 600, color: '#334155' }}>{id.slice(0, 8)}...</span>
                  {v.speedKmh != null && (
                    <span style={{ color: '#64748b' }}>{Number(v.speedKmh).toFixed(0)} km/h</span>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
