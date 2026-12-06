package lk.theekshana.garage.job;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.inventory.SparePartRepository;
import lk.theekshana.garage.notification.NotificationService;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import lk.theekshana.garage.upload.UploadedImageRepository;
import lk.theekshana.garage.vehicle.Vehicle;
import lk.theekshana.garage.vehicle.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {
    @Mock private JobCardRepository jobs;
    @Mock private VehicleRepository vehicles;
    @Mock private UserRepository users;
    @Mock private SparePartRepository parts;
    @Mock private AuditLogRepository auditLogs;
    @Mock private MongoTemplate mongoTemplate;
    @Mock private UploadedImageRepository uploadedImages;
    @Mock private NotificationService notificationService;

    private JobService service;

    @BeforeEach
    void setUp() {
        service = new JobService(jobs, vehicles, users, parts, auditLogs, mongoTemplate, uploadedImages,
                notificationService);
    }

    @Test
    void allowsExpectedServiceLifecycleTransitions() {
        assertTrue(JobService.isAllowedTransition(JobStatus.PENDING_APPOINTMENT, JobStatus.CHECKED_IN));
        assertTrue(JobService.isAllowedTransition(JobStatus.IN_PROGRESS, JobStatus.AWAITING_PARTS));
        assertTrue(JobService.isAllowedTransition(JobStatus.QUALITY_CHECK, JobStatus.COMPLETED));
        assertTrue(JobService.isAllowedTransition(JobStatus.COMPLETED, JobStatus.DELIVERED));
    }

    @Test
    void rejectsSkippedOrBackwardServiceLifecycleTransitions() {
        assertFalse(JobService.isAllowedTransition(JobStatus.PENDING_APPOINTMENT, JobStatus.IN_PROGRESS));
        assertFalse(JobService.isAllowedTransition(JobStatus.AWAITING_PARTS, JobStatus.COMPLETED));
        assertFalse(JobService.isAllowedTransition(JobStatus.DELIVERED, JobStatus.IN_PROGRESS));
    }

    @Test
    void createsAppointmentWithInitializedDamagePhotosAndStatusHistory() {
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> {
            JobCard saved = invocation.getArgument(0);
            return new JobCard("new-job-id", saved.vehicleId(), saved.customerId(), saved.assignedMechanicId(),
                    saved.requestedService(), saved.appointmentAt(), saved.status(), saved.laborTasks(),
                    saved.usedParts(), saved.damagePhotos(), saved.statusHistory(), saved.diagnosticNote(),
                    saved.diagnosticNoteUpdatedAt(), saved.diagnosticNoteUpdatedBy(), saved.createdAt(),
                    saved.updatedAt(), saved.modifiedBy());
        });

        JobDtos.JobView result = service.requestAppointment("customer-id", "CUSTOMER",
                new JobDtos.AppointmentRequest("vehicle-id", "Brake inspection",
                        Instant.now().plusSeconds(3600)));

        assertEquals("new-job-id", result.id());
        assertEquals(JobStatus.PENDING_APPOINTMENT, result.status());
        assertTrue(result.damagePhotos().isEmpty());
        assertEquals(1, result.statusHistory().size());
        verify(auditLogs).save(argThat((AuditLog log) -> log.action().equals("APPOINTMENT_REQUESTED")));
    }

    @Test
    void allowsAdministratorToRequestServiceForCustomerVehicle() {
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> invocation.getArgument(0));

        JobDtos.JobView result = service.requestAppointment("admin-id", "ADMIN",
                new JobDtos.AppointmentRequest("vehicle-id", "Brake inspection",
                        Instant.now().plusSeconds(3600)));

        assertEquals("customer-id", result.customerId());
        assertEquals(JobStatus.PENDING_APPOINTMENT, result.status());
        assertTrue(result.damagePhotos().isEmpty());
    }

    @Test
    void setsNewDiagnosticNoteAndAuditsIt() {
        prepareDiagnosticUpdate(Role.ADMIN, null);

        JobDtos.JobView result = service.setDiagnosticNote("admin-id", "job-id", "  Brake pads worn  ");

        assertEquals("Brake pads worn", result.diagnosticNote());
        assertNotNull(result.diagnosticNoteUpdatedAt());
        assertEquals("admin-id", result.diagnosticNoteUpdatedBy());
        verify(auditLogs).save(argThat((AuditLog log) ->
                log.actorRole().equals("ADMIN") && log.action().equals("JOB_DIAGNOSTIC_NOTE_UPDATED")));
    }

    @Test
    void replacesExistingDiagnosticNote() {
        prepareDiagnosticUpdate(Role.ADMIN, "Old diagnosis");

        JobDtos.JobView result = service.setDiagnosticNote("admin-id", "job-id", "New diagnosis");

        assertEquals("New diagnosis", result.diagnosticNote());
    }

    @Test
    void emptyDiagnosticNoteClearsExistingValue() {
        prepareDiagnosticUpdate(Role.ADMIN, "Old diagnosis");

        JobDtos.JobView result = service.setDiagnosticNote("admin-id", "job-id", "  ");

        assertEquals(null, result.diagnosticNote());
        assertNotNull(result.diagnosticNoteUpdatedAt());
        assertEquals("admin-id", result.diagnosticNoteUpdatedBy());
    }

    @Test
    void addsAndRemovesDamagePhoto() {
        String imageUrl = "/uploads/12345678-1234-1234-1234-123456789abc";
        User admin = user("admin-id", Role.ADMIN);
        when(users.findById("admin-id")).thenReturn(Optional.of(admin));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job(null, null)));
        when(uploadedImages.existsById("12345678-1234-1234-1234-123456789abc")).thenReturn(true);
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));

        JobDtos.JobView added = service.addDamagePhoto("admin-id", "job-id", imageUrl);
        assertEquals(List.of(imageUrl), added.damagePhotos());

        when(jobs.findById("job-id")).thenReturn(Optional.of(jobWithPhotos(List.of(imageUrl))));
        JobDtos.JobView removed = service.removeDamagePhoto("admin-id", "job-id",
                "12345678-1234-1234-1234-123456789abc");
        assertTrue(removed.damagePhotos().isEmpty());
    }

    @Test
    void receptionistCanAssignAndReassignMechanic() {
        User receptionist = user("reception-id", Role.RECEPTIONIST);
        User mechanic = user("mechanic-id", Role.MECHANIC);
        JobCard job = job("old-mechanic-id", null);
        when(users.findById("reception-id")).thenReturn(Optional.of(receptionist));
        when(users.findById("mechanic-id")).thenReturn(Optional.of(mechanic));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job));
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));

        JobDtos.JobView result = service.assignMechanic("reception-id", "job-id", "mechanic-id");

        assertEquals("mechanic-id", result.assignedMechanicId());
        assertEquals("Mechanic Name", result.assignedMechanicName());
        verify(auditLogs).save(argThat((AuditLog log) -> log.actorRole().equals("RECEPTIONIST")
                && log.action().equals("JOB_ASSIGNED")));
    }

    @Test
    void createsCustomerNotificationWhenJobStatusChanges() {
        User mechanic = user("mechanic-id", Role.MECHANIC);
        JobCard currentJob = new JobCard("job-id", "vehicle-id", "customer-id", "mechanic-id", "Repair",
                Instant.now(), JobStatus.CHECKED_IN, List.of(), List.of(), List.of(), List.of(),
                null, null, null, Instant.now(), Instant.now(), "admin-id");
        when(users.findById("mechanic-id")).thenReturn(Optional.of(mechanic));
        when(jobs.findById("job-id")).thenReturn(Optional.of(currentJob));
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));

        JobDtos.JobView result = service.updateStatus("mechanic-id", "job-id", JobStatus.IN_PROGRESS);

        assertEquals(JobStatus.IN_PROGRESS, result.status());
        verify(notificationService).createForUser(
                "customer-id",
                "Service update for Toyota Corolla (ABC123): status changed to In Progress.");
    }

    private void prepareDiagnosticUpdate(Role role, String existingNote) {
        User actor = user("admin-id", role);
        when(users.findById("admin-id")).thenReturn(Optional.of(actor));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job(null, existingNote)));
        when(jobs.save(any(JobCard.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vehicles.findById("vehicle-id")).thenReturn(Optional.of(vehicle()));
    }

    private static User user(String id, Role role) {
        User user = new User(id + "@example.com", "hash", role == Role.MECHANIC ? "Mechanic Name" : "Staff Name",
                null, role);
        user.setId(id);
        return user;
    }

    private static JobCard job(String mechanicId, String note) {
        Instant now = Instant.now();
        return new JobCard("job-id", "vehicle-id", "customer-id", mechanicId, "Repair", now,
                JobStatus.IN_PROGRESS, List.of(), List.of(), List.of(), List.of(), note, null, null,
                now, now, "admin-id");
    }

    private static JobCard jobWithPhotos(List<String> photos) {
        Instant now = Instant.now();
        return new JobCard("job-id", "vehicle-id", "customer-id", null, "Repair", now,
                JobStatus.IN_PROGRESS, List.of(), List.of(), photos, List.of(), null, null, null,
                now, now, "admin-id");
    }

    private static Vehicle vehicle() {
        Instant now = Instant.now();
        return new Vehicle("vehicle-id", "customer-id", "ABC123", "Toyota", "Corolla", 2020,
                null, 10000, now, now, "admin-id");
    }
}
