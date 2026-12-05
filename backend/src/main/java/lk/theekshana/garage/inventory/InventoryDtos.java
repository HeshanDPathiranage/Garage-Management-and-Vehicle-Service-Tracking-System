package lk.theekshana.garage.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class InventoryDtos {
    private InventoryDtos() {}

    public record CreateRequest(
            @NotBlank @Size(max = 40) String sku,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 60) String category,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice,
            @Min(0) int stockQuantity,
            @Min(0) int reorderLevel,
            @Size(max = 50) @Pattern(regexp = "^/uploads/[0-9a-fA-F-]{36}$") String imageUrl) {}

    public record UpdateRequest(
            @NotBlank @Size(max = 40) String sku,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 60) String category,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice,
            @Min(0) int stockQuantity,
            @Min(0) int reorderLevel,
            @Size(max = 50) @Pattern(regexp = "^/uploads/[0-9a-fA-F-]{36}$") String imageUrl) {}

    public record PartView(String id, String sku, String name, String category, BigDecimal unitPrice,
                           int stockQuantity, int reorderLevel, boolean lowStock, String imageUrl) {
        public static PartView from(SparePart part) {
            return new PartView(part.id(), part.sku(), part.name(), part.category(), part.unitPrice(),
                    part.stockQuantity(), part.reorderLevel(), part.stockQuantity() <= part.reorderLevel(),
                    part.imageUrl());
        }
    }
}
