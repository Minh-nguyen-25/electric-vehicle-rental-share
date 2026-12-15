package evrent.admin;

import com.jayway.jsonpath.JsonPath;
import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.enums.CommissionStatus;
import evrent.enums.Role;
import evrent.repository.AuditLogRepository;
import evrent.repository.CommissionInvoiceRepository;
import evrent.repository.ProfileRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P5 (D3): owner status only through an approved application; admin actions are audited. */
class OwnerApplicationFlowTest extends AbstractIntegrationTest {

    private static final String APPLICATION = """
            {"companyName":"Cong ty Xe Xanh","taxCode":"0312345678","bankName":"MB",
             "bankAccountNumber":"0123456789","bankAccountOwner":"NGUYEN VAN A"}""";

    @Autowired TestAuthHelper auth;
    @Autowired ProfileRepository profileRepository;
    @Autowired AuditLogRepository auditLogRepository;
    @Autowired CommissionInvoiceRepository invoiceRepository;

    private String apply(Profile user, int expectedStatus) throws Exception {
        return mockMvc.perform(post("/owner-applications").header("Authorization", auth.bearerToken(user))
                        .contentType(MediaType.APPLICATION_JSON).content(APPLICATION))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void applicationApprovedByAdminMakesAVerifiedOwnerAndIsAudited() throws Exception {
        Profile user = auth.createVerifiedRenter();
        Profile admin = auth.createAdmin();
        String id = JsonPath.read(apply(user, 201), "$.data.id");
        apply(user, 409); // one pending application at a time

        // the applicant cannot approve themself
        mockMvc.perform(post("/admin/owner-applications/{id}/approve", id).header("Authorization", auth.bearerToken(user)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/owner-applications").param("status", "PENDING")
                        .header("Authorization", auth.bearerToken(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/admin/owner-applications/{id}/approve", id).header("Authorization", auth.bearerToken(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        mockMvc.perform(post("/admin/owner-applications/{id}/approve", id).header("Authorization", auth.bearerToken(admin)))
                .andExpect(status().isConflict());

        Profile owner = profileRepository.findById(user.getId()).orElseThrow();
        assertEquals(Role.OWNER, owner.getRole());
        assertTrue(owner.getIsVerified());
        assertEquals("0312345678", owner.getTaxCode());
        assertFalse(auditLogRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc("OWNER_APPLICATION", id).isEmpty());
        assertEquals(admin.getId(),
                auditLogRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc("OWNER_APPLICATION", id).get(0).getActorId());
    }

    @Test
    void rejectionNeedsAReasonAndKeepsTheUser() throws Exception {
        Profile user = auth.createVerifiedRenter();
        Profile admin = auth.createAdmin();
        String id = JsonPath.read(apply(user, 201), "$.data.id");
        mockMvc.perform(post("/admin/owner-applications/{id}/reject", id).header("Authorization", auth.bearerToken(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/admin/owner-applications/{id}/reject", id).header("Authorization", auth.bearerToken(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Ma so thue khong khop\"}"))
                .andExpect(status().isOk());
        assertEquals(Role.USER, profileRepository.findById(user.getId()).orElseThrow().getRole());
        apply(user, 201); // may apply again after a rejection
    }

    @Test
    void registeringAsOwnerYieldsAPlainUser() throws Exception {
        String email = "owner-reg-" + System.nanoTime() + "@evrent.test";
        mockMvc.perform(post("/auth/register/phone").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Want Owner","phone":"0966%06d","email":"%s","password":"Long enough pass","role":"OWNER"}"""
                        .formatted((int) (Math.random() * 1_000_000), email)))
                .andExpect(status().isOk());
        String pending = stringRedisTemplate.opsForValue().get("register:pending:" + email);
        assertTrue(pending.contains("\"role\":\"USER\""), pending);
    }

    @Test
    void commissionCanBeMarkedPaidOnceByAdminAndIsAudited() throws Exception {
        Profile owner = auth.createVerifiedOwner();
        Profile admin = auth.createAdmin();
        CommissionInvoice invoice = invoiceRepository.save(CommissionInvoice.builder()
                .ownerId(owner.getId()).month(1).year(2026).totalRevenue(1_000_000L).commissionRate(15.0)
                .commissionAmount(150_000L).status(CommissionStatus.PENDING).createdAt(LocalDateTime.now()).build());

        mockMvc.perform(post("/admin/commissions/{id}/pay", invoice.getId()).header("Authorization", auth.bearerToken(owner)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/commissions/{id}/pay", invoice.getId()).header("Authorization", auth.bearerToken(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/admin/commissions/{id}/pay", invoice.getId()).header("Authorization", auth.bearerToken(admin)))
                .andExpect(status().isConflict());
        assertEquals(1, auditLogRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                "COMMISSION_INVOICE", invoice.getId().toString()).size());
    }
}
