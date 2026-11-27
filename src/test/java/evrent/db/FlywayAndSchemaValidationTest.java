package evrent.db;

import evrent.repository.ProfileRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.util.DataInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayAndSchemaValidationTest extends AbstractIntegrationTest {

    @Autowired
    private ProfileRepository profileRepository;

    @Test
    void flywayMigrationHistoryExistsAndSucceeded() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true",
                Integer.class
        );
        assertNotNull(appliedCount);
        assertTrue(appliedCount >= 1, "At least baseline Flyway migration must be applied");
    }

    @Test
    void dataInitializerIsRestrictedToDevProfileAndDoesNotSeedInTestOrProd() {
        Profile profileAnnotation = DataInitializer.class.getAnnotation(Profile.class);
        assertNotNull(profileAnnotation, "DataInitializer must have @Profile(\"dev\")");
        assertTrue(Arrays.asList(profileAnnotation.value()).contains("dev"));

        assertTrue(
                profileRepository.findByEmail("admin@evrent.vn").isEmpty(),
                "Default seed admin@evrent.vn must not be inserted outside dev profile"
        );
    }

    @Test
    void defaultAndProdPropertiesEnforceDdlAutoValidate() throws IOException {
        String defaultProps = Files.readString(Path.of("src/main/resources/application.properties"));
        assertTrue(
                defaultProps.contains("spring.jpa.hibernate.ddl-auto=validate"),
                "application.properties must enforce ddl-auto=validate"
        );

        Path prodPropsPath = Path.of("src/main/resources/application-prod.properties");
        assertTrue(Files.exists(prodPropsPath), "application-prod.properties must exist");
        String prodProps = Files.readString(prodPropsPath);
        assertTrue(prodProps.contains("spring.jpa.hibernate.ddl-auto=validate"));
        assertTrue(prodProps.contains("spring.jpa.show-sql=false"));
    }
}
