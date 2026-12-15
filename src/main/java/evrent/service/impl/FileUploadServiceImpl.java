package evrent.service.impl;

import evrent.exception.BadRequestException;
import evrent.service.FileUploadService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;

/**
 * Stores chat media. The file type is decided from its first bytes, never from the client's name or
 * Content-Type, and the stored name is random with an extension we choose.
 */
@Slf4j
@Service
public class FileUploadServiceImpl implements FileUploadService {

    /** Allowed media, detected by signature. */
    enum MediaKind {
        JPEG(".jpg", 10L << 20),
        PNG(".png", 10L << 20),
        WEBP(".webp", 10L << 20),
        MP4(".mp4", 50L << 20);

        final String extension;
        final long maxBytes;

        MediaKind(String extension, long maxBytes) {
            this.extension = extension;
            this.maxBytes = maxBytes;
        }
    }

    private final Path chatRoot;

    public FileUploadServiceImpl(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.chatRoot = Path.of(uploadDir).toAbsolutePath().normalize().resolve("chat");
    }

    @Override
    public String uploadChatMedia(UUID conversationId, MultipartFile file) {
        if (conversationId == null || file == null || file.isEmpty()) {
            throw new BadRequestException("Tệp tải lên trống.");
        }
        MediaKind kind = detect(file);
        if (kind == null) {
            throw new BadRequestException("Chỉ chấp nhận ảnh JPG, PNG, WEBP hoặc video MP4.");
        }
        if (file.getSize() > kind.maxBytes) {
            throw new BadRequestException("Tệp vượt quá dung lượng cho phép (" + (kind.maxBytes >> 20) + " MB).");
        }

        Path dir = chatRoot.resolve(conversationId.toString()).normalize();
        String storedName = UUID.randomUUID() + kind.extension;
        Path target = dir.resolve(storedName).normalize();
        if (!target.startsWith(chatRoot)) {
            throw new BadRequestException("Đường dẫn lưu tệp không hợp lệ.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            log.error("Could not store chat media for conversation {}", conversationId, ex);
            throw new UncheckedIOException("Could not store uploaded file", ex);
        }
        return "/uploads/chat/" + conversationId + "/" + storedName;
    }

    static MediaKind detect(MultipartFile file) {
        byte[] head = new byte[12];
        int n;
        try (InputStream in = file.getInputStream()) {
            n = in.readNBytes(head, 0, head.length);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return detect(Arrays.copyOf(head, n));
    }

    static MediaKind detect(byte[] h) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return MediaKind.JPEG;
        }
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
            return MediaKind.PNG;
        }
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return MediaKind.WEBP;
        }
        if (h.length >= 8 && h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p') {
            return MediaKind.MP4;
        }
        return null;
    }
}
