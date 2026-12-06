package com.example.shelf;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/** A shelf of items kept in a SQL table: the same shelf as the debug samples, stored in PostgreSQL. */
public final class Shelf {

    private final Connection connection;

    public Shelf(Connection connection) {
        this.connection = connection;
    }

    /** Creates the {@code item} table if it isn't there yet. */
    public void createTable() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS item (
                        name     TEXT PRIMARY KEY,
                        price    NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
                        quantity INTEGER NOT NULL CHECK (quantity > 0)
                    )""");
        }
    }

    /** Removes every item. */
    public void clear() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("TRUNCATE item");
        }
    }

    /** Puts {@code quantity} of an item on the shelf, adding to what is already there. */
    public void add(String name, BigDecimal price, int quantity) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                """
                INSERT INTO item (name, price, quantity) VALUES (?, ?, ?)
                ON CONFLICT (name) DO UPDATE SET quantity = item.quantity + EXCLUDED.quantity""")) {
            ps.setString(1, name);
            ps.setBigDecimal(2, price);
            ps.setInt(3, quantity);
            ps.executeUpdate();
        }
    }

    /** How many of an item are on the shelf, if it is there at all. */
    public Optional<Integer> quantity(String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT quantity FROM item WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getInt(1)) : Optional.empty();
            }
        }
    }

    /** The price of everything on the shelf. The database does the sum. */
    public BigDecimal total() throws SQLException {
        try (Statement st = connection.createStatement();
                ResultSet rs = st.executeQuery("SELECT COALESCE(SUM(price * quantity), 0) FROM item")) {
            rs.next();
            return rs.getBigDecimal(1);
        }
    }
}
