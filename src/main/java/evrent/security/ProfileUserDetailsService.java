package evrent.security;

import evrent.entity.Profile;
import evrent.repository.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileUserDetailsService implements UserDetailsService {

    private final ProfileRepository profileRepository;

    @Override
    public UserDetails loadUserByUsername(String username) {
        Profile profile = profileRepository.findByEmail(username)
                .or(() -> profileRepository.findByPhone(username))
                .orElseThrow(() -> new UsernameNotFoundException("Profile not found: " + username));

        return User.builder()
                .username(profile.getEmail() != null ? profile.getEmail() : profile.getPhone())
                .password(profile.getPasswordHash() != null ? profile.getPasswordHash() : "")
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + profile.getRole().name())))
                .build();
    }
}
