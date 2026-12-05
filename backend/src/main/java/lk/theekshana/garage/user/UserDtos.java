package lk.theekshana.garage.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {
    private UserDtos() {}

    public record CreateMechanicRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String temporaryPassword,
            @Size(max = 30) String phone) {}

    public record CreateStaffRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String temporaryPassword,
            @Size(max = 30) String phone,
            @NotNull Role role) {}

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String temporaryPassword,
            @Size(max = 30) String phone) {}

    public record UserView(String id, String fullName, String email, String phone, Role role) {
        public static UserView from(User user) {
            return new UserView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.getRole());
        }
    }

    public record MechanicOption(String id, String fullName) {}
}
