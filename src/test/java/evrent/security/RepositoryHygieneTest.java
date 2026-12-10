package evrent.security;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryHygieneTest {

    private static final Set<String> SECRET_KEYS = Set.of(
            "DB_PASSWORD",
            "JWT_SECRET",
            "VIETQR_CLIENT_ID",
            "VIETQR_API_KEY",
            "VIETQR_ACCOUNT_NO",
            "VIETQR_ACQ_ID",
            "BANK_TRANSFER_WEBHOOK_SECRET",
            "MAIL_USERNAME",
            "MAIL_PASSWORD",
            "PAYOS_CLIENT_ID",
            "PAYOS_API_KEY",
            "PAYOS_CHECKSUM_KEY"
    );

    @Test
    void envExampleMustNotContainRealSecretsOrNonEmptySecretValues() throws IOException {
        Path envExample = Path.of(".env.example");
        assertTrue(Files.exists(envExample), ".env.example must exist");

        List<String> lines = Files.readAllLines(envExample);
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int idx = trimmed.indexOf('=');
            if (idx <= 0) {
                continue;
            }
            String key = trimmed.substring(0, idx).trim();
            String value = trimmed.substring(idx + 1).trim();
            if (SECRET_KEYS.contains(key)) {
                assertTrue(
                        value.isEmpty() || value.startsWith("<") && value.endsWith(">"),
                        "Secret key " + key + " in .env.example must be empty or a <PLACEHOLDER>"
                );
            }
        }
    }

    @Test
    void repositoryMustNotContainHardcodedDbScriptsOrDumpArtifacts() {
        assertFalse(Files.exists(Path.of("ClearDb.java")), "ClearDb.java must be removed");
        assertFalse(Files.exists(Path.of("ClearDb.class")), "ClearDb.class must be removed");
        assertFalse(Files.exists(Path.of("dump.rdb")), "dump.rdb must be removed");
        assertFalse(Files.exists(Path.of("evrent.db")), "evrent.db must be removed");
    }

    @Test
    void noScratchOrBackupFilesTracked() throws IOException, InterruptedException {
        Process process = new ProcessBuilder("git", "ls-files")
                .redirectErrorStream(false)
                .start();
        List<String> tracked = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
                .lines()
                .toList();
        assertEquals(0, process.waitFor(), "git ls-files must succeed");

        for (String file : tracked) {
            assertFalse(file.matches(".*\\.orig$"), "Backup file must not be tracked: " + file);
            assertFalse(file.startsWith("EVRENT/"), "Scratch tree must not be tracked: " + file);
            assertFalse(file.matches("^test-.*\\.js$"), "Scratch script must not be tracked: " + file);
            assertFalse(file.equals("frontend/test_routes.py"), "Scratch script must not be tracked: " + file);
            assertFalse(file.contains(".venv/"), "Virtualenv must not be tracked: " + file);
        }
    }

    @Test
    void gitignoreMustIgnoreDumpsCompiledClassesAndUploads() throws IOException {
        String gitignore = Files.readString(Path.of(".gitignore"));
        assertTrue(gitignore.contains("*.rdb"), ".gitignore must ignore *.rdb");
        assertTrue(gitignore.contains("*.db"), ".gitignore must ignore *.db");
        assertTrue(gitignore.contains("*.class"), ".gitignore must ignore *.class");
        assertTrue(gitignore.contains("uploads/"), ".gitignore must ignore uploads/");
    }
}
