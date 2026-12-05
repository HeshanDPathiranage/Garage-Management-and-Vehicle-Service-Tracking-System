package lk.theekshana.garage.upload;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class UploadDtos {
    private UploadDtos() {}

    public record UploadRequest(
            @NotBlank @Size(max = 255) String filename,
            @NotBlank @Size(max = 40) String contentType,
            @NotBlank @Size(max = 7_000_000) String base64) {}

    public record UploadView(String url) {}
}
