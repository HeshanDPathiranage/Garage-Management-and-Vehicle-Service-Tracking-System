package lk.theekshana.garage.user;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import lk.theekshana.garage.auth.JwtAuthenticationFilter;
import lk.theekshana.garage.auth.JwtService;
import lk.theekshana.garage.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(UserAdminController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class UserAdminControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private UserAdminService userAdminService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(roles = "RECEPTIONIST")
    void receptionistCanLoadMechanicOptionsWithoutSensitiveFields() throws Exception {
        when(userAdminService.mechanicOptions())
                .thenReturn(List.of(new UserDtos.MechanicOption("mechanic-id", "Alex Mechanic")));

        mockMvc.perform(get("/api/users/mechanics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("mechanic-id"))
                .andExpect(jsonPath("$.data[0].fullName").value("Alex Mechanic"))
                .andExpect(jsonPath("$.data[0].email").doesNotExist());
    }
}
