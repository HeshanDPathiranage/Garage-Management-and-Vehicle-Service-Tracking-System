package lk.theekshana.garage.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("invoices")
@CompoundIndex(name = "customer_invoice_date_idx", def = "{'customerId': 1, 'invoiceDate': -1}")
public record Invoice(
        @Id String id,
        @Indexed(unique = true) String jobId,
        @Indexed String customerId,
        BigDecimal amount,
        Instant invoiceDate,
        InvoiceStatus status,
        String createdBy) {}
