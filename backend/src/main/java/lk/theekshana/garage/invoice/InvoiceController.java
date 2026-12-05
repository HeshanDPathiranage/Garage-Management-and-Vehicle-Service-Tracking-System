package lk.theekshana.garage.invoice;

import java.util.List;
import jakarta.validation.Valid;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {
    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<List<InvoiceDtos.InvoiceView>> list(Authentication authentication) {
        return ApiResponse.ok(invoiceService.listForCustomer(authentication.getName()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<InvoiceDtos.InvoiceView> create(Authentication authentication,
            @Valid @RequestBody InvoiceDtos.CreateRequest request) {
        return ApiResponse.ok(invoiceService.create(authentication.getName(), request), "Invoice created");
    }
}
