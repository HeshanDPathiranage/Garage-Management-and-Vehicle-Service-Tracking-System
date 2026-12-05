package lk.theekshana.garage.upload;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@WebMvcTest(UploadController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class UploadControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private UploadService uploadService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void customersCannotUploadImages() throws Exception {
        mockMvc.perform(post("/api/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filename\":\"photo.png\",\"contentType\":\"image/png\",\"base64\":\"iVBORw0KGgo=\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void authenticatedCustomersCanViewImages() throws Exception {
        when(uploadService.dataUri("image-id")).thenReturn("data:image/png;base64,iVBORw0KGgo=");

        mockMvc.perform(get("/api/uploads/image-id"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("data:image/png;base64,iVBORw0KGgo="));
    }
}
