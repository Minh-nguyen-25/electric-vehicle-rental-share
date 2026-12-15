package evrent.service.impl;

import evrent.dto.TripLocationPointDTO;
import evrent.dto.TripLocationShareDTO;
import evrent.entity.Profile;
import evrent.entity.TripBooking;
import evrent.entity.TripLocationLog;
import evrent.entity.TripLocationShare;
import evrent.entity.TripPost;
import evrent.enums.TripBookingStatus;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.TripBookingRepository;
import evrent.repository.TripLocationLogRepository;
import evrent.repository.TripLocationShareRepository;
import evrent.repository.TripPostRepository;
import evrent.security.SecurityUtils;
import evrent.service.TripLocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class TripLocationServiceImpl implements TripLocationService {

    private final TripLocationShareRepository shareRepository;
    private final TripLocationLogRepository logRepository;
    private final TripBookingRepository bookingRepository;
    private final TripPostRepository postRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;

    private static final SecureRandom SHARE_TOKEN_RANDOM = new SecureRandom();

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Override
    @Transactional
    public TripLocationShareDTO generateShareLink(UUID bookingId) {
        UUID userId = securityUtils.currentProfileId();
        TripBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking không tồn tại"));

        if (!booking.getPassengerId().equals(userId)) {
            throw new BadRequestException("Chỉ hành khách mới có thể chia sẻ vị trí chuyến đi của mình");
        }
        if (booking.getStatus() != TripBookingStatus.ACCEPTED && booking.getStatus() != TripBookingStatus.COMPLETED) {
            throw new BadRequestException("Chỉ chuyến đi đã được duyệt mới có thể chia sẻ");
        }

        TripPost post = postRepository.findById(booking.getPostId()).orElseThrow();
        Profile driver = profileRepository.findById(post.getAuthorId()).orElseThrow();

        TripLocationShare share = shareRepository.findByBookingId(bookingId).orElse(null);
        if (share == null) {
            String token = newShareToken();
            share = TripLocationShare.builder()
                    .bookingId(bookingId)
                    .shareToken(token)
                    .driverName(driver.getFullName())
                    .driverPhone(driver.getPhone())
                    .vehiclePlate(post.getVehicleDescription())
                    .isActive(true)
                    .expiresAt(post.getDepartureTime().plusDays(2))
                    .build();
            share = shareRepository.save(share);
        }

        return mapToDTO(share);
    }

    @Override
    @Transactional
    public void logLocation(UUID bookingId, Double latitude, Double longitude) {
        UUID userId = securityUtils.currentProfileId();
        if (latitude == null || longitude == null
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Tọa độ không hợp lệ.");
        }
        TripBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking không tồn tại"));
        TripPost post = postRepository.findById(booking.getPostId())
                .orElseThrow(() -> new ResourceNotFoundException("Chuyến đi không tồn tại"));
        if (!userId.equals(booking.getPassengerId()) && !userId.equals(post.getAuthorId())) {
            throw new AccessDeniedException("Bạn không thuộc chuyến đi này.");
        }
        if (booking.getStatus() != TripBookingStatus.ACCEPTED) {
            throw new BadRequestException("Chỉ ghi vị trí cho chuyến đi đã được chấp nhận.");
        }
        TripLocationLog log = TripLocationLog.builder()
                .bookingId(bookingId)
                .userId(userId)
                .latitude(latitude)
                .longitude(longitude)
                .build();
        logRepository.save(log);
    }

    @Override
    public TripLocationShareDTO getShareInfo(String shareToken) {
        TripLocationShare share = shareRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new ResourceNotFoundException("Link không hợp lệ hoặc đã hết hạn"));
        
        if (!Boolean.TRUE.equals(share.getIsActive())
                || (share.getExpiresAt() != null && share.getExpiresAt().isBefore(LocalDateTime.now()))) {
            throw new BadRequestException("Link chia sẻ đã hết hạn");
        }
        return mapToDTO(share);
    }

    @Override
    public List<TripLocationPointDTO> getSharedLocations(String shareToken) {
        TripLocationShareDTO share = getShareInfo(shareToken); // Validate token
        
        return logRepository.findByBookingIdOrderByRecordedAtAsc(share.getBookingId()).stream()
                .map(log -> TripLocationPointDTO.builder()
                        .latitude(log.getLatitude())
                        .longitude(log.getLongitude())
                        .recordedAt(log.getRecordedAt())
                        .build())
                .collect(Collectors.toList());
    }

    /** 32 byte ngẫu nhiên (SecureRandom), mã hóa base64url ~43 ký tự: không đoán được. */
    private static String newShareToken() {
        byte[] bytes = new byte[32];
        SHARE_TOKEN_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private TripLocationShareDTO mapToDTO(TripLocationShare share) {
        return TripLocationShareDTO.builder()
                .id(share.getId())
                .bookingId(share.getBookingId())
                .shareToken(share.getShareToken())
                .driverName(share.getDriverName())
                .driverPhone(share.getDriverPhone())
                .vehiclePlate(share.getVehiclePlate())
                .isActive(share.getIsActive())
                .expiresAt(share.getExpiresAt())
                .shareUrl(frontendUrl + "/share/" + share.getShareToken())
                .build();
    }
}
