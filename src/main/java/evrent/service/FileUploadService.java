package evrent.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface FileUploadService {
    String uploadChatMedia(UUID conversationId, MultipartFile file);
}
