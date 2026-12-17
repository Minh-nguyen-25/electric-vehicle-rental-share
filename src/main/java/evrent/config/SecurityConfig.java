package evrent.config;

import evrent.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.OPTIONS;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Missing/expired token -> 401 (the client refreshes); authenticated but not allowed -> 403
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        .referrerPolicy(ref -> ref.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(pp -> pp.policy("geolocation=(self), camera=(), microphone=()")))
                .authorizeHttpRequests(auth -> auth
                        // sendError(403) is re-dispatched to /error by the servlet container; without this it
                        // is re-checked as an anonymous request and the 403 turns into an empty 401
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(OPTIONS, "/**").permitAll()
                        // Liveness/readiness probes are public (status only); other actuator endpoints are admin-only
                        .requestMatchers(GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // WebSocket handshake endpoints
                        .requestMatchers("/ws/tracking/**").permitAll()
                        .requestMatchers("/ws/chat/**").permitAll()
                        // Tracking API: xác thực bằng X-Device-Key (thiết bị GPS) hoặc JWT chủ xe/admin,
                        // kiểm tra trong TrackingAuthorizer (LocationTrackingController)
                        .requestMatchers(POST, "/tracking/location").permitAll()
                        .requestMatchers(POST, "/vehicles/*/device-key").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/auth/change-password").authenticated()
                        .requestMatchers("/auth/register/phone", "/auth/login", "/auth/verify-email", "/auth/resend-otp", "/auth/forgot-password", "/auth/reset-password", "/auth/refresh", "/auth/logout", "/auth/oauth/**").permitAll()
                        .requestMatchers("/payments/webhook/bank-transfer").permitAll()
                        .requestMatchers("/api/webhooks/**").permitAll()
                        .requestMatchers(GET, "/vehicles/me").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(GET, "/vehicles", "/vehicles/nearby", "/vehicles/*").permitAll()
                        .requestMatchers(GET, "/rentals/vehicle/*/booked-slots").permitAll()
                        .requestMatchers(GET, "/profiles/me", "/profiles/*").authenticated()
                        .requestMatchers(PUT, "/profiles/me").authenticated()
                        .requestMatchers(POST, "/profiles/me/contact-change", "/profiles/me/contact-change/confirm").authenticated()
                        .requestMatchers(GET, "/profiles").hasRole("ADMIN")
                        .requestMatchers(PUT, "/profiles/*").hasRole("ADMIN")
                        .requestMatchers(POST, "/vehicles").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(PUT, "/vehicles/*").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(PATCH, "/vehicles/*/status", "/vehicles/*/telemetry").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(DELETE, "/vehicles/*").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/rentals").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(GET, "/rentals/owner").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/rentals/*/approve", "/rentals/*/reject", "/rentals/*/telemetry").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(PATCH, "/rentals/*/status").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/coupons").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/payments/*/confirm").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(POST, "/reviews").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/owner-applications", "/owner-applications/me").authenticated()
                        .requestMatchers(POST, "/reports").authenticated()
                        .requestMatchers(GET, "/reports/me").authenticated()
                        .requestMatchers("/commissions/**").authenticated()
                        .requestMatchers(POST, "/rentals/**").authenticated()

                        // Public static files
                        .requestMatchers(GET, "/uploads/**").permitAll()

                        // Trip Sharing (Ride Sharing) Routes
                        .requestMatchers(GET, "/trip-posts/me").authenticated()
                        .requestMatchers(GET, "/trip-posts/search", "/trip-posts/*").permitAll()
                        .requestMatchers(GET, "/trip-locations/public/**").permitAll()
                        .requestMatchers("/trip-posts/**", "/trip-bookings/**", "/trip-interactions/**", "/trip-locations/**").authenticated()

                        .anyRequest().authenticated()
                )
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
