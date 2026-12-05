package lk.theekshana.garage.upload;

import jakarta.validation.Valid;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class UploadController {
    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC', 'RECEPTIONIST')")
    public ApiResponse<UploadDtos.UploadView> upload(Authentication authentication,
            @Valid @RequestBody UploadDtos.UploadRequest request) {
        return ApiResponse.ok(uploadService.upload(authentication.getName(), request), "Image uploaded");
    }

    @GetMapping("/uploads/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<String> image(@PathVariable String id) {
        return ApiResponse.ok(uploadService.dataUri(id));
    }
}
