package evrent.upload;

import evrent.exception.BadRequestException;
import evrent.service.impl.FileUploadServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P3-3: chat uploads are typed by signature, stored under a random name, and stay inside the upload root. */
class FileUploadServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

    @TempDir Path root;

    @Test
    void storesRealPngWithServerChosenNameAndExtension() throws Exception {
        FileUploadServiceImpl service = new FileUploadServiceImpl(root.toString());
        UUID conv = UUID.randomUUID();
        String url = service.uploadChatMedia(conv,
                new MockMultipartFile("file", "../../evil.html", "text/html", PNG));

        assertTrue(url.startsWith("/uploads/chat/" + conv + "/"));
        assertTrue(url.endsWith(".png"), url);
        String name = url.substring(url.lastIndexOf('/') + 1);
        assertTrue(Files.exists(root.resolve("chat").resolve(conv.toString()).resolve(name)));
    }

    @Test
    void rejectsHtmlDisguisedAsImage() {
        FileUploadServiceImpl service = new FileUploadServiceImpl(root.toString());
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.uploadChatMedia(
                UUID.randomUUID(), new MockMultipartFile("file", "photo.png", "image/png", html)));
        assertTrue(ex.getMessage().contains("JPG"));
    }

    @Test
    void rejectsEmptyAndOversizedImages() {
        FileUploadServiceImpl service = new FileUploadServiceImpl(root.toString());
        assertThrows(BadRequestException.class, () -> service.uploadChatMedia(
                UUID.randomUUID(), new MockMultipartFile("file", "a.png", "image/png", new byte[0])));

        byte[] big = new byte[(10 << 20) + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThrows(BadRequestException.class, () -> service.uploadChatMedia(
                UUID.randomUUID(), new MockMultipartFile("file", "a.png", "image/png", big)));
    }

    @Test
    void detectsEachAllowedSignature() throws Exception {
        FileUploadServiceImpl service = new FileUploadServiceImpl(root.toString());
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        byte[] mp4 = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        UUID conv = UUID.randomUUID();
        assertTrue(service.uploadChatMedia(conv, new MockMultipartFile("f", "x", null, jpeg)).endsWith(".jpg"));
        assertTrue(service.uploadChatMedia(conv, new MockMultipartFile("f", "x", null, webp)).endsWith(".webp"));
        assertTrue(service.uploadChatMedia(conv, new MockMultipartFile("f", "x", null, mp4)).endsWith(".mp4"));
        try (var files = Files.list(root.resolve("chat").resolve(conv.toString()))) {
            assertEquals(3, files.count());
        }
    }
}
