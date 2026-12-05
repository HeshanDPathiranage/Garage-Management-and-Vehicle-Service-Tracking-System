package lk.theekshana.garage.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("spare_parts")
public record SparePart(
        @Id String id,
        @Indexed(unique = true) String sku,
        String name,
        String category,
        BigDecimal unitPrice,
        int stockQuantity,
        int reorderLevel,
        String imageUrl,
        Instant createdAt,
        Instant updatedAt,
        String modifiedBy) {}
