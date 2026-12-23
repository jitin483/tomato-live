package com.tomatolive.dispatch;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Every method is one database transaction. The database arbitrates all races. */
public class AssignmentStore {
    public enum Result { ACCEPTED, ALREADY_ACCEPTED, OFFER_NOT_FOUND, OFFER_EXPIRED,
                         OFFER_NOT_AVAILABLE, NO_CAPACITY, ORDER_ALREADY_ASSIGNED }

    @FunctionalInterface public interface Connections { Connection open() throws SQLException; }
    @FunctionalInterface private interface Work<T> { T run(Connection c) throws SQLException; }

    private static final int MAX_ATTEMPTS = 5;
    private final Connections connections;

    public AssignmentStore(Connections connections) { this.connections = connections; }

    /** Returns false when the Kafka event or order was already processed. */
    public boolean registerReadyOrder(UUID eventId, UUID orderId) throws SQLException {
        try {
            return inTransaction(c -> {
                update(c, "INSERT INTO inbox_event (event_id) VALUES (?)", eventId);
                update(c, "INSERT INTO dispatch_order (order_id) VALUES (?)", orderId);
                return true;
            });
        } catch (SQLIntegrityConstraintViolationException duplicate) {
            return false;
        }
    }

    /** Fails with a constraint violation if the order already has a live offer. */
    public UUID createOffer(UUID orderId, UUID riderId) throws SQLException {
        UUID offerId = UUID.randomUUID();
        inTransaction(c -> update(c, "INSERT INTO dispatch_offer (offer_id, order_id, rider_id, expires_at) "
                + "VALUES (?, ?, ?, CURRENT_TIMESTAMP(6) + INTERVAL 30 SECOND)", offerId, orderId, riderId));
        return offerId;
    }

    public Result accept(UUID offerId, UUID riderId) throws SQLException {
        return inTransaction(c -> {
            if (update(c, "UPDATE dispatch_offer SET state = 'ACCEPTED' WHERE offer_id = ? AND rider_id = ? "
                    + "AND state = 'OFFERED' AND expires_at > CURRENT_TIMESTAMP(6)", offerId, riderId) == 0) {
                return rejectionReason(c, offerId, riderId);
            }
            if (update(c, "UPDATE rider_capacity SET active_load = active_load + 1 "
                    + "WHERE rider_id = ? AND active_load < capacity", riderId) == 0) {
                c.rollback();
                return Result.NO_CAPACITY;
            }
            String orderId = queryString(c, "SELECT order_id FROM dispatch_offer WHERE offer_id = ?", offerId);
            if (update(c, "UPDATE dispatch_order SET assigned_rider_id = ?, state = 'ASSIGNED', "
                    + "version = version + 1 WHERE order_id = ? AND assigned_rider_id IS NULL", riderId, orderId) == 0) {
                c.rollback();
                return Result.ORDER_ALREADY_ASSIGNED;
            }
            update(c, "INSERT INTO outbox_event (event_id, aggregate_id, type, payload) "
                    + "VALUES (?, ?, 'RiderAssigned', JSON_OBJECT('orderId', ?, 'riderId', ?))",
                    UUID.randomUUID(), orderId, orderId, riderId);
            return Result.ACCEPTED;
        });
    }

    /** Called by the timeout worker. Returns the number of offers expired. */
    public int expireDueOffers() throws SQLException {
        return inTransaction(c -> update(c, "UPDATE dispatch_offer SET state = 'EXPIRED' "
                + "WHERE state = 'OFFERED' AND expires_at <= CURRENT_TIMESTAMP(6)"));
    }

    private Result rejectionReason(Connection c, UUID offerId, UUID riderId) throws SQLException {
        String state = queryString(c, "SELECT CASE WHEN state = 'OFFERED' AND expires_at <= CURRENT_TIMESTAMP(6) "
                + "THEN 'EXPIRED' ELSE state END FROM dispatch_offer WHERE offer_id = ? AND rider_id = ?",
                offerId, riderId);
        if (state == null) return Result.OFFER_NOT_FOUND;
        return switch (state) {
            case "ACCEPTED" -> Result.ALREADY_ACCEPTED;
            case "EXPIRED" -> Result.OFFER_EXPIRED;
            default -> Result.OFFER_NOT_AVAILABLE;
        };
    }

    /** Retries only deadlocks and serialization failures, with bounded jittered backoff. */
    private <T> T inTransaction(Work<T> work) throws SQLException {
        for (int attempt = 1; ; attempt++) {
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
            } catch (SQLException e) {
                if (!"40001".equals(e.getSQLState()) || attempt == MAX_ATTEMPTS) throw e;
                backOff(attempt, e);
            }
        }
    }

    private static void backOff(int attempt, SQLException cause) throws SQLException {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(5L << attempt) + 1);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw cause;
        }
    }

    private static int update(Connection c, String sql, Object... args) throws SQLException {
        try (var statement = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) statement.setString(i + 1, args[i].toString());
            return statement.executeUpdate();
        }
    }

    private static String queryString(Connection c, String sql, Object... args) throws SQLException {
        try (var statement = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) statement.setString(i + 1, args[i].toString());
            try (var rows = statement.executeQuery()) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }
}
