package lk.theekshana.garage.job;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.inventory.InventoryDtos;
import lk.theekshana.garage.inventory.SparePart;
import lk.theekshana.garage.inventory.SparePartRepository;
import lk.theekshana.garage.notification.NotificationService;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import lk.theekshana.garage.upload.UploadedImageRepository;
import lk.theekshana.garage.vehicle.Vehicle;
import lk.theekshana.garage.vehicle.VehicleRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JobService {
    private static final Set<JobStatus> ACTIVE_STATUSES = Set.of(
            JobStatus.PENDING_APPOINTMENT, JobStatus.CHECKED_IN, JobStatus.IN_PROGRESS,
            JobStatus.AWAITING_PARTS, JobStatus.QUALITY_CHECK);
    private static final Map<JobStatus, Set<JobStatus>> ALLOWED_TRANSITIONS = transitions();

    private final JobCardRepository jobs;
    private final VehicleRepository vehicles;
    private final UserRepository users;
    private final SparePartRepository parts;
    private final AuditLogRepository auditLogs;
    private final MongoTemplate mongoTemplate;
    private final UploadedImageRepository uploadedImages;
    private final NotificationService notificationService;

    public JobService(JobCardRepository jobs, VehicleRepository vehicles, UserRepository users,
                      SparePartRepository parts, AuditLogRepository auditLogs, MongoTemplate mongoTemplate,
                      UploadedImageRepository uploadedImages, NotificationService notificationService) {
        this.jobs = jobs;
        this.vehicles = vehicles;
        this.users = users;
        this.parts = parts;
        this.auditLogs = auditLogs;
        this.mongoTemplate = mongoTemplate;
        this.uploadedImages = uploadedImages;
        this.notificationService = notificationService;
    }

    public List<JobDtos.JobView> list(String actorId) {
        User actor = requireUser(actorId);
        List<JobCard> results = switch (actor.getRole()) {
            case ADMIN -> jobs.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
            case RECEPTIONIST -> jobs.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
            case MECHANIC -> jobs.findByAssignedMechanicIdOrderByCreatedAtDesc(actorId);
            case CUSTOMER -> jobs.findByCustomerIdOrderByCreatedAtDesc(actorId);
        };
        return results.stream().map(this::toView).toList();
    }

    @Transactional
    public JobDtos.JobView requestAppointment(String actorId, String actorRole,
                                               JobDtos.AppointmentRequest request) {
        Vehicle vehicle = vehicles.findById(request.vehicleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
        Role role = Role.valueOf(actorRole);
        if (role == Role.CUSTOMER && !vehicle.ownerId().equals(actorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only book service for your own vehicle");
        }
        if (role != Role.CUSTOMER && role != Role.RECEPTIONIST && role != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only administrators, customers, and reception can request appointments");
        }
        if (request.appointmentAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Appointment time must be in the future");
        }
        Instant now = Instant.now();
        JobCard job = jobs.save(new JobCard(null, vehicle.id(), vehicle.ownerId(), null, request.requestedService().trim(),
                request.appointmentAt(), JobStatus.PENDING_APPOINTMENT, List.of(), List.of(), List.of(),
                List.of(new JobCard.StatusEntry(JobStatus.PENDING_APPOINTMENT, actorId, now)),
                null, null, null, now, now, actorId));
        auditLogs.save(new AuditLog(actorId, actorRole, "APPOINTMENT_REQUESTED",
                "job_cards", job.id(), "Requested service for " + vehicle.licensePlate()));
        return toView(job);
    }

    @Transactional
    public JobDtos.JobView updateStatus(String actorId, String jobId, JobStatus nextStatus) {
        User actor = requireStaff(actorId);
        JobCard job = requireJob(jobId);
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }
        if (!isAllowedTransition(job.status(), nextStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Status cannot transition from " + job.status() + " to " + nextStatus);
        }
        Instant now = Instant.now();
        List<JobCard.StatusEntry> history = new ArrayList<>(job.statusHistory());
        history.add(new JobCard.StatusEntry(nextStatus, actorId, now));
        JobCard updated = copy(job, job.assignedMechanicId(), nextStatus, history, job.usedParts(),
                photoList(job), job.diagnosticNote(), job.diagnosticNoteUpdatedAt(),
                job.diagnosticNoteUpdatedBy(), now, actorId);
        jobs.save(updated);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "JOB_STATUS_CHANGED",
                "job_cards", job.id(), job.status().name(), nextStatus.name()));
        String vehicleName = vehicles.findById(job.vehicleId())
                .map(vehicle -> vehicle.make() + " " + vehicle.model() + " (" + vehicle.licensePlate() + ")")
                .orElse("your vehicle");
        notificationService.createForUser(
                job.customerId(),
                "Service update for " + vehicleName + ": status changed to " + readableStatus(nextStatus) + ".");
        return toView(updated);
    }

    @Transactional
    public JobDtos.JobView assignMechanic(String actorId, String jobId, String mechanicId) {
        User actor = requireUser(actorId);
        if (actor.getRole() != Role.ADMIN && actor.getRole() != Role.RECEPTIONIST) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators and reception can assign mechanics");
        }
        JobCard job = requireJob(jobId);
        User mechanic = users.findById(mechanicId)
                .filter(user -> user.getRole() == Role.MECHANIC && "ACTIVE".equals(user.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active mechanic not found"));
        Instant now = Instant.now();
        JobCard updated = copy(job, mechanic.getId(), job.status(), job.statusHistory(), job.usedParts(),
                photoList(job), job.diagnosticNote(), job.diagnosticNoteUpdatedAt(),
                job.diagnosticNoteUpdatedBy(), now, actorId);
        jobs.save(updated);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "JOB_ASSIGNED", "job_cards", job.id(),
                "Assigned job to mechanic " + mechanic.getId()));
        return toView(updated);
    }

    @Transactional
    public JobDtos.JobView setDiagnosticNote(String actorId, String jobId, String note) {
        User actor = requireUser(actorId);
        if (actor.getRole() != Role.ADMIN && actor.getRole() != Role.MECHANIC) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators and mechanics can edit diagnostic notes");
        }
        JobCard job = requireJob(jobId);
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }
        String normalizedNote = note.trim().isEmpty() ? null : note.trim();
        Instant now = Instant.now();
        JobCard updated = copy(job, job.assignedMechanicId(), job.status(), job.statusHistory(), job.usedParts(),
                photoList(job), normalizedNote, now, actorId, now, actorId);
        jobs.save(updated);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "JOB_DIAGNOSTIC_NOTE_UPDATED",
                "job_cards", job.id(), normalizedNote == null ? "Diagnostic note cleared" : "Diagnostic note updated"));
        return toView(updated);
    }

    @Transactional
    public JobDtos.JobView addDamagePhoto(String actorId, String jobId, String photoUrl) {
        User actor = requireStaff(actorId);
        JobCard job = requireJob(jobId);
        requireAssignedMechanic(actor, job, actorId);
        String imageId = imageIdFromUrl(photoUrl);
        if (!uploadedImages.existsById(imageId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uploaded image not found");
        }
        List<String> photos = new ArrayList<>(photoList(job));
        if (!photos.contains(photoUrl)) {
            photos.add(photoUrl);
        }
        JobCard updated = copy(job, job.assignedMechanicId(), job.status(), job.statusHistory(), job.usedParts(),
                photos, job.diagnosticNote(), job.diagnosticNoteUpdatedAt(), job.diagnosticNoteUpdatedBy(),
                Instant.now(), actorId);
        jobs.save(updated);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "JOB_DAMAGE_PHOTO_ADDED",
                "job_cards", job.id(), "Added damage photo"));
        return toView(updated);
    }

    @Transactional
    public JobDtos.JobView removeDamagePhoto(String actorId, String jobId, String imageId) {
        User actor = requireStaff(actorId);
        JobCard job = requireJob(jobId);
        requireAssignedMechanic(actor, job, actorId);
        if (!imageId.matches("^[0-9a-fA-F-]{36}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid uploaded image ID");
        }
        String photoUrl = "/uploads/" + imageId;
        List<String> photos = new ArrayList<>(photoList(job));
        if (!photos.remove(photoUrl)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Damage photo not found on this job");
        }
        JobCard updated = copy(job, job.assignedMechanicId(), job.status(), job.statusHistory(), job.usedParts(),
                photos, job.diagnosticNote(), job.diagnosticNoteUpdatedAt(), job.diagnosticNoteUpdatedBy(),
                Instant.now(), actorId);
        jobs.save(updated);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "JOB_DAMAGE_PHOTO_REMOVED",
                "job_cards", job.id(), "Removed damage photo"));
        return toView(updated);
    }

    @Transactional
    public JobDtos.JobView addPart(String actorId, String jobId, String partId, int quantity) {
        User actor = requireStaff(actorId);
        JobCard job = requireJob(jobId);
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }
        if (!ACTIVE_STATUSES.contains(job.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Parts can only be added to an active job");
        }
        SparePart snapshot = parts.findById(partId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Spare part not found"));
        Query stockCheck = Query.query(Criteria.where("_id").is(partId).and("stockQuantity").gte(quantity));
        SparePart updatedStock = mongoTemplate.findAndModify(stockCheck,
                new Update().inc("stockQuantity", -quantity).set("updatedAt", Instant.now()).set("modifiedBy", actorId),
                org.springframework.data.mongodb.core.FindAndModifyOptions.options().returnNew(true), SparePart.class);
        if (updatedStock == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for " + snapshot.sku());
        }
        List<JobCard.UsedPart> usedParts = new ArrayList<>(job.usedParts());
        usedParts.add(new JobCard.UsedPart(snapshot.id(), snapshot.sku(), snapshot.name(), quantity, snapshot.unitPrice()));
        JobCard updatedJob = copy(job, job.assignedMechanicId(), job.status(), job.statusHistory(), usedParts,
                photoList(job), job.diagnosticNote(), job.diagnosticNoteUpdatedAt(),
                job.diagnosticNoteUpdatedBy(), Instant.now(), actorId);
        jobs.save(updatedJob);
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "SPARE_PART_DEDUCTED",
                "job_cards", job.id(), quantity + " x " + snapshot.sku()));
        return toView(updatedJob);
    }

    public JobDtos.Summary summary(String actorId) {
        User actor = requireUser(actorId);
        Criteria scope = switch (actor.getRole()) {
            case ADMIN -> Criteria.where("_id").exists(true);
            case RECEPTIONIST -> Criteria.where("_id").exists(true);
            case MECHANIC -> Criteria.where("assignedMechanicId").is(actorId);
            case CUSTOMER -> Criteria.where("customerId").is(actorId);
        };
        Criteria aggregateScope = switch (actor.getRole()) {
            case ADMIN -> Criteria.where("_id").exists(true);
            case RECEPTIONIST -> Criteria.where("_id").exists(true);
            case MECHANIC -> Criteria.where("assignedMechanicId").is(actorId);
            case CUSTOMER -> Criteria.where("customerId").is(actorId);
        };
        Instant todayStart = LocalDate.now(ZoneId.of("Asia/Colombo")).atStartOfDay(ZoneId.of("Asia/Colombo")).toInstant();
        long active = mongoTemplate.count(Query.query(new Criteria().andOperator(
                scope, Criteria.where("status").in(ACTIVE_STATUSES))), JobCard.class);
        long completedToday = mongoTemplate.count(Query.query(new Criteria().andOperator(
                scope, Criteria.where("status").is(JobStatus.COMPLETED),
                Criteria.where("updatedAt").gte(todayStart))), JobCard.class);

        Aggregation statusAggregation = Aggregation.newAggregation(
                Aggregation.match(aggregateScope),
                Aggregation.group("status").count().as("count"),
                Aggregation.project("count").and("_id").as("status").andExclude("_id"),
                Aggregation.sort(Sort.Direction.ASC, "status"));
        List<JobDtos.StatusCount> breakdown = mongoTemplate.aggregate(
                statusAggregation, "job_cards", org.bson.Document.class).getMappedResults().stream()
                .map(row -> new JobDtos.StatusCount(row.getString("status"),
                        ((Number) row.get("count")).longValue())).toList();
        List<InventoryDtos.PartView> lowStock = actor.getRole() == Role.ADMIN
                ? parts.findLowStock().stream().map(InventoryDtos.PartView::from).toList()
                : List.of();
        return new JobDtos.Summary(active, completedToday, lowStock.size(), lowStock, breakdown);
    }

    private JobDtos.JobView toView(JobCard job) {
        String vehicleLabel = vehicles.findById(job.vehicleId())
                .map(vehicle -> vehicle.make() + " " + vehicle.model() + " · " + vehicle.licensePlate())
                .orElse("Vehicle unavailable");
        String mechanicName = job.assignedMechanicId() == null ? null
                : users.findById(job.assignedMechanicId()).map(User::getFullName).orElse(null);
        return JobDtos.JobView.from(job, vehicleLabel, mechanicName);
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

    private static void requireAssignedMechanic(User actor, JobCard job, String actorId) {
        if (actor.getRole() == Role.MECHANIC && !actorId.equals(job.assignedMechanicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is not assigned to you");
        }
    }

    private static String imageIdFromUrl(String photoUrl) {
        if (photoUrl == null || !photoUrl.matches("^/uploads/[0-9a-fA-F-]{36}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid uploaded image URL");
        }
        return photoUrl.substring("/uploads/".length());
    }

    private static List<String> photoList(JobCard job) {
        return job.damagePhotos() == null ? List.of() : job.damagePhotos();
    }

    private JobCard requireJob(String id) {
        return jobs.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job card not found"));
    }

    private JobCard copy(JobCard job, String mechanicId, JobStatus status, List<JobCard.StatusEntry> history,
                         List<JobCard.UsedPart> usedParts, List<String> damagePhotos, String diagnosticNote,
                         Instant diagnosticNoteUpdatedAt, String diagnosticNoteUpdatedBy,
                         Instant updatedAt, String modifiedBy) {
        return new JobCard(job.id(), job.vehicleId(), job.customerId(), mechanicId, job.requestedService(),
                job.appointmentAt(), status, job.laborTasks(), usedParts, damagePhotos, history, diagnosticNote,
                diagnosticNoteUpdatedAt, diagnosticNoteUpdatedBy, job.createdAt(), updatedAt, modifiedBy);
    }

    private static Map<JobStatus, Set<JobStatus>> transitions() {
        EnumMap<JobStatus, Set<JobStatus>> map = new EnumMap<>(JobStatus.class);
        map.put(JobStatus.PENDING_APPOINTMENT, Set.of(JobStatus.CHECKED_IN));
        map.put(JobStatus.CHECKED_IN, Set.of(JobStatus.IN_PROGRESS));
        map.put(JobStatus.IN_PROGRESS, Set.of(JobStatus.AWAITING_PARTS, JobStatus.QUALITY_CHECK));
        map.put(JobStatus.AWAITING_PARTS, Set.of(JobStatus.IN_PROGRESS));
        map.put(JobStatus.QUALITY_CHECK, Set.of(JobStatus.IN_PROGRESS, JobStatus.COMPLETED));
        map.put(JobStatus.COMPLETED, Set.of(JobStatus.DELIVERED));
        map.put(JobStatus.DELIVERED, Set.of());
        return map;
    }

    static boolean isAllowedTransition(JobStatus current, JobStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(next);
    }

    private static String readableStatus(JobStatus status) {
        return switch (status) {
            case PENDING_APPOINTMENT -> "Requested";
            case CHECKED_IN -> "Checked In";
            case IN_PROGRESS -> "In Progress";
            case AWAITING_PARTS -> "Awaiting Parts";
            case QUALITY_CHECK -> "Quality Check";
            case COMPLETED -> "Completed";
            case DELIVERED -> "Delivered";
        };
    }
}
