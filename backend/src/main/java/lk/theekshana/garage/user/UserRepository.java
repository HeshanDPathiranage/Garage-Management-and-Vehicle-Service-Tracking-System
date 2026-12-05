package lk.theekshana.garage.user;

import java.util.Optional;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRoleAndStatusOrderByFullNameAsc(Role role, String status);
    List<User> findByRoleInAndStatusOrderByFullNameAsc(List<Role> roles, String status);
}
