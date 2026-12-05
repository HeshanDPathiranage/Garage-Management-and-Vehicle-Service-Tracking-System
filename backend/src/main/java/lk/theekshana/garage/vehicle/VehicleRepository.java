package lk.theekshana.garage.vehicle;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface VehicleRepository extends MongoRepository<Vehicle, String> {
    List<Vehicle> findByOwnerIdOrderByCreatedAtDesc(String ownerId);
    boolean existsByLicensePlate(String licensePlate);
}
