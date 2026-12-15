package evrent.api;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleType;
import evrent.repository.ProfileRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P3-1: API responses must not leak identity documents, bank details or vehicle identifiers. */
class ResponseExposureTest extends AbstractIntegrationTest {

    private static final List<String> NEVER_IN_NESTED = List.of(
            "cccdNumber", "licenseNumber", "passwordHash", "bankAccountNumber", "banReason", "deviceKeyHash",
            "SECRET-CCCD-123", "SECRET-GPLX-456", "0123456789");

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired ProfileRepository profileRepository;

    private Profile withDocuments(Profile p) {
        p.setCccdNumber("SECRET-CCCD-123");
        p.setCccdIssuedDate(LocalDate.of(2020, 1, 1));
        p.setLicenseNumber("SECRET-GPLX-456");
        return profileRepository.save(p);
    }

    private String body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void publicVehicleHidesOwnerDocumentsBankAndVehicleIdentifiers() throws Exception {
        Profile owner = withDocuments(auth.createVerifiedOwner());
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);

        String anonymous = body(mockMvc.perform(get("/vehicles/{id}", v.getId())));
        for (String s : NEVER_IN_NESTED) {
            assertFalse(anonymous.contains(s), "public vehicle JSON leaks " + s + ": " + anonymous);
        }
        assertFalse(anonymous.contains(v.getFrameNumber()), "frame number must be hidden from the public");
        assertTrue(anonymous.contains(owner.getFullName()));

        String asOwner = body(mockMvc.perform(get("/vehicles/{id}", v.getId())
                .header("Authorization", auth.bearerToken(owner))));
        assertTrue(asOwner.contains(v.getFrameNumber()), "owner sees the frame number");
        assertFalse(asOwner.contains("SECRET-CCCD-123"));
    }

    @Test
    void rentalShowsCounterpartsAsSummariesOnly() throws Exception {
        Profile owner = withDocuments(auth.createVerifiedOwner());
        Profile renter = withDocuments(auth.createVerifiedRenter());
        Vehicle v = data.createVehicle(owner, VehicleType.CAR);
        Rental r = data.createRental(renter, v, LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(4), RentalStatus.APPROVED);

        for (Profile viewer : List.of(owner, renter)) {
            String json = body(mockMvc.perform(get("/rentals/{id}", r.getId())
                    .header("Authorization", auth.bearerToken(viewer))));
            for (String s : NEVER_IN_NESTED) {
                assertFalse(json.contains(s), "rental JSON leaks " + s + ": " + json);
            }
            assertTrue(json.contains(renter.getPhone()), "parties can still contact each other");
        }
    }

    @Test
    void ownProfileStillReturnsFullData() throws Exception {
        Profile renter = withDocuments(auth.createVerifiedRenter());
        String json = body(mockMvc.perform(get("/profiles/me").header("Authorization", auth.bearerToken(renter))));
        assertTrue(json.contains("SECRET-CCCD-123"));
        assertFalse(json.contains("passwordHash"));
    }
}
