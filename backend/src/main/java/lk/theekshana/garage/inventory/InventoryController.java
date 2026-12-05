package lk.theekshana.garage.inventory;

import jakarta.validation.Valid;
import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/parts")
public class InventoryController {
    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public ApiResponse<List<InventoryDtos.PartView>> list() {
        return ApiResponse.ok(inventoryService.list());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<InventoryDtos.PartView> create(Authentication authentication,
            @Valid @RequestBody InventoryDtos.CreateRequest request) {
        return ApiResponse.ok(inventoryService.create(authentication.getName(), request), "Spare part created");
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<InventoryDtos.PartView> update(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody InventoryDtos.UpdateRequest request) {
        return ApiResponse.ok(inventoryService.update(authentication.getName(), id, request), "Spare part updated");
    }
}
