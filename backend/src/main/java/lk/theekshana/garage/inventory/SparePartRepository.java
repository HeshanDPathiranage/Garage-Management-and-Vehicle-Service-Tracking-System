package lk.theekshana.garage.inventory;

import java.util.List;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SparePartRepository extends MongoRepository<SparePart, String> {
    List<SparePart> findAllByOrderByNameAsc();
    @Query("{ $expr: { $lte: ['$stockQuantity', '$reorderLevel'] } }")
    List<SparePart> findLowStock();
    boolean existsBySkuIgnoreCase(String sku);
    boolean existsBySkuIgnoreCaseAndIdNot(String sku, String id);
}
