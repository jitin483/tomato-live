package com.tomatolive.dispatch;

import static com.tomatolive.dispatch.AssignmentStore.Result.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

/** Needs an empty MySQL 8 schema: -Ddispatch.jdbc.url=... (skipped otherwise). */
class AssignmentStoreTest {
    static final String URL = System.getProperty("dispatch.jdbc.url");
    static AssignmentStore store;

    static Connection open() throws SQLException { return DriverManager.getConnection(URL); }

    @BeforeAll static void migrate() throws Exception {
        assumeTrue(URL != null, "no MySQL configured");
        String sql = Files.readString(Path.of(System.getProperty("dispatch.migration",
                "src/main/resources/db/migration/V1__dispatch.sql")));
        try (var c = open(); var s = c.createStatement()) {
            for (String part : sql.split(";")) if (!part.isBlank()) s.execute(part);
        }
        store = new AssignmentStore(AssignmentStoreTest::open);
    }

    static void exec(String sql) throws SQLException {
        try (var c = open(); var s = c.createStatement()) { s.execute(sql); }
    }
    static int number(String sql) throws SQLException {
        try (var c = open(); var s = c.createStatement(); var r = s.executeQuery(sql)) {
            r.next(); return r.getInt(1);
        }
    }
    static UUID rider(int capacity) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO rider_capacity (rider_id, capacity) VALUES ('" + id + "', " + capacity + ")");
        return id;
    }
    static UUID order() throws SQLException {
        UUID id = UUID.randomUUID();
        assertTrue(store.registerReadyOrder(UUID.randomUUID(), id));
        return id;
    }
    static int load(UUID rider) throws SQLException {
        return number("SELECT active_load FROM rider_capacity WHERE rider_id = '" + rider + "'");
    }
    static <T> List<T> together(List<Callable<T>> tasks) throws Exception {
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(Math.min(tasks.size(), 32))) {
            var futures = tasks.stream().map(t -> pool.submit(() -> { gate.await(); return t.call(); })).toList();
            gate.countDown();
            var results = new ArrayList<T>();
            for (var f : futures) results.add(f.get(60, TimeUnit.SECONDS));
            return results;
        }
    }

    @RepeatedTest(20) void simultaneousAcceptanceHasOneWinner() throws Exception {
        UUID owner = rider(2), other = rider(2), offer = store.createOffer(order(), owner);
        var results = together(List.of(() -> store.accept(offer, owner), () -> store.accept(offer, owner),
                () -> store.accept(offer, other)));
        assertEquals(1, Collections.frequency(results, ACCEPTED));
        assertEquals(OFFER_NOT_FOUND, results.get(2));
        assertEquals(1, load(owner));
        assertEquals(0, load(other));
    }
    @RepeatedTest(20) void lastCapacitySlotIsReservedOnce() throws Exception {
        UUID r = rider(1), a = store.createOffer(order(), r), b = store.createOffer(order(), r);
        var results = together(List.of(() -> store.accept(a, r), () -> store.accept(b, r)));
        assertEquals(1, Collections.frequency(results, ACCEPTED));
        assertEquals(1, Collections.frequency(results, NO_CAPACITY));
        assertEquals(1, load(r));
    }
    @Test void expiredOfferIsRejected() throws Exception {
        UUID r = rider(1), offer = store.createOffer(order(), r);
        assertEquals(30, number("SELECT TIMESTAMPDIFF(SECOND, created_at, expires_at) FROM dispatch_offer "
                + "WHERE offer_id = '" + offer + "'"), 1);
        exec("UPDATE dispatch_offer SET expires_at = CURRENT_TIMESTAMP(6) WHERE offer_id = '" + offer + "'");
        assertEquals(OFFER_EXPIRED, store.accept(offer, r));
        assertTrue(store.expireDueOffers() >= 1);
        assertEquals(OFFER_EXPIRED, store.accept(offer, r));
        assertEquals(0, load(r));
    }
    @Test void duplicateEventIsProcessedOnce() throws Exception {
        UUID event = UUID.randomUUID(), order = UUID.randomUUID();
        var results = together(List.of(() -> store.registerReadyOrder(event, order),
                () -> store.registerReadyOrder(event, order)));
        assertEquals(1, Collections.frequency(results, true));
    }
    @Test void onlyOneLiveOfferPerOrder() throws Exception {
        UUID order = order();
        store.createOffer(order, rider(1));
        UUID second = rider(1);
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> store.createOffer(order, second));
    }
    @Test void threeHundredOrdersNeverExceedCapacity() throws Exception {
        var riders = new ArrayList<UUID>();
        for (int i = 0; i < 100; i++) riders.add(rider(2));
        var tasks = new ArrayList<Callable<AssignmentStore.Result>>();
        for (int i = 0; i < 300; i++) {
            UUID r = riders.get(i % 100), offer = store.createOffer(order(), r);
            tasks.add(() -> store.accept(offer, r));
        }
        var results = together(tasks);
        assertEquals(200, Collections.frequency(results, ACCEPTED));
        assertEquals(100, Collections.frequency(results, NO_CAPACITY));
        for (UUID r : riders) assertEquals(2, load(r));
    }
}
