package lk.theekshana.garage.invoice;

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
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {
    @Mock private InvoiceRepository invoices;
    @Mock private JobCardRepository jobs;
    @Mock private UserRepository users;
    @Mock private AuditLogRepository auditLogs;

    private InvoiceService service;

    @BeforeEach
    void setUp() {
        service = new InvoiceService(invoices, jobs, users, auditLogs);
    }

    @Test
    void createsUnpaidInvoiceForJobCustomerAndAuditsIt() {
        User receptionist = user("reception-id", Role.RECEPTIONIST);
        when(users.findById("reception-id")).thenReturn(Optional.of(receptionist));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job()));
        when(invoices.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice invoice = invocation.getArgument(0);
            return new Invoice("invoice-id", invoice.jobId(), invoice.customerId(), invoice.amount(),
                    invoice.invoiceDate(), invoice.status(), invoice.createdBy());
        });

        InvoiceDtos.InvoiceView result = service.create("reception-id",
                new InvoiceDtos.CreateRequest("job-id", new BigDecimal("1250.00")));

        assertEquals("invoice-id", result.id());
        assertEquals("job-id", result.jobId());
        assertEquals(new BigDecimal("1250.00"), result.amount());
        assertEquals(InvoiceStatus.UNPAID, result.status());
        verify(invoices).save(argThat(invoice -> invoice.jobId().equals("job-id")
                && invoice.customerId().equals("customer-id")
                && invoice.status() == InvoiceStatus.UNPAID));
        verify(auditLogs).save(argThat((AuditLog log) -> log.actorRole().equals("RECEPTIONIST")
                && log.action().equals("INVOICE_CREATED")));
    }

    @Test
    void adminCanCreateUnpaidInvoiceForJobCustomer() {
        User admin = user("admin-id", Role.ADMIN);
        when(users.findById("admin-id")).thenReturn(Optional.of(admin));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job()));
        when(invoices.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice invoice = invocation.getArgument(0);
            return new Invoice("invoice-id", invoice.jobId(), invoice.customerId(), invoice.amount(),
                    invoice.invoiceDate(), invoice.status(), invoice.createdBy());
        });

        InvoiceDtos.InvoiceView result = service.create("admin-id",
                new InvoiceDtos.CreateRequest("job-id", new BigDecimal("3500.00")));

        assertEquals("invoice-id", result.id());
        assertEquals(InvoiceStatus.UNPAID, result.status());
        verify(auditLogs).save(argThat((AuditLog log) -> log.actorRole().equals("ADMIN")
                && log.action().equals("INVOICE_CREATED")));
    }

    @Test
    void listsOnlyInvoicesForAuthenticatedCustomerId() {
        when(users.findById("customer-id")).thenReturn(Optional.of(user("customer-id", Role.CUSTOMER)));
        when(invoices.findByCustomerIdOrderByInvoiceDateDesc("customer-id"))
                .thenReturn(List.of(new Invoice("invoice-id", "job-id", "customer-id",
                        new BigDecimal("1250.00"), Instant.now(), InvoiceStatus.UNPAID, "admin-id")));

        List<InvoiceDtos.InvoiceView> result = service.listForCustomer("customer-id");

        assertEquals(1, result.size());
        assertEquals("job-id", result.get(0).jobId());
        verify(invoices).findByCustomerIdOrderByInvoiceDateDesc("customer-id");
    }

    @Test
    void rejectsDuplicateInvoicesForAJob() {
        when(users.findById("admin-id")).thenReturn(Optional.of(user("admin-id", Role.ADMIN)));
        when(jobs.findById("job-id")).thenReturn(Optional.of(job()));
        when(invoices.existsByJobId("job-id")).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> service.create("admin-id",
                new InvoiceDtos.CreateRequest("job-id", BigDecimal.TEN)));
    }

    private static User user(String id, Role role) {
        User user = new User(id + "@example.com", "hash", "Test User", null, role);
        user.setId(id);
        return user;
    }

    private static JobCard job() {
        Instant now = Instant.now();
        return new JobCard("job-id", "vehicle-id", "customer-id", null, "Repair", now,
                JobStatus.IN_PROGRESS, List.of(), List.of(), List.of(), List.of(), null, null, null,
                now, now, "admin-id");
    }
}
