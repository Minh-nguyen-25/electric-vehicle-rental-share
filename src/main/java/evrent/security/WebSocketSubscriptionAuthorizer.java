package evrent.security;

import evrent.entity.Profile;
import evrent.entity.TripConversation;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.repository.RentalRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether an authenticated STOMP user may subscribe to a destination.
 * Default deny: any destination that does not match a known pattern is rejected.
 */
@Component
@RequiredArgsConstructor
public class WebSocketSubscriptionAuthorizer {

    private static final String UUID_RE = "([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})";
    private static final Pattern CHAT = Pattern.compile("^/topic/chat/" + UUID_RE + "$");
    private static final Pattern USER_CHAT = Pattern.compile("^/topic/user/" + UUID_RE + "/chat$");
    private static final Pattern VEHICLE = Pattern.compile("^/topic/vehicle/" + UUID_RE + "$");
    private static final Pattern OWNER_ALERTS = Pattern.compile("^/topic/owner/" + UUID_RE + "/alerts$");

    private final TripConversationRepository conversationRepository;
    private final VehicleRepository vehicleRepository;
    private final RentalRepository rentalRepository;

    public boolean canSubscribe(Profile profile, String destination) {
        if (profile == null || destination == null) {
            return false;
        }

        Matcher m = CHAT.matcher(destination);
        if (m.matches()) {
            Optional<TripConversation> conv = conversationRepository.findById(UUID.fromString(m.group(1)));
            return conv.isPresent() && isParticipant(conv.get(), profile.getId());
        }

        m = USER_CHAT.matcher(destination);
        if (m.matches()) {
            return profile.getId().equals(UUID.fromString(m.group(1)));
        }

        m = OWNER_ALERTS.matcher(destination);
        if (m.matches()) {
            return profile.getRole() == Role.ADMIN || profile.getId().equals(UUID.fromString(m.group(1)));
        }

        m = VEHICLE.matcher(destination);
        if (m.matches()) {
            return canWatchVehicle(profile, UUID.fromString(m.group(1)));
        }

        return false;
    }

    private boolean canWatchVehicle(Profile profile, UUID vehicleId) {
        if (profile.getRole() == Role.ADMIN) {
            return true;
        }
        Optional<Vehicle> vehicle = vehicleRepository.findById(vehicleId);
        if (vehicle.isEmpty()) {
            return false;
        }
        if (profile.getId().equals(vehicle.get().getOwnerId())) {
            return true;
        }
        return rentalRepository.existsByVehicleIdAndUserIdAndStatus(vehicleId, profile.getId(), RentalStatus.ACTIVE);
    }

    private boolean isParticipant(TripConversation conv, UUID userId) {
        return userId.equals(conv.getParticipant1Id()) || userId.equals(conv.getParticipant2Id());
    }
}
