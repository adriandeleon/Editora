package com.example.shelf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Tests {@link Shelf} against a real PostgreSQL that Testcontainers starts in a container.
 *
 * <p>The container is {@code static}, so it starts once for the class and every test shares it;
 * {@link #emptyShelf()} clears the table between tests. With no Docker or Podman reachable, the
 * whole class is skipped rather than failed ({@code disabledWithoutDocker}).
 */
@Testcontainers(disabledWithoutDocker = true)
class ShelfTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    private static Connection connection;
    private static Shelf shelf;

    @BeforeAll
    static void connect() throws SQLException {
        connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        shelf = new Shelf(connection);
        shelf.createTable();
    }

    @AfterAll
    static void disconnect() throws SQLException {
        connection.close();
    }

    @BeforeEach
    void emptyShelf() throws SQLException {
        shelf.clear();
    }

    @Test
    void addingTheSameItemTwiceAddsUpTheQuantity() throws SQLException {
        shelf.add("pencil", new BigDecimal("0.50"), 3);
        shelf.add("pencil", new BigDecimal("0.50"), 2);
        assertEquals(Optional.of(5), shelf.quantity("pencil"));
    }

    @Test
    void theDatabaseRejectsANegativePrice() {
        // The CHECK constraint lives in PostgreSQL, so only a real database can prove it holds.
        assertThrows(SQLException.class, () -> shelf.add("eraser", new BigDecimal("-1.00"), 1));
    }

    @Test
    void totalOfAnEmptyShelfIsZero_failsOnPurpose() throws SQLException {
        // Fails on purpose: SUM over NUMERIC(10, 2) comes back as 0, not 0.00, so the scales differ.
        // It is here so Test Results has a red row; a red result is the sample working.
        assertEquals(new BigDecimal("0.00"), shelf.total());
    }

    @Test
    @Disabled("Skipped on purpose, so Test Results has a skipped row")
    void restockingFromASupplierFeed() {}

    @ParameterizedTest(name = "{0} x {2} at {1} = {3}")
    @CsvSource({
        "notebook, 2.25, 4, 9.00",
        "stapler,  7.10, 1, 7.10",
        "marker,   1.20, 10, 12.00",
    })
    void totalIsPriceTimesQuantity(String name, BigDecimal price, int quantity, BigDecimal total)
            throws SQLException {
        shelf.add(name, price, quantity);
        assertEquals(total, shelf.total());
    }
}
