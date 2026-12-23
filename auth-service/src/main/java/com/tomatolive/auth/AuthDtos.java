package com.tomatolive.auth;

import jakarta.validation.constraints.*;
import java.util.UUID;

final class AuthDtos {
    private AuthDtos() {}

    record Register(@NotBlank @Email @Size(max = 254) String email,
                    @NotBlank @Size(min = 10, max = 72) String password,
                    @NotNull User.Role role) {}
    record Login(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}
    record Refresh(@NotBlank @Size(max = 100) String refreshToken) {}
    record Tokens(UUID userId, String accessToken, String refreshToken, String tokenType, long expiresIn) {}
}
