package lk.theekshana.garage.auth;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("refresh_tokens")
public record RefreshSession(
        @Id String id,
        @Indexed String userId,
        String tokenHash,
        @Indexed(expireAfter = "0s") Instant expiresAt,
        Instant createdAt) {}
