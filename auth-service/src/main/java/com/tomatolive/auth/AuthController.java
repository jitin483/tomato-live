package com.tomatolive.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final AuthService service;

    AuthController(AuthService service) { this.service = service; }

    @Operation(summary = "Register a CUSTOMER, RESTAURANT or RIDER")
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    AuthDtos.Tokens register(@Valid @RequestBody AuthDtos.Register request) { return service.register(request); }

    @Operation(summary = "Exchange credentials for tokens")
    @PostMapping("/login")
    AuthDtos.Tokens login(@Valid @RequestBody AuthDtos.Login request) { return service.login(request); }

    @Operation(summary = "Rotate a single-use refresh token")
    @PostMapping("/refresh")
    AuthDtos.Tokens refresh(@Valid @RequestBody AuthDtos.Refresh request) {
        return service.refresh(request.refreshToken());
    }

    @Operation(summary = "Revoke a refresh token family")
    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody AuthDtos.Refresh request) { service.logout(request.refreshToken()); }

    @Operation(summary = "Current identity", security = @SecurityRequirement(name = "bearer"))
    @GetMapping("/me")
    Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("id", jwt.getSubject(), "roles", jwt.getClaimAsStringList("roles"));
    }
}
