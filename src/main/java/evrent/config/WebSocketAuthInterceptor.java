package evrent.config;

import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import evrent.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final ProfileRepository profileRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            List<String> authorization = accessor.getNativeHeader("Authorization");

            if (authorization != null && !authorization.isEmpty()) {
                String token = authorization.get(0).replace("Bearer ", "");
                if (jwtService.isTokenValid(token)) {
                    Optional<Profile> profileOpt = profileRepository.findById(jwtService.extractProfileId(token));
                    if (profileOpt.isPresent()) {
                        Profile profile = profileOpt.get();
                        
                        if (Boolean.TRUE.equals(profile.getBanned())) {
                            throw new IllegalArgumentException("Tài khoản của bạn đã bị cấm");
                        }

                        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                                profile,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + profile.getRole().name()))
                        );
                        
                        // Set principal to allow @AuthenticationPrincipal or SecurityContext to work in @MessageMapping
                        accessor.setUser(authentication);
                    }
                } else {
                    throw new IllegalArgumentException("Invalid token");
                }
            }
        }
        return message;
    }
}
