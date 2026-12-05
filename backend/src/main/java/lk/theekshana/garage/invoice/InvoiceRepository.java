package lk.theekshana.garage.invoice;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InvoiceRepository extends MongoRepository<Invoice, String> {
    List<Invoice> findByCustomerIdOrderByInvoiceDateDesc(String customerId);
    boolean existsByJobId(String jobId);
}
