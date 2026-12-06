package lk.theekshana.garage.inspection;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InspectionItemRepository extends MongoRepository<InspectionItem, String> {
    List<InspectionItem> findByJobIdOrderByCreatedAtDesc(String jobId);
}
