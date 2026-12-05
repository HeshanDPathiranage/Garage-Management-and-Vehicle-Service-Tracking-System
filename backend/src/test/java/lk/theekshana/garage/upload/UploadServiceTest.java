package lk.theekshana.garage.upload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.Optional;
import lk.theekshana.garage.upload.UploadDtos.UploadRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class UploadServiceTest {
    @Mock private UploadedImageRepository images;

    @Test
    void storesAnImageAndReturnsAnOpaqueUrl() {
        UploadService service = new UploadService(images);
        byte[] pngHeader = {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a};
        when(images.save(any(UploadedImage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UploadDtos.UploadView result = service.upload("staff-id",
                new UploadRequest("damage.png", "image/png", Base64.getEncoder().encodeToString(pngHeader)));

        org.junit.jupiter.api.Assertions.assertTrue(result.url().matches("^/uploads/[0-9a-f-]{36}$"));
        verify(images).save(any(UploadedImage.class));
    }

    @Test
    void rejectsContentThatDoesNotMatchTheDeclaredImageType() {
        UploadService service = new UploadService(images);

        assertThrows(ResponseStatusException.class, () -> service.upload("staff-id",
                new UploadRequest("fake.png", "image/png", Base64.getEncoder().encodeToString(new byte[]{1, 2, 3}))));
    }

    @Test
    void returnsStoredImageAsDataUri() {
        UploadService service = new UploadService(images);
        when(images.findById("image-id")).thenReturn(Optional.of(
                new UploadedImage("image-id", "photo.jpg", "image/jpeg", "/9j/2Q==", "staff-id",
                        java.time.Instant.now())));

        assertEquals("data:image/jpeg;base64,/9j/2Q==", service.dataUri("image-id"));
    }
}
