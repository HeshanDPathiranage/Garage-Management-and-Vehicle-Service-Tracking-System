package lk.theekshana.garage.job;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface JobCardRepository extends MongoRepository<JobCard, String> {
    List<JobCard> findByCustomerIdOrderByCreatedAtDesc(String customerId);
    List<JobCard> findByAssignedMechanicIdOrderByCreatedAtDesc(String mechanicId);
    long countByStatusIn(List<JobStatus> statuses);
    long countByStatusAndUpdatedAtGreaterThanEqual(JobStatus status, java.time.Instant from);
}
