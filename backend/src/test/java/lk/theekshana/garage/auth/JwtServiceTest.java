package lk.theekshana.garage.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.jsonwebtoken.Claims;
import java.util.Base64;
import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import org.junit.jupiter.api.Test;

class JwtServiceTest {
    @Test
    void issuesDistinctAccessAndRefreshTokenTypes() {
        JwtService jwtService = new JwtService(Base64.getEncoder().encodeToString(new byte[32]), 30);
        User user = new User("customer@example.com", "hash", "Customer", null, Role.CUSTOMER);
        user.setId("customer-id");

        Claims access = jwtService.parse(jwtService.issue(user));
        Claims refresh = jwtService.parse(jwtService.issueRefresh(user));

        assertEquals("access", access.get("tokenUse", String.class));
        assertEquals("refresh", refresh.get("tokenUse", String.class));
        assertEquals("customer-id", access.getSubject());
        assertNotNull(refresh.getId());
    }

    @Test
    void rejectsSecretsShorterThanThirtyTwoDecodedBytes() {
        assertThrows(IllegalStateException.class,
                () -> new JwtService(Base64.getEncoder().encodeToString(new byte[31]), 30));
    }
}
