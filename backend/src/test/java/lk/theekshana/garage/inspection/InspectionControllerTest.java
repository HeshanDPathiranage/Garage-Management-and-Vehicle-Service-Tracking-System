package lk.theekshana.garage.inspection;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.auth.JwtAuthenticationFilter;
import lk.theekshana.garage.auth.JwtService;
import lk.theekshana.garage.config.SecurityConfig;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InspectionController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class InspectionControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private InspectionService inspectionService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(username = "mechanic-id", roles = "MECHANIC")
    void mechanicCanCreateInspectionItem() throws Exception {
        when(inspectionService.create(eq("mechanic-id"), eq("job-id"), any(InspectionDtos.CreateRequest.class)))
                .thenReturn(view(InspectionStatus.PENDING));

        mockMvc.perform(post("/api/jobs/job-id/inspections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partName\":\"Brake Pads\",\"description\":\"Worn\",\"photoUrl\":\"/uploads/12345678-1234-1234-1234-123456789abc\",\"estimatedCost\":12500.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.partName").value("Brake Pads"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        verify(inspectionService).create(eq("mechanic-id"), eq("job-id"), any(InspectionDtos.CreateRequest.class));
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void customerCannotCreateInspectionItem() throws Exception {
        mockMvc.perform(post("/api/jobs/job-id/inspections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partName\":\"Brake Pads\",\"description\":\"Worn\",\"estimatedCost\":12500.00}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void authenticatedUserCanListJobInspections() throws Exception {
        when(inspectionService.listByJob("customer-id", "job-id"))
                .thenReturn(List.of(view(InspectionStatus.PENDING)));

        mockMvc.perform(get("/api/jobs/job-id/inspections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("insp-id"));

        verify(inspectionService).listByJob("customer-id", "job-id");
    }

    @Test
    @WithMockUser(username = "admin-id", roles = "ADMIN")
    void adminCanListEmptyJobInspections() throws Exception {
        when(inspectionService.listByJob("admin-id", "job-id")).thenReturn(List.of());

        mockMvc.perform(get("/api/jobs/job-id/inspections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());

        verify(inspectionService).listByJob("admin-id", "job-id");
    }

    @Test
    @WithMockUser(username = "reception-id", roles = "RECEPTIONIST")
    void receptionistCanListJobInspections() throws Exception {
        when(inspectionService.listByJob("reception-id", "job-id"))
                .thenReturn(List.of(view(InspectionStatus.PENDING)));

        mockMvc.perform(get("/api/jobs/job-id/inspections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("insp-id"));

        verify(inspectionService).listByJob("reception-id", "job-id");
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void customerCanApproveInspectionItem() throws Exception {
        when(inspectionService.updateStatus("customer-id", "insp-id", InspectionStatus.APPROVED))
                .thenReturn(view(InspectionStatus.APPROVED));

        mockMvc.perform(patch("/api/inspections/insp-id/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        verify(inspectionService).updateStatus("customer-id", "insp-id", InspectionStatus.APPROVED);
    }

    @Test
    @WithMockUser(username = "mechanic-id", roles = "MECHANIC")
    void staffCannotApproveOrDeclineInspectionItem() throws Exception {
        mockMvc.perform(patch("/api/inspections/insp-id/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    @WithMockUser(username = "admin-id", roles = "ADMIN")
    void invalidInspectionRequestReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/jobs/job-id/inspections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partName\":\"\",\"estimatedCost\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    private static InspectionDtos.InspectionView view(InspectionStatus status) {
        Instant now = Instant.now();
        return new InspectionDtos.InspectionView(
                "insp-id",
                "job-id",
                "Brake Pads",
                "Worn",
                "/uploads/12345678-1234-1234-1234-123456789abc",
                new BigDecimal("12500.00"),
                status,
                now,
                now,
                "mechanic-id");
    }
}
