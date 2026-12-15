package evrent.trip;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Profile;
import evrent.entity.TripPost;
import evrent.enums.GenderPreference;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.repository.TripPostRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P7: seat accounting through request, accept and cancel, and who may do each step. */
class TripBookingFlowTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TripPostRepository postRepository;

    private TripPost trip(Profile driver, int seats) {
        return postRepository.save(TripPost.builder().authorId(driver.getId()).postType(TripPostType.DRIVER_OFFER)
                .originName("Hanoi").destinationName("Ninh Binh").departureTime(LocalDateTime.now().plusDays(1))
                .vehicleType(TripVehicleType.XE_DIEN_4_CHO).totalSeats(seats).availableSeats(seats)
                .genderPreference(GenderPreference.ALL).status(TripPostStatus.OPEN).build());
    }

    private String request(TripPost post, Profile passenger, int seats) throws Exception {
        String body = mockMvc.perform(post("/trip-bookings/request").header("Authorization", auth.bearerToken(passenger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postId\":\"" + post.getId() + "\",\"seatsBooked\":" + seats + ",\"agreedPrice\":100000}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void acceptingTakesSeatsCancellingGivesThemBackAndOnlyTheDriverDecides() throws Exception {
        Profile driver = auth.createVerifiedRenter();
        Profile passenger = auth.createVerifiedRenter();
        Profile stranger = auth.createVerifiedRenter();
        TripPost post = trip(driver, 3);

        String bookingId = request(post, passenger, 2);
        mockMvc.perform(post("/trip-bookings/{id}/accept", bookingId).header("Authorization", auth.bearerToken(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/trip-bookings/{id}/accept", bookingId).header("Authorization", auth.bearerToken(driver)))
                .andExpect(status().isOk());
        assertEquals(1, postRepository.findById(post.getId()).orElseThrow().getAvailableSeats());

        // a second request for more seats than are left is refused up front
        mockMvc.perform(post("/trip-bookings/request").header("Authorization", auth.bearerToken(stranger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postId\":\"" + post.getId() + "\",\"seatsBooked\":2,\"agreedPrice\":100000}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/trip-bookings/{id}/cancel", bookingId).header("Authorization", auth.bearerToken(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/trip-bookings/{id}/cancel", bookingId).header("Authorization", auth.bearerToken(passenger)))
                .andExpect(status().isOk());
        assertEquals(3, postRepository.findById(post.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void driverCannotBookTheirOwnTrip() throws Exception {
        Profile driver = auth.createVerifiedRenter();
        TripPost post = trip(driver, 2);
        mockMvc.perform(post("/trip-bookings/request").header("Authorization", auth.bearerToken(driver))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"postId\":\"" + post.getId() + "\",\"seatsBooked\":1,\"agreedPrice\":100000}"))
                .andExpect(status().isBadRequest());
    }
}
