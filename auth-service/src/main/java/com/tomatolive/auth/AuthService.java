package com.tomatolive.auth;

import com.tomatolive.auth.token.RefreshTokenStore;
import com.tomatolive.web.ApiException;
import com.tomatolive.web.WebSecurityConfig;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
class AuthService {
    private static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    @FunctionalInterface private interface Sql<T> { T run() throws SQLException; }

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final RefreshTokenStore refreshTokens;
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder jwt, RefreshTokenStore refreshTokens) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.dummyHash = passwords.encode("timing-equaliser");
    }

    AuthDtos.Tokens register(AuthDtos.Register request) {
        if (request.role() == User.Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Admin accounts cannot self-register");
        }
        requireBcryptLength(request.password());
        var user = users.save(new User(normalise(request.email()),
                passwords.encode(request.password()), request.role()));
        return tokens(user, sql(() -> refreshTokens.issue(user.id())));
    }

    AuthDtos.Tokens login(AuthDtos.Login request) {
        requireBcryptLength(request.password());
        var user = users.findByEmail(normalise(request.email()));
        boolean matches = passwords.matches(request.password(), user.map(User::passwordHash).orElse(dummyHash));
        if (user.isEmpty() || !matches) throw unauthorized();
        return tokens(user.get(), sql(() -> refreshTokens.issue(user.get().id())));
    }

    AuthDtos.Tokens refresh(String token) {
        var rotation = sql(() -> refreshTokens.rotate(token)).orElseThrow(AuthService::unauthorized);
        var user = users.findById(rotation.userId()).orElseThrow(AuthService::unauthorized);
        return tokens(user, rotation.token());
    }

    void logout(String token) {
        sql(() -> { refreshTokens.revoke(token); return null; });
    }

    private AuthDtos.Tokens tokens(User user, String refreshToken) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(WebSecurityConfig.ISSUER).subject(user.id().toString())
                .issuedAt(now).expiresAt(now.plus(ACCESS_TTL))
                .claim("roles", List.of(user.role().name())).build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        var access = jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthDtos.Tokens(user.id(), access, refreshToken, "Bearer", ACCESS_TTL.toSeconds());
    }

    private static void requireBcryptLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Password exceeds 72 bytes");
        }
    }
    private static String normalise(String email) { return email.trim().toLowerCase(Locale.ROOT); }
    private static ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid credentials");
    }
    private static <T> T sql(Sql<T> work) {
        try {
            return work.run();
        } catch (SQLException e) {
            throw new DataAccessResourceFailureException("Token store failure", e);
        }
    }
}
