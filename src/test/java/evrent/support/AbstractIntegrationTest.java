package evrent.support;

import com.redis.testcontainers.RedisContainer;
import evrent.EvRentApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        classes = EvRentApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.test.context.TestPropertySource(properties = "app.rate-limit.enabled=false")
public abstract class AbstractIntegrationTest {

    private static final DockerImageName POSTGIS_IMAGE =
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres");

    private static final DockerImageName REDIS_IMAGE =
            DockerImageName.parse("redis:7-alpine");

    /**
     * Local mode without Docker: EVRENT_IT_EXTERNAL=1 uses an existing PostgreSQL/PostGIS database
     * (EVRENT_IT_DB_URL, default jdbc:postgresql://localhost:5432/evrent_it, must be freshly created)
     * and Redis database 15 on localhost. See tools/it-local.sh.
     */
    private static final boolean EXTERNAL = "1".equals(System.getenv("EVRENT_IT_EXTERNAL"));

    protected static final PostgreSQLContainer POSTGRES = EXTERNAL ? null : new PostgreSQLContainer(POSTGIS_IMAGE)
            .withDatabaseName("ev_rent_test")
            .withUsername("test")
            .withPassword("test");

    protected static final RedisContainer REDIS = EXTERNAL ? null : new RedisContainer(REDIS_IMAGE);

    static {
        if (!EXTERNAL) {
            POSTGRES.start();
            REDIS.start();
        }
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }

    @DynamicPropertySource
    static void registerContainerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("app.upload.dir", () -> System.getProperty("java.io.tmpdir") + "/evrent-it-uploads");
        if (EXTERNAL) {
            registry.add("spring.datasource.url", () -> env("EVRENT_IT_DB_URL", "jdbc:postgresql://localhost:5432/evrent_it"));
            registry.add("spring.datasource.username", () -> env("EVRENT_IT_DB_USER", System.getProperty("user.name")));
            registry.add("spring.datasource.password", () -> env("EVRENT_IT_DB_PASSWORD", ""));
            registry.add("spring.data.redis.host", () -> "localhost");
            registry.add("spring.data.redis.port", () -> 6379);
            registry.add("spring.data.redis.database", () -> 15);
            return;
        }
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @LocalServerPort
    protected int port;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected StringRedisTemplate stringRedisTemplate;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @MockitoBean
    protected JavaMailSender javaMailSender;
}
