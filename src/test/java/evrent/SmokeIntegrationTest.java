package evrent;

import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.VehicleType;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import evrent.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SmokeIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestAuthHelper testAuthHelper;

    @Autowired
    private TestDataFactory testDataFactory;

    @Test
    void postgresPostgisAndRedisContainersAreRunningAndUsable() throws Exception {
        String postgisVersion = jdbcTemplate.queryForObject("SELECT PostGIS_Version()", String.class);
        assertNotNull(postgisVersion);

        stringRedisTemplate.opsForValue().set("smoke:test:key", "ok");
        assertEquals("ok", stringRedisTemplate.opsForValue().get("smoke:test:key"));

        Profile owner = testAuthHelper.createVerifiedOwner();
        Vehicle vehicle = testDataFactory.createVehicle(owner, VehicleType.CAR);
        assertNotNull(vehicle.getId());

        mockMvc.perform(get("/vehicles/{id}", vehicle.getId()))
                .andExpect(status().isOk());

        if (POSTGRES != null) {
            assertTrue(POSTGRES.isRunning());
            assertTrue(REDIS.isRunning());
        }
    }
}
