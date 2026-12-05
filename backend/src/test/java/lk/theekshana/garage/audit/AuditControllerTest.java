package lk.theekshana.garage.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import lk.theekshana.garage.auth.JwtAuthenticationFilter;
import lk.theekshana.garage.auth.JwtService;
import lk.theekshana.garage.config.SecurityConfig;
import lk.theekshana.garage.user.UserRepository;

@WebMvcTest(AuditController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AuditControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private MongoTemplate mongoTemplate;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(roles = "ADMIN")
    void appliesPaginationFiltersAndDefaultCreatedAtSort() throws Exception {
        AuditLog log = new AuditLog("log-id", "actor-1", "ADMIN", "JOB_ASSIGNED",
                "job_cards", "job-1", null, "Assigned mechanic", Instant.parse("2026-12-01T10:00:00Z"));
        when(mongoTemplate.find(any(Query.class), eq(AuditLog.class))).thenReturn(List.of(log));
        when(mongoTemplate.count(any(Query.class), eq(AuditLog.class))).thenReturn(41L);

        mockMvc.perform(get("/api/audit-logs")
                        .param("page", "2")
                        .param("size", "5")
                        .param("action", "JOB_ASSIGNED")
                        .param("actorId", "actor-1")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.number").value(2))
                .andExpect(jsonPath("$.data.size").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(9))
                .andExpect(jsonPath("$.data.content[0].action").value("JOB_ASSIGNED"));

        org.mockito.ArgumentCaptor<Query> queryCaptor = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(queryCaptor.capture(), eq(AuditLog.class));
        Query query = queryCaptor.getValue();
        assertEquals(10, query.getSkip());
        assertEquals(5, query.getLimit());
        assertEquals(-1, query.getSortObject().get("timestamp"));
        String filters = query.getQueryObject().toString();
        assertTrue(filters.contains("JOB_ASSIGNED"));
        assertTrue(filters.contains("actor-1"));
        assertTrue(filters.contains("$gte"));
        assertTrue(filters.contains("$lt"));
    }

    @Test
    @WithMockUser(roles = "MECHANIC")
    void deniesNonAdminUsers() throws Exception {
        mockMvc.perform(get("/api/audit-logs"))
                .andExpect(status().isForbidden());
    }
}
