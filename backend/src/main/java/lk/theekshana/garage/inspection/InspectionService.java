package lk.theekshana.garage.inspection;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.job.JobCard;
import lk.theekshana.garage.job.JobCardRepository;
import lk.theekshana.garage.upload.UploadedImageRepository;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InspectionService {
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final Pattern UPLOAD_URL_PATTERN = Pattern.compile("^/uploads/([0-9a-fA-F-]{36})$");
    private static final Pattern DATA_URI_PATTERN =
            Pattern.compile("^data:image/(?:jpeg|png|gif|webp);base64,([A-Za-z0-9+/=]+)$");

    private final InspectionItemRepository inspections;
    private final JobCardRepository jobs;
    private final UserRepository users;
    private final UploadedImageRepository uploadedImages;
    private final AuditLogRepository auditLogs;

    public InspectionService(
            InspectionItemRepository inspections,
            JobCardRepository jobs,
            UserRepository users,
            UploadedImageRepository uploadedImages,
            AuditLogRepository auditLogs) {
        this.inspections = inspections;
        this.jobs = jobs;
        this.users = users;
        this.uploadedImages = uploadedImages;
        this.auditLogs = auditLogs;
    }

    @Transactional
    public InspectionDtos.InspectionView create(String actorId, String jobId, InspectionDtos.CreateRequest request) {
        User actor = requireStaff(actorId);
        JobCard job = requireJob(jobId);
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }

        String normalizedPhotoUrl = validatePhotoUrl(request.photoUrl());
        String normalizedDescription = request.description() == null ? "" : request.description().trim();
        Instant now = Instant.now();

        InspectionItem saved = inspections.save(new InspectionItem(
                null,
                job.id(),
                request.partName().trim(),
                normalizedDescription,
                normalizedPhotoUrl,
                request.estimatedCost(),
                InspectionStatus.PENDING,
                now,
                now,
                actorId));

        auditLogs.save(new AuditLog(
                actorId,
                actor.getRole().name(),
                "INSPECTION_ITEM_ADDED",
                "inspection_items",
                saved.id(),
                "Added inspection item for job " + job.id()));

        return InspectionDtos.InspectionView.from(saved);
    }

    public List<InspectionDtos.InspectionView> listByJob(String actorId, String jobId) {
        User actor = requireUser(actorId);
        JobCard job = requireJob(jobId);

        if (actor.getRole() == Role.CUSTOMER && !actorId.equals(job.customerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only view inspections for your own job");
        }
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }

        List<InspectionItem> items = inspections.findByJobIdOrderByCreatedAtDesc(job.id());
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .map(InspectionDtos.InspectionView::from)
                .toList();
    }

    @Transactional
    public InspectionDtos.InspectionView updateStatus(String actorId, String inspectionId,
                                                     InspectionStatus nextStatus) {
        User actor = requireUser(actorId);
        if (actor.getRole() != Role.CUSTOMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only customers can approve or decline inspection items");
        }
        if (nextStatus != InspectionStatus.APPROVED && nextStatus != InspectionStatus.DECLINED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Inspection status must be APPROVED or DECLINED");
        }

        InspectionItem item = inspections.findById(inspectionId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inspection item not found"));
        JobCard job = requireJob(item.jobId());
        if (!actorId.equals(job.customerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only approve or decline inspections for your own vehicle");
        }

        InspectionItem updated = inspections.save(new InspectionItem(
                item.id(),
                item.jobId(),
                item.partName(),
                item.description(),
                item.photoUrl(),
                item.estimatedCost(),
                nextStatus,
                item.createdAt(),
                Instant.now(),
                item.createdBy()));

        auditLogs.save(new AuditLog(
                actorId,
                actor.getRole().name(),
                "INSPECTION_STATUS_UPDATED",
                "inspection_items",
                updated.id(),
                item.status().name(),
                nextStatus.name()));

        return InspectionDtos.InspectionView.from(updated);
    }

    private String validatePhotoUrl(String rawPhotoUrl) {
        if (rawPhotoUrl == null || rawPhotoUrl.isBlank()) {
            return null;
        }
        String photoUrl = rawPhotoUrl.trim();
        Matcher uploadMatcher = UPLOAD_URL_PATTERN.matcher(photoUrl);
        if (uploadMatcher.matches()) {
            String imageId = uploadMatcher.group(1);
            if (!uploadedImages.existsById(imageId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uploaded image not found");
            }
            return photoUrl;
        }
        Matcher dataUriMatcher = DATA_URI_PATTERN.matcher(photoUrl);
        if (dataUriMatcher.matches()) {
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(dataUriMatcher.group(1));
            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image data is not valid Base64");
            }
            if (decoded.length == 0 || decoded.length > MAX_IMAGE_BYTES) {
                throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be smaller than 5 MB");
            }
            return photoUrl;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Photo must be an uploaded image URL or Base64 image data URI");
    }

    private User requireUser(String id) {
        return users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
    }

    private User requireStaff(String id) {
        User user = requireUser(id);
        if (user.getRole() == Role.CUSTOMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff access required");
        }
        return user;
    }

    private JobCard requireJob(String id) {
        return jobs.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job card not found"));
    }
}
