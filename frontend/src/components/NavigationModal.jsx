import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { XMarkIcon, MapPinIcon } from '@heroicons/react/24/outline';
import { MapContainer, TileLayer, Marker, Polyline, useMap } from 'react-leaflet';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

// Component tự động zoom
function AutoFitRoute({ positions }) {
  const map = useMap();
  useEffect(() => {
    if (positions && positions.length > 0) {
      const bounds = L.latLngBounds(positions);
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [50, 50], maxZoom: 18 });
      }
    }
  }, [positions, map]);
  
  // Realtime follow user if they move a lot (Optional)
  return null;
}

export default function NavigationModal({ isOpen, onClose, vehicle }) {
  const [userLoc, setUserLoc] = useState(null);
  const [heading, setHeading] = useState(0);
  const [routes, setRoutes] = useState([]);
  const [selectedRouteIndex, setSelectedRouteIndex] = useState(0);
  const [loadingRoute, setLoadingRoute] = useState(false);

  useEffect(() => {
    let watchId;
    if (isOpen && navigator.geolocation) {
      watchId = navigator.geolocation.watchPosition(
        (pos) => {
          setUserLoc({ lat: pos.coords.latitude, lng: pos.coords.longitude });
          if (pos.coords.heading !== null && !isNaN(pos.coords.heading)) {
            setHeading(pos.coords.heading);
          }
        },
        (err) => {
          console.warn("Không thể lấy vị trí người dùng", err);
        },
        { enableHighAccuracy: true, timeout: 5000, maximumAge: 0 }
      );
    }
    return () => {
      if (watchId !== undefined && navigator.geolocation) {
        navigator.geolocation.clearWatch(watchId);
      }
    };
  }, [isOpen]);

  useEffect(() => {
    if (isOpen && userLoc && vehicle?.currentLat && vehicle?.currentLng && routes.length === 0 && !loadingRoute) {
      const fetchRoutes = async () => {
        setLoadingRoute(true);
        try {
          const A = { lat: userLoc.lat, lng: userLoc.lng };
          const B = { lat: vehicle.currentLat, lng: vehicle.currentLng };
          
          const dx = B.lng - A.lng;
          const dy = B.lat - A.lat;
          const mx = A.lng + dx/2;
          const my = A.lat + dy/2;
          
          // Offset 15% to create alternative paths
          const offset = 0.15;
          const m1 = { lng: mx - dy * offset, lat: my + dx * offset };
          const m2 = { lng: mx + dy * offset, lat: my - dx * offset };
          
          const urls = [
            `https://router.project-osrm.org/route/v1/driving/${A.lng},${A.lat};${B.lng},${B.lat}?overview=full&geometries=geojson`,
            `https://router.project-osrm.org/route/v1/driving/${A.lng},${A.lat};${m1.lng},${m1.lat};${B.lng},${B.lat}?overview=full&geometries=geojson`,
            `https://router.project-osrm.org/route/v1/driving/${A.lng},${A.lat};${m2.lng},${m2.lat};${B.lng},${B.lat}?overview=full&geometries=geojson`
          ];

          const responses = await Promise.all(
            urls.map(url => fetch(url).then(res => res.json()).catch(() => null))
          );
          
          const validRoutes = [];
          const seenDistances = new Set();
          
          responses.forEach(data => {
            if (data && data.code === 'Ok' && data.routes && data.routes.length > 0) {
              const route = data.routes[0];
              const distKey = Math.round(route.distance);
              
              // Avoid almost identical routes (within 100m)
              let isDuplicate = false;
              for (let d of seenDistances) {
                if (Math.abs(d - distKey) < 100) {
                  isDuplicate = true;
                  break;
                }
              }
              
              if (!isDuplicate) {
                seenDistances.add(distKey);
                validRoutes.push({
                  coords: route.geometry.coordinates.map(c => [c[1], c[0]]),
                  distance: (route.distance / 1000).toFixed(1),
                  duration: Math.ceil(route.duration / 60)
                });
              }
            }
          });
          
          // Sort by duration so the shortest time is first
          validRoutes.sort((a, b) => a.duration - b.duration);
          
          if (validRoutes.length > 0) {
            setRoutes(validRoutes);
            setSelectedRouteIndex(0);
          }
        } catch (error) {
          console.error("Lỗi khi tìm đường OSRM:", error);
        } finally {
          setLoadingRoute(false);
        }
      };
      fetchRoutes();
    }
  }, [isOpen, userLoc, vehicle, routes.length, loadingRoute]);

  if (!isOpen || !vehicle) return null;

  const carLat = vehicle.currentLat;
  const carLng = vehicle.currentLng;
  const carImage = vehicle.images && vehicle.images.length > 0 ? vehicle.images[0] : 'https://cdn-icons-png.flaticon.com/512/3204/3204121.png';

  const userIcon = L.divIcon({
    className: '',
    html: `<div style="width:24px;height:24px;background:#4285F4;border:3px solid #fff;border-radius:50%;box-shadow:0 0 10px rgba(0,0,0,0.3);position:relative;transform:rotate(${heading}deg);">
             <div style="position:absolute;top:-8px;left:4.5px;width:0;height:0;border-left:5px solid transparent;border-right:5px solid transparent;border-bottom:10px solid #4285F4;"></div>
           </div>`,
    iconSize: [24, 24],
    iconAnchor: [12, 12],
  });

  const carIcon = L.divIcon({
    className: '',
    html: `<div style="width:48px;height:48px;background:#fff;border:2px solid #16a34a;border-radius:50%;box-shadow:0 2px 10px rgba(0,0,0,0.3);display:flex;align-items:center;justify-content:center;overflow:hidden;">
             <img src="${carImage}" style="width:100%;height:100%;object-fit:cover;" />
           </div>`,
    iconSize: [48, 48],
    iconAnchor: [24, 24],
  });

  const mapPositions = [];
  if (carLat && carLng) mapPositions.push([carLat, carLng]);
  if (userLoc) mapPositions.push([userLoc.lat, userLoc.lng]);
  if (routes.length > 0 && routes[selectedRouteIndex]) {
    mapPositions.push(...routes[selectedRouteIndex].coords);
  }

  return (
    <AnimatePresence>
      <div className="fixed inset-0 z-[200] flex justify-center bg-slate-900/60 backdrop-blur-md p-4 pt-28 pb-10 overflow-y-auto">
        <motion.div 
          initial={{ opacity: 0, scale: 0.95, y: 20 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.95, y: 20 }}
          className="m-auto bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.15)] w-full max-w-4xl h-[75vh] min-h-[500px] overflow-hidden relative flex flex-col"
        >
          {/* Close Button Absolute Top Right */}
          <button 
            onClick={onClose}
            className="absolute top-5 right-5 w-10 h-10 flex items-center justify-center rounded-full bg-white/80 hover:bg-slate-100 transition-colors z-[2000] text-slate-500 hover:text-slate-900 shadow-sm border border-slate-200"
          >
            <XMarkIcon className="w-6 h-6" />
          </button>

          {/* Header */}
          <div className="flex justify-between items-center px-6 py-5 border-b border-slate-100 bg-slate-50/80 z-[1000] relative shrink-0">
            <h2 className="text-xl font-bold text-slate-900 flex items-center gap-2">
              <MapPinIcon className="w-6 h-6 text-[#00C6DD]" /> Chỉ đường đến xe
            </h2>
          </div>

          {/* Map Container */}
          <div className="flex-1 w-full relative z-0">
            <MapContainer 
              center={carLat && carLng ? [carLat, carLng] : [21.0285, 105.8048]} 
              zoom={15} 
              style={{ height: '100%', width: '100%' }}
              zoomControl={false}
            >
              <TileLayer
                attribution='&copy; OpenStreetMap'
                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
              />
              
              {carLat && carLng && (
                <Marker position={[carLat, carLng]} icon={carIcon} />
              )}

              {userLoc && (
                <Marker position={[userLoc.lat, userLoc.lng]} icon={userIcon} />
              )}

              {/* Render alternative routes first (behind) */}
              {routes.map((route, idx) => (
                idx !== selectedRouteIndex && (
                  <Polyline 
                    key={idx}
                    positions={route.coords} 
                    pathOptions={{ color: '#94a3b8', weight: 5, opacity: 0.8 }} 
                    eventHandlers={{
                      click: () => setSelectedRouteIndex(idx)
                    }}
                  />
                )
              ))}

              {/* Render selected route on top */}
              {routes.length > 0 && routes[selectedRouteIndex] && (
                <Polyline 
                  positions={routes[selectedRouteIndex].coords} 
                  pathOptions={{ color: '#4285F4', weight: 6, opacity: 1 }} 
                />
              )}

              {mapPositions.length > 0 && <AutoFitRoute positions={mapPositions} />}
            </MapContainer>

            {/* Bottom Info Panel */}
            <div className="absolute bottom-6 left-1/2 -translate-x-1/2 z-[1000] bg-white px-6 py-4 rounded-2xl shadow-[0_10px_30px_rgba(0,0,0,0.2)] w-11/12 max-w-sm flex flex-col gap-2 border border-slate-100">
              {loadingRoute ? (
                <div className="text-slate-600 flex items-center gap-2 font-medium">
                  <div className="w-5 h-5 border-2 border-[#00C6DD] border-t-transparent rounded-full animate-spin"></div>
                  Đang tính toán tuyến đường...
                </div>
              ) : routes.length > 0 && routes[selectedRouteIndex] ? (
                <div className="flex items-center justify-between">
                  <div>
                    <div className="text-2xl font-extrabold text-green-600">{routes[selectedRouteIndex].duration} phút</div>
                    <div className="text-sm font-medium text-slate-500">{routes[selectedRouteIndex].distance} km {selectedRouteIndex === 0 ? '• Nhanh nhất' : '• Tuyến đường phụ'}</div>
                  </div>
                  <div className="w-12 h-12 bg-blue-50 text-blue-600 rounded-full flex items-center justify-center">
                    <svg className="w-6 h-6" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                      <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M12 19l9 2-9-18-9 18 9-2zm0 0v-8" />
                    </svg>
                  </div>
                </div>
              ) : !userLoc ? (
                 <div className="text-orange-500 font-medium">Vui lòng bật định vị (GPS) để dẫn đường.</div>
              ) : (
                <div className="text-red-500 font-medium">Không tìm thấy tuyến đường khả dụng.</div>
              )}
            </div>
          </div>
        </motion.div>
      </div>
    </AnimatePresence>
  );
}
