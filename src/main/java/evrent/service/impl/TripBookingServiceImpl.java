package evrent.service.impl;

import evrent.dto.TripBookingRequestDTO;
import evrent.dto.TripBookingResponseDTO;
import evrent.dto.TripMessageDTO;
import evrent.entity.Profile;
import evrent.entity.TripBooking;
import evrent.entity.TripConversation;
import evrent.entity.TripPost;
import evrent.enums.TripBookingStatus;
import evrent.enums.TripMessageType;
import evrent.enums.TripPostStatus;
import evrent.exception.BadRequestException;
import evrent.exception.ConflictException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.TripBookingRepository;
import evrent.repository.TripPostRepository;
import evrent.security.ChatAccessGuard;
import evrent.security.SecurityUtils;
import evrent.service.NotificationService;
import evrent.service.TripBookingService;
import evrent.service.TripMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class TripBookingServiceImpl implements TripBookingService {

    private final TripBookingRepository bookingRepository;
    private final TripPostRepository postRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final TripMessageService messageService;
    private final NotificationService notificationService;
    private final ChatAccessGuard chatAccessGuard;

    @Override
    @Transactional
    public TripBookingResponseDTO createBookingRequest(TripBookingRequestDTO request) {
        UUID passengerId = securityUtils.currentProfileId();
        TripPost post = postRepository.findById(request.getPostId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chuyến đi"));

        if (post.getAuthorId().equals(passengerId)) {
            throw new BadRequestException("Không thể tự đặt chuyến của mình");
        }
        if (post.getStatus() != TripPostStatus.OPEN) {
            throw new BadRequestException("Chuyến đi không còn mở để đặt");
        }
        if (post.getAvailableSeats() < request.getSeatsBooked()) {
            throw new BadRequestException("Không đủ ghế trống");
        }

        // Tạo booking
        TripBooking booking = TripBooking.builder()
                .postId(request.getPostId())
                .passengerId(passengerId)
                .agreedPrice(request.getAgreedPrice())
                .customPickup(request.getCustomPickup())
                .customPickupLat(request.getCustomPickupLat())
                .customPickupLng(request.getCustomPickupLng())
                .customDropoff(request.getCustomDropoff())
                .customDropoffLat(request.getCustomDropoffLat())
                .customDropoffLng(request.getCustomDropoffLng())
                .seatsBooked(request.getSeatsBooked())
                .note(request.getNote())
                .status(TripBookingStatus.REQUESTED)
                .build();
        booking = bookingRepository.save(booking);

        // Gửi tin nhắn tự động vào Chat (System message - BOOKING_REQUEST)
        if (request.getConversationId() != null) {
            requireConversationOfPost(request.getConversationId(), post.getId());
            String msgContent = String.format("Đã gửi yêu cầu đặt %d ghế. Giá: %s. Đón: %s. Trả: %s",
                    request.getSeatsBooked(),
                    request.getAgreedPrice() != null ? request.getAgreedPrice() + "đ" : "Thỏa thuận",
                    request.getCustomPickup() != null ? request.getCustomPickup() : "Mặc định",
                    request.getCustomDropoff() != null ? request.getCustomDropoff() : "Mặc định");
            
            messageService.sendMessage(TripMessageDTO.builder()
                    .conversationId(request.getConversationId())
                    .messageType(TripMessageType.BOOKING_REQUEST)
                    .content(msgContent)
                    .bookingId(booking.getId())
                    .build());
        }

        // Gửi thông báo cho chủ xe
        notificationService.createNotification(
                post.getAuthorId(),
                "Yêu cầu đặt xe mới",
                "Có một hành khách vừa gửi yêu cầu đặt chuyến đi của bạn.",
                "TRIP_BOOKING",
                booking.getId().toString()
        );

        return mapToResponse(booking);
    }

    @Override
    @Transactional
    public TripBookingResponseDTO acceptBooking(UUID bookingId, UUID conversationId) {
        UUID authorId = securityUtils.currentProfileId();
        TripBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Booking"));

        TripPost post = postRepository.findById(booking.getPostId()).orElseThrow();
        if (!post.getAuthorId().equals(authorId)) {
            throw new AccessDeniedException("Chỉ chủ bài đăng mới được quyền duyệt chuyến");
        }
        if (booking.getStatus() != TripBookingStatus.REQUESTED) {
            throw new BadRequestException("Yêu cầu không hợp lệ (không ở trạng thái REQUESTED)");
        }
        if (post.getAvailableSeats() < booking.getSeatsBooked()) {
            throw new BadRequestException("Không đủ ghế trống để duyệt");
        }

        // Cập nhật trạng thái
        booking.setStatus(TripBookingStatus.ACCEPTED);
        bookingRepository.save(booking);

        // Trừ ghế. @Version on TripPost: a concurrent accept on the same post fails here instead of overselling.
        post.setAvailableSeats(post.getAvailableSeats() - booking.getSeatsBooked());
        if (post.getAvailableSeats() == 0) {
            post.setStatus(TripPostStatus.FULL);
        }
        saveSeatsOrConflict(post);

        // Gửi tin nhắn vào chat
        if (conversationId != null) {
            requireConversationOfPost(conversationId, post.getId());
            messageService.sendMessage(TripMessageDTO.builder()
                    .conversationId(conversationId)
                    .messageType(TripMessageType.BOOKING_ACCEPTED)
                    .content("Yêu cầu đặt chỗ đã được CHẤP NHẬN.")
                    .bookingId(booking.getId())
                    .build());
        }

        // Thông báo hành khách
        notificationService.createNotification(
                booking.getPassengerId(),
                "Chốt chuyến thành công!",
                "Tài xế đã chấp nhận yêu cầu chuyến đi của bạn.",
                "TRIP_BOOKING",
                booking.getId().toString()
        );

        return mapToResponse(booking);
    }

    @Override
    @Transactional
    public TripBookingResponseDTO rejectBooking(UUID bookingId, UUID conversationId) {
        UUID authorId = securityUtils.currentProfileId();
        TripBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Booking"));

        TripPost post = postRepository.findById(booking.getPostId()).orElseThrow();
        if (!post.getAuthorId().equals(authorId)) {
            throw new AccessDeniedException("Chỉ chủ bài đăng mới được quyền từ chối chuyến");
        }
        if (booking.getStatus() != TripBookingStatus.REQUESTED) {
            throw new BadRequestException("Yêu cầu không hợp lệ");
        }

        booking.setStatus(TripBookingStatus.REJECTED);
        bookingRepository.save(booking);

        // Gửi tin nhắn vào chat
        if (conversationId != null) {
            requireConversationOfPost(conversationId, post.getId());
            messageService.sendMessage(TripMessageDTO.builder()
                    .conversationId(conversationId)
                    .messageType(TripMessageType.BOOKING_REJECTED)
                    .content("Yêu cầu đặt chỗ bị TỪ CHỐI.")
                    .bookingId(booking.getId())
                    .build());
        }

        // Thông báo hành khách
        notificationService.createNotification(
                booking.getPassengerId(),
                "Yêu cầu đặt xe bị từ chối",
                "Tài xế đã từ chối yêu cầu của bạn, vui lòng tìm chuyến khác.",
                "TRIP_BOOKING",
                booking.getId().toString()
        );

        return mapToResponse(booking);
    }

    @Override
    @Transactional
    public void cancelBooking(UUID bookingId) {
        UUID userId = securityUtils.currentProfileId();
        TripBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Booking"));
        TripPost post = postRepository.findById(booking.getPostId()).orElseThrow();

        if (!booking.getPassengerId().equals(userId) && !post.getAuthorId().equals(userId)) {
            throw new AccessDeniedException("Không có quyền hủy chuyến này");
        }
        
        if (booking.getStatus() == TripBookingStatus.COMPLETED || booking.getStatus() == TripBookingStatus.CANCELLED) {
            throw new BadRequestException("Trạng thái không cho phép hủy");
        }

        boolean wasAccepted = booking.getStatus() == TripBookingStatus.ACCEPTED;
        booking.setStatus(TripBookingStatus.CANCELLED);
        bookingRepository.save(booking);

        // Nếu đã từng ACCEPTED thì phải hoàn lại ghế
        if (wasAccepted) {
            post.setAvailableSeats(post.getAvailableSeats() + booking.getSeatsBooked());
            if (post.getStatus() == TripPostStatus.FULL) {
                post.setStatus(TripPostStatus.OPEN);
            }
            saveSeatsOrConflict(post);
        }

        // Thông báo cho bên kia
        UUID targetId = booking.getPassengerId().equals(userId) ? post.getAuthorId() : booking.getPassengerId();
        notificationService.createNotification(
                targetId,
                "Chuyến đi đã bị hủy",
                "Một người dùng đã hủy chuyến đi của họ.",
                "TRIP_BOOKING",
                booking.getId().toString()
        );
    }

    @Override
    public List<TripBookingResponseDTO> getMyBookings() {
        UUID passengerId = securityUtils.currentProfileId();
        return bookingRepository.findByPassengerId(passengerId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<TripBookingResponseDTO> getPostBookings(UUID postId) {
        TripPost post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy chuyến đi"));
        if (!securityUtils.isAdmin() && !post.getAuthorId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Chỉ chủ bài đăng mới xem được danh sách đặt chỗ.");
        }
        return bookingRepository.findByPostId(postId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private void saveSeatsOrConflict(TripPost post) {
        try {
            postRepository.saveAndFlush(post);
        } catch (OptimisticLockingFailureException ex) {
            throw new ConflictException("Số ghế của chuyến đi vừa thay đổi. Vui lòng tải lại và thử lại.");
        }
    }

    /** Tin nhắn hệ thống chỉ được gửi vào cuộc trò chuyện của chính bài đăng đó, mà người gọi tham gia. */
    private void requireConversationOfPost(UUID conversationId, UUID postId) {
        TripConversation conv = chatAccessGuard.requireParticipant(conversationId);
        if (!postId.equals(conv.getPostId())) {
            throw new BadRequestException("Cuộc trò chuyện không thuộc bài đăng này.");
        }
    }

    private TripBookingResponseDTO mapToResponse(TripBooking booking) {
        Profile pass = booking.getPassenger() != null ? booking.getPassenger() : profileRepository.findById(booking.getPassengerId()).orElse(null);
        TripPost post = booking.getPost() != null ? booking.getPost() : postRepository.findById(booking.getPostId()).orElse(null);
        Profile author = post != null ? profileRepository.findById(post.getAuthorId()).orElse(null) : null;
        
        return TripBookingResponseDTO.builder()
                .id(booking.getId())
                .postId(booking.getPostId())
                .postOriginName(post != null ? post.getOriginName() : null)
                .postDestinationName(post != null ? post.getDestinationName() : null)
                .postDepartureTime(post != null ? post.getDepartureTime() : null)
                .postAuthorName(author != null ? author.getFullName() : "Unknown")
                .passengerId(booking.getPassengerId())
                .passengerName(pass != null ? pass.getFullName() : "Unknown")
                .passengerAvatar(pass != null ? pass.getAvatarUrl() : null)
                .agreedPrice(booking.getAgreedPrice())
                .customPickup(booking.getCustomPickup())
                .customPickupLat(booking.getCustomPickupLat())
                .customPickupLng(booking.getCustomPickupLng())
                .customDropoff(booking.getCustomDropoff())
                .customDropoffLat(booking.getCustomDropoffLat())
                .customDropoffLng(booking.getCustomDropoffLng())
                .seatsBooked(booking.getSeatsBooked())
                .note(booking.getNote())
                .status(booking.getStatus())
                .createdAt(booking.getCreatedAt())
                .updatedAt(booking.getUpdatedAt())
                .build();
    }
}
