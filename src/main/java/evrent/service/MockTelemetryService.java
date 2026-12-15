package evrent.service;

import evrent.dto.LocationTrackingRequest;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.repository.RentalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
// Demo data generator: off unless explicitly enabled (dev profile only).
@ConditionalOnProperty(name = "app.mock.telemetry.enabled", havingValue = "true", matchIfMissing = false)
public class MockTelemetryService {

    private final RentalRepository rentalRepository;
    private final RentalTrackingService rentalTrackingService;
    private final LocationTrackingService locationTrackingService;

    // Toạ độ giả lập GeoJSON (lon, lat) từ bạn cung cấp
    private static final double[][] ROUTE = {
            {105.7101027, 18.5243025},
            {105.7195658, 18.5127243},
            {105.7253658, 18.507948},
            {105.7342184, 18.4985399},
            {105.73895, 18.4936185},
            {105.7473447, 18.4852228},
            {105.7534499, 18.4795772},
            {105.7583341, 18.4745105},
            {105.7673394, 18.4649557},
            {105.7748183, 18.4551109},
            {105.7793972, 18.4487403},
            {105.7963393, 18.4278898},
            {105.8041235, 18.4184772},
            {105.8152655, 18.4092089},
            {105.8286971, 18.3971884},
            {105.8489971, 18.3818357},
            {105.8549497, 18.3747382},
            {105.8612075, 18.3689442},
            {105.866397, 18.3657573},
            {105.8744865, 18.3596732},
            {105.8953969, 18.3395363},
            {105.9051653, 18.3279456},
            {105.9204405, 18.3115648},
            {105.9477614, 18.2885238},
            {105.9723351, 18.2698279},
            {106.0205665, 18.2369241},
            {106.024077, 18.2343148},
            {106.0549085, 18.2257615},
            {106.0814663, 18.2189476},
            {106.1011557, 18.2140182},
            {106.1092452, 18.2115535},
            {106.1135189, 18.2108286},
            {106.1153504, 18.2116985},
            {106.1190136, 18.2086537},
            {106.1284767, 18.204304},
            {106.1469451, 18.2038691},
            {106.1579345, 18.2016942},
            {106.1683134, 18.1977793},
            {106.187545, 18.1883542},
            {106.2087607, 18.1784936},
            {106.2075321, 18.1790345},
            {106.2287479, 18.1675781},
            {106.2418742, 18.1875901},
            {106.2449268, 18.1926652},
            {106.2488952, 18.1961452},
            {106.252711, 18.1987551},
            {106.2542373, 18.1993351},
            {106.2611057, 18.203395},
            {106.260953, 18.203685},
            {106.2629373, 18.2046999},
            {106.2641583, 18.2054248}
    };

    private int currentIndex = 0;
    
    public void simulateTelemetry() {
        // Set a fake Admin SecurityContext to bypass ensureRentalViewer
        Profile adminProfile = new Profile();
        adminProfile.setId(UUID.randomUUID());
        adminProfile.setRole(Role.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(adminProfile, null, List.of())
        );

        try {
            // Tìm xe đang được thuê (trạng thái ACTIVE)
            List<Rental> activeRentals = rentalRepository.findByStatus(RentalStatus.ACTIVE);
            
            if (activeRentals.isEmpty()) {
                return;
            }

            Rental rental = activeRentals.get(0);
            
            double lng = ROUTE[currentIndex][0];
            double lat = ROUTE[currentIndex][1];
            
            // Gọi RentalService để record data xuống DB
            rentalTrackingService.recordTrackingData(rental.getId(), lat, lng, 40.0, 95);
            
            // Gọi LocationTrackingService để đẩy lên Redis -> WebSocket
            LocationTrackingRequest trackReq = new LocationTrackingRequest();
            trackReq.setVehicleId(rental.getVehicleId());
            trackReq.setLatitude(lat);
            trackReq.setLongitude(lng);
            trackReq.setSpeedKmh(40.0);
            trackReq.setBatteryPercent(95);
            locationTrackingService.processLocation(trackReq);
            
            log.info("📍 Mock Telemetry: Đã cập nhật tọa độ xe {} lên [{}, {}] lúc {}", 
                      rental.getVehicleId(), lat, lng, LocalDateTime.now());

            // Tiến tới điểm tiếp theo
            currentIndex++;
            
            // Nếu đã đi hết lộ trình, ta giữ nguyên vị trí cuối cùng để test tính năng "Đứng yên 10 tiếng"
            if (currentIndex >= ROUTE.length) {
                currentIndex = ROUTE.length - 1; 
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
