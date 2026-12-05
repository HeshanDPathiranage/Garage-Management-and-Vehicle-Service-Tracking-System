package lk.theekshana.garage.upload;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("uploaded_images")
public record UploadedImage(
        @Id String id,
        String filename,
        String contentType,
        String base64,
        String uploadedBy,
        Instant uploadedAt) {}
