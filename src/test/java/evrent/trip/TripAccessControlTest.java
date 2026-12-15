package evrent.trip;

import evrent.entity.Profile;
import evrent.entity.TripBooking;
import evrent.entity.TripConversation;
import evrent.entity.TripLocationShare;
import evrent.entity.TripPost;
import evrent.enums.Role;
import evrent.enums.TripBookingStatus;
import evrent.exception.BadRequestException;
import evrent.repository.*;
import evrent.security.ChatAccessGuard;
import evrent.security.SecurityUtils;
import evrent.service.NotificationService;
import evrent.service.TripMessageService;
import evrent.service.impl.TripBookingServiceImpl;
import evrent.service.impl.TripConversationServiceImpl;
import evrent.service.impl.TripLocationServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TripAccessControlTest {

    private TripConversationRepository conversationRepository;
    private TripMessageRepository messageRepository;
    private ProfileRepository profileRepository;
    private TripPostRepository postRepository;
    private TripBookingRepository bookingRepository;
    private TripLocationShareRepository shareRepository;
    private TripLocationLogRepository logRepository;

    private ChatAccessGuard guard;
    private TripConversationServiceImpl conversationService;
    private TripBookingServiceImpl bookingService;
    private TripLocationServiceImpl locationService;

    private Profile author;
    private Profile passenger;
    private Profile stranger;
    private TripPost post;
    private TripConversation conv;
    private TripBooking booking;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(TripConversationRepository.class);
        messageRepository = mock(TripMessageRepository.class);
        profileRepository = mock(ProfileRepository.class);
        postRepository = mock(TripPostRepository.class);
        bookingRepository = mock(TripBookingRepository.class);
        shareRepository = mock(TripLocationShareRepository.class);
        logRepository = mock(TripLocationLogRepository.class);
        SecurityUtils securityUtils = new SecurityUtils();

        guard = new ChatAccessGuard(conversationRepository, securityUtils);
        conversationService = new TripConversationServiceImpl(conversationRepository, messageRepository,
                profileRepository, postRepository, securityUtils, guard);
        bookingService = new TripBookingServiceImpl(bookingRepository, postRepository, profileRepository,
                securityUtils, mock(TripMessageService.class), mock(NotificationService.class), guard);
        locationService = new TripLocationServiceImpl(shareRepository, logRepository, bookingRepository,
                postRepository, profileRepository, securityUtils);

        author = profile(Role.USER);
        passenger = profile(Role.USER);
        stranger = profile(Role.USER);

        post = new TripPost();
        post.setId(UUID.randomUUID());
        post.setAuthorId(author.getId());
        when(postRepository.findById(post.getId())).thenReturn(Optional.of(post));

        conv = TripConversation.builder().postId(post.getId())
                .participant1Id(author.getId()).participant2Id(passenger.getId()).build();
        conv.setId(UUID.randomUUID());
        when(conversationRepository.findById(conv.getId())).thenReturn(Optional.of(conv));
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        booking = new TripBooking();
        booking.setId(UUID.randomUUID());
        booking.setPostId(post.getId());
        booking.setPassengerId(passenger.getId());
        booking.setStatus(TripBookingStatus.ACCEPTED);
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(bookingRepository.findByPostId(post.getId())).thenReturn(List.of());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Profile profile(Role role) {
        Profile p = new Profile();
        p.setId(UUID.randomUUID());
        p.setRole(role);
        return p;
    }

    private void login(Profile p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    @Test
    void guardAllowsOnlyParticipants() {
        login(stranger);
        assertThrows(AccessDeniedException.class, () -> guard.requireParticipant(conv.getId()));
        assertThrows(AccessDeniedException.class, () -> conversationService.markAsRead(conv.getId()));
        login(passenger);
        assertSame(conv, guard.requireParticipant(conv.getId()));
    }

    @Test
    void conversationMustIncludePostAuthorAndCallerIsAlwaysCurrentUser() {
        when(profileRepository.existsById(any())).thenReturn(true);
        when(conversationRepository.findExisting(any(), any(), any())).thenReturn(Optional.empty());

        // Stranger cannot open a conversation between the passenger and someone who is not the author
        login(stranger);
        assertThrows(AccessDeniedException.class,
                () -> conversationService.getOrCreateConversation(post.getId(), passenger.getId()));
        // Cannot chat with self
        assertThrows(BadRequestException.class,
                () -> conversationService.getOrCreateConversation(post.getId(), stranger.getId()));

        // Stranger -> author is allowed, and stranger is participant1 (not a spoofed id)
        var dto = conversationService.getOrCreateConversation(post.getId(), author.getId());
        assertEquals(author.getId(), dto.getOtherUserId());
        verify(conversationRepository).save(argThat(c ->
                c.getParticipant1Id().equals(stranger.getId()) && c.getParticipant2Id().equals(author.getId())));
    }

    @Test
    void onlyPostAuthorOrAdminSeesPostBookings() {
        login(stranger);
        assertThrows(AccessDeniedException.class, () -> bookingService.getPostBookings(post.getId()));
        login(passenger);
        assertThrows(AccessDeniedException.class, () -> bookingService.getPostBookings(post.getId()));
        login(author);
        assertDoesNotThrow(() -> bookingService.getPostBookings(post.getId()));
        login(profile(Role.ADMIN));
        assertDoesNotThrow(() -> bookingService.getPostBookings(post.getId()));
    }

    @Test
    void logLocationRequiresMembershipAcceptedBookingAndValidCoordinates() {
        login(stranger);
        assertThrows(AccessDeniedException.class, () -> locationService.logLocation(booking.getId(), 21.0, 105.8));

        login(passenger);
        assertThrows(BadRequestException.class, () -> locationService.logLocation(booking.getId(), 91.0, 105.8));
        assertDoesNotThrow(() -> locationService.logLocation(booking.getId(), 21.0, 105.8));

        login(author);
        assertDoesNotThrow(() -> locationService.logLocation(booking.getId(), 21.0, 105.8));

        booking.setStatus(TripBookingStatus.CANCELLED);
        assertThrows(BadRequestException.class, () -> locationService.logLocation(booking.getId(), 21.0, 105.8));
    }

    @Test
    void inactiveOrExpiredShareLinkIsRejected() {
        TripLocationShare share = TripLocationShare.builder().bookingId(booking.getId())
                .shareToken("tok").isActive(false).expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(shareRepository.findByShareToken("tok")).thenReturn(Optional.of(share));
        assertThrows(BadRequestException.class, () -> locationService.getShareInfo("tok"));

        share.setIsActive(true);
        share.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        assertThrows(BadRequestException.class, () -> locationService.getShareInfo("tok"));

        share.setExpiresAt(LocalDateTime.now().plusMinutes(1));
        assertDoesNotThrow(() -> locationService.getShareInfo("tok"));
    }

    @Test
    void newShareTokenIsLongAndUnguessable() {
        login(passenger);
        Profile driver = author;
        post.setDepartureTime(LocalDateTime.now().plusDays(1));
        when(profileRepository.findById(author.getId())).thenReturn(Optional.of(driver));
        when(shareRepository.findByBookingId(booking.getId())).thenReturn(Optional.empty());
        when(shareRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String token = locationService.generateShareLink(booking.getId()).getShareToken();
        assertTrue(token.length() >= 40, "share token must carry >= 256 bits: " + token);
    }
}
