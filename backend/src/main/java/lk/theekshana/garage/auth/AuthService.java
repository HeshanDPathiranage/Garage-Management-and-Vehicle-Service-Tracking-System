package lk.theekshana.garage.auth;

import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditLogRepository auditLogs;
    private final MongoTemplate mongoTemplate;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                       AuditLogRepository auditLogs, MongoTemplate mongoTemplate) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditLogs = auditLogs;
        this.mongoTemplate = mongoTemplate;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request) {
        if (users.existsByEmailIgnoreCase(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        User user = users.save(new User(
                request.email().trim().toLowerCase(),
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.phone(),
                Role.CUSTOMER));
        user.setModifiedBy(user.getId());
        user = users.save(user);
        auditLogs.save(new AuditLog(user.getId(), user.getRole().name(), "USER_REGISTERED",
                "users", user.getId(), "Customer account created"));
        return response(user);
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim())
                .filter(account -> passwordEncoder.matches(request.password(), account.getPasswordHash()))
                .filter(account -> "ACTIVE".equals(account.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return response(user);
    }

    @Transactional
    public AuthDtos.AuthResponse refresh(String rawToken) {
        Claims claims;
        try {
            claims = jwtService.parse(rawToken);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired");
        }
        if (!"refresh".equals(claims.get("tokenUse", String.class)) || claims.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired");
        }
        String tokenHash = hash(rawToken);
        RefreshSession session = mongoTemplate.findAndRemove(
                Query.query(Criteria.where("_id").is(claims.getId()).and("tokenHash").is(tokenHash)),
                RefreshSession.class);
        if (session == null || session.expiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired");
        }
        User user = users.findById(session.userId())
                .filter(account -> "ACTIVE".equals(account.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
        return response(user);
    }

    @Transactional
    public void logout(String rawToken) {
        try {
            Claims claims = jwtService.parse(rawToken);
            if ("refresh".equals(claims.get("tokenUse", String.class)) && claims.getId() != null) {
                mongoTemplate.findAndRemove(
                        Query.query(Criteria.where("_id").is(claims.getId()).and("tokenHash").is(hash(rawToken))),
                        RefreshSession.class);
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            // Logout remains idempotent for expired or malformed refresh tokens.
        }
    }

    private AuthDtos.AuthResponse response(User user) {
        String refreshToken = jwtService.issueRefresh(user);
        Claims claims = jwtService.parse(refreshToken);
        mongoTemplate.save(new RefreshSession(claims.getId(), user.getId(), hash(refreshToken),
                claims.getExpiration().toInstant(), Instant.now()));
        return new AuthDtos.AuthResponse(jwtService.issue(user), refreshToken, "Bearer",
                new AuthDtos.UserView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.getRole()));
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by this runtime", exception);
        }
    }
}
