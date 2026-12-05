package lk.theekshana.garage.invoice;

import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.job.JobCard;
import lk.theekshana.garage.job.JobCardRepository;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvoiceService {
    private final InvoiceRepository invoices;
    private final JobCardRepository jobs;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;

    public InvoiceService(InvoiceRepository invoices, JobCardRepository jobs, UserRepository users,
                          AuditLogRepository auditLogs) {
        this.invoices = invoices;
        this.jobs = jobs;
        this.users = users;
        this.auditLogs = auditLogs;
    }

    public List<InvoiceDtos.InvoiceView> listForCustomer(String customerId) {
        User customer = users.findById(customerId)
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Customer invoice access is required"));
        return invoices.findByCustomerIdOrderByInvoiceDateDesc(customer.getId())
                .stream().map(InvoiceDtos.InvoiceView::from).toList();
    }

    @Transactional
    public InvoiceDtos.InvoiceView create(String actorId, InvoiceDtos.CreateRequest request) {
        User actor = users.findById(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Account no longer exists"));
        if (actor.getRole() != Role.ADMIN && actor.getRole() != Role.RECEPTIONIST) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only administrators and reception can create invoices");
        }
        JobCard job = jobs.findById(request.jobId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job card not found"));
        if (invoices.existsByJobId(job.id())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An invoice already exists for this job");
        }

        Invoice invoice = invoices.save(new Invoice(null, job.id(), job.customerId(), request.amount(),
                Instant.now(), InvoiceStatus.UNPAID, actorId));
        auditLogs.save(new AuditLog(actorId, actor.getRole().name(), "INVOICE_CREATED",
                "invoices", invoice.id(), "Created invoice for job " + job.id()));
        return InvoiceDtos.InvoiceView.from(invoice);
    }
}
