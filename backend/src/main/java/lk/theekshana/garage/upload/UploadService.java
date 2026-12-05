package lk.theekshana.garage.upload;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UploadService {
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final Map<String, String> IMAGE_SIGNATURES = Map.of(
            "image/jpeg", "jpeg",
            "image/png", "png",
            "image/gif", "gif",
            "image/webp", "webp");

    private final UploadedImageRepository images;

    public UploadService(UploadedImageRepository images) {
        this.images = images;
    }

    public UploadDtos.UploadView upload(String actorId, UploadDtos.UploadRequest request) {
        String contentType = request.contentType().toLowerCase(java.util.Locale.ROOT);
        if (!IMAGE_SIGNATURES.containsKey(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPEG, PNG, GIF, or WebP image");
        }

        byte[] content;
        try {
            content = Base64.getDecoder().decode(request.base64());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image data is not valid Base64");
        }
        if (content.length == 0 || content.length > MAX_IMAGE_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be smaller than 5 MB");
        }
        if (!matchesSignature(content, contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image content does not match its file type");
        }

        String id = UUID.randomUUID().toString();
        images.save(new UploadedImage(id, request.filename().trim(), contentType,
                Base64.getEncoder().encodeToString(content), actorId, java.time.Instant.now()));
        return new UploadDtos.UploadView("/uploads/" + id);
    }

    public String dataUri(String id) {
        UploadedImage image = images.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found"));
        return "data:" + image.contentType() + ";base64," + image.base64();
    }

    private static boolean matchesSignature(byte[] content, String contentType) {
        return switch (IMAGE_SIGNATURES.get(contentType)) {
            case "jpeg" -> content.length >= 3 && (content[0] & 0xff) == 0xff
                    && (content[1] & 0xff) == 0xd8 && (content[2] & 0xff) == 0xff;
            case "png" -> content.length >= 8 && (content[0] & 0xff) == 0x89
                    && content[1] == 'P' && content[2] == 'N' && content[3] == 'G'
                    && content[4] == 0x0d && content[5] == 0x0a && content[6] == 0x1a && content[7] == 0x0a;
            case "gif" -> content.length >= 6 && (new String(content, 0, 6, java.nio.charset.StandardCharsets.US_ASCII)
                    .equals("GIF87a") || new String(content, 0, 6,
                    java.nio.charset.StandardCharsets.US_ASCII).equals("GIF89a"));
            case "webp" -> content.length >= 12
                    && new String(content, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF")
                    && new String(content, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP");
            default -> false;
        };
    }
}
