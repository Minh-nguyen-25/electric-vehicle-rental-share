package evrent.ops;

import evrent.config.ScheduledJobs;
import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P6-2: a job whose lock is held elsewhere (another instance) does not run here. */
class ScheduledJobsLockTest extends AbstractIntegrationTest {

    @Autowired ScheduledJobs jobs;
    @Autowired JdbcTemplate jdbc;

    @Test
    void jobRunsUnderADatabaseLockAndIsSkippedWhileAnotherInstanceHoldsIt() {
        jobs.purgeRefreshTokens();
        Timestamp until = jdbc.queryForObject("select lock_until from shedlock where name = 'refresh-token-purge'", Timestamp.class);
        assertTrue(until != null, "the run left a lock row");

        // simulate another instance holding the lock for the next hour
        jdbc.update("update shedlock set lock_until = now() + interval '1 hour', locked_by = 'other-node' where name = 'refresh-token-purge'");
        jobs.purgeRefreshTokens();
        assertEquals("other-node", jdbc.queryForObject("select locked_by from shedlock where name = 'refresh-token-purge'", String.class));
        jdbc.update("delete from shedlock where name = 'refresh-token-purge'");
    }
}
