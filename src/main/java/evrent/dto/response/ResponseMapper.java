package evrent.dto.response;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Report;
import evrent.entity.Vehicle;
import evrent.enums.VehicleStatus;
import evrent.repository.ProfileRepository;
import evrent.repository.VehicleRepository;
import evrent.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Maps entities to API responses according to who is asking.
 * Runs after the service transaction (open-in-view is off), so related profiles and vehicles are
 * loaded here by id, one query per kind for a whole list, never through lazy associations.
 */
@Component
@RequiredArgsConstructor
public class ResponseMapper {

    private final SecurityUtils securityUtils;
    private final ProfileRepository profileRepository;
    private final VehicleRepository vehicleRepository;

    public VehicleResponse vehicle(Vehicle v) {
        return v == null ? null : vehicles(List.of(v)).get(0);
    }

    public List<VehicleResponse> vehicles(List<Vehicle> list) {
        Map<UUID, Profile> owners = profiles(list.stream().map(Vehicle::getOwnerId));
        return list.stream().map(v -> vehicle(v, owners)).toList();
    }

    public RentalResponse rental(Rental r) {
        return r == null ? null : rentals(List.of(r)).get(0);
    }

    public List<RentalResponse> rentals(List<Rental> list) {
        Map<UUID, Profile> people = profiles(list.stream().flatMap(r -> Stream.of(r.getUserId(), r.getOwnerId())));
        Map<UUID, Vehicle> vehicles = byId(vehicleRepository.findAllById(ids(list.stream().map(Rental::getVehicleId))), Vehicle::getId);
        Map<UUID, Profile> vehicleOwners = profiles(vehicles.values().stream().map(Vehicle::getOwnerId));
        return list.stream().map(r -> {
            Vehicle v = vehicles.get(r.getVehicleId());
            return new RentalResponse(r.getId(), r.getUserId(), ProfileSummaryResponse.from(people.get(r.getUserId())),
                    r.getVehicleId(), r.getOwnerId(), ProfileSummaryResponse.from(people.get(r.getOwnerId())),
                    v == null ? null : vehicle(v, vehicleOwners),
                    r.getStartTime(), r.getEndTime(), r.getActualReturnTime(), r.getPickupLocation(), r.getReturnLocation(),
                    r.getTotalAmount(), r.getDepositAmount(), r.getLateFee(), r.getCouponCode(), r.getDiscountAmount(),
                    r.getStatus(), r.getNotes(), r.getReviewId(), r.getAwaitingPaymentSince(), r.getCreatedAt(), r.getUpdatedAt());
        }).toList();
    }

    public ReportResponse report(Report r) {
        return reports(List.of(r)).get(0);
    }

    public List<ReportResponse> reports(List<Report> list) {
        Map<UUID, Profile> people = profiles(list.stream().flatMap(r -> Stream.of(r.getReporterId(), r.getReportedUserId())));
        return list.stream().map(r -> new ReportResponse(r.getId(),
                r.getReporterId(), ProfileSummaryResponse.from(people.get(r.getReporterId())),
                r.getReportedUserId(), ProfileSummaryResponse.from(people.get(r.getReportedUserId())), r.getRentalId(),
                r.getReason(), r.getDescription(), r.getStatus(), r.getAdminNotes(), r.getCreatedAt(), r.getUpdatedAt())).toList();
    }

    private VehicleResponse vehicle(Vehicle v, Map<UUID, Profile> owners) {
        boolean privileged = isAdminOr(v.getOwnerId());
        boolean hideLivePosition = !privileged && v.getStatus() == VehicleStatus.RENTED;
        ProfileSummaryResponse owner = ProfileSummaryResponse.from(owners.get(v.getOwnerId()));
        // Vehicle listings are public: the owner's phone is shared only through a rental.
        if (owner != null && !privileged) {
            owner = owner.withoutPhone();
        }
        return new VehicleResponse(v.getId(), v.getOwnerId(), owner,
                v.getBrand(), v.getModel(), v.getVehicleType(), v.getYear(), v.getSeats(),
                privileged ? v.getFrameNumber() : null,
                privileged ? v.getEngineNumber() : null,
                v.getPlateNumber(), v.getBatteryCapacity(), v.getRangeKm(), v.getDailyRate(), v.getHourlyRate(),
                v.getStatus(), v.getConditionNotes(), v.getDescription(), v.getPickupAddress(), v.getImageUrl(),
                v.getImages() == null ? List.of() : List.copyOf(v.getImages()),
                hideLivePosition ? null : v.getCurrentLat(),
                hideLivePosition ? null : v.getCurrentLng(),
                v.getHomeLat(), v.getHomeLng(), v.getDistanceKm(),
                hideLivePosition ? null : v.getCurrentLocationUpdatedAt(),
                v.getCreatedAt(), v.getUpdatedAt());
    }

    private Map<UUID, Profile> profiles(Stream<UUID> ids) {
        return byId(profileRepository.findAllById(ids(ids)), Profile::getId);
    }

    private static Collection<UUID> ids(Stream<UUID> ids) {
        return ids.filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static <T> Map<UUID, T> byId(List<T> rows, Function<T, UUID> id) {
        return rows.stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a));
    }

    private boolean isAdminOr(UUID ownerId) {
        if (securityUtils.isAdmin()) {
            return true;
        }
        try {
            return ownerId != null && ownerId.equals(securityUtils.currentProfileId());
        } catch (AccessDeniedException anonymous) {
            return false;
        }
    }
}
