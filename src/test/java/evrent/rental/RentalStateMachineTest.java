package evrent.rental;

import evrent.domain.RentalStateMachine;
import evrent.enums.RentalStatus;
import evrent.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static evrent.enums.RentalStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class RentalStateMachineTest {

    private static final Set<List<RentalStatus>> VALID = Set.of(
            List.of(PENDING_APPROVAL, APPROVED),
            List.of(PENDING_APPROVAL, REJECTED),
            List.of(PENDING_APPROVAL, CANCELLED),
            List.of(APPROVED, CANCELLED),
            List.of(AWAITING_PAYMENT, CANCELLED),
            List.of(APPROVED, AWAITING_PAYMENT),
            List.of(APPROVED, ACTIVE),
            List.of(AWAITING_PAYMENT, ACTIVE),
            List.of(ACTIVE, COMPLETED)
    );

    static Stream<Object[]> allPairs() {
        List<Object[]> pairs = new ArrayList<>();
        for (RentalStatus from : RentalStatus.values()) {
            for (RentalStatus to : RentalStatus.values()) {
                if (from == PENDING) {
                    continue; // legacy source, covered separately
                }
                pairs.add(new Object[]{from, to, VALID.contains(List.of(from, to))});
            }
        }
        return pairs.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} valid={2}")
    @MethodSource("allPairs")
    void onlyTableTransitionsAreAllowed(RentalStatus from, RentalStatus to, boolean valid) {
        assertEquals(valid, RentalStateMachine.canTransition(from, to));
        if (valid) {
            assertDoesNotThrow(() -> RentalStateMachine.assertTransition(from, to));
        } else {
            assertThrows(ConflictException.class, () -> RentalStateMachine.assertTransition(from, to));
        }
    }

    @Test
    void exactlyNineValidPairsExcludingLegacyPendingSource() {
        // Counts canTransition across every (from,to) pair of non-legacy sources; PENDING (alias of
        // PENDING_APPROVAL as a source) would add 3 more pairs and is covered by its own test.
        long count = 0;
        for (RentalStatus from : RentalStatus.values()) {
            if (from == PENDING) continue;
            for (RentalStatus to : RentalStatus.values()) {
                if (RentalStateMachine.canTransition(from, to)) count++;
            }
        }
        assertEquals(9, count);
    }

    @Test
    void completedCannotGoBackToActive() {
        assertThrows(ConflictException.class, () -> RentalStateMachine.assertTransition(COMPLETED, ACTIVE));
    }

    @Test
    void pendingApprovalCannotSkipToActive() {
        assertThrows(ConflictException.class, () -> RentalStateMachine.assertTransition(PENDING_APPROVAL, ACTIVE));
    }

    @Test
    void legacyPendingBehavesAsPendingApprovalSourceAndIsNeverATarget() {
        for (RentalStatus to : RentalStatus.values()) {
            assertEquals(RentalStateMachine.canTransition(PENDING_APPROVAL, to), RentalStateMachine.canTransition(PENDING, to));
            assertFalse(RentalStateMachine.canTransition(to, PENDING));
        }
    }
}
