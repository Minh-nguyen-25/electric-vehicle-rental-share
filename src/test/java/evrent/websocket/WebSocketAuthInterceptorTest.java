package evrent.websocket;

import evrent.config.WebSocketAuthInterceptor;
import evrent.entity.Profile;
import evrent.entity.TripConversation;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.repository.ProfileRepository;
import evrent.repository.RentalRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.VehicleRepository;
import evrent.security.JwtService;
import evrent.security.WebSocketSubscriptionAuthorizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebSocketAuthInterceptorTest {

    private JwtService jwtService;
    private ProfileRepository profileRepository;
    private TripConversationRepository conversationRepository;
    private VehicleRepository vehicleRepository;
    private RentalRepository rentalRepository;
    private WebSocketAuthInterceptor interceptor;

    private Profile alice;
    private Profile mallory;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        profileRepository = mock(ProfileRepository.class);
        conversationRepository = mock(TripConversationRepository.class);
        vehicleRepository = mock(VehicleRepository.class);
        rentalRepository = mock(RentalRepository.class);
        interceptor = new WebSocketAuthInterceptor(jwtService, profileRepository,
                new WebSocketSubscriptionAuthorizer(conversationRepository, vehicleRepository, rentalRepository));

        alice = profile(Role.USER);
        mallory = profile(Role.USER);
    }

    private Profile profile(Role role) {
        Profile p = new Profile();
        p.setId(UUID.randomUUID());
        p.setRole(role);
        p.setEmailVerified(true);
        p.setBanned(false);
        return p;
    }

    private Message<?> connect(String authorization) {
        StompHeaderAccessor acc = StompHeaderAccessor.create(StompCommand.CONNECT);
        if (authorization != null) acc.setNativeHeader("Authorization", authorization);
        acc.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders());
    }

    private Message<?> frame(StompCommand cmd, String destination, Profile user) {
        StompHeaderAccessor acc = StompHeaderAccessor.create(cmd);
        if (destination != null) acc.setDestination(destination);
        if (user != null) {
            acc.setUser(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        }
        acc.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders());
    }

    @Test
    void connectWithoutTokenIsRejected() {
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(connect(null), null));
    }

    @Test
    void connectWithInvalidTokenIsRejected() {
        when(jwtService.parseAccessToken("bad")).thenReturn(Optional.empty());
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(connect("Bearer bad"), null));
    }

    @Test
    void connectWithBannedOrUnverifiedUserIsRejected() {
        when(jwtService.parseAccessToken("t")).thenReturn(Optional.of(new JwtService.AccessToken(alice.getId(), 0)));
        when(profileRepository.findById(alice.getId())).thenReturn(Optional.of(alice));

        alice.setBanned(true);
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(connect("Bearer t"), null));

        alice.setBanned(false);
        alice.setEmailVerified(false);
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(connect("Bearer t"), null));
    }

    @Test
    void connectWithValidTokenSetsUser() {
        when(jwtService.parseAccessToken("t")).thenReturn(Optional.of(new JwtService.AccessToken(alice.getId(), 0)));
        when(profileRepository.findById(alice.getId())).thenReturn(Optional.of(alice));

        Message<?> out = interceptor.preSend(connect("Bearer t"), null);
        assertNotNull(StompHeaderAccessor.wrap(out).getUser());
    }

    @Test
    void connectWithRevokedTokenVersionIsRejected() {
        when(jwtService.parseAccessToken("t")).thenReturn(Optional.of(new JwtService.AccessToken(alice.getId(), 0)));
        when(profileRepository.findById(alice.getId())).thenReturn(Optional.of(alice));
        alice.setTokenVersion(1);
        assertThrows(MessageDeliveryException.class, () -> interceptor.preSend(connect("Bearer t"), null));
    }

    @Test
    void subscribeWithoutAuthenticatedUserIsRejected() {
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/chat/" + UUID.randomUUID(), null), null));
    }

    @Test
    void nonParticipantCannotSubscribeToConversation() {
        UUID convId = UUID.randomUUID();
        TripConversation conv = TripConversation.builder()
                .postId(UUID.randomUUID()).participant1Id(alice.getId()).participant2Id(UUID.randomUUID()).build();
        when(conversationRepository.findById(convId)).thenReturn(Optional.of(conv));

        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/chat/" + convId, mallory), null));
        assertDoesNotThrow(
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/chat/" + convId, alice), null));
    }

    @Test
    void userCannotSubscribeToAnotherUsersInbox() {
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/user/" + alice.getId() + "/chat", mallory), null));
        assertDoesNotThrow(
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/user/" + alice.getId() + "/chat", alice), null));
    }

    @Test
    void vehicleTopicOnlyForOwnerAdminAndActiveRenter() {
        UUID vehicleId = UUID.randomUUID();
        Vehicle vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setOwnerId(alice.getId());
        when(vehicleRepository.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        String dest = "/topic/vehicle/" + vehicleId;

        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, mallory), null));
        assertDoesNotThrow(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, alice), null));
        assertDoesNotThrow(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, profile(Role.ADMIN)), null));

        when(rentalRepository.existsByVehicleIdAndUserIdAndStatus(eq(vehicleId), eq(mallory.getId()), eq(RentalStatus.ACTIVE)))
                .thenReturn(true);
        assertDoesNotThrow(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, mallory), null));
    }

    @Test
    void legacyBroadcastAndUnknownDestinationsAreDenied() {
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/vehicles", profile(Role.ADMIN)), null));
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/anything", alice), null));
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/chat/not-a-uuid", alice), null));
    }

    @Test
    void ownerAlertsOnlyForThatOwnerOrAdmin() {
        String dest = "/topic/owner/" + alice.getId() + "/alerts";
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, mallory), null));
        assertDoesNotThrow(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, dest, alice), null));
    }

    @Test
    void sendWithoutUserIsRejected() {
        assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(frame(StompCommand.SEND, "/app/x", null), null));
    }
}
