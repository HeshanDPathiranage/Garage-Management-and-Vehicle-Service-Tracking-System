package lk.theekshana.garage.invoice;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public final class InvoiceDtos {
    private InvoiceDtos() {}

    public record CreateRequest(
            @NotBlank String jobId,
            @NotNull @DecimalMin(value = "0.00") BigDecimal amount) {}

    public record InvoiceView(String id, String jobId, BigDecimal amount, Instant invoiceDate,
                              InvoiceStatus status) {
        public static InvoiceView from(Invoice invoice) {
            return new InvoiceView(invoice.id(), invoice.jobId(), invoice.amount(),
                    invoice.invoiceDate(), invoice.status());
        }
    }
}
