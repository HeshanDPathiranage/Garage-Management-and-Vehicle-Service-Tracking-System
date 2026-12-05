package lk.theekshana.garage.vehicle;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("vehicles")
public record Vehicle(
        @Id String id,
        @Indexed String ownerId,
        @Indexed(unique = true) String licensePlate,
        String make,
        String model,
        int year,
        String vin,
        int mileage,
        Instant createdAt,
        Instant updatedAt,
        String modifiedBy) {}
