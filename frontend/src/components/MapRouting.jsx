import React, { useState, useEffect } from 'react';
import { MapContainer, TileLayer, Marker, Polyline, useMap } from 'react-leaflet';
import L from 'leaflet';

// Icon cho xe
const carIcon = L.divIcon({
  className: '',
  html: `<div style="width:32px;height:32px;background:#16a34a;border:2px solid #fff;border-radius:50%;box-shadow:0 2px 5px rgba(0,0,0,0.3);display:flex;align-items:center;justify-content:center;font-size:16px;">𓇘</div>`,
  iconSize: [32, 32],
  iconAnchor: [16, 16],
});

// Icon cho người dùng
const userIcon = L.divIcon({
  className: '',
  html: `<div style="width:32px;height:32px;background:#00C6DD;border:2px solid #fff;border-radius:50%;box-shadow:0 2px 5px rgba(0,0,0,0.3);display:flex;align-items:center;justify-content:center;font-size:16px;">🦑</div>`,
  iconSize: [32, 32],
  iconAnchor: [16, 16],
});

// Component tự động zoom để hiển thị trọn vẹn cả 2 điểm và đường đi
function AutoFitRoute({ positions }) {
  const map = useMap();
  useEffect(() => {
    if (positions && positions.length > 0) {
      const bounds = L.latLngBounds(positions);
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [50, 50], maxZoom: 16 });
      }
    }
  }, [positions, map]);
  return null;
}

export default function MapRouting({ carLat, carLng, shouldRoute }) {
  const [userLoc, setUserLoc] = useState(null);
  const [routeCoords, setRouteCoords] = useState([]);
  const [routingError, setRoutingError] = useState(null);
  const [routeDistance, setRouteDistance] = useState(null);
  const [routeDuration, setRouteDuration] = useState(null);
  const [loadingRoute, setLoadingRoute] = useState(false);

  useEffect(() => {
    // Luôn lấy vị trí người dùng (để hiển thị dù có routing hay không nếu có thể)
    if (navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          setUserLoc({ lat: pos.coords.latitude, lng: pos.coords.longitude });
        },
        (err) => {
          console.warn("Không thể lấy vị trí người dùng", err);
        },
        { enableHighAccuracy: true, timeout: 5000, maximumAge: 0 }
      );
    }
  }, []);

  useEffect(() => {
    // Chỉ tính đường đi khi có yêu cầu (đơn đã được duyệt) và đã có vị trí user + xe
    if (shouldRoute && userLoc && carLat && carLng) {
      const fetchRoute = async () => {
        setLoadingRoute(true);
        setRoutingError(null);
        try {
          // Sử dụng OSRM Public API
          const response = await fetch(`https://router.project-osrm.org/route/v1/driving/${userLoc.lng},${userLoc.lat};${carLng},${carLat}?overview=full&geometries=geojson`);
          const data = await response.json();
          
          if (data.code === 'Ok' && data.routes && data.routes.length > 0) {
            const route = data.routes[0];
            // OSRM trả về GeoJSON tọa độ dạng [lng, lat], Leaflet cần [lat, lng]
            const coords = route.geometry.coordinates.map(c => [c[1], c[0]]);
            setRouteCoords(coords);
            setRouteDistance((route.distance / 1000).toFixed(1)); // km
            setRouteDuration(Math.ceil(route.duration / 60)); // phút
          } else {
            setRoutingError("Không tím thấy đường đi khả dụng.");
          }
        } catch (error) {
          console.error("Lỗi khi tìm đường OSRM:", error);
          setRoutingError("Lỗi hệ thống khi tìm đường.");
        } finally {
          setLoadingRoute(false);
        }
      };

      fetchRoute();
    } else {
      setRouteCoords([]);
      setRouteDistance(null);
      setRouteDuration(null);
    }
  }, [shouldRoute, userLoc, carLat, carLng]);

  // Các điểm cần hiển thị để tự động zoom
  const mapPositions = [];
  if (carLat && carLng) mapPositions.push([carLat, carLng]);
  if (userLoc && shouldRoute) mapPositions.push([userLoc.lat, userLoc.lng]);
  if (routeCoords.length > 0) mapPositions.push(...routeCoords);

  return (
    <div className="relative w-full h-full flex flex-col">
      <div className="flex-1 rounded-2xl overflow-hidden border border-slate-200 shadow-inner relative z-0">
        <MapContainer 
          center={carLat && carLng ? [carLat, carLng] : [21.0285, 105.8048]} 
          zoom={15} 
          style={{ height: '100%', width: '100%' }}
        >
          <TileLayer
            attribution='&copy; OpenStreetMap & OSRM'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          
          {carLat && carLng && (
            <Marker position={[carLat, carLng]} icon={carIcon} />
          )}

          {shouldRoute && userLoc && (
            <Marker position={[userLoc.lat, userLoc.lng]} icon={userIcon} />
          )}

          {routeCoords.length > 0 && (
            <Polyline 
              positions={routeCoords} 
              pathOptions={{ color: '#00C6DD', weight: 5, opacity: 0.8 }} 
            />
          )}

          {mapPositions.length > 0 && <AutoFitRoute positions={mapPositions} />}
        </MapContainer>

        {/* Overlay thông tin lộ trình */}
        {shouldRoute && (
          <div className="absolute top-4 right-4 z[1000] bg-white/95 backdrop-blur-sm p-3 rounded-xl shadow-lg border border-slate-100 max-w-[200px]">
            {loadingRoute ? (
              <div className="text-sm text-slate-600 flex items-center gap-2">
                <div className="w4 h-4 border-2 border-[#00C6DD] border-t-transparent rounded-full animate-spin"></div>
                Đang tím đường...
              </div>
            ) : routingError ? (
              <div className="text-sm text-red-500 font-medium">{routingError}</div>
            ) : routeDistance && routeDuration ? (
              <div>
                <div className="text-xs text-slate-500 font-semibold mb-1 uppercase">Lộ trình nhận xe</div>
                <div className="flex justify-between items-baseline mb-1">
                  <span className="text-slate-600 text-xs">Khoảng cách:</span>
                  <span className="text-sm font-bold text-slate-900">{routeDistance} km</span>
                </div>
                <div className="flex justify-between items-baseline">
                  <span className="text-slate-600 text-xs">Thời gian:</span>
                  <span className="text-sm font-bold text-[#00C6DD]">{routeDuration} phút</span>
                </div>
              </div>
            ) : !userLoc ? (
               <div className="text-xs text-orange-500 font-medium">Vui lòng cấp quyền vệ trí để tím đường.</div>
            ) : null}
          </div>
        )}
      </div>
    </div>
  );
}