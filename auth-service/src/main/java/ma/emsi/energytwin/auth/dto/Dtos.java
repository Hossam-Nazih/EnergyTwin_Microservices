package ma.emsi.energytwin.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Dtos {
    private Dtos() {}

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    /** The refresh token normally comes from the HttpOnly cookie; the body is for non-browser clients. */
    public record RefreshRequest(String refreshToken) {}

    public record RolesRequest(@NotEmpty Set<String> roles) {}

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {}

    public record UserDto(UUID id, String username, String email, List<String> roles, boolean enabled) {}
}
