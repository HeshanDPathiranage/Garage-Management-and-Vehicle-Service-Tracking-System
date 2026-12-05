package lk.theekshana.garage.job;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@WebMvcTest(JobController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class JobControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private JobService jobService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(username = "reception-id", roles = "RECEPTIONIST")
    void receptionistCanAssignMechanic() throws Exception {
        when(jobService.assignMechanic("reception-id", "job-id", "mechanic-id")).thenReturn(jobView());

        mockMvc.perform(patch("/api/jobs/job-id/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mechanicId\":\"mechanic-id\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.assignedMechanicName").value("Alex Mechanic"));

        verify(jobService).assignMechanic("reception-id", "job-id", "mechanic-id");
    }

    @Test
    @WithMockUser(username = "admin-id", roles = "ADMIN")
    void putReplacesDiagnosticNoteAndAcceptsEmptyNoteToClear() throws Exception {
        when(jobService.setDiagnosticNote("admin-id", "job-id", "")).thenReturn(jobView());

        mockMvc.perform(put("/api/jobs/job-id/diagnostics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(jobService).setDiagnosticNote("admin-id", "job-id", "");
    }

    private static JobDtos.JobView jobView() {
        return new JobDtos.JobView("job-id", "vehicle-id", "Toyota Corolla · ABC123", "customer-id",
                "mechanic-id", "Alex Mechanic", "Repair", Instant.now(), JobStatus.IN_PROGRESS,
                List.of(), List.of(), "Brake pads worn", Instant.now(), "admin-id", List.of(), Instant.now());
    }
}
