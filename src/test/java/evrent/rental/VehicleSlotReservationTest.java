package evrent.rental;

import evrent.service.VehicleSlotReservationService;
import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P7: the Redis slot cache refuses overlaps (with the preparation gap) and frees released slots. */
class VehicleSlotReservationTest extends AbstractIntegrationTest {

    @Autowired VehicleSlotReservationService slots;

    @Test
    void overlappingOrTooCloseReservationsAreRefusedUntilReleased() {
        UUID vehicle = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(3).withNano(0);
        UUID first = UUID.randomUUID();

        assertTrue(slots.tryReserveSlot(vehicle, first, start, start.plusHours(4), 120));
        assertFalse(slots.tryReserveSlot(vehicle, UUID.randomUUID(), start.plusHours(2), start.plusHours(6), 120),
                "overlap");
        assertFalse(slots.tryReserveSlot(vehicle, UUID.randomUUID(), start.plusHours(5), start.plusHours(7), 120),
                "inside the 2h preparation gap");
        assertTrue(slots.tryReserveSlot(vehicle, UUID.randomUUID(), start.plusHours(7), start.plusHours(9), 120),
                "after the gap");
        assertTrue(slots.tryReserveSlot(UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(4), 120),
                "another vehicle is independent");

        slots.releaseSlot(vehicle, first);
        assertTrue(slots.tryReserveSlot(vehicle, UUID.randomUUID(), start.plusHours(1), start.plusHours(3), 120));
    }
}
