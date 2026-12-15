package evrent.auth;

import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.TripConversation;
import evrent.entity.TripMessage;
import evrent.entity.TripPost;
import evrent.entity.Vehicle;
import evrent.enums.GenderPreference;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.enums.TripMessageType;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.enums.VehicleType;
import evrent.entity.TripBooking;
import evrent.enums.TripBookingStatus;
import evrent.repository.TripBookingRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.TripMessageRepository;
import evrent.repository.TripPostRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthorizationIdorTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @Autowired
    private TestDataFactory testDataFactory;

    @Autowired
    private TripPostRepository tripPostRepository;

    @Autowired
    private TripConversationRepository tripConversationRepository;

    @Autowired
    private TripMessageRepository tripMessageRepository;

    @Autowired
    private TripBookingRepository tripBookingRepository;

    @Test
    void tripBookingsAndLocationLogsMustRejectOutsiders() throws Exception {
        Profile author = testAuthHelper.createVerifiedRenter();
        Profile passenger = testAuthHelper.createVerifiedRenter();
        Profile stranger = testAuthHelper.createVerifiedRenter();

        TripPost post = tripPostRepository.save(TripPost.builder()
                .authorId(author.getId())
                .postType(TripPostType.DRIVER_OFFER)
                .originName("Hanoi")
                .destinationName("Ninh Binh")
                .departureTime(LocalDateTime.now().plusDays(1))
                .vehicleType(TripVehicleType.XE_DIEN_4_CHO)
                .totalSeats(3)
                .availableSeats(2)
                .genderPreference(GenderPreference.ALL)
                .status(TripPostStatus.OPEN)
                .build());
        TripBooking booking = tripBookingRepository.save(TripBooking.builder()
                .postId(post.getId())
                .passengerId(passenger.getId())
                .seatsBooked(1)
                .status(TripBookingStatus.ACCEPTED)
                .build());

        mockMvc.perform(get("/trip-bookings/post/{id}", post.getId())
                        .header("Authorization", testAuthHelper.bearerToken(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/trip-bookings/post/{id}", post.getId())
                        .header("Authorization", testAuthHelper.bearerToken(author)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/trip-locations/log/{id}", booking.getId())
                        .param("latitude", "21.0").param("longitude", "105.8")
                        .header("Authorization", testAuthHelper.bearerToken(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/trip-locations/log/{id}", booking.getId())
                        .param("latitude", "21.0").param("longitude", "105.8")
                        .header("Authorization", testAuthHelper.bearerToken(passenger)))
                .andExpect(status().isOk());
    }

    @Test
    void chatEndpointsMustRejectNonParticipantUsersAndSpoofedMyUserId() throws Exception {
        Profile userA = testAuthHelper.createVerifiedRenter();
        Profile userB = testAuthHelper.createVerifiedRenter();
        Profile attackerC = testAuthHelper.createVerifiedRenter();
        String attackerToken = testAuthHelper.bearerToken(attackerC);

        TripPost post = tripPostRepository.save(TripPost.builder()
                .authorId(userA.getId())
                .postType(TripPostType.DRIVER_OFFER)
                .originName("Hanoi")
                .destinationName("Hai Phong")
                .departureTime(LocalDateTime.now().plusDays(1))
                .vehicleType(TripVehicleType.XE_DIEN_4_CHO)
                .totalSeats(3)
                .availableSeats(3)
                .genderPreference(GenderPreference.ALL)
                .status(TripPostStatus.OPEN)
                .build());

        TripConversation conv = tripConversationRepository.save(TripConversation.builder()
                .postId(post.getId())
                .participant1Id(userA.getId())
                .participant2Id(userB.getId())
                .build());

        tripMessageRepository.save(TripMessage.builder()
                .conversationId(conv.getId())
                .senderId(userA.getId())
                .messageType(TripMessageType.TEXT)
                .content("Secret pickup address")
                .build());

        // 1. Attacker C cannot read A<->B messages
        mockMvc.perform(get("/trip-posts/chat/conversations/{id}/messages", conv.getId())
                        .header("Authorization", attackerToken))
                .andExpect(status().isForbidden());

        // 2. Attacker C cannot send messages into A<->B conversation
        String msgPayload = """
                {
                  "conversationId": "%s",
                  "messageType": "TEXT",
                  "content": "Injected spam"
                }
                """.formatted(conv.getId());
        mockMvc.perform(post("/trip-posts/chat/messages")
                        .header("Authorization", attackerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(msgPayload))
                .andExpect(status().isForbidden());

        // 3. Attacker C cannot mark A<->B conversation as read
        mockMvc.perform(patch("/trip-posts/chat/conversations/{id}/read", conv.getId())
                        .header("Authorization", attackerToken))
                .andExpect(status().isForbidden());

        // 4. Attacker C cannot upload media into A<->B conversation
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/trip-posts/chat/upload")
                        .file(file)
                        .param("conversationId", conv.getId().toString())
                        .header("Authorization", attackerToken))
                .andExpect(status().isForbidden());

        // 5. Attacker C cannot impersonate userA via myUserId param
        mockMvc.perform(post("/trip-posts/chat/conversations")
                        .param("postId", post.getId().toString())
                        .param("myUserId", userA.getId().toString())
                        .param("otherUserId", userB.getId().toString())
                        .header("Authorization", attackerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void existingIdorProtectionsAcrossProfilesVehiclesAndRentalsHold() throws Exception {
        Profile renterA = testAuthHelper.createVerifiedRenter();
        Profile renterB = testAuthHelper.createVerifiedRenter();
        Profile ownerA = testAuthHelper.createVerifiedOwner();
        Profile ownerB = testAuthHelper.createVerifiedOwner();

        Vehicle vehicleA = testDataFactory.createVehicle(ownerA, VehicleType.CAR);
        Rental rentalA = testDataFactory.createRental(
                renterA,
                vehicleA,
                LocalDateTime.now().plusDays(2),
                LocalDateTime.now().plusDays(3),
                RentalStatus.AWAITING_PAYMENT
        );

        // Renter B cannot view/cancel Renter A's rental
        mockMvc.perform(get("/rentals/{id}", rentalA.getId())
                        .header("Authorization", testAuthHelper.bearerToken(renterB)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/rentals/{id}/cancel", rentalA.getId())
                        .header("Authorization", testAuthHelper.bearerToken(renterB)))
                .andExpect(status().isForbidden());

        // Renter B cannot view Renter A's profile
        mockMvc.perform(get("/profiles/{id}", renterA.getId())
                        .header("Authorization", testAuthHelper.bearerToken(renterB)))
                .andExpect(status().isForbidden());

        // Owner B cannot update or delete Owner A's vehicle
        mockMvc.perform(put("/vehicles/{id}", vehicleA.getId())
                        .header("Authorization", testAuthHelper.bearerToken(ownerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "brand": "Hack",
                                  "model": "Hack",
                                  "year": 2025,
                                  "seats": 4,
                                  "plateNumber": "30A-999",
                                  "dailyRate": 1000,
                                  "hourlyRate": 100,
                                  "conditionNotes": "ok",
                                  "description": "ok",
                                  "pickupAddress": "ok"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Renter A cannot call owner-only endpoints
        mockMvc.perform(post("/rentals/{id}/approve", rentalA.getId())
                        .header("Authorization", testAuthHelper.bearerToken(renterA)))
                .andExpect(status().isForbidden());
    }
}
