import React, { useState, useEffect } from 'react';
import { MapContainer, TileLayer, Marker, Polyline, useMap } from 'react-leaflet';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { XMarkIcon, MapPinIcon, CalendarDaysIcon, UserIcon, CurrencyDollarIcon, InformationCircleIcon, BriefcaseIcon } from '@heroicons/react/24/outline';
import { getTripPostApi, getOrCreateConversationApi } from '../../services/api';
import { useAuth } from '../../context/AuthContext';
import TripChatModal from './TripChatModal';

// Map markers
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
const greenIcon = makeIcon('green');
const redIcon = makeIcon('red');
const yellowIcon = makeIcon('yellow');

function MapBoundsFitter({ points, routeCoords }) {
  const map = useMap();
  useEffect(() => {
    if (routeCoords && routeCoords.length > 0) {
      const bounds = L.latLngBounds(routeCoords);
      map.fitBounds(bounds, { padding: [55, 55], maxZoom: 14 });
    } else if (points?.length >= 2) {
      const bounds = L.latLngBounds(points.map(p => [p.lat, p.lng]));
      map.fitBounds(bounds, { padding: [55, 55], maxZoom: 14 });
    } else if (points?.length === 1) {
      map.setView([points[0].lat, points[0].lng], 15);
    }
  }, [points, routeCoords, map]);

  useEffect(() => {
    // Đảm bảo map không bị xám khi render
    const timer = setTimeout(() => {
      map.invalidateSize();
    }, 400);
    return () => clearTimeout(timer);
  }, [map]);

  return null;
}

export default function TripDetailsModal({ tripId, onClose }) {
  const { user, openAuthModal } = useAuth();
  const [trip, setTrip] = useState(null);
  const [loading, setLoading] = useState(true);
  const [showMap, setShowMap] = useState(false);
  const [routeCoords, setRouteCoords] = useState([]);
  const [mapLoading, setMapLoading] = useState(false);
  const [chatConversationId, setChatConversationId] = useState(null);
  const [openingChat, setOpeningChat] = useState(false);

  useEffect(() => {
    if (!tripId) {
      setShowMap(false);
      setRouteCoords([]);
      return;
    }
    const fetchTrip = async () => {
      setLoading(true);
      try {
        const res = await getTripPostApi(tripId);
        if (res.data) setTrip(res.data);
        else setTrip(res);
      } catch (e) {
        console.error(e);
      } finally {
        setLoading(false);
      }
    };
    fetchTrip();
  }, [tripId]);

  if (!tripId) return null;

  const points = [];
  if (trip?.originLat && trip?.originLng) {
    points.push({ lat: trip.originLat, lng: trip.originLng, type: 'origin', name: trip.originAddress || trip.originName });
  }
  if (trip?.waypoints?.length > 0) {
    trip.waypoints.forEach(wp => points.push({ lat: wp.lat, lng: wp.lng, type: 'waypoint', name: wp.address || wp.name }));
  }
  if (trip?.destinationLat && trip?.destinationLng) {
    points.push({ lat: trip.destinationLat, lng: trip.destinationLng, type: 'destination', name: trip.destinationAddress || trip.destinationName });
  }

  // Handle toggling map and fetching route
  const handleToggleMap = async () => {
    if (!showMap && points.length >= 2 && routeCoords.length === 0) {
      setMapLoading(true);
      try {
        const coordsStr = points.map(p => `${p.lng},${p.lat}`).join(';');
        const res = await fetch(`https://router.project-osrm.org/route/v1/driving/${coordsStr}?overview=full&geometries=geojson`);
        const data = await res.json();
        if (data.code === 'Ok' && data.routes?.length > 0) {
          // OSRM returns [lng, lat], Leaflet needs [lat, lng]
          setRouteCoords(data.routes[0].geometry.coordinates.map(c => [c[1], c[0]]));
        }
      } catch (e) {
        console.error('Lỗi khi lấy đường đi:', e);
      } finally {
        setMapLoading(false);
      }
    }
    setShowMap(!showMap);
  };

  const handleOpenChat = async () => {
    if (!user) {
      alert('Bạn cần đăng nhập để sử dụng chức năng này!');
      openAuthModal();
      return;
    }
    if (!trip?.authorId) {
      alert('Không tìm thấy thông tin người đăng bài.');
      return;
    }
    if (user.id === trip.authorId) {
      alert('Bạn không thể nhắn tin với chính mình!');
      return;
    }
    setOpeningChat(true);
    try {
      const conv = await getOrCreateConversationApi(trip.id, user.id, trip.authorId);
      const convData = conv.data || conv;
      setChatConversationId(convData.id);
    } catch (e) {
      alert('Không thể mở cuộc trò chuyện: ' + e.message);
    } finally {
      setOpeningChat(false);
    }
  };

  const formatDateTime = (isoString) => {
    if (!isoString) return '';
    const d = new Date(isoString);
    return `${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')} - ${d.getDate().toString().padStart(2, '0')}/${(d.getMonth() + 1).toString().padStart(2, '0')}/${d.getFullYear()}`;
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
      {/* Backdrop */}
      <div className="absolute inset-0 bg-black/80 backdrop-blur-sm" onClick={onClose} />
      
      {/* Modal Content */}
      <div className="relative bg-[#050d0b] border border-[#79d6b1]/20 rounded-2xl w-full max-w-2xl flex flex-col overflow-hidden shadow-2xl max-h-[95vh] md:max-h-[90vh]">
        {/* Close Button */}
        <button onClick={onClose} className="absolute top-4 right-4 z-50 w-8 h-8 flex items-center justify-center rounded-full bg-black/50 text-white hover:bg-[#79d6b1] hover:text-black transition-colors">
          <XMarkIcon className="w-5 h-5" />
        </button>

        {loading ? (
          <div className="flex-1 flex flex-col items-center justify-center py-32">
            <div className="w-10 h-10 border-4 border-[#79d6b1] border-t-transparent rounded-full animate-spin mb-4" />
            <p className="text-[#79d6b1]">Đang tải thông tin chuyến đi...</p>
          </div>
        ) : !trip ? (
          <div className="flex-1 flex items-center justify-center py-32">
            <p className="text-red-400">Không tìm thấy thông tin chuyến đi.</p>
          </div>
        ) : (
          <>
            <div className="flex-1 overflow-y-auto p-6 md:p-8 custom-scrollbar">
              
              <h2 className="text-2xl font-bold text-white mb-6 tracking-wide">CHI TIẾT <span className="text-[#79d6b1]">CHUYẾN ĐI</span></h2>
              
              {/* Author Info */}
              <div className="flex items-center space-x-4 mb-8 bg-[#0a1a16] border border-white/5 p-4 rounded-xl">
                <div className="w-14 h-14 rounded-full bg-[#10241e] border border-[#79d6b1]/40 flex items-center justify-center overflow-hidden flex-shrink-0">
                  <UserIcon className="w-7 h-7 text-[#79d6b1]" />
                </div>
                <div>
                  <h3 className="text-white font-semibold text-lg">{trip.authorName || 'Tài xế'}</h3>
                  <p className="text-gray-400 text-sm">Điểm đánh giá: {trip.authorRating ? `${trip.authorRating} ★` : 'Chưa có'}</p>
                </div>
                <div className="ml-auto text-right">
                   <span className={`px-3 py-1 rounded-full text-xs font-semibold ${!trip.vehicleType.includes('MAY') ? 'bg-[#10241e] text-[#79d6b1]' : 'bg-orange-900/30 text-orange-400'}`}>
                      {!trip.vehicleType.includes('MAY') ? `Còn ${trip.availableSeats} chỗ` : '1 chỗ'}
                   </span>
                </div>
              </div>

              {/* Route */}
              <div className="space-y-6 mb-8 relative before:absolute before:inset-0 before:ml-[11px] before:-translate-x-px md:before:mx-auto md:before:translate-x-0 before:h-full before:w-0.5 before:bg-gradient-to-b before:from-[#79d6b1] before:to-red-500 before:opacity-30 before:-z-10">
                <div className="relative flex items-start space-x-4">
                  <div className="w-6 h-6 rounded-full bg-[#050d0b] border-2 border-[#79d6b1] flex items-center justify-center flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-gray-500 font-medium uppercase tracking-wider mb-1">Điểm đón</p>
                    <p className="text-white font-medium text-base">{trip.originName}</p>
                    <p className="text-gray-400 text-sm mt-1">{trip.originAddress}</p>
                  </div>
                </div>
                
                {trip.waypoints?.map((wp, idx) => (
                  <div key={idx} className="relative flex items-start space-x-4">
                    <div className="w-6 h-6 rounded-full bg-[#050d0b] border-2 border-amber-400 flex items-center justify-center flex-shrink-0 mt-0.5" />
                    <div>
                      <p className="text-xs text-gray-500 font-medium uppercase tracking-wider mb-1">Điểm dừng #{idx + 1}</p>
                      <p className="text-white font-medium text-base">{wp.name}</p>
                      <p className="text-gray-400 text-sm mt-1">{wp.address}</p>
                    </div>
                  </div>
                ))}

                <div className="relative flex items-start space-x-4">
                  <div className="w-6 h-6 rounded-full bg-[#050d0b] border-2 border-red-500 flex items-center justify-center flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-gray-500 font-medium uppercase tracking-wider mb-1">Điểm đến</p>
                    <p className="text-white font-medium text-base">{trip.destinationName}</p>
                    <p className="text-gray-400 text-sm mt-1">{trip.destinationAddress}</p>
                  </div>
                </div>
              </div>

              {/* Time & Price */}
              <div className="grid grid-cols-2 gap-4 mb-8">
                <div className="bg-[#0a1a16] border border-white/5 rounded-xl p-4">
                  <div className="flex items-center space-x-2 text-gray-400 mb-2">
                    <CalendarDaysIcon className="w-5 h-5" />
                    <span className="text-xs uppercase tracking-wider">Khởi hành</span>
                  </div>
                  <p className="text-white font-medium text-base">{formatDateTime(trip.departureTime)}</p>
                </div>
                <div className="bg-[#0a1a16] border border-white/5 rounded-xl p-4">
                  <div className="flex items-center space-x-2 text-[#79d6b1] mb-2">
                    <CurrencyDollarIcon className="w-5 h-5" />
                    <span className="text-xs uppercase tracking-wider text-gray-400">Chi phí dự kiến</span>
                  </div>
                  <p className="text-[#79d6b1] font-bold text-xl">{trip.estimatedCost ? trip.estimatedCost.toLocaleString() + 'đ' : 'Thỏa thuận'}</p>
                  {trip.costNote && <p className="text-gray-500 text-xs mt-1">{trip.costNote}</p>}
                </div>
              </div>

              {/* Additional Info */}
              <div className="space-y-4 text-sm mb-6 bg-[#0a1a16] p-5 rounded-xl border border-white/5">
                <div className="flex items-start space-x-3">
                  <BriefcaseIcon className="w-5 h-5 text-gray-400 flex-shrink-0" />
                  <div>
                    <span className="text-gray-400 font-medium">Hành lý: </span>
                    <span className="text-white">{trip.luggageAllowance || 'Không có yêu cầu đặc biệt'}</span>
                  </div>
                </div>
                
                <div className="flex items-start space-x-3">
                  <InformationCircleIcon className="w-5 h-5 text-gray-400 flex-shrink-0" />
                  <div>
                    <span className="text-gray-400 font-medium">Loại xe: </span>
                    <span className="text-white">{trip.vehicleDescription || (!trip.vehicleType.includes('MAY') ? 'Ô tô' : 'Xe máy')}</span>
                  </div>
                </div>
                
                {trip.rideRules?.length > 0 && (
                  <div className="flex items-start space-x-3">
                    <InformationCircleIcon className="w-5 h-5 text-gray-400 flex-shrink-0 opacity-0" />
                    <div className="w-full">
                      <span className="text-gray-400 font-medium block mb-2">Quy định chuyến đi: </span>
                      <ul className="list-disc pl-5 space-y-1">
                         {trip.rideRules.map((rule, idx) => (
                           <li key={idx} className="text-gray-200">{rule}</li>
                         ))}
                      </ul>
                    </div>
                  </div>
                )}
              </div>

              {trip.description && (
                <div className="mb-8 p-5 bg-[#0a1a16] rounded-xl border border-white/5">
                  <p className="text-gray-400 font-medium mb-2 flex items-center gap-2">
                    <InformationCircleIcon className="w-5 h-5" />
                    Mô tả / Ghi chú thêm
                  </p>
                  <p className="text-gray-200 leading-relaxed whitespace-pre-wrap">{trip.description}</p>
                </div>
              )}

              {/* Map Toggle Button */}
              <div className="text-center mt-2 mb-4">
                <button 
                  onClick={handleToggleMap}
                  className="text-[#79d6b1] hover:text-white transition-colors underline underline-offset-4 text-sm font-medium flex items-center justify-center w-full gap-2"
                  disabled={mapLoading}
                >
                  {mapLoading && <div className="w-4 h-4 border-2 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />}
                  {showMap ? 'Ẩn bản đồ lộ trình' : 'Xem lộ trình chi tiết trên bản đồ'}
                </button>
              </div>

              {/* Collapsible Map Section */}
              {showMap && (
                <div className="h-64 sm:h-72 w-full mt-4 rounded-xl overflow-hidden border border-gray-800 bg-[#07100e] relative z-0">
                  <MapContainer center={[trip.originLat, trip.originLng]} zoom={12} style={{ height: '100%', width: '100%' }} zoomControl={true}>
                    <TileLayer 
                      url="https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}" 
                      attribution="© Google Maps" 
                      maxZoom={20}
                    />{points.length > 0 && <MapBoundsFitter points={points} routeCoords={routeCoords} />}
                    
                    {points.map((p, i) => (
                      <Marker 
                        key={i} 
                        position={[p.lat, p.lng]} 
                        icon={p.type === 'origin' ? greenIcon : p.type === 'destination' ? redIcon : yellowIcon}
                      />
                    ))}
                    
                    {/* Real-world driving route */}
                    {routeCoords.length > 0 && (
                      <Polyline 
                        positions={routeCoords} 
                        color="#3b82f6" 
                        weight={5} 
                        opacity={0.8}
                      />
                    )}
                  </MapContainer>
                </div>
              )}

            </div>
            
            {/* Footer Action */}
            <div className="p-5 md:p-6 border-t border-gray-800 bg-[#0a1a16] shrink-0">
              <button
                onClick={handleOpenChat}
                disabled={openingChat}
                className="w-full py-3.5 rounded-xl bg-[#79d6b1] text-[#050d0b] hover:bg-white transition-all font-bold text-lg tracking-wide shadow-[0_0_15px_rgba(121,214,177,0.3)] disabled:opacity-60 flex items-center justify-center gap-3"
              >
                {openingChat
                  ? <><div className="w-5 h-5 border-2 border-[#050d0b] border-t-transparent rounded-full animate-spin" /> Đang mở chat...</>
                  : '💬 NHẮN TIN ĐẶT CHỖ'
                }
              </button>
            </div>
          </>
        )}
      </div>

      {/* Chat Modal — overlays on top of Details Modal */}
      {chatConversationId && trip && (
        <TripChatModal
          conversationId={chatConversationId}
          otherUserName={trip.authorName}
          tripSummary={`${trip.originName} → ${trip.destinationName}`}
          postId={trip.id}
          postAuthorId={trip.authorId}
          onClose={() => setChatConversationId(null)}
        />
      )}
    </div>
  );
}
