package evrent.service.impl;

import evrent.exception.BadRequestException;
import evrent.service.FileUploadService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Slf4j
@Service
public class FileUploadServiceImpl implements FileUploadService {

    private final String uploadDir = "uploads/chat/";

    @Override
    public String uploadChatMedia(UUID conversationId, MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("File is empty.");
        }

        String fileName = StringUtils.cleanPath(file.getOriginalFilename());
        try {
            if (fileName.contains("..")) {
                throw new BadRequestException("Filename contains invalid path sequence: " + fileName);
            }

            // Create dir: uploads/chat/{conversationId}
            Path dirPath = Paths.get(uploadDir + conversationId.toString());
            if (!Files.exists(dirPath)) {
                Files.createDirectories(dirPath);
            }

            // Generate unique filename
            String ext = "";
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex >= 0) {
                ext = fileName.substring(dotIndex);
            }
            String uniqueFileName = UUID.randomUUID().toString() + ext;
            Path targetLocation = dirPath.resolve(uniqueFileName);
            
            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);

            // Return relative URL
            return "/uploads/chat/" + conversationId.toString() + "/" + uniqueFileName;
        } catch (IOException ex) {
            log.error("Could not store file {}. Please try again!", fileName, ex);
            throw new RuntimeException("Could not store file " + fileName, ex);
        }
    }
}
