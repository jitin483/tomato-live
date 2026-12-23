package com.tomatolive.auth.token;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

/** Needs an empty MySQL 8 schema: -Dauth.jdbc.url=... (skipped otherwise). */
class RefreshTokenStoreTest {
    static final String URL = System.getProperty("auth.jdbc.url");
    static RefreshTokenStore store;
    static final UUID USER = UUID.randomUUID();

    static Connection open() throws SQLException { return DriverManager.getConnection(URL); }

    @BeforeAll static void migrate() throws Exception {
        assumeTrue(URL != null, "no MySQL configured");
        String sql = Files.readString(Path.of(System.getProperty("auth.migration",
                "src/main/resources/db/migration/V1__auth.sql")));
        try (var c = open(); var s = c.createStatement()) {
            for (String part : sql.split(";")) if (!part.isBlank()) s.execute(part);
            s.execute("INSERT INTO users VALUES ('" + USER + "','a@b.test','x','CUSTOMER',CURRENT_TIMESTAMP(6))");
        }
        store = new RefreshTokenStore(RefreshTokenStoreTest::open);
    }

    @Test void rotationIsSingleUseAndReuseRevokesFamily() throws Exception {
        String first = store.issue(USER);
        var second = store.rotate(first).orElseThrow();
        assertEquals(USER, second.userId());
        assertTrue(store.rotate(first).isEmpty());
        assertTrue(store.rotate(second.token()).isEmpty());
    }
    @Test void logoutRevokes() throws Exception {
        String token = store.issue(USER);
        store.revoke(token);
        assertTrue(store.rotate(token).isEmpty());
    }
    @Test void unknownTokenIsRejected() throws Exception {
        assertTrue(store.rotate("nope").isEmpty());
    }
    @RepeatedTest(20) void concurrentRefreshHasOneWinnerAndNoSurvivor() throws Exception {
        String token = store.issue(USER);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Optional<RefreshTokenStore.Rotation>> task = () -> { gate.await(); return store.rotate(token); };
            var futures = List.of(pool.submit(task), pool.submit(task));
            gate.countDown();
            var winners = new java.util.ArrayList<RefreshTokenStore.Rotation>();
            for (var f : futures) f.get(30, TimeUnit.SECONDS).ifPresent(winners::add);
            assertEquals(1, winners.size());
            assertTrue(store.rotate(winners.get(0).token()).isEmpty());
        }
    }
}
