package lk.theekshana.garage.invoice;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lk.theekshana.garage.auth.JwtAuthenticationFilter;
import lk.theekshana.garage.auth.JwtService;
import lk.theekshana.garage.config.SecurityConfig;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InvoiceController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class InvoiceControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private InvoiceService invoiceService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void customerCanListTheirInvoices() throws Exception {
        when(invoiceService.listForCustomer("customer-id")).thenReturn(List.of(
                new InvoiceDtos.InvoiceView("invoice-id", "job-id", new BigDecimal("1250.00"),
                        Instant.parse("2026-12-01T10:00:00Z"), InvoiceStatus.UNPAID)));

        mockMvc.perform(get("/api/invoices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].jobId").value("job-id"))
                .andExpect(jsonPath("$.data[0].status").value("UNPAID"));

        verify(invoiceService).listForCustomer("customer-id");
    }

    @Test
    @WithMockUser(username = "admin-id", roles = "ADMIN")
    void adminCanCreateInvoice() throws Exception {
        when(invoiceService.create(eq("admin-id"), any(InvoiceDtos.CreateRequest.class)))
                .thenReturn(new InvoiceDtos.InvoiceView("invoice-id", "job-id",
                        new BigDecimal("1250.00"), Instant.now(), InvoiceStatus.UNPAID));

        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobId\":\"job-id\",\"amount\":1250.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNPAID"));
    }

    @Test
    void adminWithBearerJwtTokenCanCreateInvoice() throws Exception {
        Claims claims = Jwts.claims().subject("admin-id").add("tokenUse", "access").add("role", "ADMIN").build();
        User admin = new User("admin@example.com", "hash", "Garage Administrator", null, Role.ADMIN);
        admin.setId("admin-id");
        when(jwtService.parse("valid-admin-token")).thenReturn(claims);
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(admin));
        when(invoiceService.create(eq("admin-id"), any(InvoiceDtos.CreateRequest.class)))
                .thenReturn(new InvoiceDtos.InvoiceView("invoice-id", "job-id",
                        new BigDecimal("2500.00"), Instant.now(), InvoiceStatus.UNPAID));

        mockMvc.perform(post("/api/invoices")
                        .header("Authorization", "Bearer valid-admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobId\":\"job-id\",\"amount\":2500.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UNPAID"));

        verify(invoiceService).create(eq("admin-id"), any(InvoiceDtos.CreateRequest.class));
    }

    @Test
    @WithMockUser(username = "staff-id", roles = "RECEPTIONIST")
    void staffCannotListCustomerInvoices() throws Exception {
        mockMvc.perform(get("/api/invoices"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void customerCannotCreateInvoices() throws Exception {
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobId\":\"job-id\",\"amount\":1250.00}"))
                .andExpect(status().isForbidden());
    }
}
