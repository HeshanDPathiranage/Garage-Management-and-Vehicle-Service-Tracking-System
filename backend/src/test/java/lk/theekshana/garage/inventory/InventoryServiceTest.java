package lk.theekshana.garage.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import lk.theekshana.garage.audit.AuditLogRepository;
import lk.theekshana.garage.upload.UploadedImageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {
    @Mock private SparePartRepository parts;
    @Mock private AuditLogRepository auditLogs;
    @Mock private UploadedImageRepository uploadedImages;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(parts, auditLogs, uploadedImages);
    }

    @Test
    void updatesSkuAndAllowsManualStockQuantityChanges() {
        Instant createdAt = Instant.now().minusSeconds(60);
        SparePart current = new SparePart("part-id", "OLD-SKU", "Old name", "Oil",
                new BigDecimal("10.00"), 2, 1, null, createdAt, createdAt, "admin-id");
        when(parts.findById("part-id")).thenReturn(Optional.of(current));
        when(parts.existsBySkuIgnoreCaseAndIdNot("NEW-SKU", "part-id")).thenReturn(false);
        when(uploadedImages.existsById("12345678-1234-1234-1234-123456789abc")).thenReturn(true);
        when(parts.save(any(SparePart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.PartView updated = service.update("admin-id", "part-id",
                new InventoryDtos.UpdateRequest(" new-sku ", "New name", "Oil",
                        new BigDecimal("15.00"), 25, 4, "/uploads/12345678-1234-1234-1234-123456789abc"));

        assertEquals("NEW-SKU", updated.sku());
        assertEquals("New name", updated.name());
        assertEquals(25, updated.stockQuantity());
        assertEquals("/uploads/12345678-1234-1234-1234-123456789abc", updated.imageUrl());
        verify(auditLogs).save(any());
    }

    @Test
    void rejectsSkuAlreadyUsedByAnotherPart() {
        SparePart current = new SparePart("part-id", "OLD-SKU", "Old name", "Oil",
                BigDecimal.ONE, 2, 1, null, Instant.now(), Instant.now(), "admin-id");
        when(parts.findById("part-id")).thenReturn(Optional.of(current));
        when(parts.existsBySkuIgnoreCaseAndIdNot("TAKEN-SKU", "part-id")).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> service.update("admin-id", "part-id",
                new InventoryDtos.UpdateRequest("taken-sku", "New name", "Oil", BigDecimal.ONE, 2, 1, null)));
    }

    @Test
    void createsPartWithUploadedImageReference() {
        String imageUrl = "/uploads/12345678-1234-1234-1234-123456789abc";
        when(parts.existsBySkuIgnoreCase("OIL-01")).thenReturn(false);
        when(uploadedImages.existsById("12345678-1234-1234-1234-123456789abc")).thenReturn(true);
        when(parts.save(any(SparePart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.PartView created = service.create("admin-id",
                new InventoryDtos.CreateRequest("oil-01", "Engine oil", "Lubricants",
                        new BigDecimal("12.50"), 4, 1, imageUrl));

        assertEquals(imageUrl, created.imageUrl());
    }
}
