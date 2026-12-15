package evrent.ops;

import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P6-8: public probes, admin-only metrics, request ids, business counters. */
class ObservabilityTest extends AbstractIntegrationTest {

    @Autowired TestAuthHelper auth;
    @Autowired MeterRegistry registry;

    @Test
    void readinessProbeIsPublicAndChecksDatabaseAndRedis() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness").header("Authorization", auth.bearerToken(auth.createAdmin())))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));
    }

    @Test
    void metricsAreAdminOnly() throws Exception {
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics").header("Authorization", auth.bearerToken(auth.createVerifiedRenter())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/metrics").header("Authorization", auth.bearerToken(auth.createAdmin())))
                .andExpect(status().isOk());
    }

    @Test
    void everyResponseCarriesARequestIdAndSafeCallerIdsAreKept() throws Exception {
        mockMvc.perform(get("/vehicles")).andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
        mockMvc.perform(get("/vehicles").header("X-Request-Id", "lb-trace-12345"))
                .andExpect(header().string("X-Request-Id", "lb-trace-12345"));
        mockMvc.perform(get("/vehicles").header("X-Request-Id", "bad id\r\ninjected"))
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void rejectedWebhookIsCounted() throws Exception {
        double before = count("rejected_signature");
        mockMvc.perform(post("/api/webhooks/payos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"00\",\"data\":{\"orderCode\":1,\"amount\":1},\"signature\":\"nope\"}"))
                .andExpect(status().isOk());
        assertEquals(before + 1, count("rejected_signature"));
    }

    private double count(String outcome) {
        var c = registry.find("evrent.webhook.payos").tag("outcome", outcome).counter();
        return c == null ? 0 : c.count();
    }
}
