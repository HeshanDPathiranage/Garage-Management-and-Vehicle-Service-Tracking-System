package lk.theekshana.garage.config;

import lk.theekshana.garage.user.Role;
import lk.theekshana.garage.user.User;
import lk.theekshana.garage.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements CommandLineRunner {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String name;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
                          @Value("${GARAGE_ADMIN_EMAIL:}") String email,
                          @Value("${GARAGE_ADMIN_PASSWORD:}") String password,
                          @Value("${GARAGE_ADMIN_NAME:Garage Administrator}") String name) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email.trim().toLowerCase();
        this.password = password;
        this.name = name;
    }

    @Override
    public void run(String... args) {
        if (email.isBlank() && password.isBlank()) return;
        if (email.isBlank() || password.length() < 12) {
            throw new IllegalStateException("Set both GARAGE_ADMIN_EMAIL and a GARAGE_ADMIN_PASSWORD of at least 12 characters");
        }
        if (!users.existsByEmailIgnoreCase(email)) {
            User admin = users.save(new User(email, passwordEncoder.encode(password), name, null, Role.ADMIN));
            admin.setModifiedBy(admin.getId());
            users.save(admin);
        }
    }
}
