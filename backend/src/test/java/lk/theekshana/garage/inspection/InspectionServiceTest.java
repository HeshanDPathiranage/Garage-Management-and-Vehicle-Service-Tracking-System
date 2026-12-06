package lk.theekshana.garage.inspection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.job.JobCard;
import lk.theekshana.garage.job.JobCardRepository;
import lk.theekshana.garage.job.JobStatus;
import lk.theekshana.garage.upload.UploadedImageRepository;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class InspectionServiceTest {
    @Mock private InspectionItemRepository inspections;
    @Mock private JobCardRepository jobs;
    @Mock private UserRepository users;
    @Mock private UploadedImageRepository uploadedImages;
    @Mock private AuditLogRepository auditLogs;

    private InspectionService service;

    @BeforeEach
    void setUp() {
        service = new InspectionService(inspections, jobs, users, uploadedImages, auditLogs);
    }

    @Test
    void assignedMechanicCanAddPendingInspectionItemWithUploadedPhoto() {
        String imageId = "12345678-1234-1234-1234-123456789abc";
        String photoUrl = "/uploads/" + imageId;
        when(users.findById("mechanic-id")).thenReturn(Optional.of(user("mechanic-id", Role.MECHANIC)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        when(uploadedImages.existsById(imageId)).thenReturn(true);
        when(inspections.save(any(InspectionItem.class))).thenAnswer(invocation -> {
            InspectionItem item = invocation.getArgument(0);
            return new InspectionItem("insp-id", item.jobId(), item.partName(), item.description(),
                    item.photoUrl(), item.estimatedCost(), item.status(), item.createdAt(),
                    item.updatedAt(), item.createdBy());
        });

        InspectionDtos.InspectionView result = service.create("mechanic-id", "job-id",
                new InspectionDtos.CreateRequest("Front Brake Pads", "Worn down to 2mm", photoUrl,
                        new BigDecimal("14500.00")));

        assertEquals("insp-id", result.id());
        assertEquals("job-id", result.jobId());
        assertEquals("Front Brake Pads", result.partName());
        assertEquals(InspectionStatus.PENDING, result.status());
        assertEquals(photoUrl, result.photoUrl());
        assertEquals(new BigDecimal("14500.00"), result.estimatedCost());
        verify(auditLogs).save(argThat((AuditLog log) ->
                log.actorRole().equals("MECHANIC") && log.action().equals("INSPECTION_ITEM_ADDED")));
    }

    @Test
    void acceptsBase64DataUriPhotoWhenProvided() {
        String dataUri = "data:image/png;base64,iVBORw0KGgo=";
        when(users.findById("admin-id")).thenReturn(Optional.of(user("admin-id", Role.ADMIN)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", null)));
        when(inspections.save(any(InspectionItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InspectionDtos.InspectionView result = service.create("admin-id", "job-id",
                new InspectionDtos.CreateRequest("Air Filter", "Clogged with dust", dataUri,
                        new BigDecimal("3200.00")));

        assertEquals(dataUri, result.photoUrl());
        assertEquals(InspectionStatus.PENDING, result.status());
    }

    @Test
    void rejectsInspectionCreationByCustomerOrUnassignedMechanic() {
        when(users.findById("customer-id")).thenReturn(Optional.of(user("customer-id", Role.CUSTOMER)));
        ResponseStatusException customerDenied = assertThrows(ResponseStatusException.class,
                () -> service.create("customer-id", "job-id",
                        new InspectionDtos.CreateRequest("Belt", "Cracked", null, BigDecimal.TEN)));
        assertEquals(HttpStatus.FORBIDDEN, customerDenied.getStatusCode());

        when(users.findById("other-mech")).thenReturn(Optional.of(user("other-mech", Role.MECHANIC)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        ResponseStatusException mechDenied = assertThrows(ResponseStatusException.class,
                () -> service.create("other-mech", "job-id",
                        new InspectionDtos.CreateRequest("Belt", "Cracked", null, BigDecimal.TEN)));
        assertEquals(HttpStatus.FORBIDDEN, mechDenied.getStatusCode());
    }

    @Test
    void listsInspectionsOnlyForAuthorizedJobParticipants() {
        when(users.findById("customer-id")).thenReturn(Optional.of(user("customer-id", Role.CUSTOMER)));
        when(users.findById("other-customer")).thenReturn(Optional.of(user("other-customer", Role.CUSTOMER)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        when(inspections.findByJobIdOrderByCreatedAtDesc("job-id")).thenReturn(List.of(
                new InspectionItem("insp-1", "job-id", "Spark Plugs", "Fouled", null,
                        new BigDecimal("4800.00"), InspectionStatus.PENDING, Instant.now(), Instant.now(), "admin-id")));

        List<InspectionDtos.InspectionView> items = service.listByJob("customer-id", "job-id");
        assertEquals(1, items.size());
        assertEquals("Spark Plugs", items.get(0).partName());

        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.listByJob("other-customer", "job-id"));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
    }

    @Test
    void adminAndReceptionistReceiveEmptyListWhenNoInspectionsExist() {
        when(users.findById("admin-id")).thenReturn(Optional.of(user("admin-id", Role.ADMIN)));
        when(users.findById("reception-id")).thenReturn(Optional.of(user("reception-id", Role.RECEPTIONIST)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        when(inspections.findByJobIdOrderByCreatedAtDesc("job-id")).thenReturn(List.of());

        assertEquals(List.of(), service.listByJob("admin-id", "job-id"));
        assertEquals(List.of(), service.listByJob("reception-id", "job-id"));
    }

    @Test
    void owningCustomerCanApproveOrDeclineInspectionItem() {
        InspectionItem pending = new InspectionItem("insp-id", "job-id", "Shock Absorber", "Leaking oil",
                null, new BigDecimal("22000.00"), InspectionStatus.PENDING, Instant.now(), Instant.now(), "mechanic-id");
        when(users.findById("customer-id")).thenReturn(Optional.of(user("customer-id", Role.CUSTOMER)));
        when(inspections.findById("insp-id")).thenReturn(Optional.of(pending));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        when(inspections.save(any(InspectionItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InspectionDtos.InspectionView approved = service.updateStatus("customer-id", "insp-id",
                InspectionStatus.APPROVED);

        assertEquals(InspectionStatus.APPROVED, approved.status());
        verify(auditLogs).save(argThat((AuditLog log) ->
                log.actorRole().equals("CUSTOMER")
                        && log.action().equals("INSPECTION_STATUS_UPDATED")
                        && log.afterSummary().equals("APPROVED")));
    }

    @Test
    void rejectsStatusChangeByDifferentCustomerOrStaffOrToPending() {
        InspectionItem pending = new InspectionItem("insp-id", "job-id", "Shock Absorber", "Leaking oil",
                null, new BigDecimal("22000.00"), InspectionStatus.PENDING, Instant.now(), Instant.now(), "mechanic-id");

        when(users.findById("other-customer")).thenReturn(Optional.of(user("other-customer", Role.CUSTOMER)));
        when(inspections.findById("insp-id")).thenReturn(Optional.of(pending));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job("customer-id", "mechanic-id")));
        ResponseStatusException wrongCustomer = assertThrows(ResponseStatusException.class,
                () -> service.updateStatus("other-customer", "insp-id", InspectionStatus.DECLINED));
        assertEquals(HttpStatus.FORBIDDEN, wrongCustomer.getStatusCode());

        when(users.findById("admin-id")).thenReturn(Optional.of(user("admin-id", Role.ADMIN)));
        ResponseStatusException staffDenied = assertThrows(ResponseStatusException.class,
                () -> service.updateStatus("admin-id", "insp-id", InspectionStatus.APPROVED));
        assertEquals(HttpStatus.FORBIDDEN, staffDenied.getStatusCode());

        when(users.findById("customer-id")).thenReturn(Optional.of(user("customer-id", Role.CUSTOMER)));
        ResponseStatusException invalidStatus = assertThrows(ResponseStatusException.class,
                () -> service.updateStatus("customer-id", "insp-id", InspectionStatus.PENDING));
        assertEquals(HttpStatus.BAD_REQUEST, invalidStatus.getStatusCode());
    }

    private static User user(String id, Role role) {
        User user = new User(id + "@example.com", "hash", "Test User", null, role);
        user.setId(id);
        return user;
    }

    private static JobCard job(String customerId, String mechanicId) {
        Instant now = Instant.now();
        return new JobCard("job-id", "vehicle-id", customerId, mechanicId, "Full service", now,
                JobStatus.IN_PROGRESS, List.of(), List.of(), List.of(), List.of(), null, null, null,
                now, now, "admin-id");
    }
}
