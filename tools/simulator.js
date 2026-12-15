const fs = require('fs');
const path = require('path');

const API_TRACKING_URL = 'http://localhost:8080/tracking/location';
const API_VEHICLES_URL = 'http://localhost:8080/vehicles?size=100';
const INTERVAL_MS = 3000; // 3 giây / lần

// POST /tracking/location yêu cầu xác thực: JWT của admin/chủ xe (EVRENT_TOKEN)
// Cách dùng: EVRENT_TOKEN=<jwt> node tools/simulator.js tools/user_route.geojson
const AUTH_TOKEN = process.env.EVRENT_TOKEN;
if (!AUTH_TOKEN) {
  console.error('❌ Thiếu biến môi trường EVRENT_TOKEN (JWT của admin hoặc chủ xe).');
  process.exit(1);
}

const geojsonArg = process.argv[2];
if (!geojsonArg) {
  console.error('❌ Thiếu đường dẫn file GeoJSON!');
  process.exit(1);
}

const geojsonPath = path.resolve(geojsonArg);
if (!fs.existsSync(geojsonPath)) {
  console.error(`❌ Không tìm thấy file: ${geojsonPath}`);
  process.exit(1);
}

let geojson;
try {
  geojson = JSON.parse(fs.readFileSync(geojsonPath, 'utf-8'));
} catch (err) {
  console.error('❌ File GeoJSON không hợp lệ:', err.message);
  process.exit(1);
}

const features = geojson.features || (geojson.type === 'FeatureCollection' ? [] : [geojson]);
const routeFeatures = features
  .filter(f => f.geometry && f.geometry.type === 'LineString' && f.geometry.coordinates?.length >= 2)
  .map(f => ({
    coordinates: f.geometry.coordinates,
    properties: f.properties || {}
  }));

if (routeFeatures.length === 0) {
  console.error('❌ File GeoJSON không chứa LineString nào!');
  process.exit(1);
}

// Hàm tính khoảng cách giữa 2 điểm (Haversine formula - trả về mét)
function getDistance(coord1, coord2) {
  const R = 6371e3; // bán kính TĐ (m)
  const phi1 = coord1[1] * Math.PI / 180;
  const phi2 = coord2[1] * Math.PI / 180;
  const deltaPhi = (coord2[1] - coord1[1]) * Math.PI / 180;
  const deltaLambda = (coord2[0] - coord1[0]) * Math.PI / 180;

  const a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2) +
            Math.cos(phi1) * Math.cos(phi2) *
            Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return R * c; 
}

// Nội suy điểm nằm giữa 2 tọa độ
function interpolate(coord1, coord2, fraction) {
  return [
    coord1[0] + (coord2[0] - coord1[0]) * fraction,
    coord1[1] + (coord2[1] - coord1[1]) * fraction
  ];
}

// Xử lý route thành các đoạn nhỏ để tính toán
function processRoute(coordinates) {
  let totalLength = 0;
  const segments = [];
  for (let i = 0; i < coordinates.length - 1; i++) {
    const dist = getDistance(coordinates[i], coordinates[i+1]);
    segments.push({ start: coordinates[i], end: coordinates[i+1], dist });
    totalLength += dist;
  }
  return { totalLength, segments };
}

// Lấy tọa độ chính xác tại khoảng cách (meters) dọc theo lộ trình
function getCoordinateAtDistance(routeData, distance) {
  let currentDist = 0;
  for (const seg of routeData.segments) {
    if (currentDist + seg.dist >= distance) {
      // Tránh chia cho 0 nếu 2 điểm trùng nhau
      const fraction = seg.dist === 0 ? 0 : (distance - currentDist) / seg.dist;
      return interpolate(seg.start, seg.end, fraction);
    }
    currentDist += seg.dist;
  }
  return routeData.segments[routeData.segments.length - 1].end;
}

async function startSimulator() {
  console.log('🔄 Đang lấy danh sách xe từ DB...');
  let realVehicles = [];
  try {
    const res = await fetch(API_VEHICLES_URL);
    const data = await res.json();
    realVehicles = data.data || data.content || data;
    
    const rented = realVehicles.filter(v => v.status === 'RENTED');
    if (rented.length > 0) {
      realVehicles = rented;
    }
  } catch (err) {
    console.error('❌ Lỗi kết nối API lấy xe:', err.message);
    process.exit(1);
  }

  if (!realVehicles || realVehicles.length === 0) {
    console.error('❌ Không có xe nào trong DB để giả lập!');
    process.exit(1);
  }

  const simulators = routeFeatures.map((feature, i) => {
    const props = feature.properties;
    
    let assignedVehicle = null;
    if (props.vehicleId) {
      assignedVehicle = realVehicles.find(v => v.id === props.vehicleId);
    } else if (props.plateNumber) {
      assignedVehicle = realVehicles.find(v => v.plateNumber === props.plateNumber);
    }
    if (!assignedVehicle) assignedVehicle = realVehicles[i % realVehicles.length];
    
    const speed = props.speed !== undefined ? Number(props.speed) : 40;
    const battery = props.battery !== undefined ? Number(props.battery) : (assignedVehicle.batteryCapacity || 100);

    return {
      id: assignedVehicle.id,
      name: `${assignedVehicle.brand} ${assignedVehicle.model} (${assignedVehicle.plateNumber})`,
      routeData: processRoute(feature.coordinates),
      currentDistance: 0,
      speedKmh: speed, // km/h
      // Quãng đường đi được trong mỗi tick (3 giây) = (v * 1000 / 3600) * 3
      stepMeters: (speed * 1000 / 3600) * (INTERVAL_MS / 1000),
      battery: battery
    };
  });

  console.log('\n🚗 EV Rent - GPS Simulator (Thời gian thực mượt mà)');
  console.log('─────────────────────────────────────────');
  simulators.forEach(s => {
    console.log(`   • [${s.id.slice(0,8)}] ${s.name} - Tốc độ: ${s.speedKmh} km/h (quãng đường: ${(s.routeData.totalLength/1000).toFixed(2)} km)`);
  });
  console.log('─────────────────────────────────────────');

  async function tick() {
    const time = new Date().toLocaleTimeString('vi-VN');
    process.stdout.write(`[${time}] Cập nhật vị trí mượt cho ${simulators.length} xe... \r`);
    
    await Promise.all(simulators.map(async (sim) => {
      // 1. Tính toán tọa độ chính xác tại khoảng cách hiện tại
      const coord = getCoordinateAtDistance(sim.routeData, sim.currentDistance);
      
      // 2. Gửi API
      try {
        await fetch(API_TRACKING_URL, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${AUTH_TOKEN}` },
          body: JSON.stringify({
            vehicleId: sim.id,
            longitude: coord[0],
            latitude: coord[1],
            speedKmh: sim.speedKmh,
            batteryPercent: Math.max(5, Math.floor(sim.battery)),
          }),
        });
      } catch (e) {}

      // 3. Tiến lên theo mét, nếu vượt quá quãng đường thì quay lại từ đầu (lặp vòng tròn)
      sim.currentDistance += sim.stepMeters;
      if (sim.currentDistance >= sim.routeData.totalLength) {
        sim.currentDistance = 0; 
      }
      sim.battery = Math.max(5, sim.battery - 0.05);
    }));
  }

  tick();
  setInterval(tick, INTERVAL_MS);
}

startSimulator();
