package lk.theekshana.garage.vehicle;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class VehicleDtos {
    private VehicleDtos() {}

    public record CreateRequest(
            @NotBlank @Size(max = 15) String licensePlate,
            @NotBlank @Size(max = 60) String make,
            @NotBlank @Size(max = 60) String model,
            @Min(1950) @Max(2100) int year,
            @Size(max = 40) String vin,
            @Min(0) @Max(2_000_000) int mileage) {}

    public record VehicleView(String id, String ownerId, String licensePlate, String make, String model,
                              int year, int mileage) {
        public static VehicleView from(Vehicle vehicle) {
            return new VehicleView(vehicle.id(), vehicle.ownerId(), vehicle.licensePlate(), vehicle.make(), vehicle.model(),
                    vehicle.year(), vehicle.mileage());
        }
    }
}
