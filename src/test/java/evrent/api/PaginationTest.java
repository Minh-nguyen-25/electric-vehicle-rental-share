package evrent.api;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.Notification;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.TripConversation;
import evrent.entity.TripMessage;
import evrent.entity.TripPost;
import evrent.entity.Vehicle;
import evrent.enums.GenderPreference;
import evrent.enums.RentalStatus;
import evrent.enums.TripMessageType;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.enums.VehicleType;
import evrent.repository.NotificationRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.TripMessageRepository;
import evrent.repository.TripPostRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P6-7: chat by sentAt cursor, bounded notification pages with bulk mark-read, single-query availability. */
class PaginationTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired TestDataFactory data;
    @Autowired TripPostRepository postRepository;
    @Autowired TripConversationRepository conversationRepository;
    @Autowired TripMessageRepository messageRepository;
    @Autowired NotificationRepository notificationRepository;

    @Test
    void chatMessagesArePagedByCursorOldestFirstWithinAPage() throws Exception {
        Profile a = auth.createVerifiedRenter();
        Profile b = auth.createVerifiedRenter();
        TripPost post = postRepository.save(TripPost.builder().authorId(a.getId()).postType(TripPostType.DRIVER_OFFER)
                .originName("Hanoi").destinationName("Hai Phong").departureTime(LocalDateTime.now().plusDays(1))
                .vehicleType(TripVehicleType.XE_DIEN_4_CHO).totalSeats(3).availableSeats(3)
                .genderPreference(GenderPreference.ALL).status(TripPostStatus.OPEN).build());
        TripConversation conv = conversationRepository.save(TripConversation.builder()
                .postId(post.getId()).participant1Id(a.getId()).participant2Id(b.getId()).build());
        LocalDateTime base = LocalDateTime.now().minusHours(1).withNano(0);
        for (int i = 0; i < 5; i++) {
            messageRepository.save(TripMessage.builder().conversationId(conv.getId()).senderId(a.getId())
                    .messageType(TripMessageType.TEXT).content("m" + i).sentAt(base.plusMinutes(i)).build());
        }
        String token = auth.bearerToken(b);

        String newest = mockMvc.perform(get("/trip-posts/chat/conversations/{id}/messages", conv.getId())
                        .param("limit", "2").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(List.of("m3", "m4"), JsonPath.read(newest, "$[*].content"));

        String older = mockMvc.perform(get("/trip-posts/chat/conversations/{id}/messages", conv.getId())
                        .param("limit", "2").param("before", base.plusMinutes(3).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                        .header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(List.of("m1", "m2"), JsonPath.read(older, "$[*].content"));

        // conversation list carries only the last message and the unread count
        String convs = mockMvc.perform(get("/trip-posts/chat/conversations").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("m4", ((List<?>) JsonPath.read(convs, "$[*].lastMessage.content")).get(0));
        assertEquals(5, ((Number) ((List<?>) JsonPath.read(convs, "$[*].unreadCount")).get(0)).intValue());
    }

    @Test
    void notificationsArePagedAndMarkAllReadIsOneUpdate() throws Exception {
        Profile u = auth.createVerifiedRenter();
        for (int i = 0; i < 7; i++) {
            notificationRepository.save(Notification.builder().userId(u.getId()).title("t" + i).message("x").type("INFO").build());
        }
        String token = auth.bearerToken(u);
        String page = mockMvc.perform(get("/notifications").param("size", "5").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(5, ((List<?>) JsonPath.read(page, "$.data")).size());

        mockMvc.perform(patch("/notifications/read-all").header("Authorization", token)).andExpect(status().isOk());
        assertEquals(0, notificationRepository.countByUserIdAndIsReadFalse(u.getId()));
    }

    @Test
    void availabilitySearchUsesTheSameOverlapRuleAsTheDatabaseConstraint() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile renter = auth.createVerifiedRenter();
        Vehicle booked = data.createVehicle(owner, VehicleType.CAR);
        Vehicle free = data.createVehicle(owner, VehicleType.CAR);
        LocalDateTime start = LocalDateTime.now().plusDays(2).withHour(8).withMinute(0).withSecond(0).withNano(0);
        Rental r = data.createRental(renter, booked, start, start.plusHours(4), RentalStatus.APPROVED);

        // asks for a window starting 1h after the rental ends: inside the 2h car buffer -> blocked
        String body = mockMvc.perform(get("/vehicles")
                        .param("startTime", start.plusHours(5).toString()).param("endTime", start.plusHours(8).toString())
                        .header("Authorization", auth.bearerToken(renter)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$.data[*].id");
        assertFalse(ids.contains(booked.getId().toString()), "rental " + r.getId() + " still in its buffer");
        assertTrue(ids.contains(free.getId().toString()));
    }
}
