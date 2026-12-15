package evrent.upload;

import evrent.service.FileUploadService;
import evrent.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P3-3: uploaded content is served with nosniff and a sandboxing CSP. */
class UploadServingHeadersTest extends AbstractIntegrationTest {

    @Autowired FileUploadService uploads;

    @Test
    void servedUploadsCannotBeSniffedOrRunScripts() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
        String url = uploads.uploadChatMedia(UUID.randomUUID(), new MockMultipartFile("file", "a.png", "image/png", png));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", containsString("sandbox")));
    }
}
