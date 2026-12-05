package lk.theekshana.garage.inventory;

import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.upload.UploadedImageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryService {
    private final SparePartRepository parts;
    private final AuditLogRepository auditLogs;
    private final UploadedImageRepository uploadedImages;

    public InventoryService(SparePartRepository parts, AuditLogRepository auditLogs,
                            UploadedImageRepository uploadedImages) {
        this.parts = parts;
        this.auditLogs = auditLogs;
        this.uploadedImages = uploadedImages;
    }

    public List<InventoryDtos.PartView> list() {
        return parts.findAllByOrderByNameAsc().stream().map(InventoryDtos.PartView::from).toList();
    }

    @Transactional
    public InventoryDtos.PartView create(String actorId, InventoryDtos.CreateRequest request) {
        validateImageUrl(request.imageUrl());
        String sku = request.sku().trim().toUpperCase();
        if (parts.existsBySkuIgnoreCase(sku)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That SKU already exists");
        }
        Instant now = Instant.now();
        SparePart part = parts.save(new SparePart(null, sku, request.name().trim(), request.category().trim(),
                request.unitPrice(), request.stockQuantity(), request.reorderLevel(), request.imageUrl(),
                now, now, actorId));
        auditLogs.save(new AuditLog(actorId, "ADMIN", "SPARE_PART_CREATED", "spare_parts", part.id(),
                "Created inventory item " + sku));
        return InventoryDtos.PartView.from(part);
    }

    @Transactional
    public InventoryDtos.PartView update(String actorId, String id, InventoryDtos.UpdateRequest request) {
        validateImageUrl(request.imageUrl());
        SparePart current = parts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Spare part not found"));
        String sku = request.sku().trim().toUpperCase();
        if (parts.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That SKU already exists");
        }
        SparePart updated = parts.save(new SparePart(current.id(), sku, request.name().trim(),
                request.category().trim(), request.unitPrice(), request.stockQuantity(), request.reorderLevel(),
                request.imageUrl(), current.createdAt(), Instant.now(), actorId));
        auditLogs.save(new AuditLog(actorId, "ADMIN", "SPARE_PART_UPDATED", "spare_parts", updated.id(),
                "Updated inventory item " + updated.sku()));
        return InventoryDtos.PartView.from(updated);
    }

    private void validateImageUrl(String imageUrl) {
        if (imageUrl == null) return;
        if (!imageUrl.matches("^/uploads/[0-9a-fA-F-]{36}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid uploaded image URL");
        }
        String imageId = imageUrl.substring("/uploads/".length());
        if (!uploadedImages.existsById(imageId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uploaded image not found");
        }
    }
}
