package evrent.security;

import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final ProfileRepository profileRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);
        java.util.Optional<JwtService.AccessToken> accessToken = SecurityContextHolder.getContext().getAuthentication() == null
                ? jwtService.parseAccessToken(token) : java.util.Optional.empty();
        if (accessToken.isPresent()) {
            java.util.Optional<Profile> profileOpt = profileRepository.findById(accessToken.get().profileId())
                    .filter(accessToken.get()::isCurrentFor);
            if (profileOpt.isPresent()) {
                Profile profile = profileOpt.get();
                
                // Chặn user đã bị cấm
                if (Boolean.TRUE.equals(profile.getBanned())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json; charset=UTF-8");
                    response.getWriter().write("{\"success\":false,\"message\":\"Tài khoản của bạn đã bị cấm: " + (profile.getBanReason() != null ? profile.getBanReason() : "Vi phạm chính sách") + "\"}");
                    return;
                }

                // Chặn tài khoản chưa xác thực email
                if (!Boolean.TRUE.equals(profile.getEmailVerified())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json; charset=UTF-8");
                    response.getWriter().write("{\"success\":false,\"code\":\"EMAIL_NOT_VERIFIED\",\"message\":\"Tài khoản chưa được xác thực email. Vui lòng kiểm tra hộp thư và nhập mã OTP để tiếp tục.\"}");
                    return;
                }

                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        profile,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + profile.getRole().name()))
                );
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }
}
