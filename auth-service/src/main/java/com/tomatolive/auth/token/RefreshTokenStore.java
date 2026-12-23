package com.tomatolive.auth.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Single-use refresh tokens. Only SHA-256 hashes are stored. Reuse revokes the whole family. */
public class RefreshTokenStore {
    public record Rotation(UUID userId, String token) {}

    @FunctionalInterface public interface Connections { Connection open() throws SQLException; }
    @FunctionalInterface private interface Work<T> { T run(Connection c) throws SQLException; }
    private record Row(UUID userId, String familyId, boolean used, boolean dead) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private final Connections connections;

    public RefreshTokenStore(Connections connections) { this.connections = connections; }

    public String issue(UUID userId) throws SQLException {
        return inTransaction(c -> insert(c, userId, UUID.randomUUID().toString()));
    }

    public Optional<Rotation> rotate(String token) throws SQLException {
        return inTransaction(c -> {
            Row row = lock(c, hash(token));
            if (row == null) return Optional.empty();
            if (row.used()) {
                revokeFamily(c, row.familyId());
                return Optional.empty();
            }
            if (row.dead()) return Optional.empty();
            update(c, "UPDATE refresh_token SET used_at = CURRENT_TIMESTAMP(6) WHERE token_hash = ?", hash(token));
            return Optional.of(new Rotation(row.userId(), insert(c, row.userId(), row.familyId())));
        });
    }

    public void revoke(String token) throws SQLException {
        inTransaction(c -> {
            Row row = lock(c, hash(token));
            if (row != null) revokeFamily(c, row.familyId());
            return null;
        });
    }

    private static Row lock(Connection c, String hash) throws SQLException {
        try (var s = c.prepareStatement("SELECT user_id, family_id, used_at IS NOT NULL, "
                + "revoked_at IS NOT NULL OR expires_at <= CURRENT_TIMESTAMP(6) "
                + "FROM refresh_token WHERE token_hash = ? FOR UPDATE")) {
            s.setString(1, hash);
            try (var r = s.executeQuery()) {
                if (!r.next()) return null;
                return new Row(UUID.fromString(r.getString(1)), r.getString(2), r.getBoolean(3), r.getBoolean(4));
            }
        }
    }

    private static String insert(Connection c, UUID userId, String familyId) throws SQLException {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        update(c, "INSERT INTO refresh_token (token_hash, user_id, family_id, expires_at) "
                + "VALUES (?, ?, ?, CURRENT_TIMESTAMP(6) + INTERVAL 14 DAY)", hash(token), userId.toString(), familyId);
        return token;
    }

    private static void revokeFamily(Connection c, String familyId) throws SQLException {
        update(c, "UPDATE refresh_token SET revoked_at = CURRENT_TIMESTAMP(6) WHERE family_id = ?", familyId);
    }

    private static void update(Connection c, String sql, String... args) throws SQLException {
        try (var s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setString(i + 1, args[i]);
            s.executeUpdate();
        }
    }

    static String hash(String token) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private <T> T inTransaction(Work<T> work) throws SQLException {
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }
}
