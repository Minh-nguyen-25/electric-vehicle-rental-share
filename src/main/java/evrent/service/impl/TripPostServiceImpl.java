package evrent.service.impl;

import evrent.dto.TripPostRequest;
import evrent.dto.TripPostResponse;
import evrent.dto.WaypointDTO;
import evrent.entity.Profile;
import evrent.entity.TripPost;
import evrent.enums.GenderPreference;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.TripPostRepository;
import evrent.repository.TripReviewRepository;
import evrent.security.SecurityUtils;
import evrent.service.TripPostService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class TripPostServiceImpl implements TripPostService {

    private final TripPostRepository tripPostRepository;
    private final ProfileRepository profileRepository;
    private final TripReviewRepository tripReviewRepository;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public TripPostResponse createPost(TripPostRequest request) {
        UUID authorId = securityUtils.currentProfileId();
        validateRequest(request);

        TripPost post = buildEntityFromRequest(new TripPost(), request);
        post.setAuthorId(authorId);
        post.setAvailableSeats(request.getAvailableSeats() != null ? request.getAvailableSeats() : request.getTotalSeats());
        post.setStatus(TripPostStatus.OPEN);
        
        // Calculate route string
        updateRouteData(post, request);

        post = tripPostRepository.save(post);
        return mapToResponse(post);
    }

    @Override
    @Transactional
    public TripPostResponse updatePost(UUID postId, TripPostRequest request) {
        TripPost post = getOwnedPost(postId);
        if (post.getStatus() != TripPostStatus.OPEN) {
            throw new BadRequestException("Chỉ có thể sửa chuyến đi đang ở trạng thái OPEN.");
        }
        validateRequest(request);

        buildEntityFromRequest(post, request);
        // Recalculate available seats if total seats changed
        int diff = request.getTotalSeats() - post.getTotalSeats();
        int newAvailable = post.getAvailableSeats() + diff;
        if (newAvailable < 0) {
            throw new BadRequestException("Số ghế trống không hợp lệ. Đã có người đặt chỗ.");
        }
        post.setAvailableSeats(newAvailable);
        post.setTotalSeats(request.getTotalSeats());
        
        updateRouteData(post, request);

        post = tripPostRepository.save(post);
        return mapToResponse(post);
    }

    @Override
    public TripPostResponse getPost(UUID postId) {
        TripPost post = tripPostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chuyến đi"));
        return mapToResponse(post);
    }

    @Override
    public List<TripPostResponse> searchPosts(String origin, String destination, TripPostType postType, TripVehicleType vehicleType, GenderPreference genderPref) {
        List<TripPost> posts;
        LocalDateTime now = LocalDateTime.now();
        
        if (origin != null && destination != null) {
            String normOrigin = normalizeString(origin);
            String normDest = normalizeString(destination);
            posts = tripPostRepository.searchByRoute(normOrigin, normDest, now);
            // Apply additional filters manually since they are not in the query
            posts = posts.stream()
                .filter(p -> postType == null || p.getPostType() == postType)
                .filter(p -> vehicleType == null || p.getVehicleType() == vehicleType)
                .filter(p -> genderPref == null || p.getGenderPreference() == genderPref || p.getGenderPreference() == GenderPreference.ALL)
                .collect(Collectors.toList());
        } else {
            posts = tripPostRepository.findWithFilters(now, postType, vehicleType, genderPref);
        }
        return posts.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    @Override
    public List<TripPostResponse> getMyPosts() {
        UUID userId = securityUtils.currentProfileId();
        return tripPostRepository.findByAuthorId(userId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void cancelPost(UUID postId) {
        TripPost post = getOwnedPost(postId);
        if (post.getStatus() == TripPostStatus.COMPLETED || post.getStatus() == TripPostStatus.CANCELLED) {
            throw new BadRequestException("Không thể hủy chuyến đi này.");
        }
        post.setStatus(TripPostStatus.CANCELLED);
        tripPostRepository.save(post);
        // Todo: Hủy các booking liên quan và hoàn tiền nếu có cọc
    }

    @Override
    @Transactional
    public void checkAndExpirePosts() {
        LocalDateTime now = LocalDateTime.now();
        List<TripPost> expiredPosts = tripPostRepository.findExpiredPosts(now);
        for (TripPost post : expiredPosts) {
            post.setStatus(TripPostStatus.EXPIRED);
            tripPostRepository.save(post);
        }
        if (!expiredPosts.isEmpty()) {
            log.info("Expired {} trip posts.", expiredPosts.size());
        }
    }

    private void validateRequest(TripPostRequest request) {
        if (request.getDepartureTime().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Thời gian khởi hành không hợp lệ.");
        }
        if (request.getTotalSeats() <= 0) {
            throw new BadRequestException("Số ghế phải lớn hơn 0.");
        }
    }

    private TripPost getOwnedPost(UUID postId) {
        TripPost post = tripPostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chuyến đi"));
        if (!securityUtils.isAdmin() && !post.getAuthorId().equals(securityUtils.currentProfileId())) {
            throw new BadRequestException("Bạn không có quyền sửa chuyến đi này.");
        }
        return post;
    }

    private TripPost buildEntityFromRequest(TripPost post, TripPostRequest request) {
        post.setPostType(request.getPostType());
        post.setOriginName(request.getOriginName());
        post.setOriginAddress(request.getOriginAddress());
        post.setOriginLat(request.getOriginLat());
        post.setOriginLng(request.getOriginLng());
        post.setDestinationName(request.getDestinationName());
        post.setDestinationAddress(request.getDestinationAddress());
        post.setDestinationLat(request.getDestinationLat());
        post.setDestinationLng(request.getDestinationLng());
        post.setDepartureTime(request.getDepartureTime());
        post.setVehicleType(request.getVehicleType());
        post.setVehicleDescription(request.getVehicleDescription());
        post.setTotalSeats(request.getTotalSeats());
        post.setEstimatedCost(request.getEstimatedCost());
        post.setCostNote(request.getCostNote());
        post.setLuggageAllowance(request.getLuggageAllowance());
        post.setGenderPreference(request.getGenderPreference());
        post.setDriverGender(request.getDriverGender());
        post.setDescription(request.getDescription());
        return post;
    }

    private void updateRouteData(TripPost post, TripPostRequest request) {
        try {
            if (request.getWaypoints() != null) {
                post.setWaypoints(objectMapper.writeValueAsString(request.getWaypoints()));
            } else {
                post.setWaypoints("[]");
            }
            if (request.getRideRules() != null) {
                post.setRideRules(objectMapper.writeValueAsString(request.getRideRules()));
            } else {
                post.setRideRules("[]");
            }
        } catch (JacksonException e) {
            throw new RuntimeException("Error processing JSON data", e);
        }

        // Build Route String: "origin->wp1->wp2->dest"
        List<String> nodes = new ArrayList<>();
        nodes.add(normalizeString(request.getOriginName()));
        if (request.getWaypoints() != null) {
            for (WaypointDTO wp : request.getWaypoints()) {
                nodes.add(normalizeString(wp.getName()));
            }
        }
        nodes.add(normalizeString(request.getDestinationName()));
        post.setRouteString(String.join("->", nodes));
    }

    private String normalizeString(String s) {
        if (s == null) return "";
        String temp = Normalizer.normalize(s.toLowerCase(), Normalizer.Form.NFD);
        Pattern pattern = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        temp = pattern.matcher(temp).replaceAll("");
        return temp.replaceAll("đ", "d").trim();
    }

    private TripPostResponse mapToResponse(TripPost post) {
        Profile author = post.getAuthor() != null ? post.getAuthor() : profileRepository.findById(post.getAuthorId()).orElse(null);
        Double rating = tripReviewRepository.getAverageRating(post.getAuthorId());

        List<WaypointDTO> wps = new ArrayList<>();
        List<String> rules = new ArrayList<>();
        try {
            if (post.getWaypoints() != null && !post.getWaypoints().equals("[]")) {
                wps = objectMapper.readValue(post.getWaypoints(), new TypeReference<List<WaypointDTO>>() {});
            }
            if (post.getRideRules() != null && !post.getRideRules().equals("[]")) {
                rules = objectMapper.readValue(post.getRideRules(), new TypeReference<List<String>>() {});
            }
        } catch (JacksonException e) {
            log.error("Error parsing JSON fields for TripPost {}", post.getId());
        }

        return TripPostResponse.builder()
                .id(post.getId())
                .authorId(post.getAuthorId())
                .authorName(author != null ? author.getFullName() : "Unknown")
                .authorAvatar(author != null ? author.getAvatarUrl() : null)
                .authorRating(rating != null ? rating : 0.0)
                .postType(post.getPostType())
                .originName(post.getOriginName())
                .originAddress(post.getOriginAddress())
                .originLat(post.getOriginLat())
                .originLng(post.getOriginLng())
                .destinationName(post.getDestinationName())
                .destinationAddress(post.getDestinationAddress())
                .destinationLat(post.getDestinationLat())
                .destinationLng(post.getDestinationLng())
                .waypoints(wps)
                .departureTime(post.getDepartureTime())
                .vehicleType(post.getVehicleType())
                .vehicleDescription(post.getVehicleDescription())
                .totalSeats(post.getTotalSeats())
                .availableSeats(post.getAvailableSeats())
                .estimatedCost(post.getEstimatedCost())
                .costNote(post.getCostNote())
                .luggageAllowance(post.getLuggageAllowance())
                .genderPreference(post.getGenderPreference())
                .driverGender(post.getDriverGender())
                .rideRules(rules)
                .description(post.getDescription())
                .status(post.getStatus())
                .createdAt(post.getCreatedAt())
                .build();
    }
}
