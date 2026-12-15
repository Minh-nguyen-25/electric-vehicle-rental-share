package evrent.config;

import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.security.JwtService;
import evrent.security.WebSocketSubscriptionAuthorizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;

/**
 * Enforces authentication on every STOMP session and authorization on every subscription.
 * CONNECT without a valid token is rejected; SUBSCRIBE/SEND require an authenticated user and
 * SUBSCRIBE is checked per destination (default deny).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final ProfileRepository profileRepository;
    private final WebSocketSubscriptionAuthorizer subscriptionAuthorizer;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            accessor.setUser(authenticate(accessor));
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            Profile profile = requireProfile(accessor);
            String destination = accessor.getDestination();
            if (!subscriptionAuthorizer.canSubscribe(profile, destination)) {
                log.warn("[WS] Subscription denied: user={} destination={}", profile.getId(), destination);
                throw new MessageDeliveryException("Bạn không có quyền đăng ký kênh này");
            }
        } else if (StompCommand.SEND.equals(command)) {
            requireProfile(accessor);
        }
        return message;
    }

    private Authentication authenticate(StompHeaderAccessor accessor) {
        List<String> authorization = accessor.getNativeHeader("Authorization");
        if (authorization == null || authorization.isEmpty() || !authorization.get(0).startsWith("Bearer ")) {
            throw new MessageDeliveryException("Thiếu token xác thực");
        }
        String token = authorization.get(0).substring(7);
        JwtService.AccessToken accessToken = jwtService.parseAccessToken(token)
                .orElseThrow(() -> new MessageDeliveryException("Token không hợp lệ"));
        Profile profile = profileRepository.findById(accessToken.profileId())
                .orElseThrow(() -> new MessageDeliveryException("Tài khoản không tồn tại"));
        if (!accessToken.isCurrentFor(profile)) {
            throw new MessageDeliveryException("Token đã bị thu hồi");
        }
        if (Boolean.TRUE.equals(profile.getBanned())) {
            throw new MessageDeliveryException("Tài khoản của bạn đã bị cấm");
        }
        if (!Boolean.TRUE.equals(profile.getEmailVerified())) {
            throw new MessageDeliveryException("Tài khoản chưa xác thực email");
        }
        return new UsernamePasswordAuthenticationToken(
                profile, null, List.of(new SimpleGrantedAuthority("ROLE_" + profile.getRole().name())));
    }

    private Profile requireProfile(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user instanceof Authentication auth && auth.getPrincipal() instanceof Profile profile) {
            return profile;
        }
        throw new MessageDeliveryException("Chưa xác thực");
    }
}
