package lk.theekshana.garage.vehicle;

import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VehicleService {
    private final VehicleRepository vehicles;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;

    public VehicleService(VehicleRepository vehicles, UserRepository users, AuditLogRepository auditLogs) {
        this.vehicles = vehicles;
        this.users = users;
        this.auditLogs = auditLogs;
    }

    public List<VehicleDtos.VehicleView> list(String actorId, boolean staff) {
        List<Vehicle> results = staff ? vehicles.findAll() : vehicles.findByOwnerIdOrderByCreatedAtDesc(actorId);
        return results.stream().map(VehicleDtos.VehicleView::from).toList();
    }

    @Transactional
    public VehicleDtos.VehicleView create(String actorId, VehicleDtos.CreateRequest request) {
        User owner = users.findById(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        return createForOwner(actorId, owner.getRole().name(), owner, request);
    }

    @Transactional
    public VehicleDtos.VehicleView createForCustomer(String actorId, String customerId,
                                                      VehicleDtos.CreateRequest request) {
        User actor = users.findById(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        User owner = users.findById(customerId)
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        return createForOwner(actor.getId(), actor.getRole().name(), owner, request);
    }

    private VehicleDtos.VehicleView createForOwner(String actorId, String actorRole, User owner,
                                                    VehicleDtos.CreateRequest request) {
        String plate = request.licensePlate().trim().toUpperCase();
        if (vehicles.existsByLicensePlate(plate)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That license plate is already registered");
        }
        Instant now = Instant.now();
        Vehicle saved = vehicles.save(new Vehicle(null, owner.getId(), plate, request.make().trim(),
                request.model().trim(), request.year(), request.vin(), request.mileage(), now, now, actorId));
        auditLogs.save(new AuditLog(actorId, actorRole, "VEHICLE_CREATED",
                "vehicles", saved.id(), "Registered vehicle " + plate));
        return VehicleDtos.VehicleView.from(saved);
    }
}
